package com.lukedesando.spotifyyoutubemusiclinker

import androidx.annotation.DrawableRes

// Persist names, not ordinals: the gallery order can change.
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
    val showFullArtwork: Boolean = false,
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
        0x171E16, 0xFFF6DF, 0xD8D3B6, 0x73674B, 0xEFC779, 0x293021),
    ALMOND("Almond Blossom", "Vincent van Gogh", "Van Gogh Museum", R.drawable.almond_blossom,
        0xD9EFF0, 0x143A42, 0x294F55, 0x769CA1, 0x15545B, 0xC3DFDF,
        light = true, showFullArtwork = true),
    WHEAT("Wheat Field with Cypresses", "Vincent van Gogh", "The Met", R.drawable.wheat_field_with_cypresses,
        0xF9EBC7, 0x20382C, 0x3D503C, 0x928455, 0x23543A, 0xEFDBAA,
        light = true, showFullArtwork = true),
    RHONE("Starry Night over the Rhône", "Vincent van Gogh", "Musée d’Orsay · Photo: Paul Hermans",
        R.drawable.starry_night_over_the_rhone,
        0x111C33, 0xFFFAE7, 0xC7D4E9, 0x546E94, 0xFFD773, 0x1A2A47,
        showFullArtwork = true);

    fun step(previous: Boolean): GalleryTheme {
        val offset = if (previous) -1 else 1
        return entries[(ordinal + offset + entries.size) % entries.size]
    }

    companion object {
        fun restore(name: String?): GalleryTheme = entries.firstOrNull { it.name == name } ?: DUSK
    }
}

internal val Int.opaque: Int get() = this or (0xFF shl 24)
