package org.sipster.domain

import com.russhwolf.settings.Settings
import com.russhwolf.settings.set
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.sipster.domain.AmarIpJsonParser.arrOrNull
import org.sipster.domain.AmarIpJsonParser.dblOrNull
import org.sipster.domain.AmarIpJsonParser.str
import org.sipster.storage.CredentialCipher
import org.sipster.storage.NoOpCredentialCipher
import org.sipster.storage.SavedAccount
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URI

/**
 * HTTP response transport abstraction allowing offline unit tests to stub AmarIP API endpoints.
 */
interface AmarIpHttpTransport {
    fun postJson(url: String, jsonBody: String): Pair<Int, String?>
    fun getJson(url: String, bearerToken: String): Pair<Int, String?>
}

object DefaultAmarIpHttpTransport : AmarIpHttpTransport {
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 8_000

    override fun postJson(url: String, jsonBody: String): Pair<Int, String?> {
        val conn = (URI.create(url).toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(jsonBody) }
            val code = conn.responseCode
            val body = if (code in 200..299) readBody(conn) else null
            code to body
        } catch (_: Exception) {
            0 to null
        } finally {
            conn.disconnect()
        }
    }

    override fun getJson(url: String, bearerToken: String): Pair<Int, String?> {
        val conn = (URI.create(url).toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Authorization", "Bearer $bearerToken")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = conn.responseCode
            val body = if (code in 200..299) readBody(conn) else null
            code to body
        } catch (_: Exception) {
            0 to null
        } finally {
            conn.disconnect()
        }
    }

    private fun readBody(conn: HttpURLConnection): String =
        BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
}

/**
 * Fetches AmarIP (Semux) client account balance, dashboard telemetry, CDRs, payment history,
 * and dynamic tariff plans via `/api/login`, `/api/clients/me`, and `/api/dashboard`.
 */
