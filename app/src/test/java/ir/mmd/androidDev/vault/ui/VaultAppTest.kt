package ir.mmd.androidDev.vault.ui

import android.app.Application
import android.content.ClipboardManager
import android.net.Uri
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import ir.mmd.androidDev.vault.FakeKeys
import ir.mmd.androidDev.vault.VaultViewModel
import ir.mmd.androidDev.vault.data.Backup
import ir.mmd.androidDev.vault.data.Category
import ir.mmd.androidDev.vault.data.VaultItem
import ir.mmd.androidDev.vault.data.VaultStore
import ir.mmd.androidDev.vault.model.AppSettings
import ir.mmd.androidDev.vault.ui.theme.VaultTheme
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h892dp")
class VaultAppTest {
	@get:Rule
	val rule = createAndroidComposeRule<ComponentActivity>()
	
	@get:Rule
	val folder = TemporaryFolder()
	
	private lateinit var store: VaultStore
	private lateinit var viewModel: VaultViewModel
	private var prompts = 0
	private var exports = 0
	
	private val actions = object : VaultActions {
		override fun authenticate() {
			prompts++
		}
		override fun setAuthenticationEnabled(enabled: Boolean) {
			AppSettings.authenticationEnabled = enabled
		}
		override fun export() {
			exports++
		}
		override fun import() = Unit
	}
	
	@Before
	fun setUp() {
		AppSettings.load(ApplicationProvider.getApplicationContext())
		store = VaultStore(folder.root, FakeKeys())
	}
	
	private fun start(vararg items: VaultItem) {
		if (items.isNotEmpty()) store.save(items.toList())
		viewModel = VaultViewModel(ApplicationProvider.getApplicationContext<Application>(), store, Dispatchers.Unconfined)
		rule.setContent { VaultTheme { VaultApp(viewModel, actions) } }
	}
	
	private val mail = VaultItem(title = "Mail", content = "hunter2", category = Category.Login)
	private val bank = VaultItem(title = "Bank", content = "6037", category = Category.Card)
	private fun click(text: String) = rule.onNode(hasText(text) and hasClickAction()).performClick()
	
	/** For work on other threads, whose results arrive through the main looper. */
	private fun await(condition: () -> Boolean) = rule.waitUntil(20_000) {
		shadowOf(Looper.getMainLooper()).idle()
		condition()
	}
	
	@Test
	fun `adds an item and keeps it`() {
		start()
		rule.onNodeWithText("Nothing here yet").assertIsDisplayed()
		rule.onNodeWithContentDescription("Add").performClick()
		click("Login")
		click("Save")
		rule.onNodeWithText("Give this item a name").assertExists()
		rule.onNodeWithText("Name").performTextInput("Mail")
		rule.onNodeWithText("Password").performTextInput("hunter2")
		click("Save")
		rule.onNodeWithText("Mail").assertIsDisplayed()
		assertEquals(listOf("Mail" to "hunter2"), store.load().map { it.title to it.content })
	}
	
	@Test
	fun `conceals content until it is tapped`() {
		start(mail)
		rule.onNodeWithText("Mail").performClick()
		rule.onAllNodesWithText("hunter2").assertCountEquals(0)
		rule.onNodeWithText("Tap to reveal").performClick()
		rule.onNodeWithText("hunter2").assertIsDisplayed()
	}
	
	@Test
	fun `edits an item`() {
		start(mail, bank)
		rule.onNodeWithText("Mail").performClick()
		rule.onNodeWithContentDescription("Edit").performClick()
		rule.onNodeWithText("hunter2").performTextReplacement("hunter3")
		click("Save")
		rule.waitForIdle()
		assertEquals("hunter3", store.load().single { it.id == mail.id }.content)
		assertEquals(2, store.load().size)
	}
	
	@Test
	fun `asks before losing a draft, and keeps it while locked`() {
		AppSettings.authenticationEnabled = true
		AppSettings.lockOnLeave = true
		start(mail)
		viewModel.unlock()
		rule.onNodeWithContentDescription("Add").performClick()
		click("Note")
		rule.onNodeWithText("Name").performTextInput("Diary")
		
		viewModel.onLeave()
		rule.waitForIdle()
		rule.onNodeWithText("Vault is locked").assertIsDisplayed()
		rule.onAllNodesWithText("Diary").assertCountEquals(0)
		
		viewModel.unlock()
		rule.onNodeWithText("Diary").assertIsDisplayed()
		rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
		rule.onNodeWithText("Discard your changes?").assertIsDisplayed()
		click("Discard")
		rule.onNodeWithText("Mail").assertIsDisplayed()
	}
	
