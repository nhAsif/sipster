package org.sipster.platform

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.sipster.domain.SimUssdOption
import org.sipster.domain.UssdBalanceParser
import org.sipster.domain.UssdBalanceResult
import org.sipster.domain.UssdCarrierDetector
import org.sipster.storage.currentEpochMs
import kotlin.coroutines.resume

/**
 * Fetches SIM balances using Android's standard `TelephonyManager.sendUssdRequest()` API
 * without requiring AccessibilityService or root permissions.
 *
 * When a carrier responds with an interactive menu (`UNSOL_ON_USSD 1`, such as Grameenphone
 * `*566#` or Robi `*222#` when an upsell prompt is attached), Android drops the response text
 * and returns `USSD_RETURN_FAILURE (-1)`. In that case, callers receive `isInteractiveMenu = true`
 * and can offer [dialUssdOnSim] to open the native system USSD popup directly on that SIM via
 * `TelecomManager.placeCall()` (bypassing SIPster's own `tel:` intent filter).
 */
object UssdBalanceFetcher {
    private const val TAG = "SipsterUssd"
    private const val DEFAULT_TIMEOUT_MS = 20_000L
    private const val INTER_REQUEST_DELAY_CLEAN_MS = 2_000L
    private const val INTER_REQUEST_DELAY_AFTER_FAIL_MS = 5_000L

    private val ussdMutex = Mutex()
    private var lastRequestCompletedAtMs: Long = 0L
    private var lastRequestFailed: Boolean = false

    fun hasCallPhonePermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED

