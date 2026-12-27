package lk.thisara.s50control.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/** Stores sign-in details encrypted on the phone (Android Keystore). */
class Prefs(context: Context) {
    private val secure: SharedPreferences? = runCatching {
        val key = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            context, "s50_secure", key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.getOrNull()

    /** False when the phone's keystore can't be used; the password is then never saved. */
    val canStorePassword: Boolean get() = secure != null

    // Non-secret settings fall back to normal storage; the password never does.
    private val prefs: SharedPreferences = secure ?: context.getSharedPreferences("s50_plain", Context.MODE_PRIVATE)

    var host: String
        get() = prefs.getString("host", "192.168.8.1") ?: "192.168.8.1"
        set(v) = prefs.edit().putString("host", v).apply()

    var username: String
        get() = prefs.getString("user", "user") ?: "user"
        set(v) = prefs.edit().putString("user", v).apply()

    var password: String
        get() = secure?.getString("pass", "") ?: ""
        set(v) { secure?.edit()?.putString("pass", v)?.apply() }

    /** Xray panel passcode, kept only in encrypted storage (empty when not saved). */
    var xrayPin: String
        get() = secure?.getString("xray_pin", "") ?: ""
        set(v) { secure?.edit()?.putString("xray_pin", v)?.apply() }

    /** Band lock method found on this modem ("qnwprefcfg", "qcfg" or "none"). */
    var bandMethod: String
        get() = prefs.getString("band_method", "") ?: ""
        set(v) = prefs.edit().putString("band_method", v).apply()

    /** The modem's band setting before the first lock, restored by "Unlock all". */
    var bandOriginal: String
        get() = prefs.getString("band_original", "") ?: ""
        set(v) = prefs.edit().putString("band_original", v).apply()

    /** Bands this app last locked to, comma-separated (empty = not locked). */
    var bandLocked: String
        get() = prefs.getString("band_locked", "") ?: ""
        set(v) = prefs.edit().putString("band_locked", v).apply()

    /** Appearance: "system", "light" or "dark". */
    var themeMode: String
        get() = prefs.getString("theme_mode", "system") ?: "system"
        set(v) = prefs.edit().putString("theme_mode", v).apply()

    var remember: Boolean
        get() = prefs.getBoolean("remember", true)
        set(v) = prefs.edit().putBoolean("remember", v).apply()
}
