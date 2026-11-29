// GENERATED from gateway-contract.openrpc.json (prototype)
package heimdall.gateway.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ApprovalCancelledPayload(
    @SerialName("session_id") val sessionId: String,
    @SerialName("stored_session_id") val storedSessionId: String,
    val reason: String,
    @SerialName("cancelled_count") val cancelledCount: Long,
    @SerialName("request_ids") val requestIds: List<String>,
)

@Serializable
data class ApprovalPendingParams(
    @SerialName("session_id") val sessionId: String,
    val profile: String? = null,
)

@Serializable
data class ApprovalPendingResult(
    val approvals: List<PendingApproval>,
)

@Serializable
data class BillingBlock(
    val provider: String,
    @SerialName("provider_label") val providerLabel: String,
    val model: String,
    @SerialName("billing_url") val billingUrl: String? = null,
    @SerialName("is_nous") val isNous: Boolean,
    val message: String,
    val unverified: Boolean? = null,
)

@Serializable
data class CanonicalApprovalParams(
    val profile: String? = null,
    @SerialName("session_id") val sessionId: String,
    @SerialName("execution_generation") val executionGeneration: Long,
    @SerialName("prompt_id") val promptId: String,
    val choice: String,
)

@Serializable
data class CanonicalAttachment(
    val path: String,
    val mime: String,
)

@Serializable
data class CanonicalClientIdentity(
    val name: String,
    val version: String? = null,
    val kind: String? = null,
)

@Serializable
data class CanonicalClientLabel(
    val name: String,
    val version: String? = null,
    val kind: String? = null,
)

@Serializable
data class CanonicalControlParams(
    val profile: String? = null,
    @SerialName("session_id") val sessionId: String,
    @SerialName("execution_generation") val executionGeneration: Long,
)

@Serializable
data class CanonicalCorrectionParams(
    val profile: String? = null,
    @SerialName("session_id") val sessionId: String,
    @SerialName("execution_generation") val executionGeneration: Long,
    val text: String,
)

@Serializable
class CanonicalCorrectionResult

@Serializable
data class CanonicalCreateParams(
    val profile: String? = null,
    @SerialName("request_id") val requestId: String? = null,
    val source: String? = null,
    val cwd: String? = null,
    @SerialName("row_cwd") val rowCwd: String? = null,
    val model: String? = null,
    val provider: String? = null,
    @SerialName("base_url") val baseUrl: String? = null,
    @SerialName("api_key") val apiKey: String? = null,
    val toolsets: List<String>? = null,
    val reasoning: String? = null,
    @SerialName("max_turns") val maxTurns: kotlinx.serialization.json.JsonElement? = null,
    @SerialName("ignore_rules") val ignoreRules: Boolean? = null,
    val yolo: Boolean? = null,
    @SerialName("safe_mode") val safeMode: Boolean? = null,
    @SerialName("ignore_user_config") val ignoreUserConfig: Boolean? = null,
    val skills: List<String>? = null,
    val checkpoints: Boolean? = null,
    @SerialName("accept_hooks") val acceptHooks: Boolean? = null,
    @SerialName("pass_session_id") val passSessionId: Boolean? = null,
    val editor: kotlinx.serialization.json.JsonElement? = null,
    val title: String? = null,
    val hidden: Boolean? = null,
    @SerialName("follow_profile_config") val followProfileConfig: Boolean? = null,
    @SerialName("service_tier") val serviceTier: String? = null,
    @SerialName("cwd_explicit") val cwdExplicit: Boolean? = null,
    @SerialName("run_budget") val runBudget: Double? = null,
    val verbose: Boolean? = null,
    @SerialName("client_env") val clientEnv: Map<String, String>? = null,
    val client: CanonicalClientIdentity? = null,
)

@Serializable
data class CanonicalEventsParams(
    val profile: String? = null,
    @SerialName("session_id") val sessionId: String,
    @SerialName("last_sequence") val lastSequence: Long? = null,
    @SerialName("last_seen") val lastSeen: Long? = null,
    @SerialName("replay_epoch") val replayEpoch: String? = null,
)

@Serializable
data class CanonicalEventsResult(
    val events: List<CanonicalReplayEvent>,
    @SerialName("latest_seq") val latestSeq: Long,
    @SerialName("last_sequence") val lastSequence: Long,
    val epoch: String,
    @SerialName("replay_epoch") val replayEpoch: String,
    val truncated: Boolean,
    @SerialName("snapshot_required") val snapshotRequired: Boolean,
    val count: Long,
    @SerialName("open_requests") val openRequests: List<OpenRequestEntry>? = null,
)

@Serializable
data class CanonicalListParams(
    val profile: String? = null,
    val scope: String? = null,
    val limit: Long? = null,
    val title: String? = null,
    @SerialName("include_hidden") val includeHidden: Boolean? = null,
    val workspace: String? = null,
    val picker: Boolean? = null,
    val query: String? = null,
    val cursor: String? = null,
)

@Serializable
data class CanonicalListResult(
    val sessions: List<CanonicalSessionListRow>,
    val scope: String,
    @SerialName("next_cursor") val nextCursor: String? = null,
)

@Serializable
data class CanonicalModelOverride(
    val model: String,
    val provider: String? = null,
    val reasoning: String? = null,
)

@Serializable
data class CanonicalPendingAdmission(
    @SerialName("admission_id") val admissionId: String,
    val ref: CanonicalSessionRef,
    val sequence: Long,
    val status: String,
    val outcome: String? = null,
    @SerialName("authority_epoch") val authorityEpoch: Long,
    @SerialName("execution_generation") val executionGeneration: Long? = null,
    @SerialName("input_id") val inputId: String,
    val text: String,
    val controls: List<String>? = null,
    val steering: Boolean? = null,
)