    fun hasReadPhoneStatePermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun listAvailableSims(context: Context): List<SimUssdOption> {
        if (!hasReadPhoneStatePermission(context)) {
            return emptyList()
        }

        val subManager = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            ?: return emptyList()

        val activeList = runCatching { subManager.activeSubscriptionInfoList }.getOrNull()
        if (activeList.isNullOrEmpty()) {
            return emptyList()
        }

        return activeList.sortedBy { it.simSlotIndex }.map { info ->
            val carrierName = info.carrierName?.toString().orEmpty()
            val displayName = info.displayName?.toString().orEmpty()
            val mccMnc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                "${info.mccString.orEmpty()}${info.mncString.orEmpty()}"
            } else {
                @Suppress("DEPRECATION")
                val mcc = info.mcc.takeIf { it > 0 }?.toString().orEmpty()
                @Suppress("DEPRECATION")
                val mnc = info.mnc.takeIf { it > 0 }?.toString()?.padStart(2, '0').orEmpty()
                "$mcc$mnc"
            }
            val phone = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    subManager.getPhoneNumber(info.subscriptionId)
                } else {
                    @Suppress("DEPRECATION")
                    info.number.orEmpty()
                }
            }.getOrDefault("")

            SimUssdOption(
                subscriptionId = info.subscriptionId,
                slotIndex = info.simSlotIndex,
                carrierName = carrierName,
                displayName = displayName,
                mccMnc = mccMnc,
                phoneNumber = phone,
                detectedCarrier = UssdCarrierDetector.detect(carrierName, displayName, mccMnc),
            )
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchBalance(
        context: Context,
        subscriptionId: Int,
        ussdCode: String,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    ): UssdBalanceResult {
        val trimmedCode = ussdCode.trim()
        if (trimmedCode.isEmpty()) {
            return failureResult(subscriptionId, "", "USSD code cannot be empty")
        }
        if (!hasCallPhonePermission(context)) {
            return failureResult(
                subscriptionId,
                trimmedCode,
                "CALL_PHONE permission is required to dial USSD codes",
            )
        }

        val baseTm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            ?: return failureResult(subscriptionId, trimmedCode, "Telephony service unavailable")

        val resolvedSubId = resolveSubscriptionId(context, subscriptionId)
        if (resolvedSubId < 0) {
            return failureResult(
                subscriptionId,
                trimmedCode,
                "Select a SIM card before checking USSD balance",
            )
        }

        return ussdMutex.withLock {
            val requiredGap = if (lastRequestFailed) INTER_REQUEST_DELAY_AFTER_FAIL_MS else INTER_REQUEST_DELAY_CLEAN_MS
            val sinceLast = currentEpochMs() - lastRequestCompletedAtMs
            if (lastRequestCompletedAtMs > 0L && sinceLast in 0 until requiredGap) {
                delay(requiredGap - sinceLast)
            }

            val result = try {
                executeUssdRequest(baseTm, resolvedSubId, trimmedCode, timeoutMs)
            } finally {
                lastRequestCompletedAtMs = currentEpochMs()
            }
            lastRequestFailed = !result.success
            result
        }
    }

    /**
     * Opens the native system USSD popup directly on the requested SIM using
     * `TelecomManager.placeCall()` (bypassing app resolver conflicts with SIPster's `tel:` filter).
     *
     * Returns `Result.success(Unit)` if the call was dispatched, or a failure if permission is
     * missing or the phone account cannot be launched.
     */
    @SuppressLint("MissingPermission")
    fun dialUssdOnSim(
        context: Context,
        subscriptionId: Int,
        ussdCode: String,
    ): Result<Unit> = runCatching {
        val trimmedCode = ussdCode.trim()
        require(trimmedCode.isNotEmpty()) { "USSD code cannot be empty" }
        check(hasCallPhonePermission(context)) { "CALL_PHONE permission is required to dial USSD codes" }

        val baseTm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            ?: error("Telephony service unavailable")
        val resolvedSubId = resolveSubscriptionId(context, subscriptionId)
        val handle = if (resolvedSubId >= 0) {
            resolvePhoneAccountHandle(context, baseTm, resolvedSubId)
        } else {
            null
        }
        val uri = Uri.fromParts("tel", trimmedCode, null)
        val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager

        if (telecom != null) {
            val extras = Bundle().apply {
                if (handle != null) {
                    putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
                }
            }
            telecom.placeCall(uri, extras)
        } else {
            val callIntent = Intent(Intent.ACTION_CALL, uri).apply {
                setPackage("com.android.server.telecom")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (handle != null) {
                    putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
                }
            }
            context.startActivity(callIntent)
        }
        Log.d(TAG, "Dispatched native USSD dial subId=$resolvedSubId code=$trimmedCode handle=${handle?.id}")
    }

    private fun resolveSubscriptionId(context: Context, requestedSubId: Int): Int {
        if (requestedSubId >= 0) return requestedSubId
        val defaultVoice = runCatching { SubscriptionManager.getDefaultVoiceSubscriptionId() }.getOrDefault(-1)
        if (defaultVoice >= 0) return defaultVoice
        val sims = listAvailableSims(context)
        return if (sims.size == 1) sims[0].subscriptionId else -1
    }

    @SuppressLint("MissingPermission")
    private fun resolvePhoneAccountHandle(
        context: Context,
        baseTm: TelephonyManager,
        subscriptionId: Int,
    ): PhoneAccountHandle? {
        val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return null
        val subManager = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
        val subInfo = runCatching {
            subManager?.activeSubscriptionInfoList?.firstOrNull { it.subscriptionId == subscriptionId }
        }.getOrNull()
        val iccId = subInfo?.iccId.orEmpty()

        val handles = runCatching { telecom.callCapablePhoneAccounts }.getOrDefault(emptyList())
        val simHandles = handles.filter { handle ->
            val account = runCatching { telecom.getPhoneAccount(handle) }.getOrNull() ?: return@filter false
            val isSelfManaged = (account.capabilities and PhoneAccount.CAPABILITY_SELF_MANAGED) != 0
            val isSimSub = (account.capabilities and PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION) != 0
            !isSelfManaged && isSimSub
        }.ifEmpty { handles }

        // 1. Official API 30+ mapping.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            simHandles.firstOrNull { handle ->
                runCatching { baseTm.getSubscriptionId(handle) == subscriptionId }.getOrDefault(false)
            }?.let { return it }
        }

        // 2. Match handle ID against subscriptionId or ICCID (works on AOSP & OEM ROMs).
        simHandles.firstOrNull { handle ->
            val id = handle.id.orEmpty()
            id == subscriptionId.toString() || (iccId.isNotBlank() && id.equals(iccId, ignoreCase = true))
        }?.let { return it }

        // 3. Fallback: match by slot index if PhoneAccount SORT_ORDER matches.
        if (subInfo != null) {
            simHandles.firstOrNull { handle ->
                val account = runCatching { telecom.getPhoneAccount(handle) }.getOrNull()
                val sortOrder = account?.extras?.getInt("android.telecom.extra.SORT_ORDER", -1) ?: -1
                sortOrder == subInfo.simSlotIndex
            }?.let { return it }
        }

        return null
    }

    @SuppressLint("MissingPermission")
    private suspend fun executeUssdRequest(
        baseTm: TelephonyManager,
        subscriptionId: Int,
        trimmedCode: String,
        timeoutMs: Long,
    ): UssdBalanceResult {
        val tm = runCatching { baseTm.createForSubscriptionId(subscriptionId) }.getOrDefault(baseTm)

        val result = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<UssdBalanceResult> { continuation ->
                val handler = Handler(Looper.getMainLooper())
                val callback = object : TelephonyManager.UssdResponseCallback() {
                    override fun onReceiveUssdResponse(
                        telephonyManager: TelephonyManager,
                        request: String,
                        response: CharSequence,
                    ) {
                        if (!continuation.isActive) return
                        val parsed = UssdBalanceParser.parse(
                            rawResponse = response.toString(),
                            ussdCode = trimmedCode,
                            subscriptionId = subscriptionId,
                            fetchedAtMs = currentEpochMs(),
                        )
                        Log.d(
                            TAG,
                            "subId=$subscriptionId code=$trimmedCode ok=${parsed.success} bal='${parsed.mainBalanceText}' exp='${parsed.validityText}' len=${parsed.rawResponse.length}",
                        )
                        continuation.resume(parsed)
                    }

                    override fun onReceiveUssdResponseFailed(
                        telephonyManager: TelephonyManager,
                        request: String,
                        failureCode: Int,
                    ) {
                        if (!continuation.isActive) return
                        Log.w(TAG, "subId=$subscriptionId code=$trimmedCode FAILED failureCode=$failureCode")
                        val isInteractiveFailure = failureCode == TelephonyManager.USSD_RETURN_FAILURE
                        val reason = when (failureCode) {
                            TelephonyManager.USSD_RETURN_FAILURE ->
                                "Interactive menu — tap Dial"
                            TelephonyManager.USSD_ERROR_SERVICE_UNAVAIL ->
                                "USSD service unavailable"
                            else -> "USSD failed (code $failureCode)"
                        }
                        continuation.resume(
                            UssdBalanceResult(
                                subscriptionId = subscriptionId,
                                ussdCode = trimmedCode,
                                rawResponse = "",
                                success = false,
                                errorMessage = reason,
                                fetchedAtMs = currentEpochMs(),
                                isInteractiveMenu = isInteractiveFailure,
                            ),
                        )
                    }
                }

                runCatching {
                    tm.sendUssdRequest(trimmedCode, callback, handler)
                }.onFailure { error ->
                    if (continuation.isActive) {
                        continuation.resume(
                            failureResult(
                                subscriptionId,
                                trimmedCode,
                                error.message ?: "Unable to send USSD request",
                            ),
                        )
                    }
                }
            }
        }

        return result ?: failureResult(
            subscriptionId,
            trimmedCode,
            "USSD timed out",
        )
    }

    private fun failureResult(
        subscriptionId: Int,
        ussdCode: String,
        message: String,
    ): UssdBalanceResult = UssdBalanceResult(
        subscriptionId = subscriptionId,
        ussdCode = ussdCode,
        rawResponse = "",
        success = false,
        errorMessage = message,
        fetchedAtMs = currentEpochMs(),
    )
}
