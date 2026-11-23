package im.hikaru.harness.profile.file

import im.hikaru.contracts.common.ApiResult
import im.hikaru.contracts.harness.mcp.McpAuthenticateRequest
import im.hikaru.contracts.harness.mcp.McpAuthenticateResponse
import im.hikaru.contracts.harness.mcp.McpAuthStatus
import im.hikaru.contracts.harness.mcp.McpEnabledRequest
import im.hikaru.contracts.harness.mcp.McpListResponse
import im.hikaru.contracts.harness.mcp.McpMutationResponse
import im.hikaru.contracts.harness.mcp.McpRemoveRequest
import im.hikaru.contracts.harness.mcp.McpServerInfo
import im.hikaru.contracts.harness.mcp.McpUpsertRequest
import im.hikaru.harness.api.gateway.GatewayResultCodes
import im.hikaru.harness.api.gateway.mcp.McpApiService
import im.hikaru.harness.loader.Entry
import im.hikaru.harness.mcp.client.McpConnectionPhase
import im.hikaru.harness.mcp.client.McpRegistry
import im.hikaru.harness.mcp.client.McpTransportConfig
import im.hikaru.harness.mcp.client.decodeMcpServerConfig
import im.hikaru.harness.profile.EntryPatch
import im.hikaru.harness.profile.PatchValue
import java.nio.channels.FileChannel
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

public const val MCP_PROFILE_PLUGIN_NAME: String = "mcp-client"

public class ProfilePatchConflictException(
    public val expectedRevision: String,
    public val actualRevision: String,
) : IllegalStateException("Profile patch changed concurrently")

public class ProfilePatchReadOnlyException(
    public val entryId: String,
) : IllegalStateException("Profile entry is not user-owned: $entryId")

public class ProfilePatchEntryNotFoundException(
    public val entryId: String,
) : NoSuchElementException("MCP profile entry was not found: $entryId")

private class McpAuthorizationUnsupportedException : IllegalStateException("MCP authorization is unsupported")

private class McpAuthorizationUnavailableException : IllegalStateException("MCP authorization is unavailable")

public data class ProfilePatchRevision(
    public val digest: String,
    public val byteLength: Long,
)

public data class McpProfileEntry(
    public val entryId: String,
    public val serverName: String,
    public val config: JsonObject,
    public val disabled: Boolean,
    public val editable: Boolean,
)

public data class McpProfileSnapshot(
    public val revision: ProfilePatchRevision,
    public val entries: List<McpProfileEntry>,
)

public sealed interface McpProfilePatchOperation {
    public data class Upsert(
        public val serverName: String,
        public val config: JsonObject,
        public val disabled: Boolean = false,
    ) : McpProfilePatchOperation

    public data class SetEnabled(
        public val entryId: String,
        public val enabled: Boolean,
    ) : McpProfilePatchOperation

    public data class Remove(
        public val entryId: String,
    ) : McpProfilePatchOperation
}

public data class McpProfileMutationResult(
    public val snapshot: McpProfileSnapshot,
    public val saved: Boolean,
    public val applied: Boolean,
    public val applyFailureCode: String? = null,
)

/**
 * Owns the user patch document used by MCP management.
 *
 * The service only edits inserted `mcp-client` entries. Entries supplied by a bundle or another
 * overlay remain visible but are reported as read-only and cannot be removed through this API.
 */
