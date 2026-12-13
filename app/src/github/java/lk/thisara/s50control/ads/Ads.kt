package lk.thisara.s50control.ads

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** The GitHub build has no ads: these do nothing. */
object Ads {
    fun init(activity: Activity) {}
}

@Composable
fun AdBanner(modifier: Modifier = Modifier) {}

@Composable
fun AdPrivacyRow() {}