@Serializable
data class CanonicalPendingPrompt(
    val kind: String,
    @SerialName("prompt_id") val promptId: String,
    @SerialName("execution_generation") val executionGeneration: Long,
    val choices: List<String>,
    val command: String? = null,
    val description: String? = null,
    val edit: kotlinx.serialization.json.JsonElement? = null,
    val question: String? = null,
    @SerialName("multi_select") val multiSelect: Boolean? = null,
    @SerialName("timeout_s") val timeoutS: Long? = null,
)

@Serializable
data class CanonicalReplayEvent(
    val type: String,
    @SerialName("session_id") val sessionId: String,
    val payload: kotlinx.serialization.json.JsonElement,
    @SerialName("replay_epoch") val replayEpoch: String,
    val seq: Long,
    @SerialName("authority_epoch") val authorityEpoch: Long? = null,
    @SerialName("execution_generation") val executionGeneration: Long? = null,
    @SerialName("admission_id") val admissionId: String? = null,
)

@Serializable
data class CanonicalResumeParams(
    val profile: String? = null,
    @SerialName("session_id") val sessionId: String? = null,
    val title: String? = null,
    val latest: String? = null,
    val workspace: String? = null,
    val source: String? = null,
    val editor: kotlinx.serialization.json.JsonElement? = null,
    @SerialName("api_key") val apiKey: String? = null,
    @SerialName("defer_history") val deferHistory: Boolean? = null,
    @SerialName("omit_messages") val omitMessages: Boolean? = null,
    val cols: Long? = null,
    @SerialName("display_projection") val displayProjection: Boolean? = null,
)

@Serializable
data class CanonicalSessionHandle(
    val ref: CanonicalSessionRef,
    @SerialName("instance_id") val instanceId: String,
    @SerialName("authority_epoch") val authorityEpoch: Long,
    val revision: Long,
    @SerialName("execution_generation") val executionGeneration: Long,
    @SerialName("execution_state") val executionState: String,
)

@Serializable
data class CanonicalSessionInfo(
    val provider: String? = null,
    val tools: Map<String, List<String>>? = null,
    val skills: Map<String, List<String>>? = null,
    @SerialName("mcp_servers") val mcpServers: List<McpServerStatus>? = null,
    val version: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("update_behind") val updateBehind: kotlinx.serialization.json.JsonElement? = null,
    @SerialName("update_command") val updateCommand: String? = null,
    val branch: String? = null,
    val project: ProjectRef? = null,
    @SerialName("system_prompt") val systemPrompt: String? = null,
    @SerialName("context_length") val contextLength: Long? = null,
    @SerialName("enabled_toolsets") val enabledToolsets: List<String>? = null,
    @SerialName("tool_availability") val toolAvailability: kotlinx.serialization.json.JsonElement? = null,
    @SerialName("tool_availability_warnings") val toolAvailabilityWarnings: List<String>? = null,
    @SerialName("unknown_toolsets") val unknownToolsets: List<String>? = null,
    val usage: Usage? = null,
    val source: String,
    val model: String? = null,
    val lazy: Boolean,
    @SerialName("profile_id") val profileId: String,
    @SerialName("desktop_protocol") val desktopProtocol: String,
    @SerialName("profile_name") val profileName: String,
    val cwd: String? = null,
    @SerialName("edit_approval_policy") val editApprovalPolicy: String? = null,
    @SerialName("launch_request") val launchRequest: kotlinx.serialization.json.JsonElement? = null,
    val client: CanonicalClientLabel? = null,
    @SerialName("reasoning_effort") val reasoningEffort: String? = null,
    @SerialName("reasoning_effort_wire") val reasoningEffortWire: String? = null,
    @SerialName("service_tier") val serviceTier: String? = null,
    val fast: Boolean? = null,
    val title: String? = null,
    val archived: Boolean? = null,
    @SerialName("started_at") val startedAt: Double? = null,
    @SerialName("last_active_at") val lastActiveAt: Double? = null,
    val yolo: Boolean? = null,
    @SerialName("api_mode") val apiMode: String? = null,
    @SerialName("tool_count") val toolCount: Long? = null,
    @SerialName("credential_hint") val credentialHint: String? = null,
    @SerialName("config_warning") val configWarning: String? = null,
)

@Serializable
data class CanonicalSessionInfoParams(
    @SerialName("session_id") val sessionId: String,
)

@Serializable
data class CanonicalSessionListRow(
    @SerialName("session_id") val sessionId: String,
    val id: String,
    val title: String,
    val source: String? = null,
    @SerialName("started_at") val startedAt: Double? = null,
    @SerialName("message_count") val messageCount: Long,
    val running: Boolean,
    val model: String? = null,
    @SerialName("resolved_id") val resolvedId: String? = null,
    @SerialName("root_title") val rootTitle: String? = null,
    val preview: String? = null,
    @SerialName("last_reply") val lastReply: String? = null,
    val cwd: String? = null,
    @SerialName("git_branch") val gitBranch: String? = null,
    val workspace: String? = null,
    @SerialName("last_active_at") val lastActiveAt: Double? = null,
    val pinned: Boolean? = null,
)

@Serializable
data class CanonicalSessionRef(
    @SerialName("profile_id") val profileId: String,
    @SerialName("session_id") val sessionId: String,
)

@Serializable
data class CanonicalSnapshot(
    @SerialName("session_id") val sessionId: String,
    @SerialName("stored_session_id") val storedSessionId: String,
    val messages: List<TranscriptMessage>,
    @SerialName("messages_omitted") val messagesOmitted: Boolean? = null,
    @SerialName("display_messages") val displayMessages: List<TranscriptMessage>? = null,
    @SerialName("message_count") val messageCount: Long,
    val running: Boolean,
    @SerialName("authority_epoch") val authorityEpoch: Long,
    @SerialName("replay_epoch") val replayEpoch: String,
    @SerialName("last_sequence") val lastSequence: Long,
    @SerialName("subscription_id") val subscriptionId: String,
    val revision: Long,
    @SerialName("execution_generation") val executionGeneration: Long,
    val pending: List<CanonicalPendingAdmission>,
    val prompts: List<CanonicalPendingPrompt>,
    val info: CanonicalSnapshotInfo,
    @SerialName("pending_connection") val pendingConnection: ConnectionRequestPayload? = null,
    @SerialName("todo_state") val todoState: TodoState? = null,
    @SerialName("open_requests") val openRequests: List<OpenRequestEntry>? = null,
)

