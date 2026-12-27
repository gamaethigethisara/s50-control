package lk.thisara.s50control.data

import org.json.JSONObject

/**
 * Locks the modem to one LTE cell (tower sector), cmd 160 (web page "LTE lock"):
 *  GET  -> {lte_lock_sw "1"/"0", lte_lock_freq (EARFCN), lte_lock_pci, lock_4g_flag}
 *  POST {subcmd:0, lte_lock_sw, lte_lock_freq, lte_lock_pci}
 * The current cell comes from cmd 1002 (PCI, FREQ = EARFCN). Locking to a good cell stops the router
 * from hopping to a weaker or busier one; if that cell goes away the router has no service until unlocked.
 */
class CellLocker(private val api: RouterApi) {

    data class Cell(val pci: String, val earfcn: String)
    data class State(val locked: Cell?, val current: Cell?, val enodeb: String?, val cellId: String?)

    private fun checkAllowed(j: JSONObject) {
        if (j.optString("message") == "LIMITED_ACCESS") {
            throw RouterApi.ApiException("This router account isn't allowed to lock a cell.")
        }
    }

    suspend fun read(): State {
        val j = api.call(Cmd.LTE_CELL_LOCK)
        checkAllowed(j)
        val locked = if (j.optString("lte_lock_sw") == "1")
            Cell(j.optString("lte_lock_pci"), j.optString("lte_lock_freq")).takeIf { it.pci.isNotBlank() } else null
        val d = runCatching { api.call(Cmd.SYS_INFO_NETWORK_DETAIL) }.getOrNull()
        val cur = d?.let { Cell(it.firstString("PCI", "pci"), it.firstString("FREQ", "EARFCN", "earfcn")) }
            ?.takeIf { it.pci.isNotBlank() && it.earfcn.isNotBlank() }
        return State(locked, cur, d?.firstString("ENODEBID")?.ifBlank { null }, d?.firstString("CELL_ID")?.ifBlank { null })
    }

    suspend fun lock(cell: Cell) {
        require(cell.pci.toIntOrNull() in 0..503) { "PCI must be 0–503" }
        require((cell.earfcn.toIntOrNull() ?: -1) >= 0) { "EARFCN must be a number" }
        post(mapOf("subcmd" to 0, "lte_lock_sw" to "1", "lte_lock_freq" to cell.earfcn, "lte_lock_pci" to cell.pci))
    }

    suspend fun unlock() = post(mapOf("subcmd" to 0, "lte_lock_sw" to "0", "lte_lock_freq" to "", "lte_lock_pci" to ""))

    private suspend fun post(extra: Map<String, Any?>) {
        val r = api.call(Cmd.LTE_CELL_LOCK, "POST", extra, timeoutMs = 20_000)
        checkAllowed(r)
        if (!r.optBoolean("success", false) && r.optString("message") != "0") {
            throw RouterApi.ApiException("The router rejected the cell lock")
        }
    }
}
