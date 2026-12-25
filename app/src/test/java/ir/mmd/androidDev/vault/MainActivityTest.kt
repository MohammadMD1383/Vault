package ir.mmd.androidDev.vault

import android.view.WindowManager
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MainActivityTest {
	@get:Rule
	val rule = createAndroidComposeRule<MainActivity>()
	
	@Test
	fun `starts hidden from recents and opens the settings`() {
		assertNotEquals(0, rule.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE)
		rule.onNodeWithContentDescription("Settings").performClick()
		rule.onNodeWithText("Lock the vault").assertExists()
	}
}
