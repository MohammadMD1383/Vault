package ir.mmd.androidDev.vault.ui.page

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import ir.mmd.androidDev.vault.R
import ir.mmd.androidDev.vault.VaultViewModel
import ir.mmd.androidDev.vault.data.Category
import ir.mmd.androidDev.vault.data.ContentFormat
import ir.mmd.androidDev.vault.data.Totp
import ir.mmd.androidDev.vault.data.VaultItem
import ir.mmd.androidDev.vault.model.AppSettings
import ir.mmd.androidDev.vault.ui.component.BackButton
import ir.mmd.androidDev.vault.ui.component.CategoryBadge
import ir.mmd.androidDev.vault.ui.component.PageMaxWidth
import ir.mmd.androidDev.vault.ui.component.Tip
import ir.mmd.androidDev.vault.ui.component.flyingBetweenPages
import ir.mmd.androidDev.vault.ui.component.label
import ir.mmd.androidDev.vault.util.SecretClipboard
import ir.mmd.androidDev.vault.util.relativeTime
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemPage(viewModel: VaultViewModel, id: String?, onEdit: (VaultItem) -> Unit, onBack: () -> Unit) {
	// Keeps showing the item while the page closes after deleting it.
	var last by remember { mutableStateOf(viewModel.find(id)) }
	val current = viewModel.find(id)
	if (current != null && current != last) last = current
	val item = last
	
	if (item == null) {
		// The item doesn't exist anymore, or the vault is still being read after the system closed the app.
		LaunchedEffect(viewModel.loadState) {
			if (viewModel.loadState != VaultViewModel.LoadState.Loading) onBack()
		}
		return
	}
	
	val context = LocalContext.current
	val haptics = LocalHapticFeedback.current
	val colors = MaterialTheme.colorScheme
	var deleting by remember { mutableStateOf(false) }
	
	fun copy() {
		SecretClipboard.copy(context, item.contentToCopy())
		haptics.performHapticFeedback(HapticFeedbackType.Confirm)
		if (AppSettings.closeAfterCopy) onBack()
	}
	
	Scaffold(
		containerColor = colors.surfaceContainer,
		contentWindowInsets = WindowInsets.safeDrawing,
		topBar = {
			TopAppBar(
				title = {},
				navigationIcon = { BackButton(onBack) },
				actions = {
					FavoriteButton(item.favorite) {
						haptics.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
						viewModel.toggleFavorite(item.id)
					}
				},
				colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surfaceContainer)
			)
		}
	) { padding ->
		Box(Modifier.fillMaxSize(), Alignment.TopCenter) {
			Column(
				horizontalAlignment = Alignment.CenterHorizontally,
				verticalArrangement = Arrangement.spacedBy(16.dp),
				modifier = Modifier
					.widthIn(max = PageMaxWidth)
					.fillMaxSize()
					.verticalScroll(rememberScrollState())
					.padding(padding)
					.padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 112.dp)
			) {
				CategoryBadge(item.category, 128.dp, Modifier.flyingBetweenPages("badge-${item.id}"))
				Column(horizontalAlignment = Alignment.CenterHorizontally) {
					Text(
						item.title,
						style = MaterialTheme.typography.displaySmallEmphasized,
						textAlign = TextAlign.Center,
						modifier = Modifier.flyingBetweenPages("title-${item.id}").semantics { heading() }
					)
					Text(
						stringResource(item.category.label),
						style = MaterialTheme.typography.titleMedium,
						color = colors.onSurfaceVariant,
						modifier = Modifier.padding(top = 4.dp)
					)
				}
				val totp = remember(item) { if (item.category == Category.Authenticator) Totp.parse(item.content) else null }
				if (totp != null) CodeCard(totp) else ContentCard(item)
				if (item.updatedAt != 0L) Text(
					stringResource(R.string.item_updated, relativeTime(item.updatedAt)),
					style = MaterialTheme.typography.bodyMedium,
					color = colors.onSurfaceVariant
				)
			}
			
			HorizontalFloatingToolbar(
				expanded = true,
				colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
				floatingActionButton = {
					Tip(stringResource(R.string.text_copy)) {
						FloatingToolbarDefaults.VibrantFloatingActionButton(::copy) {
							Icon(Icons.Rounded.ContentCopy, stringResource(R.string.text_copy))
						}
					}
				},
				modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp)
			) {
				Tip(stringResource(R.string.text_edit)) {
					IconButton({ onEdit(item) }, IconButtonDefaults.shapes()) {
						Icon(Icons.Rounded.Edit, stringResource(R.string.text_edit))
					}
				}
				Tip(stringResource(R.string.text_delete)) {
					IconButton({ deleting = true }, IconButtonDefaults.shapes()) {
						Icon(Icons.Rounded.Delete, stringResource(R.string.text_delete))
					}
				}
			}
		}
	}
	
	if (deleting) DeleteDialog(
		item,
		onDelete = {
			viewModel.delete(item.id)
			onBack()
		},
		onDismissRequest = { deleting = false }
	)
}

