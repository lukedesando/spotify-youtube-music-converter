package com.lukedesando.spotifyyoutubemusiclinker

import androidx.annotation.DrawableRes

// Use the approved scenes and color tokens from desando.org. Persist names, not ordinals.
internal enum class GalleryTheme(
    val title: String,
    val artist: String,
    val source: String,
    @DrawableRes val art: Int,
    val background: Int,
    val ink: Int,
    val muted: Int,
    val line: Int,
    val accent: Int,
    val frame: Int,
    val light: Boolean = false,
) {
    DUSK("Mountain Dusk", "Ansimuz", "itch.io", R.drawable.mountain_dusk,
        0x151323, 0xFFF6EB, 0xE2BBAD, 0x745459, 0xFFD3AD, 0x282037),
    PRINT("Twilight Moon at Ryōgoku Bridge", "Utagawa Hiroshige", "The Met", R.drawable.hiroshige,
        0xF5EBD8, 0x162D37, 0x394E50, 0x8D8273, 0x25596A, 0xE3D4BA, light = true),
    NEON("Warped City", "Ansimuz", "itch.io", R.drawable.warped_city,
        0x1B1030, 0xFFF1FC, 0xE5C9F0, 0x6B4483, 0x7BF2F7, 0x281840),
    INDIGO("Kajikazawa in Kai Province", "Katsushika Hokusai", "The Met", R.drawable.hokusai,
        0x142A3A, 0xF2F6FF, 0xC3D5E3, 0x53728A, 0xBFE7FF, 0x203D55),
    FOG("Nocturne: The Thames at Battersea", "James McNeill Whistler", "The Met", R.drawable.whistler,
        0xE2E9E9, 0x273739, 0x43585C, 0x7D9092, 0x23546A, 0xCDD9DB, light = true),
    ANDES("Heart of the Andes", "Frederic Edwin Church", "The Met", R.drawable.andes,
        0x171E16, 0xFFF6DF, 0xD8D3B6, 0x73674B, 0xEFC779, 0x293021);

    fun step(previous: Boolean): GalleryTheme {
        val offset = if (previous) -1 else 1
        return entries[(ordinal + offset + entries.size) % entries.size]
    }

    companion object {
        fun restore(name: String?): GalleryTheme = entries.firstOrNull { it.name == name } ?: DUSK
    }
}

internal val Int.opaque: Int get() = this or (0xFF shl 24)
