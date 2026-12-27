package dev.hermeskotlin.ui.focusfeed

/**
 * What a page says about a swipe that moved nothing and what was done about it, fit for the log, or null when [message]
 * is another line of its console. It holds kinds of elements, their sizes and styles, never text or addresses; anything
 * on the page could write such a line, so only that much of it is kept.
 */
internal fun heldNote(message: String?): String? = message?.takeIf { it.startsWith(HELD) }
    ?.drop(HELD.length)
    ?.split(' ')
    ?.filter { HELD_PART.matches(it) }
    ?.joinToString(" ")
    ?.take(1000)
    ?.ifEmpty { null }

private const val HELD = "ff-held "
private val HELD_PART = Regex("(did|seen|room|held|html|body|spot)=[a-z0-9.,/_-]*")
