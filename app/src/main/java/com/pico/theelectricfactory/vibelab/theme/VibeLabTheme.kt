package com.pico.theelectricfactory.vibelab.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Typography
import com.pico.theelectricfactory.vibelab.R

private val OnestFontFamily =
    FontFamily(
        weightVariant(R.font.onest, FontWeight.Thin, 100),
        weightVariant(R.font.onest, FontWeight.ExtraLight, 200),
        weightVariant(R.font.onest, FontWeight.Light, 300),
        weightVariant(R.font.onest, FontWeight.Normal, 400),
        weightVariant(R.font.onest, FontWeight.Medium, 500),
        weightVariant(R.font.onest, FontWeight.SemiBold, 600),
        weightVariant(R.font.onest, FontWeight.Bold, 700),
        weightVariant(R.font.onest, FontWeight.ExtraBold, 800),
        weightVariant(R.font.onest, FontWeight.Black, 900),
    )

/**
 * Noto Sans SC, cut down to the characters the Chinese strings use (a new character needs the font
 * subset again, or it is drawn in the system font). Its weight axis runs from Regular
 * to Black, so lighter weights are drawn as Regular.
 */
private val ChineseFontFamily =
    FontFamily(
        weightVariant(R.font.noto_sans_sc_subset, FontWeight.Normal, 400),
        weightVariant(R.font.noto_sans_sc_subset, FontWeight.Medium, 500),
        weightVariant(R.font.noto_sans_sc_subset, FontWeight.SemiBold, 600),
        weightVariant(R.font.noto_sans_sc_subset, FontWeight.Bold, 700),
        weightVariant(R.font.noto_sans_sc_subset, FontWeight.ExtraBold, 800),
        weightVariant(R.font.noto_sans_sc_subset, FontWeight.Black, 900),
    )

@OptIn(ExperimentalTextApi::class)
private fun weightVariant(resId: Int, weight: FontWeight, wght: Int): Font =
    Font(
        resId = resId,
        weight = weight,
        variationSettings = FontVariation.Settings(FontVariation.weight(wght)),
    )

/** Whether [this] holds Chinese characters (or Chinese punctuation), which Onest does not have. */
fun String.hasChinese(): Boolean =
    any { it in '　'..'〿' || it in '㐀'..'鿿' || it in '＀'..'￯' }

/**
 * The style to draw [text] with: Chinese text in the Chinese font, the rest in the theme's. Decided per
 * text, so a bare number keeps Onest's figures in either language.
 */
fun TextStyle.forText(text: String): TextStyle =
    if (text.hasChinese()) copy(fontFamily = ChineseFontFamily) else this

@Composable
fun VibeLabTheme(content: @Composable () -> Unit) {
    PicoTheme(
        colorScheme =
            PicoTheme.colorScheme.copy(
                labelPrimary = PicoTheme.colorScheme.labelPrimaryLight,
                labelSecondary = PicoTheme.colorScheme.labelPrimaryLight.copy(alpha = 0.80f),
            ),
        typography = PicoTheme.typography.withFontFamily(OnestFontFamily),
        content = content,
    )
}

private fun Typography.withFontFamily(fontFamily: FontFamily): Typography =
    copy(
        bodyLarge = bodyLarge.copy(fontFamily = fontFamily),
        bodyLargeMultiline = bodyLargeMultiline.copy(fontFamily = fontFamily),
        bodyMedium = bodyMedium.copy(fontFamily = fontFamily),
        bodyMediumMultiline = bodyMediumMultiline.copy(fontFamily = fontFamily),
        bodySmall = bodySmall.copy(fontFamily = fontFamily),
        bodyTiny = bodyTiny.copy(fontFamily = fontFamily),
        displayLarge = displayLarge.copy(fontFamily = fontFamily),
        displayMedium = displayMedium.copy(fontFamily = fontFamily),
        displaySmall = displaySmall.copy(fontFamily = fontFamily),
        headlineLarge = headlineLarge.copy(fontFamily = fontFamily),
        headlineMedium = headlineMedium.copy(fontFamily = fontFamily),
        headlineSmall = headlineSmall.copy(fontFamily = fontFamily),
        labelLarge = labelLarge.copy(fontFamily = fontFamily),
        labelMedium = labelMedium.copy(fontFamily = fontFamily),
        labelSmall = labelSmall.copy(fontFamily = fontFamily),
        titleLarge = titleLarge.copy(fontFamily = fontFamily),
        titleMedium = titleMedium.copy(fontFamily = fontFamily),
        titleSmall = titleSmall.copy(fontFamily = fontFamily),
    )
