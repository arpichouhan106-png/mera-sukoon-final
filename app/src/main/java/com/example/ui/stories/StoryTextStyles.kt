package com.example.ui.stories

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.example.R

data class StoryOverlayColorSwatch(
    val id: String,
    val label: String,
    val color: Color
)

val STORY_OVERLAY_COLORS = listOf(
    StoryOverlayColorSwatch("white", "White", Color(0xFFFFFFFF)),
    StoryOverlayColorSwatch("black", "Black", Color(0xFF121212)),
    StoryOverlayColorSwatch("pink", "Pink", Color(0xFFFF4081)),
    StoryOverlayColorSwatch("gold", "Gold", Color(0xFFFFD54F)),
    StoryOverlayColorSwatch("teal", "Teal", Color(0xFF26A69A)),
    StoryOverlayColorSwatch("red", "Red", Color(0xFFFF3B30)),
    StoryOverlayColorSwatch("purple", "Purple", Color(0xFFAB47BC)),
    StoryOverlayColorSwatch("sky_blue", "Sky Blue", Color(0xFF40C4FF))
)

private val ClassicSansFamily = FontFamily(Font(R.font.poppins, FontWeight.Normal))
private val ElegantSerifFamily = FontFamily(Font(R.font.playfair_display, FontWeight.Normal))
private val CursiveHandwritingFamily = FontFamily(Font(R.font.pacifico, FontWeight.Normal))
private val BoldNeonFamily = FontFamily(Font(R.font.montserrat, FontWeight.Normal))
private val TypewriterMonoFamily = FontFamily(Font(R.font.roboto_mono, FontWeight.Normal))
private val ItalicShayariFamily = FontFamily(Font(R.font.lora, FontWeight.Normal))

enum class StoryOverlayFontStyle(
    val id: String,
    val label: String,
    val fontFamily: FontFamily,
    val fontWeight: FontWeight,
    val fontStyle: FontStyle,
    val isNeon: Boolean = false
) {
    CLASSIC_SANS(
        id = "CLASSIC_SANS",
        label = "Classic Sans",
        fontFamily = ClassicSansFamily,
        fontWeight = FontWeight.SemiBold,
        fontStyle = FontStyle.Normal
    ),
    ELEGANT_SERIF(
        id = "ELEGANT_SERIF",
        label = "Elegant Serif",
        fontFamily = ElegantSerifFamily,
        fontWeight = FontWeight.Bold,
        fontStyle = FontStyle.Normal
    ),
    CURSIVE(
        id = "CURSIVE",
        label = "Cursive",
        fontFamily = CursiveHandwritingFamily,
        fontWeight = FontWeight.Normal,
        fontStyle = FontStyle.Normal
    ),
    BOLD_NEON(
        id = "BOLD_NEON",
        label = "Bold Neon",
        fontFamily = BoldNeonFamily,
        fontWeight = FontWeight.ExtraBold,
        fontStyle = FontStyle.Normal,
        isNeon = true
    ),
    TYPEWRITER_MONO(
        id = "TYPEWRITER_MONO",
        label = "Typewriter Mono",
        fontFamily = TypewriterMonoFamily,
        fontWeight = FontWeight.Medium,
        fontStyle = FontStyle.Normal
    ),
    ITALIC_SHAYARI(
        id = "ITALIC_SHAYARI",
        label = "Italic Shayari",
        fontFamily = ItalicShayariFamily,
        fontWeight = FontWeight.SemiBold,
        fontStyle = FontStyle.Italic
    );

    fun buildTextStyle(
        textColor: Color,
        fontSize: TextUnit = 24.sp
    ): TextStyle {
        val isDarkText = textColor.luminance() < 0.12f
        val shadow = when {
            isNeon -> Shadow(
                color = if (isDarkText) Color.White.copy(alpha = 0.85f) else textColor.copy(alpha = 0.92f),
                offset = Offset(0f, 0f),
                blurRadius = 20f
            )
            isDarkText -> Shadow(
                color = Color.White.copy(alpha = 0.55f),
                offset = Offset(0f, 1f),
                blurRadius = 4f
            )
            else -> Shadow(
                color = Color.Black.copy(alpha = 0.75f),
                offset = Offset(1f, 2f),
                blurRadius = 6f
            )
        }
        return TextStyle(
            color = textColor,
            fontFamily = fontFamily,
            fontWeight = fontWeight,
            fontStyle = fontStyle,
            fontSize = fontSize,
            lineHeight = fontSize * 1.25f,
            letterSpacing = if (isNeon) 1.2.sp else 0.sp,
            textAlign = TextAlign.Center,
            shadow = shadow
        )
    }

    fun backdropColorFor(textColor: Color): Color {
        val isDarkText = textColor.luminance() < 0.12f
        return when {
            isDarkText -> Color.White.copy(alpha = 0.78f)
            isNeon -> Color.Black.copy(alpha = 0.45f)
            else -> Color.Black.copy(alpha = 0.28f)
        }
    }

    companion object {
        fun fromId(rawId: String?): StoryOverlayFontStyle {
            return entries.firstOrNull { it.id.equals(rawId?.trim(), ignoreCase = true) } ?: CLASSIC_SANS
        }
    }
}
