package ir.mmd.androidDev.vault.ui.page

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import ir.mmd.androidDev.vault.R
import ir.mmd.androidDev.vault.VaultViewModel
import ir.mmd.androidDev.vault.data.Category
import ir.mmd.androidDev.vault.data.ContentFormat
import ir.mmd.androidDev.vault.data.Totp
import ir.mmd.androidDev.vault.hasFormat
import ir.mmd.androidDev.vault.ui.component.CategoryBadge
import ir.mmd.androidDev.vault.ui.component.ConfirmDialog
import ir.mmd.androidDev.vault.ui.component.GeneratorSheet
import ir.mmd.androidDev.vault.ui.component.PageMaxWidth
import ir.mmd.androidDev.vault.ui.component.StrengthMeter
import ir.mmd.androidDev.vault.ui.component.Tip
import ir.mmd.androidDev.vault.ui.component.TonalIconButton
import ir.mmd.androidDev.vault.ui.component.icon
import ir.mmd.androidDev.vault.ui.component.label
import ir.mmd.androidDev.vault.ui.component.softTextFieldColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorPage(viewModel: VaultViewModel, onBack: () -> Unit) {
	// Keeps showing the draft while the page closes after saving it.
	val draft = remember { viewModel.draft }
	if (draft == null) {
		// The system closed the app in the meantime, and drafts aren't written anywhere.
		LaunchedEffect(Unit) { onBack() }
		return
	}
	
	val haptics = LocalHapticFeedback.current
	val colors = MaterialTheme.colorScheme
	val motion = MaterialTheme.motionScheme
	var submitted by rememberSaveable { mutableStateOf(false) }
	var discarding by remember { mutableStateOf(false) }
	val titleMissing = draft.title.text.isBlank()
	val contentMissing = draft.content.text.isEmpty()
	val category = draft.category
	val contentError = when {
		contentMissing -> stringResource(R.string.error_content_cannot_be_empty)
		category == Category.Authenticator && Totp.parse(draft.content.text.toString()) == null -> stringResource(R.string.error_setup_key)
		draft.activeFormat.isNotEmpty() && ContentFormat.isValid(draft.activeFormat) &&
			!ContentFormat.matches(draft.activeFormat, draft.content.text.toString()) -> stringResource(R.string.error_does_not_fit)
		
		else -> null
	}
	val formatInvalid = !ContentFormat.isValid(draft.activeFormat)
	var generating by remember { mutableStateOf(false) }
	val titleFocus = remember { FocusRequester() }
	
	fun close() {
		viewModel.discardDraft()
		onBack()
	}
	
	fun save() {
		submitted = true
		if (titleMissing || contentError != null || formatInvalid) {
			haptics.performHapticFeedback(HapticFeedbackType.Reject)
			return
		}
		haptics.performHapticFeedback(HapticFeedbackType.Confirm)
		viewModel.saveDraft()
		onBack()
	}
	
	LaunchedEffect(Unit) {
		if (draft.original == null && titleMissing) titleFocus.requestFocus()
	}
	
	BackHandler { if (draft.hasChanges) discarding = true else close() }
	
	Scaffold(
		containerColor = colors.surfaceContainer,
		contentWindowInsets = WindowInsets.safeDrawing,
		topBar = {
			TopAppBar(
				title = {
					Text(
						stringResource(if (draft.original == null) R.string.text_new_item else R.string.text_edit_item),
						style = MaterialTheme.typography.headlineSmallEmphasized
					)
				},
				navigationIcon = {
					TonalIconButton(Icons.Rounded.Close, stringResource(R.string.text_close), Modifier.padding(horizontal = 8.dp)) {
						if (draft.hasChanges) discarding = true else close()
					}
				},
				colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surfaceContainer)
			)
		}
	) { padding ->
		Box(Modifier.fillMaxSize().padding(padding), Alignment.TopCenter) {
			Column(Modifier.widthIn(max = PageMaxWidth).fillMaxSize()) {
				Column(
					verticalArrangement = Arrangement.spacedBy(12.dp),
					horizontalAlignment = Alignment.CenterHorizontally,
					modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp)
				) {
					CategoryBadge(draft.category, 96.dp)
					CategoryPicker(draft.category) { draft.category = it }
					
					TextField(
						state = draft.title,
						label = { Text(stringResource(R.string.text_key)) },
						isError = submitted && titleMissing,
						supportingText = if (submitted && titleMissing) {
							{ Text(stringResource(R.string.error_key_cannot_be_empty)) }
						} else null,
						lineLimits = TextFieldLineLimits.SingleLine,
						keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
						shape = MaterialTheme.shapes.largeIncreased,
						colors = softTextFieldColors(),
						modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(titleFocus)
					)
					
					TextField(
						state = draft.content,
						label = {
							Text(
								stringResource(
									when (category) {
										Category.Login -> R.string.text_password
										Category.Authenticator -> R.string.text_setup_key
										else -> R.string.text_content
									}
								)
							)
						},
						isError = submitted && contentError != null,
						supportingText = when {
							submitted && contentError != null -> {
								{ Text(contentError) }
							}
							
							category == Category.Authenticator -> {
								{ Text(stringResource(R.string.setup_key_help)) }
							}
							
							else -> null
						},
						trailingIcon = if (category == Category.Login) {
							{
								Tip(stringResource(R.string.generator_title)) {
									IconButton({ generating = true }, IconButtonDefaults.shapes()) {
										Icon(Icons.Rounded.AutoAwesome, stringResource(R.string.generator_title))
									}
								}
							}
						} else null,
						textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
						// Keyboards should neither correct passwords nor remember them.
						keyboardOptions = if (category == Category.Note) KeyboardOptions(KeyboardCapitalization.Sentences)
						else KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
						lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = if (category == Category.Note) 5 else 1),
						shape = MaterialTheme.shapes.largeIncreased,
						colors = softTextFieldColors(),
						modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
					)
					
					AnimatedVisibility(
						category == Category.Login && !contentMissing,
						enter = fadeIn(motion.defaultEffectsSpec()) + expandVertically(motion.defaultSpatialSpec()),
						exit = fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.defaultSpatialSpec())
					) {
						StrengthMeter(draft.content.text.toString(), Modifier.padding(horizontal = 32.dp, vertical = 4.dp))
					}
					
					AnimatedVisibility(
						category.hasFormat,
						enter = fadeIn(motion.defaultEffectsSpec()) + expandVertically(motion.defaultSpatialSpec()),
						exit = fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.defaultSpatialSpec())
					) {
						TextField(
							state = draft.format,
							label = { Text(stringResource(R.string.text_format)) },
							placeholder = { Text("####-####-####-####") },
							isError = submitted && formatInvalid,
							supportingText = {
								Text(
									if (submitted && formatInvalid) stringResource(R.string.error_format)
									else stringResource(R.string.format_help)
								)
							},
							textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr),
							keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
							lineLimits = TextFieldLineLimits.SingleLine,
							shape = MaterialTheme.shapes.largeIncreased,
							colors = softTextFieldColors(),
							modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
						)
					}
				}
				
				val size = ButtonDefaults.MediumContainerHeight
				Button(
					onClick = ::save,
					shapes = ButtonDefaults.shapesFor(size),
					contentPadding = ButtonDefaults.contentPaddingFor(size, hasStartIcon = true),
					modifier = Modifier.fillMaxWidth().padding(16.dp).heightIn(min = size)
				) {
					Icon(Icons.Rounded.Check, null, Modifier.size(ButtonDefaults.MediumIconSize))
					Spacer(Modifier.width(ButtonDefaults.MediumIconSpacing))
					Text(stringResource(R.string.text_save), style = MaterialTheme.typography.titleMediumEmphasized)
				}
			}
		}
	}
	
	if (generating) GeneratorSheet(
		onUse = { draft.content.setTextAndPlaceCursorAtEnd(it) },
		onDismissRequest = { generating = false }
	)
	
	if (discarding) ConfirmDialog(
		icon = Icons.Rounded.EditOff,
		title = stringResource(R.string.discard_title),
		text = stringResource(R.string.discard_text),
		confirmLabel = stringResource(R.string.text_discard),
		onConfirm = {
			discarding = false
			close()
		},
		onDismissRequest = { discarding = false }
	)
}

@Composable
private fun CategoryPicker(selected: Category, onSelect: (Category) -> Unit) {
	val haptics = LocalHapticFeedback.current
	val categories = Category.entries
	val state = rememberLazyListState(selected.ordinal.coerceAtMost(categories.lastIndex - 1))
	
	LazyRow(
		state = state,
		horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
		contentPadding = PaddingValues(horizontal = 16.dp),
		modifier = Modifier.fillMaxWidth()
	) {
		itemsIndexed(categories) { index, category ->
			ToggleButton(
				checked = category == selected,
				onCheckedChange = {
					haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
					onSelect(category)
				},
				icon = { Icon(category.icon, null, Modifier.size(ToggleButtonDefaults.IconSize)) },
				shapes = when (index) {
					0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
					categories.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
					else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
				},
				colors = ToggleButtonDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceBright),
				modifier = Modifier.semantics { role = Role.RadioButton }
			) {
				Text(stringResource(category.label))
			}
		}
	}
}
