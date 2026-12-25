package ir.mmd.androidDev.vault.ui.page

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import ir.mmd.androidDev.vault.R
import ir.mmd.androidDev.vault.VaultViewModel
import ir.mmd.androidDev.vault.ui.VaultActions
import ir.mmd.androidDev.vault.ui.component.MorphingShape

@Composable
fun LockPage(viewModel: VaultViewModel, actions: VaultActions) {
	LifecycleResumeEffect(Unit) {
		if (viewModel.promptPending && !viewModel.authenticating) {
			viewModel.promptPending = false
			actions.authenticate()
		}
		onPauseOrDispose { }
	}
	
	val scale by animateFloatAsState(
		if (viewModel.authenticating) 1.12f else 1f,
		MaterialTheme.motionScheme.slowSpatialSpec()
	)
	
	Column(
		horizontalAlignment = Alignment.CenterHorizontally,
		verticalArrangement = Arrangement.Center,
		modifier = Modifier
			.fillMaxSize()
			.safeDrawingPadding()
			.verticalScroll(rememberScrollState())
			.padding(32.dp)
	) {
		MorphingShape(224.dp, MaterialTheme.colorScheme.primaryContainer, Modifier.scale(scale)) {
			Icon(Icons.Rounded.Lock, null, Modifier.size(80.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
		}
		
		Spacer(Modifier.height(48.dp))
		Text(
			stringResource(R.string.lock_title),
			style = MaterialTheme.typography.displaySmallEmphasized,
			textAlign = TextAlign.Center
		)
		Spacer(Modifier.height(8.dp))
		Text(
			stringResource(R.string.lock_text),
			style = MaterialTheme.typography.bodyLarge,
			color = MaterialTheme.colorScheme.onSurfaceVariant,
			textAlign = TextAlign.Center
		)
		Spacer(Modifier.height(40.dp))
		
		val size = ButtonDefaults.LargeContainerHeight
		Button(
			onClick = actions::authenticate,
			shapes = ButtonDefaults.shapesFor(size),
			contentPadding = ButtonDefaults.contentPaddingFor(size, hasStartIcon = true),
			enabled = !viewModel.authenticating,
			modifier = Modifier.heightIn(min = size)
		) {
			Icon(Icons.Rounded.Fingerprint, null, Modifier.size(ButtonDefaults.LargeIconSize))
			Spacer(Modifier.width(ButtonDefaults.LargeIconSpacing))
			Text(stringResource(R.string.text_unlock), style = MaterialTheme.typography.headlineSmallEmphasized)
		}
	}
}