@Serializable
data class CanonicalSnapshotInfo(
    val provider: String? = null,
    val tools: Map<String, List<String>>? = null,
    val skills: Map<String, List<String>>? = null,
    @SerialName("mcp_servers") val mcpServers: List<McpServerStatus>? = null,
    val version: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("update_behind") val updateBehind: kotlinx.serialization.json.JsonElement? = null,
    @SerialName("update_command") val updateCommand: String? = null,
    val branch: String? = null,
    val project: ProjectRef? = null,
    @SerialName("system_prompt") val systemPrompt: String? = null,
    @SerialName("context_length") val contextLength: Long? = null,
    @SerialName("enabled_toolsets") val enabledToolsets: List<String>? = null,
    @SerialName("tool_availability") val toolAvailability: kotlinx.serialization.json.JsonElement? = null,
    @SerialName("tool_availability_warnings") val toolAvailabilityWarnings: List<String>? = null,
    @SerialName("unknown_toolsets") val unknownToolsets: List<String>? = null,
    val usage: Usage? = null,
    @SerialName("desktop_protocol") val desktopProtocol: String,
    val source: String? = null,
    val model: String? = null,
    val lazy: Boolean? = null,
    @SerialName("profile_id") val profileId: String? = null,
    @SerialName("profile_name") val profileName: String? = null,
    val cwd: String? = null,
    @SerialName("edit_approval_policy") val editApprovalPolicy: String? = null,
    @SerialName("launch_request") val launchRequest: kotlinx.serialization.json.JsonElement? = null,
    val client: CanonicalClientLabel? = null,
    @SerialName("reasoning_effort") val reasoningEffort: String? = null,
    @SerialName("reasoning_effort_wire") val reasoningEffortWire: String? = null,
    @SerialName("service_tier") val serviceTier: String? = null,
    val fast: Boolean? = null,
    val title: String? = null,
    val archived: Boolean? = null,
    @SerialName("started_at") val startedAt: Double? = null,
    @SerialName("last_active_at") val lastActiveAt: Double? = null,
    val yolo: Boolean? = null,
    @SerialName("api_mode") val apiMode: String? = null,
    @SerialName("tool_count") val toolCount: Long? = null,
    @SerialName("credential_hint") val credentialHint: String? = null,
    @SerialName("config_warning") val configWarning: String? = null,
)

@Serializable
data class CanonicalSubmitParams(
    val profile: String? = null,
    @SerialName("session_id") val sessionId: String,
    val text: String,
    @SerialName("submission_id") val submissionId: String? = null,
    @SerialName("input_id") val inputId: String? = null,
    val queued: Boolean? = null,
    val attachments: List<CanonicalAttachment>? = null,
    val finite: Boolean? = null,
    val unattended: Boolean? = null,
    val surface: String? = null,
    @SerialName("voice_context") val voiceContext: String? = null,
    val interrupted: Boolean? = null,
    @SerialName("voice_turn") val voiceTurn: Boolean? = null,
    @SerialName("display_kind") val displayKind: String? = null,
    @SerialName("title_preview") val titlePreview: String? = null,
    @SerialName("turn_author") val turnAuthor: CanonicalTurnAuthor? = null,
    @SerialName("api_text") val apiText: String? = null,
    @SerialName("model_override") val modelOverride: CanonicalModelOverride? = null,
    @SerialName("clarify_batch") val clarifyBatch: Boolean? = null,
)

@Serializable
class CanonicalSubmitResult

@Serializable
data class CanonicalTurnAuthor(
    val id: String? = null,
    val name: String? = null,
    @SerialName("is_bot") val isBot: Boolean? = null,
    val origin: String? = null,
)

@Serializable
enum class CatalogAppState {
    @SerialName("present") PRESENT,
    @SerialName("missing_app") MISSING_APP,
    @SerialName("app_not_running") APP_NOT_RUNNING,
    @SerialName("unknown") UNKNOWN,
}

@Serializable
data class CatalogApproved(
    val force: Boolean,
    val enable: Boolean,
    val ref: String? = null,
)

@Serializable
data class CatalogScan(
    val status: CatalogScanStatus,
    val summary: String,
)

@Serializable
enum class CatalogScanStatus {
    @SerialName("passed") PASSED,
    @SerialName("warnings") WARNINGS,
    @SerialName("failed") FAILED,
}

@Serializable
data class CatalogServerError(
    val name: String,
    val error: String,
)

@Serializable
enum class CatalogTier {
    @SerialName("official") OFFICIAL,
    @SerialName("verified") VERIFIED,
    @SerialName("community") COMMUNITY,
}

@Serializable
class ChangeSignalPayload

@Serializable
data class ClarifyRespondParams(
    @SerialName("session_id") val sessionId: String,
    @SerialName("execution_generation") val executionGeneration: Long,
    @SerialName("prompt_id") val promptId: String,
    val answer: String,
)

@Serializable
data class ConnectionDisplay(
    val suggested: List<String>,
)

