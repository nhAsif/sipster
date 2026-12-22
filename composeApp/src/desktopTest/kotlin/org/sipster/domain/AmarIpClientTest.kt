package org.sipster.domain

import com.russhwolf.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.sipster.storage.SavedAccount
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AmarIpClientTest {

    @AfterTest
    fun cleanupRates() {
        CallRates.clearDynamicRates()
    }

    @Test
    fun fetchesAndCachesBalanceCdrsAndDynamicRates() = runBlocking {
        val settings = TestMemorySettings()
        var loginCalls = 0
        var meCalls = 0

        val transport = object : AmarIpHttpTransport {
            override fun postJson(url: String, jsonBody: String): Pair<Int, String?> {
                loginCalls++
                return 200 to """{"token":"jwt_123"}"""
            }

            override fun getJson(url: String, bearerToken: String): Pair<Int, String?> {
                if (bearerToken != "jwt_123") return 401 to null
                return when {
                    url.endsWith("/api/clients/me") -> {
                        meCalls++
                        200 to """
                        {
                          "balance": 8.26,
                          "currency": "BDT",
                          "billing_type": "prepaid",
                          "credit_limit": 0.0,
                          "is_active": true,
                          "rate_plan_name": "SCL_Low",
                          "concurrent_limit": 2,
                          "callerid": "09649513872",
                          "call_forward_enabled": false,
                          "call_forward_number": "",
                          "cdr": [
                            {
                              "callee_number": "+8809649513872",
                              "status": "failed",
                              "sip_status_code": 487,
                              "hangup_cause": "trunk_cancel",
                              "start_time": "2026-12-02T18:36:00Z",
                              "duration": 0,
                              "billable_duration": 0,
                              "call_cost": 0.0,
                              "rate_per_minute": 0.0,
                              "network": "amarip",
                              "pdd": 1.2
                            }
                          ],
                          "payments": [
                            {
                              "amount": 100.0,
                              "type": "credit",
                              "description": "Top-up",
                              "balance_after": 108.26,
                              "created_at": "2026-12-01"
                            }
                          ],
                          "rate_plan_entries": [
                            { "prefix": "017", "rate_per_minute": 0.28, "description": "GP Promo" }
                          ]
                        }
                        """.trimIndent()
                    }
                    url.endsWith("/api/dashboard") -> {
                        200 to """
                        {
                          "today_calls": 38,
                          "today_duration": 0,
                          "today_asr": 0.0,
                          "today_acd": 0.0
                        }
                        """.trimIndent()
                    }
                    else -> 404 to null
                }
            }
        }

        val client = AmarIpClient(settings, transport, Dispatchers.Unconfined)
        val account = SavedAccount(
            id = "acc1",
            username = "amrip",
            password = "secret",
            server = "103.170.231.10",
        )
        assertTrue(client.isSupportedAccount(account))

        val stats = client.fetchProviderStats(account)
        assertNotNull(stats)
        assertEquals(8.26, stats.balance.balance, 0.001)
        assertEquals("৳8.26 BDT", client.formatBalance(stats.balance))
        assertEquals("৳8.26", client.formatCompactBalance(stats.balance))
        assertEquals(38, stats.dashboard?.todayCalls)
        assertEquals(1, stats.cdrs.size)
        assertEquals(487, stats.cdrs.first().sipStatusCode)
        assertEquals(1, stats.payments.size)
        assertEquals(0.28, CallRates.ratePerMin("01711000001"), 0.001)
        assertEquals(1, loginCalls)
        assertEquals(1, meCalls)

        // Cached instance reads without HTTP
        val freshClient = AmarIpClient(settings, transport, Dispatchers.Unconfined)
        val cachedBal = freshClient.loadCachedBalance("amrip")
        assertNotNull(cachedBal)
        assertEquals(8.26, cachedBal.balance, 0.001)
        val cachedStats = freshClient.loadCachedStats("amrip")
        assertNotNull(cachedStats)
        assertEquals("SCL_Low", cachedStats.ratePlanName)
    }

    @Test
    fun oversizedJsonDoesNotFailBalanceOrStatsWithPreferencesLimit() = runBlocking {
        val settings = TestMemorySettings(maxStringLen = 8_192)
        val padding = "x".repeat(12_000)
        val transport = object : AmarIpHttpTransport {
            override fun postJson(url: String, jsonBody: String): Pair<Int, String?> =
                200 to """{"token":"jwt_big"}"""

            override fun getJson(url: String, bearerToken: String): Pair<Int, String?> = when {
                url.endsWith("/api/clients/me") -> {
                    200 to """
                    {
                      "balance": 18.77,
                      "currency": "BDT",
                      "billing_type": "prepaid",
                      "is_active": true,
                      "rate_plan_name": "SCL_Low",
                      "cdr": [
                        {
                          "callee_number": "01752831761",
                          "status": "completed",
                          "sip_status_code": 200,
                          "hangup_cause": "switch_bye",
                          "start_time": "2026-12-22T04:31:29Z",
                          "duration": 42,
                          "billable_duration": 42,
                          "call_cost": 0.21,
                          "rate_per_minute": 0.3,
                          "network": "$padding",
                          "pdd": 2.973
                        }
                      ]
                    }
                    """.trimIndent()
                }
                url.endsWith("/api/dashboard") -> 200 to """{"today_calls": 5, "notes": "$padding"}"""
                else -> 404 to null
            }
        }

        val client = AmarIpClient(settings, transport, Dispatchers.Unconfined)
        val account = SavedAccount(
            id = "acc1",
            username = "09649513872",
            password = "secret",
            server = "amarip.net",
        )

        val stats = client.fetchProviderStats(account)
        assertNotNull(stats)
        assertEquals(18.77, stats.balance.balance, 0.001)
        assertEquals("৳18.77", client.formatCompactBalance(stats.balance))
        assertEquals(1, stats.cdrs.size)

        val bal = client.fetchBalance(account)
        assertNotNull(bal)
        assertEquals(18.77, bal.balance, 0.001)

        // Fresh client still recovers the persisted balance even when raw JSON exceeded 8 KB.
        val freshClient = AmarIpClient(settings, transport, Dispatchers.Unconfined)
        val cachedBal = freshClient.loadCachedBalance("09649513872")
        assertNotNull(cachedBal)
        assertEquals(18.77, cachedBal.balance, 0.001)
    }
}

