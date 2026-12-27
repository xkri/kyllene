package dev.hermeskotlin.ui.focusfeed

/** Where a link on the Focus Feed screen leads. */
internal enum class FocusFeedLink {
    /** The feed's own site: stays in its view. */
    Feed,

    /** YouTube's own pages: its app, where the user is signed in. Closed while the feed's filter is on. */
    YouTube,

    /** X: its app too, for the same reason. */
    X,

    /** Any other web page: read inside the app, over the feed. */
    Page,

    /** Mail, phone numbers and the like: whichever app takes them. */
    Other,
}

internal fun focusFeedLink(link: String, feed: String): FocusFeedLink {
    if (link.startsWith(feed)) return FocusFeedLink.Feed
    val scheme = link.substringBefore(':').lowercase()
    if (scheme != "https" && scheme != "http") return FocusFeedLink.Other
    val host = focusFeedLinkHost(link)
    fun isAt(site: String) = host == site || host.endsWith(".$site")
    return when {
        isAt("youtube.com") || isAt("youtu.be") || isAt("youtube-nocookie.com") -> FocusFeedLink.YouTube
        isAt("x.com") || isAt("twitter.com") -> FocusFeedLink.X
        else -> FocusFeedLink.Page
    }
}

/** The host alone: no sign-in part, port, path or query. */
internal fun focusFeedLinkHost(link: String): String =
    link.substringAfter("://").takeWhile { it !in "/?#\\" }.substringAfterLast('@').substringBefore(':').lowercase()

private val BLOCKED_SUBREDDITS = setOf("all", "popular", "home", "mod", "friends")

private fun pathOf(link: String): String {
    val afterScheme = link.substringAfter("://", "")
    val slash = afterScheme.indexOf('/')
    if (slash < 0) return "/"
    return afterScheme.substring(slash).takeWhile { it != '?' && it != '#' }.ifEmpty { "/" }
}

private fun isRedditHost(host: String): Boolean = host == "reddit.com" || host.endsWith(".reddit.com")

/** Extracts the lowercased subreddit name from a Reddit subreddit link, or null if not one. */
internal fun subredditFromUrl(link: String): String? {
    val scheme = link.substringBefore(':').lowercase()
    if (scheme != "https" && scheme != "http") return null
    if (!isRedditHost(focusFeedLinkHost(link))) return null
    val parts = pathOf(link).split('/').filter { it.isNotEmpty() }
    if (parts.size < 2 || parts[0].lowercase() != "r") return null
    val name = parts[1].lowercase()
    if (name in BLOCKED_SUBREDDITS || !name.matches(Regex("[a-z0-9_]{2,21}"))) return null
    return name
}

/** What happens to a link tapped on Reddit's own site in the feed. */
internal enum class RedditStep {
    /** Reddit pages that belong here: the user's subreddits, searches, and any post, wherever it was found. */
    Stay,

    /** The site a post links to: opens over Reddit. */
    Outside,

    /** The home feed, r/all, r/popular, other people's subreddits and profiles, sign-in: kept shut. */
    Locked,

    /** Not a web page, like the calls that open Reddit's app. */
    Ignored,
}

private val REDDIT_POST_PAGES = setOf("comments", "gallery", "media", "video", "poll", "s", "search")
private val REDDIT_MEDIA_HOSTS = listOf("redd.it", "redditstatic.com", "redditmedia.com", "imgur.com")

/** Posts and searches are open whatever subreddit they are from, or a search would lead nowhere; only feeds are locked to [allowedSubs]. */
internal fun redditStep(link: String, allowedSubs: Set<String>): RedditStep {
    val scheme = link.substringBefore(':').lowercase()
    if (scheme != "https" && scheme != "http") return RedditStep.Ignored
    val host = focusFeedLinkHost(link)
    if (REDDIT_MEDIA_HOSTS.any { host == it || host.endsWith(".$it") }) return RedditStep.Stay
    if (!isRedditHost(host) || host == "out.reddit.com") return RedditStep.Outside
    val parts = pathOf(link).split('/').filter { it.isNotEmpty() }.map { it.lowercase() }
    val open = when (parts.firstOrNull()) {
        null -> false
        "r" -> parts.getOrNull(2) in setOf("comments", "s") ||
            parts.getOrNull(1).let { sub -> sub != null && sub !in BLOCKED_SUBREDDITS && allowedSubs.any { it.equals(sub, ignoreCase = true) } }
        "user", "u" -> parts.getOrNull(2) == "comments" && parts.size > 3
        else -> parts[0] in REDDIT_POST_PAGES
    }
    return if (open) RedditStep.Stay else RedditStep.Locked
}

/**
 * Whether [link] is a page of Reddit's site, its short links too, rather than a picture or a video on its other hosts.
 */
internal fun isRedditPage(link: String): Boolean {
    val host = focusFeedLinkHost(link)
    val site = isRedditHost(host) && host != "out.reddit.com" || host == "redd.it"
    return site && link.substringBefore(':').lowercase() in setOf("https", "http")
}

/** Whether [link] is Reddit's own home feed, which is where signing in ends when nothing else was asked for. */
internal fun redditHome(link: String): Boolean =
    isRedditPage(link) && focusFeedLinkHost(link) != "redd.it" && pathOf(link) == "/"

private val REDDIT_SIGN_IN_PAGES = setOf("login", "register", "account", "password")

/** Whether [link] is where Reddit signs someone in, or asks them to let another site use their account. */
internal fun redditSignIn(link: String): Boolean {
    if (!isRedditPage(link)) return false
    if (focusFeedLinkHost(link) == "accounts.reddit.com") return true
    val parts = pathOf(link).split('/').filter { it.isNotEmpty() }.map { it.lowercase() }
    val first = parts.firstOrNull() ?: return false
    // "authorize.compact" is the same page drawn for phones.
    return first in REDDIT_SIGN_IN_PAGES ||
        first == "api" && parts.getOrNull(1) == "v1" && parts.getOrNull(2)?.substringBefore('.') == "authorize"
}

/** What a Reddit address shows, however it is written: a post has several addresses, which Reddit swaps while it loads. */
internal fun redditPlace(link: String): String {
    val parts = pathOf(link).split('/').filter { it.isNotEmpty() }.map { it.lowercase() }
    val post = parts.indexOf("comments")
    return if (post >= 0 && post + 1 < parts.size) "comments/${parts[post + 1]}" else parts.joinToString("/")
}

/** The subreddit in a Reddit address as it is written there, or null. */
internal fun redditName(link: String): String? = subredditFromUrl(link)?.let { name ->
    pathOf(link).split('/').first { it.equals(name, ignoreCase = true) }
}

/** Scheme, host and port of [link], the way a page's origin is written. */
internal fun focusFeedSite(link: String): String =
    link.substringBefore("://") + "://" + link.substringAfter("://").takeWhile { it !in "/?#\\" }.substringAfterLast('@')
