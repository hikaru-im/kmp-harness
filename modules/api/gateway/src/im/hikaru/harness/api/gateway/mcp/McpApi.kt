package im.hikaru.harness.api.gateway.mcp

import im.hikaru.contracts.common.ApiResult
import im.hikaru.contracts.harness.mcp.McpAuthenticateRequest
import im.hikaru.contracts.harness.mcp.McpAuthenticateResponse
import im.hikaru.contracts.harness.mcp.McpEnabledRequest
import im.hikaru.contracts.harness.mcp.McpListResponse
import im.hikaru.contracts.harness.mcp.McpMutationResponse
import im.hikaru.contracts.harness.mcp.McpRemoveRequest
import im.hikaru.contracts.harness.mcp.McpUpsertRequest
import im.hikaru.harness.api.gateway.ApiEndpoint
import im.hikaru.harness.api.gateway.ApiGateway
import im.hikaru.harness.runtime.Context
import im.hikaru.harness.runtime.effect.Disposable
import im.hikaru.harness.runtime.service.ServiceKey

/** Management methods backed by the Host's user-owned MCP profile service. */
public interface McpApiService {
    public suspend fun list(): ApiResult<McpListResponse>
    public suspend fun upsert(request: McpUpsertRequest): ApiResult<McpMutationResponse>
    public suspend fun setEnabled(request: McpEnabledRequest): ApiResult<McpMutationResponse>
    public suspend fun remove(request: McpRemoveRequest): ApiResult<McpMutationResponse>
    public suspend fun authenticate(request: McpAuthenticateRequest): ApiResult<McpAuthenticateResponse>
}

public object McpApiKey : ServiceKey<McpApiService>("api.mcp")

public object McpListEndpoint : ApiEndpoint<Unit, McpListResponse>("mcp.list")
public object McpUpsertEndpoint : ApiEndpoint<McpUpsertRequest, McpMutationResponse>("mcp.upsert")
public object McpEnabledEndpoint : ApiEndpoint<McpEnabledRequest, McpMutationResponse>("mcp.enabled")
public object McpRemoveEndpoint : ApiEndpoint<McpRemoveRequest, McpMutationResponse>("mcp.remove")
public object McpAuthenticateEndpoint : ApiEndpoint<McpAuthenticateRequest, McpAuthenticateResponse>("mcp.authenticate")

/** Registers all MCP management methods as one owner-scoped group. */
public suspend fun ApiGateway.registerMcpApi(owner: Context): Disposable {
    val service = owner.get(McpApiKey)
    if (service == null) {
        return Disposable {}
    }

    val registrations = mutableListOf<Disposable>()
    try {
        registrations += register(McpListEndpoint) { service.list() }
        registrations += register(McpUpsertEndpoint) { service.upsert(it) }
        registrations += register(McpEnabledEndpoint) { service.setEnabled(it) }
        registrations += register(McpRemoveEndpoint) { service.remove(it) }
        registrations += register(McpAuthenticateEndpoint) { service.authenticate(it) }
        val group = Disposable { registrations.asReversed().forEach { it.dispose() } }
        return owner.effect(group)
    } catch (error: Throwable) {
        registrations.asReversed().forEach { registration ->
            try {
                registration.dispose()
            } catch (_: Throwable) {
                // Preserve the registration error; owner cleanup remains authoritative.
            }
        }
        throw error
    }
}
