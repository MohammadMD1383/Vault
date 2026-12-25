@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package ir.mmd.androidDev.vault.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Timelapse
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import ir.mmd.androidDev.vault.R
import ir.mmd.androidDev.vault.data.Category

val Category.icon: ImageVector
	get() = when (this) {
		Category.Login -> Icons.Rounded.Password
		Category.Authenticator -> Icons.Rounded.Timelapse
		Category.Card -> Icons.Rounded.CreditCard
		Category.Note -> Icons.AutoMirrored.Rounded.StickyNote2
		Category.Key -> Icons.Rounded.VpnKey
		Category.Other -> Icons.Rounded.Inventory2
	}

val Category.label: Int
	get() = when (this) {
		Category.Login -> R.string.category_login
		Category.Authenticator -> R.string.category_authenticator
		Category.Card -> R.string.category_card
		Category.Note -> R.string.category_note
		Category.Key -> R.string.category_key
		Category.Other -> R.string.category_other
	}

private val Category.polygon: RoundedPolygon
	get() = when (this) {
		Category.Login -> MaterialShapes.Cookie9Sided
		Category.Authenticator -> MaterialShapes.Cookie12Sided
		Category.Card -> MaterialShapes.Cookie4Sided
		Category.Note -> MaterialShapes.Clover4Leaf
		Category.Key -> MaterialShapes.Sunny
		Category.Other -> MaterialShapes.Pentagon
	}

private val Category.colors: Pair<Color, Color>
	@Composable get() = MaterialTheme.colorScheme.run {
		when (this@colors) {
			Category.Login -> primaryContainer to onPrimaryContainer
			Category.Authenticator -> tertiary to onTertiary
			Category.Card -> tertiaryContainer to onTertiaryContainer
			Category.Note -> secondaryContainer to onSecondaryContainer
			Category.Key -> primary to onPrimary
			Category.Other -> surfaceContainerHighest to onSurfaceVariant
		}
	}

/** Material shapes are one unit wide, so this fits them into the drawing area. */
private fun DrawScope.drawMorph(morph: Morph, progress: Float, path: Path, color: Color) {
	path.rewind()
	morph.toPath(progress, path)
	val center = path.getBounds().center
	withTransform({
		translate(size.center.x, size.center.y)
		scale(size.minDimension, size.minDimension, Offset.Zero)
		translate(-center.x, -center.y)
	}) {
		drawPath(path, color)
	}
}

/** An item's icon on a shape of its own. It springs from shape to shape when the category changes. */
@Composable
fun CategoryBadge(category: Category, size: Dp, modifier: Modifier = Modifier, spin: Boolean = false) {
	val (container, content) = category.colors
	val containerColor by animateColorAsState(container, MaterialTheme.motionScheme.defaultEffectsSpec())
	val contentColor by animateColorAsState(content, MaterialTheme.motionScheme.defaultEffectsSpec())
	
	var target by remember { mutableStateOf(category.polygon) }
	var morph by remember { mutableStateOf(Morph(target, target)) }
	val progress = remember { Animatable(1f) }
	val path = remember { Path() }
	val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
	
	LaunchedEffect(category) {
		if (target === category.polygon) return@LaunchedEffect
		morph = Morph(target, category.polygon)
		target = category.polygon
		progress.snapTo(0f)
		progress.animateTo(1f, spec)
	}
	
	val rotation = if (spin) rememberInfiniteTransition().animateFloat(
		0f, 360f, infiniteRepeatable(tween(40_000, easing = LinearEasing))
	) else null
	
	Box(
		contentAlignment = Alignment.Center,
		modifier = modifier
			.size(size)
			.drawBehind {
				withTransform({ rotate(rotation?.value ?: 0f) }) {
					drawMorph(morph, progress.value, path, containerColor)
				}
			}
	) {
		Icon(category.icon, null, Modifier.size(size * 0.46f), tint = contentColor)
	}
}

private val settle = CubicBezierEasing(0.34f, 1.35f, 0.64f, 1f)

/** A big shape that slowly turns and keeps changing. It stands still when animations are turned off. */
@Composable
fun MorphingShape(size: Dp, color: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
	val morphs = remember {
		listOf(
			MaterialShapes.Cookie9Sided,
			MaterialShapes.SoftBurst,
			MaterialShapes.Clover4Leaf,
			MaterialShapes.Sunny,
			MaterialShapes.Cookie6Sided,
			MaterialShapes.Flower
		).let { shapes -> shapes.mapIndexed { i, shape -> Morph(shape, shapes[(i + 1) % shapes.size]) } }
	}
	val path = remember { Path() }
	val transition = rememberInfiniteTransition()
	val phase by transition.animateFloat(
		0f, morphs.size.toFloat(), infiniteRepeatable(tween(morphs.size * 1800, easing = LinearEasing))
	)
	val rotation by transition.animateFloat(0f, 360f, infiniteRepeatable(tween(30_000, easing = LinearEasing)))
	
	Box(
		contentAlignment = Alignment.Center,
		modifier = modifier
			.size(size)
			.drawBehind {
				val index = phase.toInt().coerceIn(morphs.indices)
				// Rests on each shape for a while before moving on.
				val progress = settle.transform(((phase - index) * 2.5f - 1.5f).coerceIn(0f, 1f))
				withTransform({ rotate(rotation) }) {
					drawMorph(morphs[index], progress, path, color)
				}
			}
	) {
		content()
	}
}
