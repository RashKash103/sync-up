package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.profile

import org.w3c.dom.Document
import org.w3c.dom.Element

private const val CATEGORY_HEADER =
    "com.laurencedawson.reddit_sync.ui.preferences.defaults.CategoryHeaderPreference"

internal const val CHECK_BOX =
    "com.laurencedawson.reddit_sync.ui.preferences.defaults.SyncCheckBoxPreference"

/** The screen a profile's settings are on: Posts, which is where the feed's own options are. */
internal const val PROFILE_SETTINGS_SCREEN = "res/xml/cat_posts.xml"

private const val PROFILES = "Profiles"

/**
 * The *Profiles* category on the posts settings, made the first time a patch asks for it.
 *
 * <p>A category of its own at the end of the screen rather than rows inside one of Sync's, so
 * nothing Sync hides on a tablet takes it with it. Several patches add to it, so it is looked
 * for by its heading before one is made.
 */
internal fun profilesCategory(document: Document): Element {
    val headers = document.getElementsByTagName(CATEGORY_HEADER)
    (0 until headers.length).map { headers.item(it) as Element }
        .firstOrNull { it.getAttribute("app:categoryTitle") == PROFILES }
        ?.let { return it.parentNode as Element }

    val category = document.createElement("PreferenceCategory")
    document.createElement(CATEGORY_HEADER).let { header ->
        header.setAttribute("app:categoryTitle", PROFILES)
        category.appendChild(header)
    }
    document.documentElement.appendChild(category)
    return category
}

internal fun Element.addSwitch(key: String, title: String, summary: String, default: Boolean) {
    val row = ownerDocument.createElement(CHECK_BOX)
    row.setAttribute("android:key", key)
    row.setAttribute("android:title", title)
    row.setAttribute("android:summary", summary)
    row.setAttribute("android:defaultValue", default.toString())
    appendChild(row)
}
