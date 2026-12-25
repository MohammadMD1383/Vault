package ir.mmd.androidDev.vault.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import ir.mmd.androidDev.vault.R

/** Text in scripts that the font doesn't cover, such as Persian, falls back to the system font. */
@OptIn(ExperimentalTextApi::class)
private fun googleSansFlex(roundness: Float) = FontFamily(
	listOf(400, 500, 600, 700, 800).map {
		Font(
			resId = R.font.google_sans_flex,
			weight = FontWeight(it),
			variationSettings = FontVariation.Settings(
				FontVariation.weight(it),
				FontVariation.Setting("ROND", roundness)
			)
		)
	}
)

private val plain = googleSansFlex(roundness = 0f)
private val rounded = googleSansFlex(roundness = 100f)

private fun TextStyle.hero() = copy(fontFamily = rounded, fontWeight = FontWeight.ExtraBold)

val Typography = Typography(fontFamily = plain).run {
	copy(
		displayLargeEmphasized = displayLargeEmphasized.hero(),
		displayMediumEmphasized = displayMediumEmphasized.hero(),
		displaySmallEmphasized = displaySmallEmphasized.hero(),
		headlineLargeEmphasized = headlineLargeEmphasized.hero(),
		headlineMediumEmphasized = headlineMediumEmphasized.hero(),
		headlineSmallEmphasized = headlineSmallEmphasized.hero()
	)
}