public class McpProfilePatchMutationService(
    private val host: ProfiledHarnessHost,
    private val codec: ProfilePatchYamlCodec = ProfilePatchYamlCodec(),
    private val registry: McpRegistry? = null,
    private val authorizationProvider: McpAuthorizationProvider? = null,
) : McpApiService {
    private val mutex = Mutex()
    private val authMutex = Mutex()

    public suspend fun snapshot(): McpProfileSnapshot = mutex.withLock {
        withContext(Dispatchers.IO) { readSnapshot() }
    }

    override suspend fun list(): ApiResult<McpListResponse> = apiCall {
        val snapshot = snapshot()
        McpListResponse(snapshot.revision.digest, snapshot.entries.map { toApiServer(it) })
    }

    override suspend fun upsert(request: McpUpsertRequest): ApiResult<McpMutationResponse> = apiCall {
        val result = mutate(
            request.expectedRevision,
            McpProfilePatchOperation.Upsert(request.serverName, request.config, disabled = !request.enabled),
        )
        toApiResponse(result, result.snapshot.entries.firstOrNull { it.serverName == request.serverName })
    }

    override suspend fun setEnabled(request: McpEnabledRequest): ApiResult<McpMutationResponse> = apiCall {
        val result = mutate(
            request.expectedRevision,
            McpProfilePatchOperation.SetEnabled(request.entryId, request.enabled),
        )
        toApiResponse(result, result.snapshot.entries.firstOrNull { it.entryId == request.entryId })
    }

    override suspend fun remove(request: McpRemoveRequest): ApiResult<McpMutationResponse> = apiCall {
        val result = mutate(
            request.expectedRevision,
            McpProfilePatchOperation.Remove(request.entryId),
        )
        toApiResponse(result, null)
    }

    override suspend fun authenticate(request: McpAuthenticateRequest): ApiResult<McpAuthenticateResponse> =
        authMutex.withLock {
            apiCall {
                require(SERVER_NAME_PATTERN.matches(request.serverName)) { "Invalid MCP server name" }
                val provider = authorizationProvider ?: throw McpAuthorizationUnsupportedException()
                val entry = snapshot().entries.firstOrNull { it.serverName == request.serverName }
                    ?: throw ProfilePatchEntryNotFoundException(request.serverName)
                val config = decodeMcpServerConfig(entry.config)
                if (config.transport is McpTransportConfig.Stdio ||
                    provider.status(request.serverName, entry.config) == McpAuthStatus.Unsupported
                ) {
                    throw McpAuthorizationUnsupportedException()
                }
                val result = provider.beginAuthorization(request.serverName, entry.config)
                val url = result.authorizationUrl ?: throw McpAuthorizationUnavailableException()
                validateAuthorizationUrl(url)
                McpAuthenticateResponse(url)
            }
        }

    public suspend fun mutate(
        expectedRevision: String,
        operation: McpProfilePatchOperation,
    ): McpProfileMutationResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            val source = readDocument()
            if (source.revision.digest != expectedRevision) {
                throw ProfilePatchConflictException(expectedRevision, source.revision.digest)
            }

            val nextPatches = applyOperation(source.patches, operation)
            val encoded = codec.encode(nextPatches)
            // Decode before touching the target so strict field and secret checks remain enforced.
            codec.decode(encoded, host.home.profilePatch.toString())

            // Re-check after encoding so an external editor cannot be overwritten while we work.
            val latest = readDocument()
            if (latest.revision.digest != source.revision.digest) {
                throw ProfilePatchConflictException(expectedRevision, latest.revision.digest)
            }
            writeAtomically(host.home.profilePatch, encoded)
            val saved = readDocument()

            var applied = true
            var applyFailureCode: String? = null
            try {
                host.refresh()
            } catch (error: Throwable) {
                applied = false
                applyFailureCode = error::class.simpleName ?: "Unknown"
            }
            McpProfileMutationResult(
                snapshot = snapshotFrom(saved.patches, saved.revision),
                saved = true,
                applied = applied,
                applyFailureCode = applyFailureCode,
            )
        }
    }

    private fun applyOperation(
        patches: List<EntryPatch>,
        operation: McpProfilePatchOperation,
    ): List<EntryPatch> = when (operation) {
        is McpProfilePatchOperation.Upsert -> upsert(patches, operation)
        is McpProfilePatchOperation.SetEnabled -> setEnabled(patches, operation)
        is McpProfilePatchOperation.Remove -> remove(patches, operation)
    }

    private fun upsert(
        patches: List<EntryPatch>,
        operation: McpProfilePatchOperation.Upsert,
    ): List<EntryPatch> {
        validateServer(operation.serverName, operation.config)
        val entryId = entryId(operation.serverName)
        val rows = patches.toMutableList()
        val location = findInsertedEntry(rows, entryId)
        val entry = Entry(entryId, MCP_PROFILE_PLUGIN_NAME, operation.config, operation.disabled)
        if (location != null) {
            val (rowIndex, entryIndex) = location
            val row = rows[rowIndex]
            rows[rowIndex] = row.copy(insert = row.insert!!.toMutableList().also { it[entryIndex] = entry })
            return rows
        }
        if (host.current.entries.any { it.id == entryId && it.name == MCP_PROFILE_PLUGIN_NAME }) {
            throw ProfilePatchReadOnlyException(entryId)
        }
        rows += EntryPatch(insert = listOf(entry))
        return rows
    }

    private fun setEnabled(
        patches: List<EntryPatch>,
        operation: McpProfilePatchOperation.SetEnabled,
    ): List<EntryPatch> {
        validateEntryId(operation.entryId)
        val rows = patches.toMutableList()
        val location = findInsertedEntry(rows, operation.entryId)
        if (location != null) {
            val (rowIndex, entryIndex) = location
            val row = rows[rowIndex]
            val inserted = row.insert ?: error("MCP insertion row disappeared")
            val old = inserted[entryIndex]
            rows[rowIndex] = row.copy(insert = inserted.toMutableList().also {
                it[entryIndex] = old.copy(disabled = !operation.enabled)
            })
            return rows
        }
        if (host.current.entries.any { it.id == operation.entryId && it.name == MCP_PROFILE_PLUGIN_NAME }) {
            throw ProfilePatchReadOnlyException(operation.entryId)
        }
        throw ProfilePatchEntryNotFoundException(operation.entryId)
    }

    private fun remove(
        patches: List<EntryPatch>,
        operation: McpProfilePatchOperation.Remove,
    ): List<EntryPatch> {
        validateEntryId(operation.entryId)
        val rows = patches.toMutableList()
        val location = findInsertedEntry(rows, operation.entryId)
        if (location != null) {
            val (rowIndex, entryIndex) = location
            val row = rows[rowIndex]
            val remaining = row.insert!!.toMutableList().also { it.removeAt(entryIndex) }
            if (remaining.isEmpty()) rows.removeAt(rowIndex) else rows[rowIndex] = row.copy(insert = remaining)
            return rows
        }
        if (host.current.entries.any { it.id == operation.entryId && it.name == MCP_PROFILE_PLUGIN_NAME }) {
            throw ProfilePatchReadOnlyException(operation.entryId)
        }
        throw ProfilePatchEntryNotFoundException(operation.entryId)
    }

    private fun findInsertedEntry(
        patches: List<EntryPatch>,
        entryId: String,
    ): Pair<Int, Int>? = patches
        .mapIndexedNotNull { rowIndex, row ->
            row.insert?.indexOfFirst { it.id == entryId }?.takeIf { it >= 0 }?.let { rowIndex to it }
        }
        .firstOrNull()

    private fun readSnapshot(): McpProfileSnapshot {
        val document = readDocument()
        return snapshotFrom(document.patches, document.revision)
    }

    private fun snapshotFrom(
        patches: List<EntryPatch>,
        revision: ProfilePatchRevision,
    ): McpProfileSnapshot {
        val userEntries = patches.flatMap { it.insert.orEmpty() }
            .filter { it.name == MCP_PROFILE_PLUGIN_NAME }
            .mapNotNull { entry ->
                val config = entry.config as? JsonObject ?: return@mapNotNull null
                val serverName = config["serverName"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                McpProfileEntry(entry.id, serverName, config, entry.disabled, editable = true)
            }
        val userIds = userEntries.mapTo(hashSetOf()) { it.entryId }
        val readOnlyEntries = host.current.entries
            .asSequence()
            .filter { it.name == MCP_PROFILE_PLUGIN_NAME && it.id !in userIds }
            .mapNotNull { entry ->
                val config = entry.config as? JsonObject ?: return@mapNotNull null
                val serverName = config["serverName"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                McpProfileEntry(entry.id, serverName, config, entry.disabled, editable = false)
            }
            .toList()
        return McpProfileSnapshot(revision, userEntries + readOnlyEntries)
    }

    private suspend fun toApiServer(entry: McpProfileEntry): McpServerInfo {
        val live = registry?.states?.value?.get(entry.serverName)
        val authStatus = live?.authStatus ?: providerAuthStatus(entry) ?: configAuthStatus(entry.config)
        return McpServerInfo(
            entryId = entry.entryId,
            serverName = entry.serverName,
            config = entry.config,
            enabled = !entry.disabled,
            editable = entry.editable,
            connectionPhase = when {
                entry.disabled -> "disabled"
                live == null -> "configured"
                else -> live.phase.apiValue()
            },
            authStatus = authStatus,
            generation = live?.generation ?: 0L,
            toolCount = live?.toolCount,
            resourcesAvailable = live?.resourcesAvailable ?: false,
            failureCode = live?.failureCode,
        )
    }

    private fun McpConnectionPhase.apiValue(): String = when (this) {
        McpConnectionPhase.Connecting -> "connecting"
        McpConnectionPhase.Connected -> "connected"
        McpConnectionPhase.Reconnecting -> "reconnecting"
        McpConnectionPhase.Failed -> "failed"
    }

    private suspend fun providerAuthStatus(entry: McpProfileEntry): McpAuthStatus? {
        val provider = authorizationProvider ?: return null
        val transport = try {
            decodeMcpServerConfig(entry.config).transport
        } catch (_: IllegalArgumentException) {
            null
        }
        if (transport is McpTransportConfig.Stdio) return McpAuthStatus.Unsupported
        if (transport == null) return McpAuthStatus.Unknown
        return provider.status(entry.serverName, entry.config)
    }

    private fun configAuthStatus(config: JsonObject): McpAuthStatus = try {
        when (decodeMcpServerConfig(config).transport) {
            is McpTransportConfig.Stdio -> McpAuthStatus.Unsupported
            is McpTransportConfig.Http -> McpAuthStatus.Unknown
        }
    } catch (_: IllegalArgumentException) {
        val transportType = config["transport"]?.jsonObject?.get("type")?.jsonPrimitive?.contentOrNull
        if (transportType == "stdio") McpAuthStatus.Unsupported else McpAuthStatus.Unknown
    }

    private fun validateAuthorizationUrl(value: String) {
        val uri = try {
            java.net.URI(value)
        } catch (_: Exception) {
            throw IllegalArgumentException("Invalid MCP authorization URL")
        }
        require(
            !uri.isOpaque && uri.scheme?.lowercase() == "https" && !uri.host.isNullOrBlank() &&
                uri.rawUserInfo == null && uri.rawFragment == null &&
                (uri.port == -1 || uri.port in 1..65_535),
        ) { "Invalid MCP authorization URL" }
    }

    private suspend fun toApiResponse(
        result: McpProfileMutationResult,
        entry: McpProfileEntry?,
    ): McpMutationResponse = McpMutationResponse(
        revision = result.snapshot.revision.digest,
        saved = result.saved,
        applied = result.applied,
        applyFailureCode = result.applyFailureCode,
        server = entry?.let { toApiServer(it) },
    )

    private suspend fun <T> apiCall(block: suspend () -> T): ApiResult<T> = try {
        ApiResult(code = ApiResult.SUCCESS_CODE, msg = "", data = block())
    } catch (_: McpAuthorizationUnsupportedException) {
        ApiResult(code = GatewayResultCodes.Unsupported, msg = "MCP authorization is unsupported")
    } catch (_: McpAuthorizationUnavailableException) {
        ApiResult(code = GatewayResultCodes.ConfigurationError, msg = "MCP authorization is unavailable")
    } catch (_: ProfilePatchConflictException) {
        ApiResult(code = GatewayResultCodes.Conflict, msg = "MCP profile revision conflict")
    } catch (_: ProfilePatchReadOnlyException) {
        ApiResult(code = GatewayResultCodes.Forbidden, msg = "MCP profile entry is read-only")
    } catch (_: ProfilePatchEntryNotFoundException) {
        ApiResult(code = GatewayResultCodes.NotFound, msg = "MCP profile entry was not found")
    } catch (_: IllegalArgumentException) {
        ApiResult(code = GatewayResultCodes.BadRequest, msg = "Invalid MCP profile request")
    } catch (_: Throwable) {
        ApiResult(code = GatewayResultCodes.InternalError, msg = "MCP profile operation failed")
    }

    private fun validateServer(serverName: String, config: JsonObject) {
        require(SERVER_NAME_PATTERN.matches(serverName)) { "Invalid MCP server name" }
        require(config["serverName"]?.jsonPrimitive?.contentOrNull == serverName) {
            "MCP config serverName must match the requested server name"
        }
    }

    private fun validateEntryId(entryId: String) {
        require(ENTRY_ID_PATTERN.matches(entryId)) { "Invalid MCP profile entry id" }
    }

    private fun entryId(serverName: String): String = "mcp-client:$serverName"

    private fun readDocument(): Document {
        val path = host.home.profilePatch
        val content = if (Files.exists(path)) Files.readString(path) else "[]\n"
        return Document(codec.decode(content, path.toString()), revision(content))
    }

    private fun revision(content: String): ProfilePatchRevision = ProfilePatchRevision(
        digest = MessageDigest.getInstance("SHA-256")
            .digest(content.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) },
        byteLength = content.toByteArray(Charsets.UTF_8).size.toLong(),
    )

    private fun writeAtomically(path: Path, content: String) {
        path.parent?.let { Files.createDirectories(it) }
        val temporary = path.resolveSibling(".${path.fileName}.tmp-${UUID.randomUUID()}")
        try {
            Files.writeString(
                temporary,
                content,
                Charsets.UTF_8,
                StandardOpenOption.CREATE_NEW,
                StandardOpenOption.WRITE,
            )
            FileChannel.open(temporary, StandardOpenOption.WRITE).use { it.force(true) }
            try {
                Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private data class Document(
        val patches: List<EntryPatch>,
        val revision: ProfilePatchRevision,
    )

    private companion object {
        val SERVER_NAME_PATTERN = Regex("[A-Za-z0-9_-]{1,32}")
        val ENTRY_ID_PATTERN = Regex("mcp-client:[A-Za-z0-9_-]{1,32}")
    }
}
