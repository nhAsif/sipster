package org.sipster.domain

import com.russhwolf.settings.Settings
import org.sipster.storage.BalancePortalStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UssdBalanceModelsTest {

    @Test
    fun operatorUssdCodesMatchBalanceMd() {
        assertEquals(listOf("*566#"), CarrierPortalType.GP.ussdCodes)
        assertEquals(listOf("*222#", "*1#"), CarrierPortalType.ROBI.ussdCodes)
        assertEquals(listOf("*778#"), CarrierPortalType.AIRTEL_CIRKLE.ussdCodes)
        assertEquals(listOf("*124#"), CarrierPortalType.BANGLALINK.ussdCodes)
        assertEquals(listOf("*152#"), CarrierPortalType.TELETALK.ussdCodes)
    }

    @Test
    fun detectsBangladeshCarriersByNameAndMccMnc() {
        assertEquals(CarrierPortalType.GP, UssdCarrierDetector.detect("Grameenphone", "", "47001"))
        assertEquals(CarrierPortalType.GP, UssdCarrierDetector.detect("", "", "47001"))
        assertEquals(CarrierPortalType.ROBI, UssdCarrierDetector.detect("Robi", "", "47002"))
        assertEquals(CarrierPortalType.AIRTEL_CIRKLE, UssdCarrierDetector.detect("Airtel", "", "47002"))
        assertEquals(CarrierPortalType.AIRTEL_CIRKLE, UssdCarrierDetector.detect("", "", "47007"))
        assertEquals(CarrierPortalType.BANGLALINK, UssdCarrierDetector.detect("Banglalink", "", "47003"))
        assertEquals(CarrierPortalType.TELETALK, UssdCarrierDetector.detect("Teletalk", "", "47004"))
        assertNull(UssdCarrierDetector.detect("Unknown Carrier", "", "310260"))
    }

    @Test
    fun parsesBalanceAndExpiryForAllOperators() {
        val gp = UssdBalanceParser.parse(
            rawResponse = "Your balance is Tk. 25.50. Validity: 15/02/2027",
            ussdCode = "*566#",
            subscriptionId = 1,
            fetchedAtMs = 1000L,
        )
        assertTrue(gp.success)
        assertEquals("৳25.50", gp.mainBalanceText)
        assertEquals(25.50, gp.balanceAmount)
        assertEquals("15/02/2027", gp.validityText)

        val robi = UssdBalanceParser.parse(
            rawResponse = "Main Balance: Tk 32.50, Valid till 10-02-2027",
            ussdCode = "*222#",
        )
        assertEquals("৳32.50", robi.mainBalanceText)
        assertEquals("10-02-2027", robi.validityText)

        val robiAlt = UssdBalanceParser.parse(
            rawResponse = "Current Balance is BDT 150.00. Expiry Date: 2027-03-01",
            ussdCode = "*1#",
        )
        assertEquals("৳150.00", robiAlt.mainBalanceText)
        assertEquals("2027-03-01", robiAlt.validityText)

        val airtel = UssdBalanceParser.parse(
            rawResponse = "Main Acc Balance: Tk 18.40. Validity 28-Feb-2027",
            ussdCode = "*778#",
        )
        assertEquals("৳18.40", airtel.mainBalanceText)
        assertEquals("28-Feb-2027", airtel.validityText)

        val bl = UssdBalanceParser.parse(
            rawResponse = "Your balance is Tk. 64.80 and validity 12-03-2027",
            ussdCode = "*124#",
        )
        assertEquals("৳64.80", bl.mainBalanceText)
        assertEquals("12-03-2027", bl.validityText)

        val teletalk = UssdBalanceParser.parse(
            rawResponse = "Current Bal: 42.50 Tk, Valid up to 05/05/2027",
            ussdCode = "*152#",
        )
        assertEquals("৳42.50", teletalk.mainBalanceText)
        assertEquals("05/05/2027", teletalk.validityText)

        val empty = UssdBalanceParser.parse("", "*566#")
        assertFalse(empty.success)
    }

    @Test
    fun parsesRealDeviceGrameenphoneAndRobiResponses() {
        val gpLive = UssdBalanceParser.parse(
            rawResponse = "Your account balance is BDT 0.00 Valid till 03-12-2026; : 150Min at 119Tk for 7Days. Press 1 to start the offer.",
            ussdCode = "*566#",
            subscriptionId = 1,
        )
        assertTrue(gpLive.success)
        assertEquals("৳0.00", gpLive.mainBalanceText)
        assertEquals(0.0, gpLive.balanceAmount)
        assertEquals("03-12-2026", gpLive.validityText)

        val robi222Live = UssdBalanceParser.parse(
            rawResponse = "Bal:TK 15.22 Val:26/01/2027;Enjoy 1Paisa/sec(+tax) call rate, validity 5days! Recharge 54TK",
            ussdCode = "*222#",
            subscriptionId = 2,
        )
        assertTrue(robi222Live.success)
        assertEquals("৳15.22", robi222Live.mainBalanceText)
        assertEquals(15.22, robi222Live.balanceAmount)
        assertEquals("26/01/2027", robi222Live.validityText)

        val robi1Live = UssdBalanceParser.parse(
            rawResponse = "Balance: TK 15.22, EXP: 26-01-27\nTotal Mins:0\nTotal SMS:0\nTotal Data: 0\n1) Min & SMS balance details\n2) Data Balance\n3) Check SIM Count\n* Next",
            ussdCode = "*1#",
            subscriptionId = 2,
        )
        assertTrue(robi1Live.success)
        assertEquals("৳15.22", robi1Live.mainBalanceText)
        assertEquals(15.22, robi1Live.balanceAmount)
        assertEquals("26-01-27", robi1Live.validityText)
    }

    @Test
    fun appliesResultToSnapshotAndHeaderResolverRespectsShowValidity() {
        val result = UssdBalanceParser.parse(
            rawResponse = "Your balance is Tk. 75.00. Validity: 20/05/2027",
            ussdCode = "*566#",
            subscriptionId = 2,
            fetchedAtMs = 5000L,
        )
        val sim = SimUssdOption(
            subscriptionId = 2,
            slotIndex = 1,
            carrierName = "Grameenphone",
            phoneNumber = "+8801712345678",
            detectedCarrier = CarrierPortalType.GP,
        )

        val snapshot = UssdBalanceParser.applyToSnapshot(
            existing = null,
            carrierType = CarrierPortalType.GP,
            result = result,
            simOption = sim,
        )
        assertEquals("01712345678", snapshot.phoneNumber)
        assertEquals("৳75.00", snapshot.mainBalanceText)
        assertEquals("20/05/2027", snapshot.validityText)
        assertEquals("*566#", snapshot.ussdCode)
        assertEquals(2, snapshot.subscriptionId)
        assertTrue(snapshot.showValidity)

        val groupsVisible = HeaderBalanceResolver.buildSourceGroups(
            accounts = emptyList(),
            sipBalances = emptyMap(),
            carrierPortals = listOf(snapshot),
        )
        val expiryItem = groupsVisible.single().items.firstOrNull { it.metric == HeaderBalanceMetric.EXPIRY }
        assertNotNull(expiryItem)
        assertEquals("20/05/2027", expiryItem.condensedText)

        val groupsHidden = HeaderBalanceResolver.buildSourceGroups(
            accounts = emptyList(),
            sipBalances = emptyMap(),
            carrierPortals = listOf(snapshot.copy(showValidity = false)),
        )
        assertNull(groupsHidden.single().items.firstOrNull { it.metric == HeaderBalanceMetric.EXPIRY })
    }

    @Test
    fun syncsDetectedSimsAndPreservesExistingBalances() {
        val store = BalancePortalStore(settings = FakeSettings())
        val gpSim = SimUssdOption(
            subscriptionId = 1,
            slotIndex = 0,
            carrierName = "Grameenphone",
            displayName = "GP Personal",
            mccMnc = "47001",
            phoneNumber = "+8801712345678",
            detectedCarrier = CarrierPortalType.GP,
        )
        val blSim = SimUssdOption(
            subscriptionId = 2,
            slotIndex = 1,
            carrierName = "Banglalink",
            displayName = "BL Work",
            mccMnc = "47003",
            detectedCarrier = CarrierPortalType.BANGLALINK,
        )

        val initial = store.syncDetectedSims(listOf(gpSim, blSim))
        assertEquals(2, initial.size)
        assertEquals("GP Personal", initial[0].label)
        assertEquals("*566#", initial[0].ussdCode)
        assertEquals("BL Work", initial[1].label)
        assertEquals("*124#", initial[1].ussdCode)

        val result = UssdBalanceParser.parse(
            rawResponse = "Your balance is Tk. 99.50. Validity: 10/08/2027",
            ussdCode = "*566#",
            subscriptionId = 1,
            fetchedAtMs = 9999L,
        )
        store.applyUssdResult(initial[0].id, result, gpSim)

        // Re-syncing keeps fetched balance & expiry intact and does not duplicate cards.
        val resynced = store.syncDetectedSims(listOf(gpSim, blSim))
        assertEquals(2, resynced.size)
        assertEquals("৳99.50", resynced[0].mainBalanceText)
        assertEquals("10/08/2027", resynced[0].validityText)

        // Failed USSD fetch records error without wiping previous balance.
        store.applyUssdResult(
            initial[0].id,
            UssdBalanceResult(
                subscriptionId = 1,
                ussdCode = "*566#",
                rawResponse = "",
                success = false,
                errorMessage = "Timed out",
            ),
            gpSim,
        )
        val afterFailure = store.carrierPortals.value.first { it.id == initial[0].id }
        assertEquals("৳99.50", afterFailure.mainBalanceText)
        assertEquals("Timed out", afterFailure.errorMessage)
    }

    @Test
    fun showUssdInStatsDefaultsOnAndPersistsToggle() {
        val settings = FakeSettings()
        val store = BalancePortalStore(settings = settings)
        assertTrue(store.showUssdInStats.value)

        store.setShowUssdInStats(false)
        assertFalse(store.showUssdInStats.value)

        val reloaded = BalancePortalStore(settings = settings)
        assertFalse(reloaded.showUssdInStats.value)

        reloaded.setShowUssdInStats(true)
        assertTrue(BalancePortalStore(settings = settings).showUssdInStats.value)
    }

    @Test
    fun rejectsNonBalanceAndMmiErrorResponses() {
        val mmiComplete = UssdBalanceParser.parse("MMI complete.", "*566#")
        assertFalse(mmiComplete.success)
        assertEquals("", mmiComplete.mainBalanceText)
        assertTrue(mmiComplete.errorMessage.isNotBlank())

        val wrongInput = UssdBalanceParser.parse("Sorry, you have given wrong input", "*566#")
        assertFalse(wrongInput.success)
        assertTrue(wrongInput.errorMessage.contains("wrong input", ignoreCase = true))

        val connProblem = UssdBalanceParser.parse("Connection problem or invalid MMI code.", "*222#")
        assertFalse(connProblem.success)
        assertTrue(connProblem.errorMessage.contains("Connection problem", ignoreCase = true))
    }

    @Test
    fun prefersLabeledBalanceAndPrimarySegmentOverPromoText() {
        val promoFirst = UssdBalanceParser.parse(
            rawResponse = "Offer: 1GB at 29Tk! Your balance is 15.22 Tk. Valid till 26/01/2027",
            ussdCode = "*222#",
        )
        assertTrue(promoFirst.success)
        assertEquals("৳15.22", promoFirst.mainBalanceText)
        assertEquals(15.22, promoFirst.balanceAmount)
        assertEquals("26/01/2027", promoFirst.validityText)

        val promoExpiryAfterSemicolon = UssdBalanceParser.parse(
            rawResponse = "Your account balance is BDT 0.00 Valid till 03-12-2026; Offer valid till 31-12-2027 at 119Tk",
            ussdCode = "*566#",
        )
        assertTrue(promoExpiryAfterSemicolon.success)
        assertEquals("৳0.00", promoExpiryAfterSemicolon.mainBalanceText)
        assertEquals("03-12-2026", promoExpiryAfterSemicolon.validityText)
    }

    @Test
    fun deduplicatesLegacyFallbackSlotPortalWhenRealSubsArrive() {
        val settings = FakeSettings()
        val store = BalancePortalStore(settings = settings)

        // Simulate legacy fallback card created before READ_PHONE_STATE or with defaultVoiceSubId = -1.
        store.upsertCarrierPortal(
            CarrierPortalSnapshot(
                id = "sim-slot-0",
                type = CarrierPortalType.GP,
                label = "Grameenphone",
                enabled = true,
                mainBalanceText = "৳12.50",
                validityText = "03-12-2026",
                ussdCode = "*566#",
                subscriptionId = null,
            ),
        )
        // Simulate duplicate card already persisted on device (as seen in screenshot: 2x GP + 1x Robi).
        store.upsertCarrierPortal(
            CarrierPortalSnapshot(
                id = "sim-1",
                type = CarrierPortalType.GP,
                label = "Grameenphone",
                enabled = true,
                ussdCode = "*566#",
                subscriptionId = 1,
                errorMessage = "Carrier returned an error",
            ),
        )
        store.upsertCarrierPortal(
            CarrierPortalSnapshot(
                id = "sim-2",
                type = CarrierPortalType.ROBI,
                label = "Robi",
                enabled = true,
                ussdCode = "*222#",
                subscriptionId = 2,
            ),
        )

        val realSims = listOf(
            SimUssdOption(
                subscriptionId = 1,
                slotIndex = 0,
                carrierName = "Grameenphone",
                displayName = "Grameenphone",
                mccMnc = "47001",
                detectedCarrier = CarrierPortalType.GP,
            ),
            SimUssdOption(
                subscriptionId = 2,
                slotIndex = 1,
                carrierName = "Robi",
                displayName = "Robi",
                mccMnc = "47002",
                detectedCarrier = CarrierPortalType.ROBI,
            ),
        )

        val synced = store.syncDetectedSims(realSims)
        assertEquals(2, synced.size)
        val gp = synced.first { it.type == CarrierPortalType.GP }
        assertEquals("sim-1", gp.id)
        assertEquals(1, gp.subscriptionId)
        assertEquals("৳12.50", gp.mainBalanceText)
        assertEquals("03-12-2026", gp.validityText)

        // Blank-balance success result must NOT wipe existing balance or clear error silently.
        store.applyUssdResult(
            portalId = gp.id,
            result = UssdBalanceResult(
                subscriptionId = 1,
                ussdCode = "*566#",
                rawResponse = "MMI complete.",
                mainBalanceText = "",
                success = true,
                errorMessage = "",
            ),
            simOption = realSims[0],
        )
        val afterBlank = store.carrierPortals.value.first { it.id == gp.id }
        assertEquals("৳12.50", afterBlank.mainBalanceText)
        assertTrue(afterBlank.errorMessage.isNotBlank())
        assertEquals("MMI complete.", afterBlank.lastUssdResponse)
    }

    @Test
    fun migratesSingleLegacyFallbackPortalInPlace() {
        val store = BalancePortalStore(settings = FakeSettings())
        store.upsertCarrierPortal(
            CarrierPortalSnapshot(
                id = "sim-slot-0",
                type = CarrierPortalType.GP,
                label = "Grameenphone",
                enabled = true,
                ussdCode = "*566#",
                subscriptionId = null,
            ),
        )
        val synced = store.syncDetectedSims(
            listOf(
                SimUssdOption(
                    subscriptionId = 1,
                    slotIndex = 0,
                    carrierName = "Grameenphone",
                    displayName = "Grameenphone",
                    mccMnc = "47001",
                    detectedCarrier = CarrierPortalType.GP,
                ),
            ),
        )
        assertEquals(1, synced.size)
        assertEquals("sim-1", synced[0].id)
        assertEquals(1, synced[0].subscriptionId)
    }

    private class FakeSettings : Settings {
        private val data = mutableMapOf<String, Any>()
        override val keys: Set<String> get() = data.keys
        override val size: Int get() = data.size
        override fun clear() = data.clear()
        override fun remove(key: String) { data.remove(key) }
        override fun hasKey(key: String): Boolean = key in data
        override fun putInt(key: String, value: Int) { data[key] = value }
        override fun getInt(key: String, defaultValue: Int): Int = data[key] as? Int ?: defaultValue
        override fun getIntOrNull(key: String): Int? = data[key] as? Int
        override fun putLong(key: String, value: Long) { data[key] = value }
        override fun getLong(key: String, defaultValue: Long): Long = data[key] as? Long ?: defaultValue
        override fun getLongOrNull(key: String): Long? = data[key] as? Long
        override fun putString(key: String, value: String) { data[key] = value }
        override fun getString(key: String, defaultValue: String): String = data[key] as? String ?: defaultValue
        override fun getStringOrNull(key: String): String? = data[key] as? String
        override fun putFloat(key: String, value: Float) { data[key] = value }
        override fun getFloat(key: String, defaultValue: Float): Float = data[key] as? Float ?: defaultValue
        override fun getFloatOrNull(key: String): Float? = data[key] as? Float
        override fun putDouble(key: String, value: Double) { data[key] = value }
        override fun getDouble(key: String, defaultValue: Double): Double = data[key] as? Double ?: defaultValue
        override fun getDoubleOrNull(key: String): Double? = data[key] as? Double
        override fun putBoolean(key: String, value: Boolean) { data[key] = value }
        override fun getBoolean(key: String, defaultValue: Boolean): Boolean = data[key] as? Boolean ?: defaultValue
        override fun getBooleanOrNull(key: String): Boolean? = data[key] as? Boolean
    }
}