private class TestMemorySettings(private val maxStringLen: Int = Int.MAX_VALUE) : Settings {
    private val map = linkedMapOf<String, Any>()
    override val keys: Set<String> get() = map.keys.toSet()
    override val size: Int get() = map.size
    override fun clear() = map.clear()
    override fun remove(key: String) { map.remove(key) }
    override fun hasKey(key: String): Boolean = map.containsKey(key)
    override fun putInt(key: String, value: Int) { map[key] = value }
    override fun getInt(key: String, defaultValue: Int): Int = map[key] as? Int ?: defaultValue
    override fun getIntOrNull(key: String): Int? = map[key] as? Int
    override fun putLong(key: String, value: Long) { map[key] = value }
    override fun getLong(key: String, defaultValue: Long): Long = map[key] as? Long ?: defaultValue
    override fun getLongOrNull(key: String): Long? = map[key] as? Long
    override fun putString(key: String, value: String) {
        if (value.length > maxStringLen) {
            throw IllegalArgumentException("Value too long: $value")
        }
        map[key] = value
    }
    override fun getString(key: String, defaultValue: String): String = map[key] as? String ?: defaultValue
    override fun getStringOrNull(key: String): String? = map[key] as? String
    override fun putFloat(key: String, value: Float) { map[key] = value }
    override fun getFloat(key: String, defaultValue: Float): Float = map[key] as? Float ?: defaultValue
    override fun getFloatOrNull(key: String): Float? = map[key] as? Float
    override fun putDouble(key: String, value: Double) { map[key] = value }
    override fun getDouble(key: String, defaultValue: Double): Double = map[key] as? Double ?: defaultValue
    override fun getDoubleOrNull(key: String): Double? = map[key] as? Double
    override fun putBoolean(key: String, value: Boolean) { map[key] = value }
    override fun getBoolean(key: String, defaultValue: Boolean): Boolean = map[key] as? Boolean ?: defaultValue
    override fun getBooleanOrNull(key: String): Boolean? = map[key] as? Boolean
}
