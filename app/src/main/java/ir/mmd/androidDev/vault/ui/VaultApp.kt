@file:OptIn(ExperimentalSharedTransitionApi::class)

package ir.mmd.androidDev.vault.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import ir.mmd.androidDev.vault.R
import ir.mmd.androidDev.vault.VaultViewModel
import ir.mmd.androidDev.vault.model.AppSettings
import ir.mmd.androidDev.vault.ui.component.ConfirmDialog
import ir.mmd.androidDev.vault.ui.component.LocalPageVisibility
import ir.mmd.androidDev.vault.ui.component.LocalSharedTransition
import ir.mmd.androidDev.vault.ui.component.PasswordDialog
import ir.mmd.androidDev.vault.ui.page.EditorPage
import ir.mmd.androidDev.vault.ui.page.HomePage
import ir.mmd.androidDev.vault.ui.page.ItemPage
import ir.mmd.androidDev.vault.ui.page.LockPage
import ir.mmd.androidDev.vault.ui.page.SettingsPage
import kotlinx.coroutines.launch

/** What only the activity can do. */
interface VaultActions {
	fun authenticate()
	val canUseFingerprint: Boolean
	fun addFingerprint()
	fun export()
	fun import()
}

@Composable
fun VaultApp(viewModel: VaultViewModel, actions: VaultActions) {
	val navController = rememberNavController()
	val pages = rememberSaveableStateHolder()
	val snackbar = remember { SnackbarHostState() }
	val resources = LocalResources.current
	val motion = MaterialTheme.motionScheme
	
	LaunchedEffect(Unit) {
		viewModel.messages.collect { message ->
			val result = snackbar.showSnackbar(
				message = if (message.argument == null) resources.getString(message.text) else resources.getString(message.text, message.argument),
				actionLabel = message.undo?.let { resources.getString(R.string.text_undo) },
				duration = if (message.undo == null) SnackbarDuration.Short else SnackbarDuration.Long
			)
			if (result == SnackbarResult.ActionPerformed) message.undo?.invoke()
		}
	}
	
	Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
		// While the vault is locked nothing of it is composed, so nothing can show through or be read aloud.
		AnimatedContent(
			targetState = viewModel.locked,
			label = "lock",
			transitionSpec = {
				if (targetState) fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec())
				else (fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.slowSpatialSpec(), 0.88f)) togetherWith
					(fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.defaultSpatialSpec(), 1.25f))
			}
		) { locked ->
			if (locked) LockPage(viewModel, actions)
			else pages.SaveableStateProvider("pages") {
				Pages(viewModel, actions, navController)
			}
		}
		
		if (!viewModel.locked) {
			val lifecycle = LocalLifecycleOwner.current.lifecycle
			LaunchedEffect(lifecycle) {
				// The file picker and the fingerprint prompt can't be opened from the background.
				lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
					launch { viewModel.exportReady.collect { actions.export() } }
					launch { viewModel.passwordSet.collect { if (actions.canUseFingerprint) actions.addFingerprint() } }
				}
			}
			
			Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
				SnackbarHost(snackbar, Modifier.navigationBarsPadding().imePadding().padding(bottom = 88.dp))
			}
			
			if (viewModel.importPending != null) PasswordDialog(
				title = stringResource(R.string.backup_password_title),
				text = stringResource(R.string.backup_password_text),
				isNew = false,
				wrongPassword = viewModel.importPasswordWrong,
				working = viewModel.working,
				onConfirm = viewModel::finishImport,
				onDismissRequest = viewModel::cancelImport
			)
			
			if (viewModel.choosingPassword) PasswordDialog(
				title = stringResource(R.string.backup_new_password_title),
				text = stringResource(R.string.vault_password_text),
				isNew = true,
				working = viewModel.working,
				onConfirm = viewModel::setPassword,
				onDismissRequest = { if (!viewModel.working) viewModel.choosingPassword = false }
			)
			else if (
				AppSettings.authenticationEnabled && !viewModel.hasPassword && !AppSettings.passwordOffered &&
				viewModel.loadState == VaultViewModel.LoadState.Ready
			) ConfirmDialog(
				icon = Icons.Rounded.Password,
				title = stringResource(R.string.offer_password_title),
				text = stringResource(R.string.offer_password_text),
				confirmLabel = stringResource(R.string.text_choose_password),
				dismissLabel = stringResource(R.string.text_not_now),
				onConfirm = {
					AppSettings.passwordOffered = true
					viewModel.choosingPassword = true
				},
				onDismissRequest = { AppSettings.passwordOffered = true },
				destructive = false
			)
		}
	}
}