@Serializable
data class ConnectionOperationTarget(
    val name: String,
    val kind: ConnectionTargetKind,
    val action: ConnectionTargetAction,
    val state: ConnectionTargetState,
    val resolved: Boolean? = null,
    val detail: String? = null,
    val instructions: String? = null,
    @SerialName("discovery_error") val discoveryError: String? = null,
    @SerialName("connect_url") val connectUrl: String? = null,
    @SerialName("connection_id") val connectionId: String? = null,
    val alias: String? = null,
    val attempt: String? = null,
    @SerialName("required_env") val requiredEnv: List<ConnectionTargetEnvField>? = null,
    val launch: ConnectionTargetLaunch? = null,
    val tools: List<String>? = null,
    val hint: String? = null,
    val display: String? = null,
    val description: String? = null,
    val tier: CatalogTier? = null,
    val platforms: List<String>? = null,
    val repo: String? = null,
    val sha: String? = null,
    val subdir: String? = null,
    val scan: CatalogScan? = null,
    @SerialName("requires_hermes") val requiresHermes: String? = null,
    @SerialName("has_desktop_half") val hasDesktopHalf: Boolean? = null,
    @SerialName("target_profile") val targetProfile: String? = null,
    @SerialName("app_state") val appState: CatalogAppState? = null,
    val skill: String? = null,
    val phase: InstallPhase? = null,
    val approved: CatalogApproved? = null,
    val enabled: Boolean? = null,
    @SerialName("missing_env") val missingEnv: List<String>? = null,
    @SerialName("server_errors") val serverErrors: List<CatalogServerError>? = null,
    @SerialName("already_installed") val alreadyInstalled: Boolean? = null,
    @SerialName("upstream_repo") val upstreamRepo: String? = null,
)

@Serializable
data class ConnectionRequestPayload(
    @SerialName("op_id") val opId: String,
    val seq: Long,
    @SerialName("deadline_at") val deadlineAt: Double,
    @SerialName("timeout_seconds") val timeoutSeconds: Double,
    val targets: List<ConnectionOperationTarget>,
    @SerialName("tool_call_id") val toolCallId: String? = null,
    val display: ConnectionDisplay? = null,
)

@Serializable
enum class ConnectionTargetAction {
    @SerialName("authorize") AUTHORIZE,
    @SerialName("connect") CONNECT,
    @SerialName("enable") ENABLE,
    @SerialName("install") INSTALL,
    @SerialName("reconnect") RECONNECT,
}

@Serializable
data class ConnectionTargetEnvField(
    val name: String,
    val required: Boolean,
    val secret: Boolean,
    val default: String,
    val prompt: String? = null,
)

@Serializable
enum class ConnectionTargetKind {
    @SerialName("connector") CONNECTOR,
    @SerialName("mcp") MCP,
    @SerialName("plugin") PLUGIN,
    @SerialName("skill") SKILL,
}

@Serializable
data class ConnectionTargetLaunch(
    val kind: ConnectionTargetLaunchKind,
    val target: String,
    val env: List<String>? = null,
    val cwd: String? = null,
)

@Serializable
enum class ConnectionTargetLaunchKind {
    @SerialName("remote") REMOTE,
    @SerialName("stdio") STDIO,
}

@Serializable
enum class ConnectionTargetState {
    @SerialName("pending") PENDING,
    @SerialName("initiated") INITIATED,
    @SerialName("connected") CONNECTED,
    @SerialName("skipped") SKIPPED,
    @SerialName("failed") FAILED,
    @SerialName("expired") EXPIRED,
    @SerialName("not_connected") NOT_CONNECTED,
}

@Serializable
data class ErrorPayload(
    val message: String,
)

@Serializable
data class ErrorSurface(
    val layer: String,
    val code: String,
    val retryable: Boolean,
    val provider: String? = null,
    val model: String? = null,
    @SerialName("resets_at") val resetsAt: Double? = null,
    @SerialName("usage_limit") val usageLimit: UsageLimit? = null,
)

@Serializable
data class FailedDelegation(
    @SerialName("delegation_id") val delegationId: String,
    @SerialName("task_index") val taskIndex: Long? = null,
    val status: String,
    val goal: String? = null,
    val error: String? = null,
    @SerialName("dispatched_at") val dispatchedAt: Double? = null,
    @SerialName("completed_at") val completedAt: Double? = null,
)

@Serializable
data class GatewayReadyPayload(
    val skin: SkinPayload,
    @SerialName("change_events") val changeEvents: Boolean,
    @SerialName("replay_epoch") val replayEpoch: String,
    val heartbeat: Boolean? = null,
    @SerialName("session_authority") val sessionAuthority: Boolean? = null,
)

@Serializable
enum class InstallPhase {
    @SerialName("downloading") DOWNLOADING,
    @SerialName("python_packages") PYTHON_PACKAGES,
    @SerialName("loading_tools") LOADING_TOOLS,
}

@Serializable
enum class LiveSessionStatus {
    @SerialName("idle") IDLE,
    @SerialName("starting") STARTING,
    @SerialName("waiting") WAITING,
    @SerialName("working") WORKING,
    @SerialName("streaming") STREAMING,
    @SerialName("resuming") RESUMING,
}

@Serializable
data class McpServerStatus(
    val name: String? = null,
    val status: String? = null,
    @SerialName("tool_count") val toolCount: Long? = null,
    val error: String? = null,
)

@Serializable
data class MessageCompletePayload(
    val text: kotlinx.serialization.json.JsonElement? = null,
    val usage: Usage? = null,
    val status: TurnStatus? = null,
    val reasoning: String? = null,
    val warning: String? = null,
    @SerialName("response_previewed") val responsePreviewed: Boolean? = null,
    @SerialName("response_reused") val responseReused: Boolean? = null,
    @SerialName("response_transformed") val responseTransformed: Boolean? = null,
    val billing: BillingBlock? = null,
    @SerialName("failure_reason") val failureReason: String? = null,
    val rendered: String? = null,
    val error: String? = null,
    val recoverable: Boolean? = null,
    @SerialName("error_surface") val errorSurface: ErrorSurface? = null,
    val partial: Boolean? = null,
    @SerialName("persisted_turn") val persistedTurn: PersistedTurn? = null,
    val paused: Boolean? = null,
)

