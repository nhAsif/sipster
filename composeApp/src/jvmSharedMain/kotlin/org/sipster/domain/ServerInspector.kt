package org.sipster.domain

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI

actual suspend fun inspectSipServer(
    rawHost: String,
    registration: SipRegistrationSnapshot,
    call: SipCallSnapshot,
    quality: CallQualitySnapshot?,
): ServerInspectionReport = ServerInspector.inspect(
    rawHost = rawHost,
    registration = registration,
    call = call,
    quality = quality,
)

/**
 * Pure diagnostic runner inspecting DNS resolution, current SIP registration state,
 * active call audio quality, and AmarIP/Webvoice CDR endpoint reachability.
 */
object ServerInspector {

    fun cleanHost(raw: String): String =
        raw.trim()
            .removePrefix("sip:")
            .removePrefix("sips:")
            .removePrefix("http://")
            .removePrefix("https://")
            .substringBefore("/")
            .substringBefore(";")
            .substringBefore(":")
            .trim()

    suspend fun inspect(
        rawHost: String,
        registration: SipRegistrationSnapshot,
        call: SipCallSnapshot,
        quality: CallQualitySnapshot?,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        dnsResolver: (String) -> String = { host -> InetAddress.getByName(host).hostAddress.orEmpty() },
        httpProbe: (String) -> Int = ::defaultHttpProbe,
    ): ServerInspectionReport = withContext(ioDispatcher) {
        val host = cleanHost(rawHost)
        if (host.isBlank()) return@withContext ServerInspectionReport()

        val dnsResult = runCatching {
            val start = System.nanoTime()
            val ip = dnsResolver(host)
            val latencyMs = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(0L)
            if (ip.isBlank()) {
                DnsCheckResult(status = InspectStatus.FAIL, error = "Empty DNS response")
            } else {
                DnsCheckResult(status = InspectStatus.PASS, resolvedIp = ip, latencyMs = latencyMs)
            }
        }.getOrElse { err ->
            DnsCheckResult(status = InspectStatus.FAIL, error = err.message ?: "DNS lookup failed")
        }

        val regResult = when {
            registration.registered -> RegistrationCheckResult(
                status = InspectStatus.PASS,
                statusText = registration.status.ifBlank { "Registered" },
                transport = registration.transport.ifBlank { "UDP" },
            )
            registration.status.contains("Connecting", ignoreCase = true) -> RegistrationCheckResult(
                status = InspectStatus.WARN,
                statusText = registration.status,
                transport = registration.transport,
            )
            else -> RegistrationCheckResult(
                status = InspectStatus.FAIL,
                statusText = registration.status.ifBlank { "Unregistered" },
                transport = registration.transport,
            )
        }

        val qualityResult = when {
            call.phase == SipCallPhase.ACTIVE || quality != null -> {
                val codec = quality?.codecName?.ifBlank { call.codecName } ?: call.codecName
                val mos = quality?.mos ?: 0.0
                val rtt = quality?.rttMs ?: 0.0
                val jitter = quality?.jitterMs ?: 0.0
                val status = when {
                    mos >= 3.8 || (mos == 0.0 && codec.isNotBlank()) -> InspectStatus.PASS
                    mos >= 3.0 -> InspectStatus.WARN
                    else -> InspectStatus.FAIL
                }
                val detail = buildString {
                    if (mos > 0.0) append("MOS ${"%.2f".format(mos)}")
                    if (rtt > 0.0) {
                        if (isNotEmpty()) append(" • ")
                        append("RTT ${rtt.toInt()} ms")
                    }
                    if (jitter > 0.0) {
                        if (isNotEmpty()) append(" • ")
                        append("Jitter ${"%.1f".format(jitter)} ms")
                    }
                    if (isEmpty()) append("Active call")
                }
                CallQualityCheckResult(
                    status = status,
                    codec = codec.ifBlank { "Unknown" },
                    detail = detail,
                )
            }
            else -> CallQualityCheckResult(
                status = InspectStatus.WARN,
                codec = "—",
                detail = "No active call (start a call to measure MOS/jitter)",
            )
        }

        val cdrUrls = SipCdrSyncClient.resolveCdrBaseUrls(host)
        val cdrResult = if (cdrUrls.isEmpty()) {
            CdrCheckResult(
                status = InspectStatus.WARN,
                endpoint = "N/A",
                detail = "No AmarIP/Webvoice CDR portal mapped for $host",
            )
        } else {
            val endpoint = cdrUrls.first()
            val code = runCatching { httpProbe(endpoint) }.getOrDefault(0)
            when {
                code in 200..499 -> CdrCheckResult(
                    status = InspectStatus.PASS,
                    endpoint = endpoint,
                    detail = "Reachable (HTTP $code)",
                )
                code >= 500 -> CdrCheckResult(
                    status = InspectStatus.WARN,
                    endpoint = endpoint,
                    detail = "Server returned HTTP $code",
                )
                else -> CdrCheckResult(
                    status = InspectStatus.FAIL,
                    endpoint = endpoint,
                    detail = "Unreachable or timed out",
                )
            }
        }

        ServerInspectionReport(
            host = host,
            dns = dnsResult,
            register = regResult,
            callQuality = qualityResult,
            cdr = cdrResult,
        )
    }

    private fun defaultHttpProbe(baseUrl: String): Int {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URI.create(baseUrl).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 5_000
                readTimeout = 5_000
                instanceFollowRedirects = true
            }
            conn.responseCode
        } catch (_: Exception) {
            0
        } finally {
            runCatching { conn?.disconnect() }
        }
    }
}
