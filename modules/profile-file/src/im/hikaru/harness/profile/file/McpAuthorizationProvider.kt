package im.hikaru.harness.profile.file

import im.hikaru.contracts.harness.mcp.McpAuthStatus
import kotlinx.serialization.json.JsonObject

/**
 * Host-owned authorization capability. Config values are environment references; providers keep
 * credentials out of UI state and never return resolved tokens or Authorization headers.
 */
public interface McpAuthorizationProvider {
    public suspend fun status(serverName: String, config: JsonObject): McpAuthStatus

    /** Starts authorization and returns a browser URL, or null when the transport has no OAuth flow. */
    public suspend fun beginAuthorization(serverName: String, config: JsonObject): McpAuthorizationResult
}

public data class McpAuthorizationResult(
    val authorizationUrl: String? = null,
)