@Serializable
data class MessageDeltaPayload(
    val text: String? = null,
    val rendered: String? = null,
    val verbose: Boolean? = null,
    @SerialName("turn_id") val turnId: String? = null,
    val segment: Long? = null,
    val offset: Long? = null,
)

@Serializable
data class MessageStartPayload(
    @SerialName("display_kind") val displayKind: String? = null,
    @SerialName("display_text") val displayText: String? = null,
    @SerialName("notification_category") val notificationCategory: String? = null,
    val text: String? = null,
    @SerialName("turn_id") val turnId: String? = null,
)

@Serializable
data class OpenRequestEntry(
    val id: String,
    val method: String,
    val params: kotlinx.serialization.json.JsonElement,
)

@Serializable
data class PendingApproval(
    @SerialName("request_id") val requestId: String? = null,
    val command: String? = null,
    val description: String? = null,
    @SerialName("pattern_key") val patternKey: String? = null,
    @SerialName("pattern_keys") val patternKeys: List<String>? = null,
    @SerialName("allow_permanent") val allowPermanent: Boolean? = null,
    @SerialName("allow_session") val allowSession: Boolean? = null,
    @SerialName("smart_denied") val smartDenied: Boolean? = null,
    val choices: List<String>? = null,
    @SerialName("tool_name") val toolName: String? = null,
)

@Serializable
data class PersistedTurn(
    @SerialName("row_ids") val rowIds: List<Long>,
    val complete: Boolean,
    @SerialName("user_row_id") val userRowId: Long? = null,
    @SerialName("final_assistant_row_id") val finalAssistantRowId: Long? = null,
    @SerialName("user_row_ids") val userRowIds: List<Long>? = null,
    @SerialName("submission_id") val submissionId: String? = null,
)

@Serializable
data class PlanGauge(
    val id: String,
    val label: String,
    @SerialName("used_bp") val usedBp: Long,
    @SerialName("resets_at_ms") val resetsAtMs: Long? = null,
)

@Serializable
data class ProfileParams(
    val profile: String? = null,
)

@Serializable
data class ProjectFolder(
    val path: String,
    val label: String? = null,
    @SerialName("is_primary") val isPrimary: Boolean? = null,
    @SerialName("added_at") val addedAt: Long? = null,
)

@Serializable
data class ProjectInfo(
    val id: String,
    val slug: String,
    val name: String,
    val description: String? = null,
    val icon: String? = null,
    val color: String? = null,
    @SerialName("board_slug") val boardSlug: String? = null,
    @SerialName("primary_path") val primaryPath: String? = null,
    val archived: Boolean? = null,
    @SerialName("created_at") val createdAt: Long,
    val folders: List<ProjectFolder>? = null,
)

@Serializable
data class ProjectRef(
    val id: String,
    val slug: String,
    val name: String,
    @SerialName("primary_path") val primaryPath: String? = null,
)

@Serializable
data class ProjectTreeLane(
    val id: String,
    val label: String,
    val path: String? = null,
    val isMain: Boolean? = null,
    val isKanban: Boolean? = null,
    val isGit: Boolean? = null,
    val sessions: List<ProjectTreeSession>? = null,
)

@Serializable
data class ProjectTreeNode(
    val id: String,
    val label: String,
    val path: String? = null,
    val color: String? = null,
    val icon: String? = null,
    val isAuto: Boolean? = null,
    val isNoProject: Boolean? = null,
    val sessionCount: Long? = null,
    val lastActive: Double? = null,
    val totalTokens: Long? = null,
    val totalCostUsd: Double? = null,
    val repos: List<ProjectTreeRepo>? = null,
    val previewSessions: List<ProjectTreeSession>? = null,
    val sessionIds: List<String>? = null,
)

@Serializable
data class ProjectTreeRepo(
    val id: String,
    val label: String,
    val path: String? = null,
    val groups: List<ProjectTreeLane>? = null,
    val sessionCount: Long? = null,
)

@Serializable
data class ProjectTreeSession(
    val id: String,
    val title: String? = null,
    val preview: String? = null,
    val source: String? = null,
    val model: String? = null,
    @SerialName("started_at") val startedAt: Double? = null,
    @SerialName("ended_at") val endedAt: Double? = null,
    @SerialName("last_active") val lastActive: Double? = null,
    @SerialName("message_count") val messageCount: Long? = null,
    @SerialName("tool_call_count") val toolCallCount: Long? = null,
    @SerialName("input_tokens") val inputTokens: Long? = null,
    @SerialName("output_tokens") val outputTokens: Long? = null,
    @SerialName("is_active") val isActive: Boolean? = null,
    val cwd: String? = null,
    @SerialName("git_branch") val gitBranch: String? = null,
    @SerialName("git_repo_root") val gitRepoRoot: String? = null,
    @SerialName("parent_session_id") val parentSessionId: String? = null,
    val pinned: Boolean? = null,
    val unread: Boolean? = null,
    val archived: Boolean? = null,
    @SerialName("actual_cost_usd") val actualCostUsd: Double? = null,
    @SerialName("estimated_cost_usd") val estimatedCostUsd: Double? = null,
    @SerialName("handoff_platform") val handoffPlatform: String? = null,
    @SerialName("handoff_state") val handoffState: String? = null,
    @SerialName("_lineage_root_id") val LineageRootId: String? = null,
    @SerialName("_lineage_ids") val LineageIds: List<String>? = null,
    @SerialName("continuation_kind") val continuationKind: String? = null,
    val profile: String? = null,
)

@Serializable
data class ProjectsPayload(
    val projects: List<ProjectInfo>,
    @SerialName("active_id") val activeId: String? = null,
)