@Composable
private fun FavoriteButton(favorite: Boolean, onToggle: (Boolean) -> Unit) {
	val scale by animateFloatAsState(if (favorite) 1.15f else 1f, MaterialTheme.motionScheme.fastSpatialSpec())
	val description = stringResource(R.string.text_favorite)
	Tip(description) {
		FilledTonalIconToggleButton(
			checked = favorite,
			onCheckedChange = onToggle,
			shapes = IconButtonDefaults.toggleableShapes(),
			modifier = Modifier.padding(horizontal = 8.dp)
		) {
			Icon(if (favorite) Icons.Rounded.Star else Icons.Rounded.StarOutline, description, Modifier.scale(scale))
		}
	}
}

@Composable
private fun CodeCard(totp: Totp) {
	val motion = MaterialTheme.motionScheme
	val code by produceState(totp.code(), totp) {
		while (true) {
			value = totp.code()
			delay(1000 - System.currentTimeMillis() % 1000)
		}
	}
	// Redraws the ring on every frame. The time itself comes from the clock.
	val frame by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1000, easing = LinearEasing)))
	
	Surface(
		shape = MaterialTheme.shapes.extraLargeIncreased,
		color = MaterialTheme.colorScheme.surfaceBright,
		modifier = Modifier.fillMaxWidth()
	) {
		Row(
			horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
			verticalAlignment = Alignment.CenterVertically,
			modifier = Modifier.padding(24.dp)
		) {
			AnimatedContent(
				code,
				label = "code",
				transitionSpec = {
					(fadeIn(motion.defaultEffectsSpec()) + slideInVertically(motion.defaultSpatialSpec()) { it / 2 }) togetherWith
						(fadeOut(motion.fastEffectsSpec()) + slideOutVertically(motion.defaultSpatialSpec()) { -it / 2 })
				}
			) {
				Text(
					it.chunked((it.length + 1) / 2).joinToString(" "),
					style = MaterialTheme.typography.displayMediumEmphasized.copy(
						fontFeatureSettings = "tnum",
						textDirection = TextDirection.Ltr
					)
				)
			}
			CircularWavyProgressIndicator({
				frame
				totp.remaining()
			})
		}
	}
}

@Composable
private fun ContentCard(item: VaultItem) {
	var revealed by remember { mutableStateOf(!AppSettings.concealContent || item.category == Category.Note) }
	val motion = MaterialTheme.motionScheme
	val haptics = LocalHapticFeedback.current
	val container by animateColorAsState(
		if (revealed) MaterialTheme.colorScheme.surfaceBright else MaterialTheme.colorScheme.secondaryContainer,
		motion.defaultEffectsSpec()
	)
	val hiddenDescription = stringResource(R.string.content_hidden)
	
	Surface(
		onClick = {
			haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
			revealed = !revealed
		},
		shape = MaterialTheme.shapes.extraLargeIncreased,
		color = container,
		modifier = Modifier.fillMaxWidth()
	) {
		Column(
			horizontalAlignment = Alignment.CenterHorizontally,
			verticalArrangement = Arrangement.spacedBy(16.dp),
			modifier = Modifier.padding(24.dp)
		) {
			AnimatedContent(
				targetState = revealed,
				label = "content",
				contentAlignment = Alignment.Center,
				transitionSpec = {
					(fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), 0.85f)) togetherWith
						fadeOut(motion.fastEffectsSpec()) using SizeTransform(clip = false) { _, _ -> motion.defaultSpatialSpec() }
				}
			) { visible ->
				// A fixed number of dots, so that they don't give the length away.
				if (visible) Text(
					ContentFormat.apply(item.format, item.content),
					style = when {
						item.content.length > 48 || '\n' in item.content -> MaterialTheme.typography.bodyLarge
						else -> MaterialTheme.typography.headlineSmall
					}.copy(textDirection = TextDirection.Content),
					textAlign = if (item.category == Category.Note) TextAlign.Start else TextAlign.Center,
					modifier = Modifier.fillMaxWidth()
				) else Text(
					"••••••••••",
					style = MaterialTheme.typography.headlineSmall,
					textAlign = TextAlign.Center,
					modifier = Modifier.fillMaxWidth().semantics { contentDescription = hiddenDescription }
				)
			}
			
			Row(
				horizontalArrangement = Arrangement.spacedBy(8.dp),
				verticalAlignment = Alignment.CenterVertically
			) {
				Icon(if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null)
				Text(
					stringResource(if (revealed) R.string.text_hide else R.string.text_reveal),
					style = MaterialTheme.typography.labelLargeEmphasized
				)
			}
		}
	}
}
