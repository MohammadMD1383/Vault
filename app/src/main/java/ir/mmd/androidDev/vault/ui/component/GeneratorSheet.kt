@file:OptIn(ExperimentalMaterial3Api::class)

package ir.mmd.androidDev.vault.ui.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import ir.mmd.androidDev.vault.R
import ir.mmd.androidDev.vault.data.Passwords
import ir.mmd.androidDev.vault.data.Passwords.CharacterSet
import ir.mmd.androidDev.vault.data.Passwords.Strength
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun GeneratorSheet(onUse: (String) -> Unit, onDismissRequest: () -> Unit) {
	val sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
	val scope = rememberCoroutineScope()
	val haptics = LocalHapticFeedback.current
	val motion = MaterialTheme.motionScheme
	
	var length by remember { mutableIntStateOf(20) }
	var sets by remember { mutableStateOf(CharacterSet.entries.toSet()) }
	var password by remember { mutableStateOf(Passwords.generate(length, sets)) }
	val slider = rememberSliderState(length.toFloat(), trackRange = Passwords.LENGTHS.first.toFloat()..Passwords.LENGTHS.last.toFloat())
	val spin = remember { Animatable(0f) }
	
	fun regenerate() {
		password = Passwords.generate(length, sets)
	}
	
	ModalBottomSheet(onDismissRequest, sheetState = sheetState) {
		Column(
			horizontalAlignment = Alignment.CenterHorizontally,
			verticalArrangement = Arrangement.spacedBy(16.dp),
			modifier = Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
		) {
			Text(stringResource(R.string.generator_title), style = MaterialTheme.typography.headlineSmallEmphasized)
			
			Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
				AnimatedContent(
					password,
					label = "password",
					contentAlignment = Alignment.Center,
					transitionSpec = {
						(fadeIn(motion.fastEffectsSpec()) + slideInVertically(motion.fastSpatialSpec()) { it / 3 }) togetherWith
							(fadeOut(motion.fastEffectsSpec()) + slideOutVertically(motion.fastSpatialSpec()) { -it / 3 })
					}
				) {
					Text(
						it,
						style = MaterialTheme.typography.titleLargeEmphasized.copy(textDirection = TextDirection.Ltr),
						textAlign = TextAlign.Center,
						modifier = Modifier.fillMaxWidth().heightIn(min = 104.dp).wrapContentHeight().padding(24.dp)
					)
				}
			}
			StrengthMeter(password)
			
			Column(Modifier.fillMaxWidth()) {
				val label = stringResource(R.string.generator_length, length)
				Text(label, style = MaterialTheme.typography.titleMedium)
				Slider(
					state = slider,
					onValueChange = {
						slider.value = it
						if (it.roundToInt() == length) return@Slider
						length = it.roundToInt()
						haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
						regenerate()
					},
					modifier = Modifier.semantics { contentDescription = label }
				)
			}
			
			Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
				CharacterSet.entries.forEachIndexed { index, set ->
					ToggleButton(
						checked = set in sets,
						onCheckedChange = {
							val changed = if (it) sets + set else sets - set
							// There has to be something left to pick from.
							if (changed.isNotEmpty()) {
								sets = changed
								haptics.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
								regenerate()
							}
						},
						shapes = when (index) {
							0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
							CharacterSet.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
							else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
						},
						modifier = Modifier.weight(1f)
					) {
						val name = stringResource(
							when (set) {
								CharacterSet.Lowercase -> R.string.generator_lowercase
								CharacterSet.Uppercase -> R.string.generator_uppercase
								CharacterSet.Digits -> R.string.generator_digits
								CharacterSet.Symbols -> R.string.generator_symbols
							}
						)
						Text(
							when (set) {
								CharacterSet.Lowercase -> "abc"
								CharacterSet.Uppercase -> "ABC"
								CharacterSet.Digits -> "123"
								CharacterSet.Symbols -> "#$&"
							},
							maxLines = 1,
							modifier = Modifier.semantics { contentDescription = name }
						)
					}
				}
			}
			
			val size = ButtonDefaults.MediumContainerHeight
			Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				FilledTonalButton(
					onClick = {
						regenerate()
						haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
						scope.launch { spin.animateTo((spin.targetValue + 180f), motion.defaultSpatialSpec()) }
					},
					shapes = ButtonDefaults.shapesFor(size),
					contentPadding = ButtonDefaults.contentPaddingFor(size, hasStartIcon = true),
					modifier = Modifier.weight(1f).heightIn(min = size)
				) {
					Icon(Icons.Rounded.Refresh, null, Modifier.size(ButtonDefaults.MediumIconSize).rotate(spin.value))
					Spacer(Modifier.width(ButtonDefaults.MediumIconSpacing))
					Text(stringResource(R.string.generator_another), maxLines = 1)
				}
				Button(
					onClick = {
						onUse(password)
						haptics.performHapticFeedback(HapticFeedbackType.Confirm)
						scope.launch { sheetState.hide() }.invokeOnCompletion { onDismissRequest() }
					},
					shapes = ButtonDefaults.shapesFor(size),
					contentPadding = ButtonDefaults.contentPaddingFor(size),
					modifier = Modifier.weight(1f).heightIn(min = size)
				) {
					Text(stringResource(R.string.generator_use), maxLines = 1)
				}
			}
		}
	}
}

@Composable
fun StrengthMeter(password: String, modifier: Modifier = Modifier) {
	val strength = Passwords.strength(password)
	val motion = MaterialTheme.motionScheme
	val progress by animateFloatAsState((strength.ordinal + 1) / Strength.entries.size.toFloat(), motion.defaultSpatialSpec())
	val color by animateColorAsState(
		MaterialTheme.colorScheme.run {
			when (strength) {
				Strength.Weak -> error
				Strength.Fair -> tertiary
				Strength.Good, Strength.Strong -> primary
			}
		},
		motion.defaultEffectsSpec()
	)
	
	Row(
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(12.dp),
		modifier = modifier.fillMaxWidth()
	) {
		LinearWavyProgressIndicator({ progress.coerceIn(0f, 1f) }, Modifier.weight(1f), color = color)
		Text(
			stringResource(
				when (strength) {
					Strength.Weak -> R.string.strength_weak
					Strength.Fair -> R.string.strength_fair
					Strength.Good -> R.string.strength_good
					Strength.Strong -> R.string.strength_strong
				}
			),
			style = MaterialTheme.typography.labelLargeEmphasized,
			color = color
		)
	}
}
