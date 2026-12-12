package lk.thisara.s50control.data

/**
 * LTE band lock over the router's AT terminal.
 *
 * The S50's firmware has no band lock page and the modem's command set is not documented, so
 * the app first finds out, with read-only queries only, which known command family the modem
 * answers to. It sends a lock only when one is recognised:
 *  - Quectel-style  AT+QNWPREFCFG="lte_band",1:3:8
 *  - Quectel-style  AT+QCFG="band",<gsm>,<lte mask>,<tds>,1
 * Before the first lock it saves the modem's own setting so "Unlock all" can restore it.
 */
class BandLocker(private val send: suspend (String) -> String, private val prefs: Prefs) {

    enum class Method(val key: String) { QNWPREFCFG("qnwprefcfg"), QCFG("qcfg"), NONE("none") }

    class NotSupported : Exception(
        "This modem didn't answer to any known band lock command, so nothing was changed."
    )

    data class Band(val number: Int, val frequency: String, val duplex: String)

    companion object {
        /** LTE bands this router reports in its carrier-aggregation list. */
        val BANDS = listOf(
            Band(1, "2100 MHz", "FDD"),
            Band(3, "1800 MHz", "FDD"),
            Band(5, "850 MHz", "FDD"),
            Band(8, "900 MHz", "FDD"),
            Band(38, "2600 MHz", "TDD"),
            Band(40, "2300 MHz", "TDD"),
            Band(41, "2500 MHz", "TDD"),
        )
    }

    val lockedBands: List<Int>
        get() = prefs.bandLocked.split(",").mapNotNull { it.trim().toIntOrNull() }

    private suspend fun at(cmd: String): String = send(cmd)

    private fun ok(reply: String) = reply.contains("OK", ignoreCase = false) && !reply.contains("ERROR", ignoreCase = true)

    /** Finds the band command family with read-only queries; remembers the result. */
    suspend fun detect(): Method {
        Method.entries.firstOrNull { it.key == prefs.bandMethod }?.let { return it }

        val qnw = at("AT+QNWPREFCFG=\"lte_band\"")
        if (qnw.contains("+QNWPREFCFG", ignoreCase = true) && ok(qnw)) {
            if (prefs.bandOriginal.isBlank()) prefs.bandOriginal = Regex("""lte_band"\s*,\s*([0-9:]+)""").find(qnw)?.groupValues?.get(1) ?: ""
            prefs.bandMethod = Method.QNWPREFCFG.key
            return Method.QNWPREFCFG
        }
        val qcfg = at("AT+QCFG=\"band\"")
        if (qcfg.contains("+QCFG", ignoreCase = true) && ok(qcfg)) {
            if (prefs.bandOriginal.isBlank()) {
                prefs.bandOriginal = Regex("""band"\s*,\s*(0x[0-9a-fA-F]+)\s*,\s*(0x[0-9a-fA-F]+)\s*,\s*(0x[0-9a-fA-F]+)""")
                    .find(qcfg)?.groupValues?.drop(1)?.joinToString(",") ?: ""
            }
            prefs.bandMethod = Method.QCFG.key
            return Method.QCFG
        }
        prefs.bandMethod = Method.NONE.key
        return Method.NONE
    }

    /** Clears the remembered result so the next action detects again. */
    fun forgetDetection() { prefs.bandMethod = "" }

    suspend fun lock(bands: List<Int>): String {
        require(bands.isNotEmpty()) { "Choose at least one band" }
        val sorted = bands.sorted()
        val reply = when (detect()) {
            Method.QNWPREFCFG -> at("AT+QNWPREFCFG=\"lte_band\",${sorted.joinToString(":")}")
            Method.QCFG -> {
                val orig = prefs.bandOriginal.split(",")
                val gsm = orig.getOrNull(0)?.takeIf { it.isNotBlank() } ?: "0x0"
                val tds = orig.getOrNull(2)?.takeIf { it.isNotBlank() } ?: "0x0"
                var mask = 0UL
                sorted.forEach { mask = mask or (1UL shl (it - 1)) }
                at("AT+QCFG=\"band\",$gsm,0x${mask.toString(16)},$tds,1")
            }
            Method.NONE -> throw NotSupported()
        }
        if (!ok(reply)) throw IllegalStateException("The modem rejected the lock: ${reply.take(120)}")
        prefs.bandLocked = sorted.joinToString(",")
        return reply
    }

    suspend fun unlockAll(): String {
        val orig = prefs.bandOriginal
        val reply = when (detect()) {
            Method.QNWPREFCFG -> at("AT+QNWPREFCFG=\"lte_band\",${orig.ifBlank { BANDS.joinToString(":") { it.number.toString() } }}")
            Method.QCFG -> {
                val parts = orig.split(",")
                if (parts.size == 3) at("AT+QCFG=\"band\",${parts[0]},${parts[1]},${parts[2]},1")
                else {
                    var mask = 0UL
                    BANDS.forEach { mask = mask or (1UL shl (it.number - 1)) }
                    at("AT+QCFG=\"band\",0x0,0x${mask.toString(16)},0x0,1")
                }
            }
            Method.NONE -> throw NotSupported()
        }
        if (!ok(reply)) throw IllegalStateException("The modem rejected the change: ${reply.take(120)}")
        prefs.bandLocked = ""
        return reply
    }
}