@Serializable
data class ProjectsTreeParams(
    val profile: String? = null,
    @SerialName("preview_limit") val previewLimit: Long? = null,
    @SerialName("session_limit") val sessionLimit: Long? = null,
)

@Serializable
data class ProjectsTreeResult(
    val projects: List<ProjectTreeNode>,
    @SerialName("active_id") val activeId: String? = null,
    @SerialName("scoped_session_ids") val scopedSessionIds: List<String>? = null,
)

@Serializable
data class PromptReceiptParams(
    @SerialName("session_id") val sessionId: String,
    @SerialName("admission_id") val admissionId: String,
    @SerialName("include_result") val includeResult: Boolean? = null,
)

@Serializable
data class PromptReceiptResult(
    @SerialName("admission_id") val admissionId: String,
    val ref: CanonicalSessionRef,
    val sequence: Long,
    val status: String,
    val outcome: String? = null,
    @SerialName("authority_epoch") val authorityEpoch: Long,
    @SerialName("execution_generation") val executionGeneration: Long? = null,
    val result: kotlinx.serialization.json.JsonElement? = null,
    val usage: kotlinx.serialization.json.JsonElement? = null,
)

@Serializable
data class PromptResponseResult(
    val status: String,
    @SerialName("prompt_id") val promptId: String,
)

@Serializable
data class RequestCancelPayload(
    val id: String,
    val method: String,
    val reason: String,
)

@Serializable
class RuntimeDescribeParams

@Serializable
data class RuntimeDescribeResult(
    @SerialName("instance_id") val instanceId: String,
    @SerialName("profile_id") val profileId: String,
    @SerialName("authority_epoch") val authorityEpoch: Long,
    val capabilities: List<String>,
    @SerialName("session_create") val sessionCreate: SessionCreateDescriptor,
    val skin: SkinPayload? = null,
)

@Serializable
data class SessionActiveItem(
    val current: Boolean,
    val id: String,
    @SerialName("last_active") val lastActive: Double,
    @SerialName("message_count") val messageCount: Long,
    val model: String,
    val preview: String,
    @SerialName("session_key") val sessionKey: String,
    val source: String? = null,
    @SerialName("started_at") val startedAt: Double,
    val status: LiveSessionStatus,
    val title: String,
)

@Serializable
data class SessionActiveListParams(
    val profile: String? = null,
    @SerialName("current_session_id") val currentSessionId: String? = null,
)

@Serializable
data class SessionActiveListResult(
    val sessions: List<SessionActiveItem>,
)

@Serializable
data class SessionCreateDescriptor(
    val sources: List<String>,
    val parameters: List<String>,
)

@Serializable
data class SessionDetachParams(
    @SerialName("session_id") val sessionId: String,
    @SerialName("subscription_id") val subscriptionId: String,
    @SerialName("end_reason") val endReason: String? = null,
)

@Serializable
data class SessionDetachResult(
    @SerialName("session_id") val sessionId: String,
    @SerialName("subscription_id") val subscriptionId: String,
    val detached: Boolean,
)

@Serializable
data class SessionLiveInfo(
    val model: String? = null,
    val provider: String? = null,
    @SerialName("reasoning_effort") val reasoningEffort: String? = null,
    @SerialName("reasoning_effort_wire") val reasoningEffortWire: String? = null,
    @SerialName("service_tier") val serviceTier: String? = null,
    val fast: Boolean? = null,
    val yolo: Boolean? = null,
    @SerialName("approval_mode") val approvalMode: String? = null,
    val tools: Map<String, List<String>>? = null,
    val skills: Map<String, List<String>>? = null,
    val cwd: String? = null,
    val branch: String? = null,
    val project: ProjectRef? = null,
    @SerialName("terminal_backend") val terminalBackend: String? = null,
    val personality: String? = null,
    val running: Boolean? = null,
    @SerialName("turn_started_at") val turnStartedAt: Double? = null,
    val title: String? = null,
    @SerialName("stored_session_id") val storedSessionId: String? = null,
    @SerialName("desktop_contract") val desktopContract: kotlinx.serialization.json.JsonElement? = null,
    val version: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("update_behind") val updateBehind: kotlinx.serialization.json.JsonElement? = null,
    @SerialName("update_command") val updateCommand: String? = null,
    val usage: Usage? = null,
    @SerialName("profile_name") val profileName: String? = null,
    @SerialName("mcp_servers") val mcpServers: List<McpServerStatus>? = null,
    @SerialName("system_prompt") val systemPrompt: String? = null,
    @SerialName("credential_warning") val credentialWarning: String? = null,
    val lazy: Boolean? = null,
)

@Serializable
data class SessionParams(
    @SerialName("session_id") val sessionId: String,
    val profile: String? = null,
)

@Serializable
data class SessionTitlePayload(
    @SerialName("session_id") val sessionId: String,
    val title: String,
)

@Serializable
data class SkinPayload(
    val name: String? = null,
    val description: String? = null,
    val colors: Map<String, String>? = null,
    @SerialName("light_colors") val lightColors: Map<String, String>? = null,
    @SerialName("dark_colors") val darkColors: Map<String, String>? = null,
    val branding: Map<String, String>? = null,
    @SerialName("banner_logo") val bannerLogo: String? = null,
    @SerialName("banner_hero") val bannerHero: String? = null,
    @SerialName("tool_prefix") val toolPrefix: String? = null,
    @SerialName("help_header") val helpHeader: String? = null,
)

@Serializable
data class StatusUpdatePayload(
    val kind: String,
    val text: String,
)

@Serializable
data class StoredTranscriptParams(
    val profile: String? = null,
    @SerialName("session_id") val sessionId: String,
    @SerialName("subagent_id") val subagentId: String? = null,
    val cursor: String? = null,
    val limit: Long? = null,
    val order: String? = null,
    @SerialName("inline_images") val inlineImages: Boolean? = null,
)

