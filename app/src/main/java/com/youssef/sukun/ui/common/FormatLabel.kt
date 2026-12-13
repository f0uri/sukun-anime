package com.youssef.sukun.ui.common

/**
 * What an entry is, in one word he can read on a card.
 *
 * A pilot OVA and a 148-episode series look the same on a poster, so the card has to say
 * which it is holding. The industry names stay as they are (OVA, ONA) because that is how
 * they are written in the sheet's own table; the rest are Arabic.
 */
object FormatLabel {

    fun of(format: String?): String = when (format?.uppercase()) {
        "TV" -> "مسلسل"
        "TV_SHORT" -> "قصير"
        "ONA" -> "ONA"
        "OVA" -> "OVA"
        "SPECIAL" -> "خاص"
        "MOVIE" -> "فيلم"
        "MUSIC" -> "موسيقى"
        else -> ""
    }

    /** One episode reads as a count, not as "1 حلقة": a pilot is one episode, and it says so. */
    fun episodes(count: Int?): String = when {
        count == null || count <= 0 -> ""
        count == 1 -> "حلقة واحدة"
        count == 2 -> "حلقتان"
        count <= 10 -> "$count حلقات"
        else -> "$count حلقة"
    }

    /** What the card's second line says: what it is, then how long it is. */
    fun cardLine(format: String?, episodes: Int?): String =
        listOf(of(format), episodes(episodes)).filter { it.isNotBlank() }.joinToString(" · ")
}
