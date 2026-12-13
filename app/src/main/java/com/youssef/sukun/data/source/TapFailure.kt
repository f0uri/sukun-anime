package com.youssef.sukun.data.source

/**
 * What went wrong on a tap, in words that tell him something.
 *
 * Every failure used to read «تعذر تشغيل الحلقة», which says nothing: a challenge, a page with
 * no player, a source that never listed the episode and a dead mirror all looked the same. The
 * step the chain died at is known, so it is said.
 */
object TapFailure {

    const val NO_SOURCE = "لم يُعثر على هذه الحلقة في أي مصدر"
    const val CHALLENGED = "المصدر رفض الوصول (تحقق الحماية)"
    const val NO_PLAYER = "الصفحة لا تعرض مشغّلًا لهذه الحلقة"
    const val NO_FILE = "المشغّل لا يعطي رابطًا مباشرًا"
    const val CHANGED = "المشغّل غيّر شكله، ولم يُقرأ رابط البث"
    const val TIMEOUT = "المصدر لم يُجب في الوقت المتاح"
    const val EMPTY = "الصفحة وصلت بلا قائمة"
    const val NETWORK = "تعذر الوصول إلى المصدر"

    /**
     * [decline] is the source's own word for why it did not answer (challenged, timeout,
     * empty, failed), and [hadRow] is whether the screen had a row for this episode at all.
     */
    fun describe(decline: String?, hadRow: Boolean): String = when {
        !hadRow -> NO_SOURCE
        decline == "challenged" -> CHALLENGED
        decline == "timeout" -> TIMEOUT
        decline == "empty" -> EMPTY
        decline == "failed" -> NETWORK
        decline == "changed" -> CHANGED
        // A row existed and the source answered, so the page was read and held no player.
        else -> NO_PLAYER
    }

    /** The one line for a step that produced nothing from a page that did load. */
    fun afterRead(decline: String?, hadRow: Boolean): String = when (decline) {
        null -> if (hadRow) NO_PLAYER else NO_SOURCE
        else -> describe(decline, hadRow)
    }
}
