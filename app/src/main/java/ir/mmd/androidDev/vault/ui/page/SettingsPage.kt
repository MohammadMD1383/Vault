@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package ir.mmd.androidDev.vault.ui.page

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPasteOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ir.mmd.androidDev.vault.R
import ir.mmd.androidDev.vault.VaultViewModel
import ir.mmd.androidDev.vault.model.AppSettings
import ir.mmd.androidDev.vault.model.AppSettings.Palette
import ir.mmd.androidDev.vault.model.AppSettings.Theme
import ir.mmd.androidDev.vault.ui.VaultActions
import ir.mmd.androidDev.vault.ui.component.BackButton
import ir.mmd.androidDev.vault.ui.component.PageMaxWidth
import ir.mmd.androidDev.vault.ui.component.PageTitle
import ir.mmd.androidDev.vault.ui.component.PasswordDialog
import ir.mmd.androidDev.vault.ui.theme.colorSchemeOf
import ir.mmd.androidDev.vault.ui.theme.isVaultDark
import ir.mmd.androidDev.vault.ui.theme.supportsWallpaperColors
import ir.mmd.androidDev.vault.util.relativeTime

@Composable
fun SettingsPage(viewModel: VaultViewModel, actions: VaultActions, onBack: () -> Unit) {
	val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
	val colors = MaterialTheme.colorScheme
	var choosingPassword by remember { mutableStateOf(false) }
	val motion = MaterialTheme.motionScheme
	val ready = !viewModel.working && viewModel.loadState == VaultViewModel.LoadState.Ready
	
	Scaffold(
		containerColor = colors.surfaceContainer,
		contentWindowInsets = WindowInsets.safeDrawing,
		modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
		topBar = {
			LargeFlexibleTopAppBar(
				title = { PageTitle(stringResource(R.string.text_settings)) },
				navigationIcon = { BackButton(onBack) },
				colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surfaceContainer, scrolledContainerColor = colors.surfaceContainer),
				scrollBehavior = scrollBehavior
			)
		}
	) { padding ->
		Box(Modifier.fillMaxSize(), Alignment.TopCenter) {
			Column(
				verticalArrangement = Arrangement.spacedBy(24.dp),
				modifier = Modifier
					.widthIn(max = PageMaxWidth)
					.fillMaxSize()
					.verticalScroll(rememberScrollState())
					.padding(padding)
					.padding(16.dp)
			) {
				Section(R.string.settings_appearance) {
					ThemePicker()
					PalettePicker()
				}
				
				Section(R.string.settings_security) {
					Toggle(
						0, 8, Icons.Rounded.Lock,
						R.string.settings_enable_auth,
						when {
							viewModel.hasPassword -> R.string.settings_lock_password_text
							AppSettings.authenticationEnabled -> R.string.settings_lock_screen_text
							else -> R.string.settings_enable_auth_text
						},
						AppSettings.authenticationEnabled,
						{ if (it) viewModel.choosingPassword = true else viewModel.removeLock() },
						enabled = ready
					)
					Action(
						1, 8, Icons.Rounded.Key,
						stringResource(if (viewModel.hasPassword) R.string.text_change_password else R.string.text_choose_password),
						stringResource(R.string.settings_password_text),
						enabled = ready && AppSettings.authenticationEnabled
					) { viewModel.choosingPassword = true }
					Toggle(
						2, 8, Icons.Rounded.Fingerprint,
						R.string.settings_fingerprint, R.string.settings_fingerprint_text,
						viewModel.hasFingerprint,
						{ if (it) actions.addFingerprint() else viewModel.removeFingerprint() },
						enabled = ready && viewModel.hasPassword
					)
					Toggle(
						3, 8, Icons.Rounded.LockClock,
						R.string.settings_enable_re_auth, R.string.settings_enable_re_auth_text,
						AppSettings.lockOnLeave, { AppSettings.lockOnLeave = it },
						enabled = AppSettings.authenticationEnabled
					)
					Toggle(
						4, 8, Icons.Rounded.VisibilityOff,
						R.string.settings_hide_in_recents, R.string.settings_hide_in_recents_text,
						AppSettings.hideInRecents, { AppSettings.hideInRecents = it }
					)
					Toggle(
						5, 8, Icons.Rounded.Password,
						R.string.settings_conceal, R.string.settings_conceal_text,
						AppSettings.concealContent, { AppSettings.concealContent = it }
					)
					Toggle(
						6, 8, Icons.Rounded.ContentPasteOff,
						R.string.settings_clear_clipboard, R.string.settings_clear_clipboard_text,
						AppSettings.clearClipboard, { AppSettings.clearClipboard = it }
					)
					Toggle(
						7, 8, Icons.AutoMirrored.Rounded.ExitToApp,
						R.string.settings_close_after_copy, R.string.settings_close_after_copy_text,
						AppSettings.closeAfterCopy, { AppSettings.closeAfterCopy = it }
					)
				}
				
				Section(R.string.settings_backup) {
					Text(
						stringResource(R.string.settings_backup_text),
						style = MaterialTheme.typography.bodyMedium,
						color = colors.onSurfaceVariant,
						modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
					)
					Action(
						0, 2, Icons.Rounded.Upload,
						stringResource(R.string.text_export_data),
						if (AppSettings.lastBackupAt == 0L) stringResource(R.string.backup_never)
						else stringResource(R.string.backup_last, relativeTime(AppSettings.lastBackupAt)),
						enabled = ready && viewModel.items.isNotEmpty()
					) { choosingPassword = true }
					Action(
						1, 2, Icons.Rounded.Download,
						stringResource(R.string.text_import_data),
						stringResource(R.string.settings_import_text),
						enabled = ready,
						onClick = actions::import
					)
					AnimatedVisibility(
						viewModel.working,
						enter = fadeIn(motion.defaultEffectsSpec()) + expandVertically(motion.defaultSpatialSpec()),
						exit = fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.defaultSpatialSpec())
					) {
						LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
					}
				}
			}
		}
	}
	
	if (choosingPassword) PasswordDialog(
		title = stringResource(R.string.backup_new_password_title),
		text = stringResource(R.string.backup_new_password_text),
		isNew = true,
		onConfirm = {
			choosingPassword = false
			viewModel.prepareExport(it)
		},
		onDismissRequest = { choosingPassword = false }
	)
}

