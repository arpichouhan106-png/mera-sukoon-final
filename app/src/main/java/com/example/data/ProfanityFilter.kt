package com.example.data

object ProfanityFilter {
    private val badWords = listOf(
        "abuse", "gaali", "bitch", "slut", "chutiya", "madarchod", "behanchod",
        "bhenchod", "harami", "kamine", "kamina", "asshole", "bastard", "fuck",
        "shit", "randi", "bhosdike", "mc", "bc", "saale", "haramkhor", "gandu"
    )

    fun cleanText(text: String): String {
        var cleaned = text
        badWords.forEach { word ->
            val regex = Regex("(?i)\\b${Regex.escape(word)}\\b")
            cleaned = cleaned.replace(regex, "***")
        }
        return cleaned
    }

    fun containsProfanity(text: String): Boolean {
        val tokens = text.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
        return tokens.any { it in badWords } ||
            badWords.filter { it.length >= 4 }.any { word -> text.lowercase().contains(word) }
    }
}