@Composable
private fun Pages(viewModel: VaultViewModel, actions: VaultActions, navController: NavHostController) {
	val motion = MaterialTheme.motionScheme
	val slide = motion.defaultSpatialSpec<IntOffset>()
	val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
	
	fun back() {
		// Ignores taps on a page that is already on its way out, which would close the page below too.
		if (navController.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) navController.popBackStack()
	}
	
	fun open(route: String) = navController.navigate(route) { launchSingleTop = true }
	
	SharedTransitionLayout {
		CompositionLocalProvider(LocalSharedTransition provides this) {
			NavHost(
				navController = navController,
				startDestination = "home",
				enterTransition = { fadeIn(motion.defaultEffectsSpec()) + slideInHorizontally(slide) { direction * it / 4 } },
				exitTransition = { fadeOut(motion.fastEffectsSpec()) + slideOutHorizontally(slide) { -direction * it / 8 } },
				popEnterTransition = { fadeIn(motion.defaultEffectsSpec()) + slideInHorizontally(slide) { -direction * it / 8 } },
				popExitTransition = { fadeOut(motion.fastEffectsSpec()) + slideOutHorizontally(slide) { direction * it / 4 } }
			) {
				page(
					"home",
					// The item's badge and title fly on their own, so the rest of the page only fades.
					exitTransition = { if (targetState.destination.route == "item/{id}") fadeOut(motion.fastEffectsSpec()) else null },
					popEnterTransition = { if (initialState.destination.route == "item/{id}") fadeIn(motion.defaultEffectsSpec()) else null }
				) {
					HomePage(
						viewModel = viewModel,
						onOpen = { open("item/$it") },
						onAdd = {
							viewModel.startDraft(it)
							open("editor")
						},
						onEdit = {
							viewModel.startDraft(it)
							open("editor")
						},
						onOpenSettings = { open("settings") }
					)
				}
				
				page(
					"item/{id}",
					enterTransition = { if (initialState.destination.route == "home") fadeIn(motion.defaultEffectsSpec()) else null },
					popExitTransition = { if (targetState.destination.route == "home") fadeOut(motion.fastEffectsSpec()) else null }
				) { id ->
					ItemPage(
						viewModel = viewModel,
						id = id,
						onEdit = {
							viewModel.startDraft(it)
							open("editor")
						},
						onBack = ::back
					)
				}
				
				page(
					"editor",
					enterTransition = { fadeIn(motion.defaultEffectsSpec()) + slideInVertically(slide) { it / 3 } },
					popExitTransition = { fadeOut(motion.fastEffectsSpec()) + slideOutVertically(slide) { it / 3 } }
				) {
					EditorPage(viewModel, onBack = ::back)
				}
				
				page("settings") {
					SettingsPage(viewModel, actions, onBack = ::back)
				}
			}
		}
	}
}

private typealias TransitionFor<T> = AnimatedContentTransitionScope<NavBackStackEntry>.() -> T

private fun NavGraphBuilder.page(
	route: String,
	enterTransition: TransitionFor<EnterTransition?>? = null,
	exitTransition: TransitionFor<ExitTransition?>? = null,
	popEnterTransition: TransitionFor<EnterTransition?>? = enterTransition,
	popExitTransition: TransitionFor<ExitTransition?>? = exitTransition,
	content: @Composable AnimatedVisibilityScope.(id: String?) -> Unit
) = composable(
	route = route,
	enterTransition = enterTransition,
	exitTransition = exitTransition,
	popEnterTransition = popEnterTransition,
	popExitTransition = popExitTransition
) { entry ->
	CompositionLocalProvider(LocalPageVisibility provides this) {
		content(entry.arguments?.getString("id"))
	}
}
