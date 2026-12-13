package lk.thisara.s50control.data

/**
 * LTE bands used by Sri Lankan mobile networks, for the best-band finder.
 *
 * Collected from public band lists (frequencycheck.com, kimovil.com, operator news) in December 2026.
 * Not every band is used at every tower: a band with no signal where you are is simply skipped
 * during the test, so listing a band here never makes the router lose its connection for good.
 */
object Operators {

    data class Operator(val name: String, val bands: List<Int>, val note: String)

    val HUTCH = Operator("Hutch", listOf(1, 3, 8, 41),
        "4G on 1800 MHz (B3), 900 MHz (B8) and 2100 MHz (B1); 2500 MHz (B41) in some areas.")
    val MOBITEL = Operator("Mobitel", listOf(1, 3, 8, 40, 41),
        "4G on 1800 MHz (B3), 2100 MHz (B1), 900 MHz (B8) and TDD 2300/2500 MHz (B40, B41).")
    val DIALOG = Operator("Dialog", listOf(1, 3, 5, 8, 40, 41),
        "4G on 1800 MHz (B3), 2100 MHz (B1), 850/900 MHz (B5, B8) and TDD 2300/2500 MHz (B40, B41).")
    val AIRTEL = Operator("Airtel", listOf(1, 3, 5, 8, 40, 41),
        "Airtel is now part of Dialog and shares its bands.")

    val ALL = listOf(HUTCH, MOBITEL, DIALOG, AIRTEL)

    /** Recognises the operator from the name the router shows (for example "Hutch" or "SLTMOBITEL"). */
    fun detect(networkName: String): Operator? {
        val n = networkName.lowercase()
        return when {
            "hutch" in n || "etisalat" in n -> HUTCH
            "mobitel" in n || "slt" in n -> MOBITEL
            "dialog" in n -> DIALOG
            "airtel" in n -> AIRTEL
            else -> null
        }
    }
}
