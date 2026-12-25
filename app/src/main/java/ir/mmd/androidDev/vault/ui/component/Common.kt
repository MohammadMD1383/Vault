@file:OptIn(ExperimentalSharedTransitionApi::class)

package ir.mmd.androidDev.vault.ui.component

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecureTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ir.mmd.androidDev.vault.R
import ir.mmd.androidDev.vault.data.Backup

val LocalSharedTransition = compositionLocalOf<SharedTransitionScope?> { null }
val LocalPageVisibility = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Lets something that is on two pages, like an item's title, fly from one to the other. */
@Composable
fun Modifier.flyingBetweenPages(key: String): Modifier {
	val visibility = LocalPageVisibility.current ?: return this
	return with(LocalSharedTransition.current ?: return this) {
		val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Rect>()
		sharedBounds(rememberSharedContentState(key), visibility, boundsTransform = { _, _ -> spec })
	}
}

/** Pages stay readable on tablets and unfolded phones. */
val PageMaxWidth = 720.dp

/** The app bar sets the size, which shrinks while scrolling. */
@Composable
fun PageTitle(text: String) = MaterialTheme.typography.displaySmallEmphasized.let {
	Text(text, fontFamily = it.fontFamily, fontWeight = it.fontWeight)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Tip(text: String, content: @Composable () -> Unit) = TooltipBox(
	positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
	tooltip = { PlainTooltip { Text(text) } },
	state = rememberTooltipState(),
	content = content
)

@Composable
fun TonalIconButton(icon: ImageVector, description: String, modifier: Modifier = Modifier, onClick: () -> Unit) = Tip(description) {
	FilledTonalIconButton(onClick, IconButtonDefaults.shapes(), modifier) { Icon(icon, description) }
}

@Composable
fun BackButton(onClick: () -> Unit) =
	TonalIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.text_back), Modifier.padding(horizontal = 8.dp), onClick)

@Composable
fun softTextFieldColors(): TextFieldColors = MaterialTheme.colorScheme.run {
	TextFieldDefaults.colors(
		focusedContainerColor = surfaceContainerLowest,
		unfocusedContainerColor = surfaceBright,
		errorContainerColor = errorContainer,
		errorTextColor = onErrorContainer,
		errorLabelColor = onErrorContainer,
		focusedIndicatorColor = Color.Transparent,
		unfocusedIndicatorColor = Color.Transparent,
		disabledIndicatorColor = Color.Transparent,
		errorIndicatorColor = Color.Transparent
	)
}

@Composable
fun ConfirmDialog(
	icon: ImageVector,
	title: String,
	text: String,
	confirmLabel: String,
	onConfirm: () -> Unit,
	onDismissRequest: () -> Unit,
	dismissLabel: String = stringResource(R.string.text_cancel),
	destructive: Boolean = true
) = AlertDialog(
	onDismissRequest = onDismissRequest,
	icon = { Icon(icon, null) },
	title = { Text(title, style = MaterialTheme.typography.headlineSmallEmphasized) },
	text = { Text(text) },
	confirmButton = {
		Button(
			onClick = onConfirm,
			shapes = ButtonDefaults.shapes(),
			colors = if (destructive) MaterialTheme.colorScheme.run {
				ButtonDefaults.buttonColors(containerColor = error, contentColor = onError)
			} else ButtonDefaults.buttonColors()
		) { Text(confirmLabel) }
	},
	dismissButton = {
		TextButton(onDismissRequest, ButtonDefaults.shapes()) { Text(dismissLabel) }
	}
)

/** Asks for a password, twice if [isNew] so that a typo can't lock the user out. */
@Composable
fun PasswordDialog(
	title: String,
	text: String,
	isNew: Boolean,
	onConfirm: (CharArray) -> Unit,
	onDismissRequest: () -> Unit,
	wrongPassword: Boolean = false,
	working: Boolean = false
) {
	val password = rememberTextFieldStateUnsaved()
	val repeated = rememberTextFieldStateUnsaved()
	val longEnough = password.text.length >= Backup.MIN_PASSWORD_LENGTH
	val matches = password.text.contentEquals(repeated.text)
	
	AlertDialog(
		onDismissRequest = onDismissRequest,
		title = { Text(title, style = MaterialTheme.typography.headlineSmallEmphasized) },
		text = {
			Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
				Text(text)
				PasswordField(
					password,
					stringResource(R.string.text_password),
					error = when {
						!isNew && wrongPassword -> stringResource(R.string.error_wrong_password)
						isNew && password.text.isNotEmpty() && !longEnough ->
							stringResource(R.string.error_short_password, Backup.MIN_PASSWORD_LENGTH)
						
						else -> null
					}
				)
				if (isNew) PasswordField(
					repeated,
					stringResource(R.string.text_repeat_password),
					error = if (repeated.text.isNotEmpty() && !matches) stringResource(R.string.error_passwords_differ) else null
				)
				if (working) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
			}
		},
		confirmButton = {
			Button(
				onClick = { onConfirm(password.toCharArray()) },
				shapes = ButtonDefaults.shapes(),
				enabled = !working && if (isNew) longEnough && matches else password.text.isNotEmpty()
			) { Text(stringResource(if (isNew) R.string.text_continue else R.string.text_open)) }
		},
		dismissButton = {
			TextButton(onDismissRequest, ButtonDefaults.shapes()) { Text(stringResource(R.string.text_cancel)) }
		}
	)
}

/** Unlike `rememberTextFieldState`, this never puts the text in the saved instance state, which leaves the app. */
@Composable
fun rememberTextFieldStateUnsaved() = remember { TextFieldState() }

fun TextFieldState.toCharArray() = CharArray(text.length) { text[it] }

@Composable
fun PasswordField(
	state: TextFieldState,
	label: String,
	error: String?,
	modifier: Modifier = Modifier,
	onDone: (() -> Unit)? = null
) = SecureTextField(
	state = state,
	label = { Text(label) },
	isError = error != null,
	supportingText = error?.let { { Text(it) } },
	shape = MaterialTheme.shapes.large,
	colors = softTextFieldColors(),
	keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = if (onDone == null) ImeAction.Default else ImeAction.Done),
	onKeyboardAction = onDone?.let { { _ -> it() } },
	modifier = modifier.fillMaxWidth()
)
