package com.lukedesando.spotifyyoutubemusiclinker

internal class ThemeSelection(private val read: () -> String?, private val save: (String) -> Unit) {
    var current = GalleryTheme.restore(read())
        private set

    fun step(previous: Boolean): GalleryTheme {
        current = current.step(previous)
        save(current.name)
        return current
    }

    fun refresh(): Boolean {
        val saved = GalleryTheme.restore(read())
        if (current == saved) return false
        current = saved
        return true
    }
}