@Composable
private fun Section(title: Int, content: @Composable ColumnScope.() -> Unit) = Column(
	verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
) {
	Text(
		stringResource(title),
		style = MaterialTheme.typography.titleMediumEmphasized,
		color = MaterialTheme.colorScheme.primary,
		modifier = Modifier.padding(start = 16.dp, bottom = 8.dp).semantics { heading() }
	)
	content()
}

@Composable
private fun itemColors() = MaterialTheme.colorScheme.run {
	ListItemDefaults.segmentedColors(
		containerColor = surfaceBright,
		disabledContainerColor = surfaceBright,
		selectedContainerColor = surfaceBright,
		selectedContentColor = onSurface,
		selectedSupportingContentColor = onSurfaceVariant,
		selectedLeadingContentColor = primary
	)
}

@Composable
private fun Toggle(
	index: Int,
	count: Int,
	icon: ImageVector,
	title: Int,
	text: Int,
	checked: Boolean,
	onCheckedChange: (Boolean) -> Unit,
	enabled: Boolean = true
) {
	val haptics = LocalHapticFeedback.current
	val shapes = ListItemDefaults.segmentedShapes(index, count)
	SegmentedListItem(
		checked = checked,
		onCheckedChange = {
			haptics.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
			onCheckedChange(it)
		},
		shapes = ListItemDefaults.shapes(
			shape = shapes.shape,
			selectedShape = shapes.shape,
			pressedShape = shapes.pressedShape,
			focusedShape = shapes.focusedShape,
			hoveredShape = shapes.hoveredShape,
			draggedShape = shapes.draggedShape
		),
		enabled = enabled,
		colors = itemColors(),
		verticalAlignment = Alignment.CenterVertically,
		leadingContent = { Icon(icon, null) },
		supportingContent = { Text(stringResource(text)) },
		trailingContent = {
			Switch(
				checked = checked,
				onCheckedChange = null,
				enabled = enabled,
				thumbContent = {
					Icon(if (checked) Icons.Rounded.Check else Icons.Rounded.Close, null, Modifier.size(SwitchDefaults.IconSize))
				}
			)
		}
	) {
		Text(stringResource(title))
	}
}