actual class AmarIpClient internal constructor(
    private val settings: Settings,
    private val transport: AmarIpHttpTransport,
    private val ioDispatcher: CoroutineDispatcher,
    private val credentialCipher: CredentialCipher = NoOpCredentialCipher,
) : AmarIpGateway {

    actual constructor(
        settings: Settings,
        credentialCipher: CredentialCipher,
    ) : this(
        settings = settings,
        transport = DefaultAmarIpHttpTransport,
        ioDispatcher = Dispatchers.IO,
        credentialCipher = credentialCipher,
    )

    @Volatile
    private var memCachedUser: String? = null

    @Volatile
    private var memCachedStats: ProviderStats? = null

    override fun isSupportedAccount(account: SavedAccount?): Boolean {
        if (account == null) return false
        return AmarIpJsonParser.isSupportedServer(account.server)
    }

    override fun formatBalance(info: BalanceInfo): String = AmarIpJsonParser.formatBalance(info)

    override fun formatCompactBalance(info: BalanceInfo): String = AmarIpJsonParser.formatCompactBalance(info)

    override fun loadCachedBalance(username: String): BalanceInfo? {
        val user = username.trim()
        if (user.isEmpty()) return null
        val cachedMem = if (memCachedUser == user) memCachedStats?.balance else null
        if (cachedMem != null) return cachedMem
        if (settings.getStringOrNull(KEY_CACHED_USER) != user) return null
        val rawBits = settings.getLongOrNull(KEY_CACHED_BALANCE_BITS) ?: return null
        val balance = Double.fromBits(rawBits)
        val currency = settings.getString(KEY_CACHED_CURRENCY, "BDT").ifBlank { "BDT" }
        return BalanceInfo(balance, currency)
    }

    override fun loadCachedStats(username: String): ProviderStats? {
        val user = username.trim()
        if (user.isEmpty()) return null
        if (memCachedUser == user) {
            memCachedStats?.let { return it }
        }
        if (settings.getStringOrNull(KEY_CACHED_USER) != user) return null
        val meStr = settings.getStringOrNull(KEY_CACHED_ME_JSON) ?: return null
        val dashStr = settings.getStringOrNull(KEY_CACHED_DASH_JSON)
        val meJson = AmarIpJsonParser.parseObjectOrNull(meStr) ?: return null
        val dashJson = dashStr?.let { AmarIpJsonParser.parseObjectOrNull(it) }
        return AmarIpJsonParser.parseProviderStats(meJson, dashJson)?.also { stats ->
            if (stats.rates.isNotEmpty()) CallRates.setDynamicRates(stats.rates)
            memCachedUser = user
            memCachedStats = stats
        }
    }

    override suspend fun fetchBalance(account: SavedAccount, serverOverride: String): BalanceInfo? =
        withContext(ioDispatcher) {
            if (!isSupportedAccount(account) && serverOverride.isBlank()) return@withContext null
            val username = account.username.trim()
            val password = account.password
            if (username.isEmpty() || password.isEmpty()) return@withContext null

            val baseUrl = resolveBaseUrl(serverOverride)
            val (_, clientPair) = fetchAuthenticatedJson(baseUrl, username, password, "/api/clients/me")
                ?: return@withContext null
            val (meRaw, clientJson) = clientPair

            val balance = clientJson.dblOrNull("balance") ?: return@withContext null
            if (balance.isNaN()) return@withContext null
            val currency = clientJson.str("currency", "BDT").ifBlank { "BDT" }

            settings[KEY_CACHED_USER] = username
            settings[KEY_CACHED_BALANCE_BITS] = balance.toRawBits()
            settings[KEY_CACHED_CURRENCY] = currency
            putCachedJson(KEY_CACHED_ME_JSON, meRaw)

            val dashJson = settings.getStringOrNull(KEY_CACHED_DASH_JSON)?.let {
                AmarIpJsonParser.parseObjectOrNull(it)
            }
            AmarIpJsonParser.parseProviderStats(clientJson, dashJson)?.let { stats ->
                memCachedUser = username
                memCachedStats = stats
            }

            val rates = AmarIpJsonParser.parseRates(clientJson.arrOrNull("rate_plan_entries"))
            if (rates.isNotEmpty()) CallRates.setDynamicRates(rates)

            BalanceInfo(balance, currency)
        }

    override suspend fun fetchProviderStats(account: SavedAccount, serverOverride: String): ProviderStats? =
        withContext(ioDispatcher) {
            if (!isSupportedAccount(account) && serverOverride.isBlank()) return@withContext null
            val username = account.username.trim()
            val password = account.password
            if (username.isEmpty() || password.isEmpty()) return@withContext null

            val baseUrl = resolveBaseUrl(serverOverride)
            val (token, clientPair) = fetchAuthenticatedJson(baseUrl, username, password, "/api/clients/me")
                ?: return@withContext null
            val (meRaw, clientJson) = clientPair

            val dashPair = getJson(baseUrl, token, "/api/dashboard")
            val stats = AmarIpJsonParser.parseProviderStats(clientJson, dashPair?.second)
                ?: return@withContext null

            settings[KEY_CACHED_USER] = username
            settings[KEY_CACHED_BALANCE_BITS] = stats.balance.balance.toRawBits()
            settings[KEY_CACHED_CURRENCY] = stats.balance.currency
            putCachedJson(KEY_CACHED_ME_JSON, meRaw)
            if (dashPair != null) {
                putCachedJson(KEY_CACHED_DASH_JSON, dashPair.first)
            }

            if (stats.rates.isNotEmpty()) {
                CallRates.setDynamicRates(stats.rates)
            }
            memCachedUser = username
            memCachedStats = stats
            stats
        }

    private fun resolveBaseUrl(serverOverride: String): String {
        val raw = serverOverride.trim().ifEmpty { DEFAULT_BASE_URL }.trimEnd('/')
        return if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
            raw
        } else {
            "https://$raw"
        }
    }

    private fun fetchAuthenticatedJson(
        baseUrl: String,
        username: String,
        password: String,
        path: String,
    ): Pair<String, Pair<String, JsonObject>>? {
        var token = if (settings.getStringOrNull(KEY_TOKEN_USER) == username) {
            settings.getStringOrNull(KEY_TOKEN)?.let { stored ->
                if (credentialCipher.needsEncryption(stored)) {
                    val encrypted = credentialCipher.encrypt(stored)
                    if (encrypted != stored) settings[KEY_TOKEN] = encrypted
                    stored
                } else {
                    credentialCipher.decrypt(stored)
                }
            }
        } else {
            null
        }
        if (token.isNullOrBlank()) {
            token = login(baseUrl, username, password) ?: return null
            saveToken(username, token)
        }
        var result = getJson(baseUrl, token, path)
        if (result == null) {
            token = login(baseUrl, username, password) ?: run {
                settings.remove(KEY_TOKEN)
                return null
            }
            saveToken(username, token)
            result = getJson(baseUrl, token, path) ?: return null
        }
        return token to result
    }

    private fun saveToken(username: String, token: String) {
        settings[KEY_TOKEN_USER] = username
        settings[KEY_TOKEN] = credentialCipher.encrypt(token)
    }

    /**
     * Persists a raw JSON blob into [Settings] without throwing when JVM
     * `java.util.prefs.Preferences` rejects values exceeding 8,192 characters.
     */
    private fun putCachedJson(key: String, value: String) {
        if (value.length > MAX_SETTINGS_STRING_LEN) {
            settings.remove(key)
            return
        }
        try {
            settings[key] = value
        } catch (_: IllegalArgumentException) {
            settings.remove(key)
        }
    }

    private fun login(baseUrl: String, username: String, password: String): String? {
        val payload = buildJsonObject {
            put("username", username)
            put("password", password)
        }.toString()
        val (code, body) = transport.postJson("$baseUrl/api/login", payload)
        if (code !in 200..299 || body.isNullOrBlank()) return null
        val obj = AmarIpJsonParser.parseObjectOrNull(body) ?: return null
        return obj.str("token").takeIf { it.isNotBlank() }
    }

    private fun getJson(baseUrl: String, token: String, path: String): Pair<String, JsonObject>? {
        val (code, body) = transport.getJson("$baseUrl$path", token)
        if (code !in 200..299 || body.isNullOrBlank()) return null
        val obj = AmarIpJsonParser.parseObjectOrNull(body) ?: return null
        return body to obj
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://amarip.net"
        private const val MAX_SETTINGS_STRING_LEN = 8_000
        private const val KEY_TOKEN = "amarip_jwt_token"
        private const val KEY_TOKEN_USER = "amarip_jwt_user"
        private const val KEY_CACHED_USER = "amarip_cached_user"
        private const val KEY_CACHED_BALANCE_BITS = "amarip_cached_balance_bits"
        private const val KEY_CACHED_CURRENCY = "amarip_cached_currency"
        private const val KEY_CACHED_ME_JSON = "amarip_cached_me_json"
        private const val KEY_CACHED_DASH_JSON = "amarip_cached_dash_json"
    }
}