	@Test
	fun `deletes after asking and can undo it`() {
		start(mail)
		rule.onNodeWithText("Mail").performClick()
		rule.onNodeWithContentDescription("Delete").performClick()
		assertEquals(1, store.load().size)
		click("Delete")
		rule.waitForIdle()
		assertEquals(0, store.load().size)
		click("Undo")
		rule.onNodeWithText("Mail").assertIsDisplayed()
		assertEquals(1, store.load().size)
	}
	
	@Test
	fun `searches without caring about case`() {
		start(mail, bank)
		rule.onNodeWithText("Search your vault").performTextInput("mAi")
		rule.onNodeWithText("Mail").assertIsDisplayed()
		rule.onAllNodesWithText("Bank").assertCountEquals(0)
	}
	
	@Test
	fun `copies as sensitive`() {
		start(mail)
		rule.onNodeWithContentDescription("Copy Mail").performClick()
		val clip = rule.activity.getSystemService(ClipboardManager::class.java).primaryClip!!
		assertEquals("hunter2", clip.getItemAt(0).text)
		assertTrue(clip.description.extras.getBoolean("android.content.extra.IS_SENSITIVE"))
	}
	
	@Test
	fun `prompts once per lock`() {
		AppSettings.authenticationEnabled = true
		start(mail)
		rule.waitForIdle()
		assertEquals(1, prompts)
		rule.onAllNodesWithText("Mail").assertCountEquals(0)
		viewModel.unlock()
		rule.onNodeWithText("Mail").assertIsDisplayed()
	}
	
	@Test
	fun `changes settings right away`() {
		start()
		rule.onNodeWithContentDescription("Settings").performClick()
		click("Dark")
		click("Iris")
		rule.onNodeWithText("Conceal content").performScrollTo().performClick()
		rule.waitForIdle()
		
		AppSettings.load(ApplicationProvider.getApplicationContext())
		assertEquals(AppSettings.Theme.Dark, AppSettings.theme)
		assertEquals(AppSettings.Palette.Iris, AppSettings.palette)
		assertFalse(AppSettings.concealContent)
	}
	
	@Test
	fun `formats on screen but copies the original`() {
		start(bank.copy(content = "6037991234567890", format = "####-####-####-####"))
		rule.onNodeWithText("Bank").performClick()
		rule.onNodeWithText("Tap to reveal").performClick()
		rule.onNodeWithText("6037-9912-3456-7890").assertIsDisplayed()
		rule.onNodeWithContentDescription("Copy").performClick()
		val clip = rule.activity.getSystemService(ClipboardManager::class.java).primaryClip!!
		assertEquals("6037991234567890", clip.getItemAt(0).text)
	}
	
	@Test
	fun `does not save content that does not fit its format`() {
		start(bank.copy(format = "####-####"))
		rule.onNodeWithText("Bank").performClick()
		rule.onNodeWithContentDescription("Edit").performClick()
		click("Save")
		rule.onNodeWithText("This doesn’t fit the display format below").assertExists()
		rule.onNodeWithText("6037").performTextReplacement("60379912")
		click("Save")
		rule.waitForIdle()
		assertEquals("60379912", store.load().single().content)
	}
	
	@Test
	fun `generates a password into the editor`() {
		start(mail)
		rule.onNodeWithText("Mail").performClick()
		rule.onNodeWithContentDescription("Edit").performClick()
		rule.onNodeWithContentDescription("Generate a password").performClick()
		click("Use this")
		click("Save")
		rule.waitForIdle()
		assertEquals(20, store.load().single().content.length)
	}
	
	@Test
	fun `encrypts a backup, asks where to save it once, and reads it back`() {
		start(mail, bank)
		viewModel.prepareExport("correct horse".toCharArray())
		await { exports == 1 && !viewModel.working }
		val file = folder.newFile("vault.bak")
		viewModel.export(Uri.fromFile(file))
		await { !viewModel.working }
		assertEquals(setOf(mail, bank), Backup.read(file.readBytes(), "correct horse".toCharArray()).toSet())
		
		viewModel.delete(mail.id)
		viewModel.import(Uri.fromFile(file))
		await { viewModel.importPending != null && !viewModel.working }
		rule.onNodeWithText("Password").performTextInput("wrong")
		click("Open")
		await { viewModel.importPasswordWrong && !viewModel.working }
		viewModel.finishImport("correct horse".toCharArray())
		await { viewModel.importPending == null && !viewModel.working }
		assertEquals(setOf("Mail", "Bank"), store.load().map { it.title }.toSet())
		assertEquals(1, exports)
	}
	
	@Test
	fun `leaves a vault alone that it cannot open`() {
		store.save(listOf(mail))
		val bytes = folder.root.listFiles()!!.single().readBytes()
		store = VaultStore(folder.root, FakeKeys())
		start()
		rule.onNodeWithText("Couldn’t open your vault").assertIsDisplayed()
		viewModel.delete(mail.id)
		assertTrue(folder.root.listFiles()!!.single().readBytes().contentEquals(bytes))
	}
}
