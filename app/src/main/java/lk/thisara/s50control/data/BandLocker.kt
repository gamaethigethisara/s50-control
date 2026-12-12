package lk.thisara.s50control.data

import java.math.BigInteger

/**
 * LTE band lock through the router's own LOCK_BAND command (cmd 161), the same call its
 * hidden "Lock Band" page (js/advance/lockBand.js) makes.
 *
 * GET  {cmd:161}  -> all_band_4g (supported bands, hex mask), band_4g_switch ("1" = locked),
 *                    band_4g_mask (locked bands, hex), plus the same fields for 3G.
 * POST {cmd:161, band4gRadio:"1"|"0", lock4gBand:<hex>, band3gRadio, lock3gBand}
 *                 -> {message:"0"} on success.
 * In a mask, bit n-1 stands for band n (bit 0 = B1, bit 2 = B3, bit 37 = B38 ...).
 */
class BandLocker(private val api: RouterApi) {

    data class Band(val number: Int, val frequency: String, val duplex: String)

    data class State(
        val supported: List<Band>,
        val locked: Boolean,
        val lockedBands: List<Int>,
        val raw: org.json.JSONObject,
    )

    companion object {
        private val NAMES = mapOf(
            1 to ("2100 MHz" to "FDD"), 2 to ("1900 MHz" to "FDD"), 3 to ("1800 MHz" to "FDD"),
            4 to ("1700 MHz" to "FDD"), 5 to ("850 MHz" to "FDD"), 7 to ("2600 MHz" to "FDD"),
            8 to ("900 MHz" to "FDD"), 12 to ("700 MHz" to "FDD"), 13 to ("700 MHz" to "FDD"),
            17 to ("700 MHz" to "FDD"), 20 to ("800 MHz" to "FDD"), 25 to ("1900 MHz" to "FDD"),
            26 to ("850 MHz" to "FDD"), 28 to ("700 MHz" to "FDD"), 32 to ("1500 MHz" to "SDL"),
            34 to ("2000 MHz" to "TDD"), 38 to ("2600 MHz" to "TDD"), 39 to ("1900 MHz" to "TDD"),
            40 to ("2300 MHz" to "TDD"), 41 to ("2500 MHz" to "TDD"), 42 to ("3500 MHz" to "TDD"),
            43 to ("3700 MHz" to "TDD"), 66 to ("1700 MHz" to "FDD"), 71 to ("600 MHz" to "FDD"),
        )

        fun band(n: Int): Band = NAMES[n]?.let { Band(n, it.first, it.second) } ?: Band(n, "", "")

        fun bandsFromHex(hex: String): List<Int> {
            val clean = hex.trim().removePrefix("0x").removePrefix("0X")
            if (clean.isEmpty()) return emptyList()
            val v = runCatching { BigInteger(clean, 16) }.getOrNull() ?: return emptyList()
            return (0 until v.bitLength()).filter { v.testBit(it) }.map { it + 1 }
        }

        fun hexFromBands(bands: List<Int>): String {
            var v = BigInteger.ZERO
            bands.forEach { v = v.setBit(it - 1) }
            return v.toString(16) // lower case, no leading zeros, like the router page
        }
    }

    suspend fun read(): State {
        val j = api.call(Cmd.LOCK_BAND)
        if (!j.optBoolean("success", false)) throw RouterApi.ApiException("This router didn't return its band settings")
        val supported = bandsFromHex(j.optString("all_band_4g")).map { band(it) }
        val locked = j.optString("band_4g_switch") == "1"
        val lockedBands = if (locked) bandsFromHex(j.optString("band_4g_mask")) else emptyList()
        return State(supported, locked, lockedBands, j)
    }

    /** Locks LTE to the given bands. 3G settings are sent back unchanged. */
    suspend fun lock(bands: List<Int>, current: State) {
        require(bands.isNotEmpty()) { "Choose at least one band" }
        post(current, band4gOn = true, mask4g = hexFromBands(bands))
    }

    /** Back to automatic: lock switched off, every supported band allowed. */
    suspend fun unlockAll(current: State) {
        post(current, band4gOn = false, mask4g = current.raw.optString("all_band_4g").lowercase())
    }

    private suspend fun post(current: State, band4gOn: Boolean, mask4g: String) {
        val r = current.raw
        val reply = api.call(Cmd.LOCK_BAND, "POST", mapOf(
            "band4gRadio" to if (band4gOn) "1" else "0",
            "lock4gBand" to mask4g,
            "band3gRadio" to r.optString("band_3g_switch", "0"),
            "lock3gBand" to r.optString("band_3g_mask").lowercase(),
        ), timeoutMs = 20_000)
        if (reply.optString("message") != "0" && !reply.optBoolean("success", false)) {
            throw RouterApi.ApiException("The router rejected the band change")
        }
    }
}