@Serializable
data class StoredTranscriptResult(
    @SerialName("session_id") val sessionId: String,
    val rows: List<StoredTranscriptRow>,
    @SerialName("next_cursor") val nextCursor: String? = null,
    val reset: Boolean,
    @SerialName("subagent_id") val subagentId: String? = null,
    val available: Boolean? = null,
    val running: Boolean? = null,
    @SerialName("child_session_id") val childSessionId: String? = null,
)

@Serializable
data class StoredTranscriptRow(
    val role: String,
    val text: String? = null,
    val content: kotlinx.serialization.json.JsonElement? = null,
    @SerialName("tool_call_id") val toolCallId: String? = null,
    val timestamp: Double? = null,
    @SerialName("row_id") val rowId: Long? = null,
    @SerialName("display_kind") val displayKind: String? = null,
    @SerialName("display_metadata") val displayMetadata: kotlinx.serialization.json.JsonElement? = null,
    val name: String? = null,
    val context: String? = null,
    val args: kotlinx.serialization.json.JsonElement? = null,
    val labels: List<ToolLabel>? = null,
    val reasoning: String? = null,
    @SerialName("row_kind") val rowKind: String,
    @SerialName("compacted_messages") val compactedMessages: Long? = null,
    val truncated: Boolean? = null,
)

@Serializable
data class StreamDeltaPayload(
    val text: String,
    val rendered: String? = null,
    val verbose: Boolean? = null,
)

@Serializable
data class SubagentEventPayload(
    val goal: String,
    @SerialName("task_count") val taskCount: Long,
    @SerialName("task_index") val taskIndex: Long,
    @SerialName("subagent_id") val subagentId: String? = null,
    @SerialName("parent_id") val parentId: String? = null,
    @SerialName("child_session_id") val childSessionId: String? = null,
    @SerialName("delegation_id") val delegationId: String? = null,
    val depth: Long? = null,
    val model: String? = null,
    @SerialName("tool_count") val toolCount: Long? = null,
    val toolsets: List<String>? = null,
    @SerialName("input_tokens") val inputTokens: Long? = null,
    @SerialName("output_tokens") val outputTokens: Long? = null,
    @SerialName("reasoning_tokens") val reasoningTokens: Long? = null,
    @SerialName("api_calls") val apiCalls: Long? = null,
    @SerialName("files_read") val filesRead: List<String>? = null,
    @SerialName("files_written") val filesWritten: List<String>? = null,
    @SerialName("output_tail") val outputTail: List<SubagentOutputTailEntry>? = null,
    @SerialName("tool_name") val toolName: String? = null,
    val text: String? = null,
    val status: SubagentStatus? = null,
    val summary: String? = null,
    @SerialName("duration_seconds") val durationSeconds: Double? = null,
    @SerialName("tool_preview") val toolPreview: String? = null,
)

@Serializable
data class SubagentIdParams(
    @SerialName("session_id") val sessionId: String,
    val profile: String? = null,
    @SerialName("subagent_id") val subagentId: String,
)

@Serializable
data class SubagentInterruptResult(
    val found: Boolean,
    @SerialName("subagent_id") val subagentId: String,
)

@Serializable
data class SubagentListResult(
    val subagents: List<SubagentSnapshot>? = null,
    val delegations: List<FailedDelegation>? = null,
)

@Serializable
data class SubagentOutputTailEntry(
    val tool: String,
    val preview: String,
    @SerialName("is_error") val isError: Boolean,
)

@Serializable
data class SubagentRosterEntry(
    @SerialName("session_id") val sessionId: String,
    val subagents: Long? = null,
    val background: Long? = null,
)

@Serializable
data class SubagentRosterResult(
    val sessions: List<SubagentRosterEntry>? = null,
)

@Serializable
data class SubagentSnapshot(
    @SerialName("subagent_id") val subagentId: String,
    @SerialName("parent_id") val parentId: String? = null,
    val depth: Long? = null,
    val goal: String? = null,
    @SerialName("delegation_id") val delegationId: String? = null,
    val model: String? = null,
    @SerialName("started_at") val startedAt: Double? = null,
    val status: SubagentStatus? = null,
    @SerialName("tool_count") val toolCount: Long? = null,
    @SerialName("last_tool") val lastTool: String? = null,
    @SerialName("accepting_steer") val acceptingSteer: Boolean? = null,
    @SerialName("child_session_id") val childSessionId: String? = null,
)

@Serializable
enum class SubagentStatus {
    @SerialName("queued") QUEUED,
    @SerialName("running") RUNNING,
    @SerialName("completed") COMPLETED,
    @SerialName("failed") FAILED,
    @SerialName("error") ERROR,
    @SerialName("timeout") TIMEOUT,
    @SerialName("interrupted") INTERRUPTED,
}

@Serializable
data class SubagentTailResult(
    @SerialName("subagent_id") val subagentId: String,
    val available: Boolean? = null,
    val text: String? = null,
    val truncated: Boolean? = null,
)

@Serializable
data class TodoState(
    val todos: List<kotlinx.serialization.json.JsonElement>,
    val revision: Long,
)

@Serializable
data class TodoUpdatedPayload(
    val todos: List<kotlinx.serialization.json.JsonElement>,
    val revision: Long,
)

@Serializable
data class ToolCompletePayload(
    @SerialName("tool_id") val toolId: String,
    val name: String,
    val args: kotlinx.serialization.json.JsonElement? = null,
    @SerialName("duration_s") val durationS: Double? = null,
    val result: kotlinx.serialization.json.JsonElement? = null,
    val summary: String? = null,
    @SerialName("result_text") val resultText: String? = null,
    @SerialName("inline_diff") val inlineDiff: String? = null,
    val todos: List<kotlinx.serialization.json.JsonElement>? = null,
    val revision: Long? = null,
    val labels: List<ToolLabel>? = null,
    @SerialName("image_path") val imagePath: String? = null,
)

