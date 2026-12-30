package org.sipster.domain

enum class InspectStatus {
    IDLE,
    RUNNING,
    PASS,
    WARN,
    FAIL,
}

data class DnsCheckResult(
    val status: InspectStatus = InspectStatus.IDLE,
    val resolvedIp: String? = null,
    val latencyMs: Long = 0L,
    val error: String? = null,
)

data class RegistrationCheckResult(
    val status: InspectStatus = InspectStatus.IDLE,
    val statusText: String = "",
    val transport: String = "",
)

data class CallQualityCheckResult(
    val status: InspectStatus = InspectStatus.IDLE,
    val codec: String = "",
    val detail: String = "",
)

data class CdrCheckResult(
    val status: InspectStatus = InspectStatus.IDLE,
    val endpoint: String = "",
    val detail: String = "",
)

data class ServerInspectionReport(
    val host: String = "",
    val dns: DnsCheckResult = DnsCheckResult(),
    val register: RegistrationCheckResult = RegistrationCheckResult(),
    val callQuality: CallQualityCheckResult = CallQualityCheckResult(),
    val cdr: CdrCheckResult = CdrCheckResult(),
)

expect suspend fun inspectSipServer(
    rawHost: String,
    registration: SipRegistrationSnapshot,
    call: SipCallSnapshot,
    quality: CallQualitySnapshot?,
): ServerInspectionReport
