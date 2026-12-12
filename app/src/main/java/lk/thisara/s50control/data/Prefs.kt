package lk.thisara.s50control.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/** Login details phone eke encrypted widiyata save karanawa (Android Keystore). */
class Prefs(context: Context) {
    private val prefs: SharedPreferences = runCatching {
        val key = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            context, "s50_secure", key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.getOrElse { context.getSharedPreferences("s50_plain", Context.MODE_PRIVATE) }

    var host: String
        get() = prefs.getString("host", "192.168.8.1") ?: "192.168.8.1"
        set(v) = prefs.edit().putString("host", v).apply()

    var username: String
        get() = prefs.getString("user", "user") ?: "user"
        set(v) = prefs.edit().putString("user", v).apply()

    var password: String
        get() = prefs.getString("pass", "") ?: ""
        set(v) = prefs.edit().putString("pass", v).apply()

    var remember: Boolean
        get() = prefs.getBoolean("remember", true)
        set(v) = prefs.edit().putBoolean("remember", v).apply()
}
