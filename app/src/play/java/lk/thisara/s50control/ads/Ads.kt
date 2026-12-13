package lk.thisara.s50control.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.MobileAds
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import lk.thisara.s50control.BuildConfig
import lk.thisara.s50control.ui.SettingRow
import lk.thisara.s50control.ui.theme.Slate
import java.util.concurrent.atomic.AtomicBoolean

/**
 * AdMob banners for the Google Play build.
 *
 * Ads appear only when a banner ID is configured (ADMOB_BANNER_ID). Before any ad is requested,
 * Google's consent form (UMP) is shown to people in regions that need it (EEA, UK, Switzerland).
 */
object Ads {
    private val started = AtomicBoolean(false)

    val enabled: Boolean get() = BuildConfig.ADMOB_BANNER_ID.isNotBlank()

    /** True once ads may be requested (consent gathered or not needed). */
    var ready by mutableStateOf(false)
        private set

    /** True when the person must be able to change their ad consent from Settings. */
    var privacyOptionsRequired by mutableStateOf(false)
        private set

    fun init(activity: Activity) {
        if (!enabled) return
        val consent = UserMessagingPlatform.getConsentInformation(activity)
        consent.requestConsentInfoUpdate(
            activity,
            ConsentRequestParameters.Builder().build(),
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { _ ->
                    privacyOptionsRequired = consent.privacyOptionsRequirementStatus ==
                        ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
                    if (consent.canRequestAds()) start(activity)
                }
            },
            { _ -> if (consent.canRequestAds()) start(activity) },
        )
        // Consent from an earlier session is already known: start without waiting.
        if (consent.canRequestAds()) start(activity)
    }

    private fun start(activity: Activity) {
        if (!started.compareAndSet(false, true)) return
        val app = activity.applicationContext
        Thread { MobileAds.initialize(app) {} }.start()
        ready = true
    }

    fun showPrivacyOptions(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { _ ->
            privacyOptionsRequired = UserMessagingPlatform.getConsentInformation(activity).privacyOptionsRequirementStatus ==
                ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** An adaptive banner the width of the screen. Shows nothing when ads are off. */
@Composable
fun AdBanner(modifier: Modifier = Modifier) {
    if (!Ads.enabled || !Ads.ready) return
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val widthDp = maxWidth.value.toInt().coerceAtLeast(320)
        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { ctx ->
                AdView(ctx).apply {
                    adUnitId = BuildConfig.ADMOB_BANNER_ID
                    setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(ctx, widthDp))
                    loadAd(AdRequest.Builder().build())
                }
            },
            onRelease = { it.destroy() },
        )
    }
}

/** Settings row for changing ad consent; shown only where the law requires it. */
@Composable
fun AdPrivacyRow() {
    if (!Ads.enabled || !Ads.privacyOptionsRequired) return
    val activity = LocalContext.current.findActivity() ?: return
    SettingRow(Icons.Outlined.PrivacyTip, Slate, "Ad privacy choices", "Change how ads use your data",
        onClick = { Ads.showPrivacyOptions(activity) },
        trailing = { Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
}