@Composable
private fun Action(
	index: Int,
	count: Int,
	icon: ImageVector,
	title: String,
	text: String,
	enabled: Boolean,
	onClick: () -> Unit
) = SegmentedListItem(
	onClick = onClick,
	shapes = ListItemDefaults.segmentedShapes(index, count),
	enabled = enabled,
	colors = itemColors(),
	verticalAlignment = Alignment.CenterVertically,
	leadingContent = { Icon(icon, null) },
	supportingContent = { Text(text) }
) {
	Text(title)
}

@Composable
private fun ThemePicker() {
	val haptics = LocalHapticFeedback.current
	Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
		Theme.entries.forEachIndexed { index, theme ->
			ToggleButton(
				checked = AppSettings.theme == theme,
				onCheckedChange = {
					haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
					AppSettings.theme = theme
				},
				shapes = when (index) {
					0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
					Theme.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
					else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
				},
				colors = ToggleButtonDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceBright),
				contentPadding = PaddingValues(horizontal = 8.dp),
				modifier = Modifier.weight(1f).semantics { role = Role.RadioButton }
			) {
				Text(
					stringResource(
						when (theme) {
							Theme.SystemDefault -> R.string.theme_system
							Theme.Light -> R.string.theme_light
							Theme.Dark -> R.string.theme_dark
						}
					)
				)
			}
		}
	}
}

@Composable
private fun PalettePicker() = Row(
	horizontalArrangement = Arrangement.SpaceEvenly,
	modifier = Modifier
		.fillMaxWidth()
		.padding(top = 8.dp)
		.clip(MaterialTheme.shapes.large)
		.background(MaterialTheme.colorScheme.surfaceBright)
		.padding(8.dp)
) {
	val haptics = LocalHapticFeedback.current
	val dark = isVaultDark()
	val palettes = Palette.entries.filter { supportsWallpaperColors || it != Palette.Wallpaper }
	val active = if (AppSettings.palette in palettes) AppSettings.palette else Palette.Lagoon
	
	palettes.forEach { palette ->
		val scheme = colorSchemeOf(palette, dark)
		val selected = palette == active
		val name = stringResource(
			when (palette) {
				Palette.Wallpaper -> R.string.palette_wallpaper
				Palette.Lagoon -> R.string.palette_lagoon
				Palette.Iris -> R.string.palette_iris
				Palette.Ember -> R.string.palette_ember
			}
		)
		val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
		val rotation by animateFloatAsState(if (selected) 90f else 0f, spec)
		val scale by animateFloatAsState(if (selected) 1f else 0.8f, spec)
		
		Column(
			horizontalAlignment = Alignment.CenterHorizontally,
			verticalArrangement = Arrangement.spacedBy(4.dp),
			modifier = Modifier
				.weight(1f)
				.clip(MaterialTheme.shapes.medium)
				.selectable(selected, role = Role.RadioButton) {
					haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
					AppSettings.palette = palette
				}
				.padding(vertical = 8.dp)
		) {
			Box(contentAlignment = Alignment.Center) {
				Box(
					Modifier
						.size(56.dp)
						.scale(scale)
						.rotate(rotation)
						.clip((if (selected) MaterialShapes.Cookie9Sided else MaterialShapes.Circle).toShape())
						.background(scheme.primary)
				)
				androidx.compose.animation.AnimatedVisibility(
					selected,
					enter = scaleIn(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeIn(),
					exit = scaleOut() + fadeOut()
				) {
					Icon(Icons.Rounded.Check, null, tint = scheme.onPrimary)
				}
			}
			Text(name, style = MaterialTheme.typography.labelMedium)
		}
	}
}
