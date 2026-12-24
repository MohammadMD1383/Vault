package ir.mmd.androidDev.vault.util

import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import ir.mmd.androidDev.vault.R

/** Such as "5 minutes ago". [time] is in epoch millis. */
@Composable
fun relativeTime(time: Long): String {
	val now = System.currentTimeMillis()
	return if (now - time < DateUtils.MINUTE_IN_MILLIS) stringResource(R.string.text_just_now)
	else DateUtils.getRelativeTimeSpanString(time, now, DateUtils.MINUTE_IN_MILLIS).toString()
}
