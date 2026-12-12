package lk.thisara.s50control.ui.screens

/** Samples kept for live speed (2 s apart, so about 2 minutes). */
const val SPEED_HISTORY = 60

/** Formats bits per second as Kbps / Mbps. */
fun formatSpeed(bps: Double): Pair<String, String> = when {
    bps >= 1_000_000 -> (if (bps >= 100_000_000) "%.0f" else "%.1f").format(bps / 1_000_000) to "Mbps"
    bps >= 1_000 -> "%.0f".format(bps / 1_000) to "Kbps"
    else -> "%.0f".format(bps) to "bps"
}

fun speedText(bps: Double) = formatSpeed(bps).let { "${it.first} ${it.second}" }
