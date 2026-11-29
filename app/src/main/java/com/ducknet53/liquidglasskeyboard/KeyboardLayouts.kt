package com.ducknet53.liquidglasskeyboard

/** Real Q layouts. No fake keys: every entry inserts its own character. */
object KeyboardLayouts {

    val lettersTr: List<List<String>> = listOf(
        listOf("q", "w", "e", "r", "t", "y", "u", "ı", "o", "p", "ğ", "ü"),
        listOf("a", "s", "d", "f", "g", "h", "j", "k", "l", "ş", "i"),
        listOf("z", "x", "c", "v", "b", "n", "m", "ö", "ç")
    )

    val lettersEn: List<List<String>> = listOf(
        listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
        listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
        listOf("z", "x", "c", "v", "b", "n", "m")
    )

    val symbols: List<List<String>> = listOf(
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
        listOf("@", "#", "$", "%", "&", "*", "-", "+", "(", ")"),
        listOf("!", "?", "\"", "'", ":", ";", "/", "=", "<", ">")
    )

    val emojis: List<String> = listOf(
        "😀", "😂", "😍", "🥰", "😎", "🤔", "😴", "😢",
        "😡", "🥳", "😇", "🤩", "😜", "🙂", "🙃", "😉",
        "❤️", "🔥", "👍", "👏", "🙏", "💪", "🎉", "✨",
        "🐱", "🐶", "🦁", "🐼", "🦊", "🐸", "🦄", "🐝",
        "🍕", "🍔", "🍎", "☕", "🍰", "🍓", "🥑", "🍦",
        "⚽", "🏀", "🎮", "🎵", "🚗", "✈️", "🌙", "☀️"
    )

    fun lettersFor(language: String): List<List<String>> =
        if (language == KeyboardPreferences.LANG_EN) lettersEn else lettersTr
}