@Serializable
data class ToolLabel(
    val kind: ToolLabelKind,
    val app: String,
    val action: String,
    val emoji: String,
    val text: String,
    val name: String,
    val preview: String? = null,
)

@Serializable
enum class ToolLabelKind {
    @SerialName("connector") CONNECTOR,
    @SerialName("mcp") MCP,
    @SerialName("tool") TOOL,
}

@Serializable
data class ToolProgressPayload(
    @SerialName("tool_id") val toolId: String,
    val name: String,
    val progress: Double,
    val total: Double? = null,
    val percent: Long? = null,
    val message: String? = null,
)

@Serializable
data class ToolStartPayload(
    @SerialName("tool_id") val toolId: String,
    val name: String,
    val context: String? = null,
    val args: kotlinx.serialization.json.JsonElement? = null,
    @SerialName("args_text") val argsText: String? = null,
    val preview: String? = null,
    val labels: List<ToolLabel>? = null,
)

@Serializable
data class TranscriptMessage(
    val role: String,
    val text: String? = null,
    val content: kotlinx.serialization.json.JsonElement? = null,
    @SerialName("tool_call_id") val toolCallId: String? = null,
    val timestamp: Double? = null,
    @SerialName("row_id") val rowId: Long? = null,
    @SerialName("display_kind") val displayKind: String? = null,
    @SerialName("display_metadata") val displayMetadata: kotlinx.serialization.json.JsonElement? = null,
    val name: String? = null,
    val context: String? = null,
    val args: kotlinx.serialization.json.JsonElement? = null,
    val labels: List<ToolLabel>? = null,
    val reasoning: String? = null,
)

@Serializable
enum class TurnStatus {
    @SerialName("complete") COMPLETE,
    @SerialName("error") ERROR,
    @SerialName("interrupted") INTERRUPTED,
}

@Serializable
data class Usage(
    val model: String? = null,
    val input: Long? = null,
    val output: Long? = null,
    val reasoning: Long? = null,
    val prompt: Long? = null,
    val completion: Long? = null,
    val total: Long? = null,
    val calls: Long? = null,
    val compressions: Long? = null,
    @SerialName("context_used") val contextUsed: Long? = null,
    @SerialName("context_max") val contextMax: Long? = null,
    @SerialName("context_percent") val contextPercent: Long? = null,
    @SerialName("context_source") val contextSource: String? = null,
    @SerialName("context_estimated") val contextEstimated: Boolean? = null,
    @SerialName("cache_hit_pct") val cacheHitPct: Long? = null,
    @SerialName("cache_read") val cacheRead: Long? = null,
    @SerialName("cache_write") val cacheWrite: Long? = null,
    @SerialName("avg_latency_s") val avgLatencyS: Double? = null,
    @SerialName("avg_tps") val avgTps: Double? = null,
    @SerialName("active_subagents") val activeSubagents: Long? = null,
    @SerialName("dev_credits_spent_micros") val devCreditsSpentMicros: Long? = null,
    @SerialName("cost_usd") val costUsd: Double? = null,
    @SerialName("cost_status") val costStatus: String? = null,
    @SerialName("plan_gauge") val planGauge: PlanGauge? = null,
)

@Serializable
data class UsageLimit(
    @SerialName("gauge_id") val gaugeId: String,
    val scope: String,
    @SerialName("limit_name") val limitName: String,
    @SerialName("resets_at_ms") val resetsAtMs: Long? = null,
    val message: String,
    val suggestions: List<UsageLimitSuggestion>? = null,
    val credits: UsageLimitCredits? = null,
    @SerialName("current_model") val currentModel: String? = null,
)

@Serializable
data class UsageLimitCredits(
    val action: String,
)

@Serializable
data class UsageLimitSuggestion(
    val model: String,
    val label: String,
    val note: String,
    val provider: String? = null,
)

object RpcMethods {
    // "runtime.describe": params=RuntimeDescribeParams result=RuntimeDescribeResult
    // "session.list": params=CanonicalListParams result=CanonicalListResult
    // "session.info": params=CanonicalSessionInfoParams result=CanonicalSessionInfo
    // "session.active_list": params=SessionActiveListParams result=SessionActiveListResult
    // "subagent.list": params=SessionParams result=SubagentListResult
    // "subagent.roster": params=ProfileParams result=SubagentRosterResult
    // "subagent.tail": params=SubagentIdParams result=SubagentTailResult
    // "session.transcript": params=StoredTranscriptParams result=StoredTranscriptResult
    // "session.resume": params=CanonicalResumeParams result=CanonicalSnapshot
    // "session.detach": params=SessionDetachParams result=SessionDetachResult
    // "session.events.since": params=CanonicalEventsParams result=CanonicalEventsResult
    // "prompt.submit": params=CanonicalSubmitParams result=CanonicalSubmitResult
    // "prompt.receipt": params=PromptReceiptParams result=PromptReceiptResult
    // "session.interrupt": params=CanonicalControlParams result=CanonicalSessionHandle
    // "approval.pending": params=ApprovalPendingParams result=ApprovalPendingResult
    // "approval.respond": params=CanonicalApprovalParams result=PromptResponseResult
    // "clarify.respond": params=ClarifyRespondParams result=PromptResponseResult
    // "session.create": params=CanonicalCreateParams result=CanonicalSnapshot
    // "projects.list": params=ProfileParams result=ProjectsPayload
    // "projects.tree": params=ProjectsTreeParams result=ProjectsTreeResult
    // "subagent.interrupt": params=SubagentIdParams result=SubagentInterruptResult
    // "session.steer": params=CanonicalCorrectionParams result=CanonicalCorrectionResult
}