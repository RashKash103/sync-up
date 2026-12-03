package app.morphe.patches.reddit.customclients.sync.syncforreddit.http.instagram

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.util.getReference
import app.morphe.util.indexOfFirstInstructionOrThrow
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.patcher.util.returnEarly
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.http.interceptHttpRequests
import app.morphe.patches.reddit.customclients.sync.syncforreddit.settings.answerTheScreenLookupWith
import app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.profile.profileChipsDressedFingerprint
import app.morphe.patches.util.drawableNamed
import app.morphe.patches.util.requireExtensionMethods
import org.w3c.dom.Element
import com.android.tools.smali.dexlib2.AccessFlags

private const val EXTENSION_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/http/instagram/InstagramPatch;"

private const val LINKS_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/http/instagram/InstagramLinks;"

private const val REWRITE_METHOD = "rewrite(Ljava/lang/String;)Ljava/lang/String;"

/** What opens a tapped account in the app, since no address of ours ever reaches one. */
private const val OPENS_ACCOUNT_METHOD =
    "opensAccount(Landroid/content/Context;Ljava/lang/String;)Z"

/** Where the chip that leaves a mirrored profile is wired. */
private const val PROFILE_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/mirrored/MirroredProfile;"

private const val SETTLE_CHIPS_METHOD =
    "settleChips(Ljava/lang/Object;Ljava/lang/String;)V"

/** Where a feed row of every shape is settled, since the six do not share their buttons. */
private const val ROWS_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/mirrored/MirroredRows;"

private const val SETTLE_ROW_METHOD = "settleRow(Ljava/lang/Object;Lxa/d;)V"

private const val DRAWS_AS_A_MIRROR_METHOD = "drawsAsAMirror(Lxa/d;)Z"

private const val SETTLE_STATS_METHOD = "settleStats(Ljava/lang/Object;Lxa/d;)V"

private const val CHIP_ROW = "res/layout/view_chip_group_profile.xml"

private const val CHIP_CLASS =
    "com.laurencedawson.reddit_sync.ui.views.responsive.chips.ContentChip"

/** The chip ours is put after, so it is reachable without scrolling the row. */
private const val THE_CHIP_BEFORE = "About"

private const val CHIP_ID = "sync_up_instagram_open"

/** What it says, which is the wording the post's own menu already uses for the same thing. */
private const val CHIP_SAYS = "Open in browser"

/**
 * Icons that survived the resource shrinker, most apt first. Nothing cosmetic may fail a patch,
 * so a build where none of them is real gets a chip with no icon rather than no chip at all.
 */
private val CHIP_ICONS = listOf("outline_open_in_new_24", "outline_launch_24", "outline_info_24")

private const val OUTWARDS_TEXT_METHOD =
    "outwards(Ljava/lang/String;)Ljava/lang/String;"

private const val TO_THE_INSTANCE_METHOD =
    "outwardsToTheInstance(Ljava/lang/String;)Ljava/lang/String;"

private const val OUTWARDS_CHARS_METHOD =
    "outwards(Ljava/lang/CharSequence;)Ljava/lang/CharSequence;"

private const val INSTAGRAM_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/http/instagram/Instagram;"

private const val SCREEN_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/http/instagram/InstagramScreen;"

private const val SETTINGS_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/http/instagram/InstagramSettings;"

private const val INPUT_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/http/instagram/InstagramInstanceInput;"

private const val SETTLE_METHOD = "settle(Lpa/d;)V"

private const val BANNER_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/http/instagram/InstagramBanner;"

private const val WORDING_METHOD =
    "wording(Lya/c;Ljava/lang/String;)Ljava/lang/String;"

private const val CHIPS_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/mirrored/MirroredChips;"

private const val SETTLE_CHIP_METHOD = "settle(Ljava/lang/Object;Lxa/d;)V"

private const val SETTLE_SAVE_METHOD = "settleSave(Ljava/lang/Object;Lxa/d;)V"

private const val VIEWS_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/mirrored/MirroredViews;"

private const val SETTLE_REPLY_METHOD =
    "settleReplyFab(Ljava/lang/Object;Ljava/lang/Object;)V"

/** The field Sync binds the floating reply button to, which the minifier left named. */
private const val THE_FAB_FIELD = "mFab"

private const val DECLINES_REPLY_METHOD = "declinesReply(Ljava/lang/Object;)Z"

private const val SETTLE_SORT_LABEL_METHOD = "settleSortLabel(Ljava/lang/Object;)V"

private const val SETTLE_BADGE_METHOD = "settleBadge(Ljava/lang/Object;Lxa/d;)Z"

/** What answers whether the viewer is about to play a video of Reddit's. */
private const val READS_AS_REDDIT_VIDEO_METHOD =
    "readsAsRedditVideo(Ljava/lang/String;)Z"

/** What answers whether the viewer should simply play what it has been handed. */
private const val PLAYS_DIRECTLY_METHOD = "playsDirectly(Ljava/lang/String;)Z"

/** The host Sync reads a Reddit video by, which a mirrored one borrows to be drawn. */
private const val A_REDDIT_VIDEO = "v.redd.it"

private const val SETTLE_COMMENT_ACTIONS_METHOD =
    "settleCommentActions(Ljava/lang/Object;Lxa/d;)V"

private const val ARCHIVED_BADGE_METHOD = "archivedBadge(Lxa/d;)Z"

private const val LOCKED_BADGE_METHOD = "lockedBadge(Lxa/d;)Z"

/** Sync's post and comment model. */
private const val POST_CLASS = "Lxa/d;"

/** What Sync asks a post to decide whether to badge it as archived, and as locked. */
private const val POST_IS_ARCHIVED = "d"

private const val POST_IS_LOCKED = "m0"

private const val MENUS_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/mirrored/MirroredMenus;"

private const val TIDY_MENU_METHOD = "settle(Ljava/lang/Object;Landroid/view/View;)V"

/** What hides them before anything is measured, so the sheet never has to be corrected. */
private const val SETTLE_ROWS_METHOD = "settleRows(Ljava/lang/Object;)V"

/** What binds those rows, and so the point at which they exist to be read. */
private const val BUTTER_KNIFE = "Lbutterknife/ButterKnife;"

private const val DECLINES_METHOD = "declines(Ljava/lang/Object;Ljava/lang/String;)Z"

private const val DECLINES_SECTION_METHOD =
    "declinesSection(Ljava/lang/Object;Ljava/lang/String;)Z"

private const val DECLINES_SORT_METHOD =
    "declinesSort(Ljava/lang/Object;Ljava/lang/String;)Z"

/** The sheet that orders a thread's comments. */
private const val COMMENT_SORT_CLASS = "Lt9/u;"

/** Sync's own closing of a sheet, inherited by every one of them from `Ls9/f;`. */
private const val CLOSE_SHEET = "x3()V"

private const val FEED_PREFIX_METHOD = "feedPrefix(Lxa/d;)Ljava/lang/String;"

/** What Sync writes in front of a feed's name. */
private const val A_SUBREDDIT = "r/"

private const val KARMA_WORD_METHOD = "karmaWord()Ljava/lang/String;"

/** What Sync calls the number under a profile's name. */
private const val KARMA = " karma"

/** What shortens the number in front of it, which Sync writes out in full. */
private const val FOLLOWER_COUNT_METHOD = "followerCount(I)Ljava/lang/String;"

private const val STRING_BUILDER = "Ljava/lang/StringBuilder;"

private const val SCORE_WORD_METHOD = "scoreWord(Lxa/d;)Ljava/lang/String;"

/** What Sync calls a comment's score, which is what the wording hook is found by. */
private const val POINTS = " point"

/** The accessor the score is read through, which names the model being drawn. */
private const val READS_THE_SCORE = "L0"

private const val HIDDEN_WORD_METHOD = "hiddenWord(Lxa/d;)Ljava/lang/String;"

/** What Sync writes where a score is not to be shown. */
private const val SCORE_HIDDEN = "[score hidden]"

/** What Sync writes in front of a score where *Delimit comment scores* is on. */
private const val DELIMITER = "\u2022 "

/** What answers it, so that a score left out does not leave a bullet standing alone. */
private const val DELIMITER_WORD_METHOD = "delimiterWord(Lxa/d;)Ljava/lang/String;"

/** The accessor asked whether a score is hidden, which names the model being drawn. */
private const val ASKS_IF_HIDDEN = "M0"

private const val ARCHIVED_NOTICE =
    "This is an archived post.\nYou will not be able to vote or comment"

/** Sync's own settings screen, which every one of its screens is. */
private const val SETTINGS_SCREEN = "Lpa/d;"

/** Where a link's fate is decided, which is what this changes. */
private const val LINKS_SCREEN = "res/xml/cat_links.xml"

/** The section of that screen listing which links Sync opens itself. */
private const val OPENED_IN_APP = "Links opened in app"

/** The screen of ours, written where Sync keeps its own. */
private const val OUR_SCREEN = "cat_sync_up_instagram"

/** Its id, which has to be a number no screen of Sync's own uses. */
private const val OUR_SCREEN_ID = "SYNC_UP_INSTAGRAM"

private const val OUR_SCREEN_NUMBER = 8220

private const val ROW_KEY = "sync_up_instagram_row"

/** The switch that turns it on, which is Sync's own kind so it reads as one of that list. */
internal const val ON_KEY = "sync_up_instagram"

private const val PREFERENCES = "com.laurencedawson.reddit_sync.ui.preferences"

private const val CATEGORY_HEADER = "$PREFERENCES.defaults.CategoryHeaderPreference"

private const val CHECK_BOX = "$PREFERENCES.defaults.SyncCheckBoxPreference"

private const val SYNC_PREFERENCE =
    "com.laurencedawson.reddit_sync.ui.preferences.defaults.SyncPreference"

private const val HEADER = "$PREFERENCES.HeaderPreference"

private const val ROOT_ROW = "$PREFERENCES.custom.RootPreference"

/**
 * @return What a row of a selection sheet answers when asked what it reads, which is the only
 *         method on it taking nothing and giving back a string. Resolved rather than written
 *         down, since the name is the minifier's.
 */
private fun optionSays(context: BytecodePatchContext): String =
    context.mutableClassDefBy(SELECTION_OPTION_CLASS).methods
        .firstOrNull { method ->
            method.parameters.isEmpty() &&
                    method.returnType == "Ljava/lang/String;" &&
                    method.name != "toString"
        }
        ?.name
        ?: throw PatchException("A row of a sheet will not say what it is")

private const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"

/**
 * Puts the switch on *Link handling* and the setting up on a screen of its own.
 *
 * <p><b>It was one row on *Media*, and that was the wrong place twice over.</b> What this
 * changes is where an Instagram link goes, which is what *Link handling* is for — and Sync's own
 * list of which links it opens itself is exactly the list a reader would look down to find out
 * whether Instagram is one of them. So the switch goes in that list, among *Images*, *YouTube
 * videos* and the rest, and reads as one of them.
 *
 * <p>And an address was never the whole of it. An instance somebody runs for themselves is very
 * often behind a reverse proxy asking for a password or a client certificate, because publishing
 * an Instagram front end with nothing in front of it invites everybody else's traffic and the
 * rate limit that comes with it. None of that fits in a row, so there is a screen.
 *
 * <p>Has no name, and so is not offered on its own.
 */
internal val instagramSettingsPatch = resourcePatch(
    description = "Adds the Instagram switch to Link handling and the screen that sets it up.",
) {
    execute {
        // An id for the screen, which is how Sync tells its screens apart.
        document("res/values/integers.xml").use { document ->
            val resources = document.getElementsByTagName("resources").item(0) as Element
            val id = document.createElement("integer")
            id.setAttribute("name", OUR_SCREEN_ID)
            id.appendChild(document.createTextNode(OUR_SCREEN_NUMBER.toString()))
            resources.appendChild(id)
        }

        // The screen, written where Sync keeps its own. Line by line rather than as one
        // indented block: trimming the indent off a template happens after what is interpolated
        // into it has been put in, so four spaces end up in front of the declaration and the
        // patch fails while the APK is rebuilt, naming neither the file nor the line.
        val rows = """
            <PreferenceCategory>
                <$CATEGORY_HEADER app:categoryTitle="Your instance" />
                <$SYNC_PREFERENCE
                    android:key="$ROW_KEY"
                    android:title="Address"
                    android:summary="Not set" />
                <$SYNC_PREFERENCE
                    android:key="sync_up_instagram_try"
                    android:title="Try it"
                    android:summary="Asks the instance whether it is there and says what came back" />
            </PreferenceCategory>
            <PreferenceCategory>
                <$CATEGORY_HEADER app:categoryTitle="If it asks for a password" />
                <$CHECK_BOX
                    android:key="sync_up_instagram_basic"
                    android:title="Send a username and password"
                    android:summary="For an instance behind something asking for one (HTTP Basic authentication)"
                    android:defaultValue="false" />
                <$SYNC_PREFERENCE
                    android:key="sync_up_instagram_user"
                    android:title="Username"
                    android:summary="Not set" />
                <$SYNC_PREFERENCE
                    android:key="sync_up_instagram_password"
                    android:title="Password"
                    android:summary="Not set" />
            </PreferenceCategory>
            <PreferenceCategory>
                <$CATEGORY_HEADER app:categoryTitle="If it asks for a certificate" />
                <$CHECK_BOX
                    android:key="sync_up_instagram_mtls"
                    android:title="Send a client certificate"
                    android:summary="For an instance that asks for one (mTLS)"
                    android:defaultValue="false" />
                <$SYNC_PREFERENCE
                    android:key="sync_up_instagram_certificate"
                    android:title="Certificate"
                    android:summary="Not set" />
            </PreferenceCategory>
            <PreferenceCategory>
                <$CATEGORY_HEADER app:categoryTitle="About Kittygram" />
                <$SYNC_PREFERENCE
                    android:key="sync_up_instagram_project"
                    android:title="Kittygram"
                    android:summary="The front end your instance runs, and what this reads an Instagram post out of. Tap to open the project on Codeberg." />
                <$SYNC_PREFERENCE
                    android:key="sync_up_instagram_selfhost"
                    android:title="You have to run your own"
                    android:summary="There are public instances, and this does not offer them: a public one sees every post you open and is shared with whoever else found it, which is most of what a front end exists to avoid. Running one is a container and a port."
                    android:selectable="false" />
            </PreferenceCategory>
            <PreferenceCategory>
                <$CATEGORY_HEADER app:categoryTitle="Kept out of a backup" />
                <$SYNC_PREFERENCE
                    android:key="sync_up_instagram_note"
                    android:title="Where this is kept"
                    android:summary="The address, the password, and the certificate are kept in a file of their own rather than in Sync's settings, so that Sync's Backup cannot write them out. The address of a server you run says that you run one and where."
                    android:selectable="false" />
            </PreferenceCategory>
        """.trimIndent().prependIndent("    ")

        get("res/xml/$OUR_SCREEN.xml").writeText(
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
                    "<PreferenceScreen xmlns:android=\"http://schemas.android.com/apk/res/android\"\n" +
                    "    xmlns:app=\"http://schemas.android.com/apk/res-auto\">\n" +
                    "    <$HEADER app:title=\"Instagram mirror\" />\n" +
                    rows + "\n" +
                    "</PreferenceScreen>\n",
        )

        document(LINKS_SCREEN).use { document ->
            val headers = document.getElementsByTagName(CATEGORY_HEADER)
            val openedInApp = (0 until headers.length)
                .map { headers.item(it) as Element }
                .firstOrNull { it.getAttribute("app:categoryTitle") == OPENED_IN_APP }
                ?.parentNode as? Element
                ?: throw PatchException("No $OPENED_IN_APP section to put the switch in")

            // Among Sync's own switches for what it opens itself, written the way they are:
            // a title and nothing else, since the list is read as a list.
            val on = document.createElement(CHECK_BOX)
            on.setAttributeNS(ANDROID_NAMESPACE, "android:key", ON_KEY)
            on.setAttributeNS(ANDROID_NAMESPACE, "android:title", "Instagram posts")
            on.setAttributeNS(ANDROID_NAMESPACE, "android:defaultValue", "false")
            // Hidden until the extension has given it something to do, so a build where the
            // bytecode half did not apply shows no switch rather than one that does nothing.
            on.setAttribute("app:isPreferenceVisible", "false")
            openedInApp.appendChild(on)

            // The way in to the setting up, as its own section rather than inside one of Sync's:
            // a category can be hidden whole, and a row of ours inside one would go with it.
            val screen = document.getElementsByTagName("PreferenceScreen").item(0) as? Element
                ?: throw PatchException("The Link handling screen is not a screen")

            val category = document.createElement("PreferenceCategory")
            category.setAttribute("app:isPreferenceVisible", "false")

            val header = document.createElement(CATEGORY_HEADER)
            header.setAttribute("app:categoryTitle", "Instagram")
            category.appendChild(header)

            val row = document.createElement(ROOT_ROW)
            row.setAttributeNS(ANDROID_NAMESPACE, "android:title", "Instagram mirror")
            row.setAttributeNS(
                ANDROID_NAMESPACE,
                "android:summary",
                "The Kittygram you host, and what it asks for",
            )
            drawableNamed("outline_dns_24")?.let { row.setAttribute("app:custom_icon", it) }
            row.setAttribute("app:preference_ref", "@integer/$OUR_SCREEN_ID")
            category.appendChild(row)

            // Right after the list the switch is in, so the two read as one thing.
            screen.insertBefore(category, openedInApp.nextSibling)
        }
    }
}

/**
 * Puts the chip that leaves a mirrored profile into the profile's own row.
 *
 * <p>The row is a layout rather than something built at runtime — a `<merge>` of `ContentChip`
 * views, one per entry — so a chip of ours is declared beside Sync's own and found by its id.
 * The id is declared here with `@+id/`, where it is used, rather than in a values file: a file
 * holding nothing but `<item type="id">` is refused when the resource table is written back.
 *
 * <p>Hidden on every profile that is not a mirror, which the extension does as the row is
 * dressed. Declared visible would show it on all of Reddit's for the frame before that.
 *
 * <p>Has no name, and so is not offered on its own.
 */
internal val instagramChipPatch = resourcePatch(
    description = "Adds the chip that opens a mirrored account on Instagram itself.",
) {
    execute {
        val icon = CHIP_ICONS.firstNotNullOfOrNull { drawableNamed(it) }

        document(CHIP_ROW).use { document ->
            val chips = document.getElementsByTagName(CHIP_CLASS)
            val after = (0 until chips.length)
                .map { chips.item(it) as Element }
                .firstOrNull { it.getAttribute("android:text") == THE_CHIP_BEFORE }
                ?: throw PatchException("No chip to put the Instagram one after")

            val chip = document.createElement(CHIP_CLASS)
            chip.setAttributeNS(ANDROID_NAMESPACE, "android:id", "@+id/$CHIP_ID")
            chip.setAttributeNS(ANDROID_NAMESPACE, "android:layout_width", "wrap_content")
            chip.setAttributeNS(ANDROID_NAMESPACE, "android:layout_height", "wrap_content")
            chip.setAttributeNS(ANDROID_NAMESPACE, "android:text", CHIP_SAYS)
            chip.setAttributeNS(ANDROID_NAMESPACE, "android:visibility", "gone")
            if (icon != null) {
                chip.setAttribute("app:chipIcon", icon)
            }

            after.parentNode.insertBefore(chip, after.nextSibling)
        }
    }
}

/**
 * Reads an Instagram post inside Sync, as a thread, out of the reader's own Kittygram.
 *
 * <p>Nothing is drawn by this patch and no view is injected. Sync renders whatever
 * Reddit-shaped JSON reaches it, so a link is rewritten into a thread address, Sync asks for
 * that thread, and the interceptor answers it out of the instance — the same mechanism that
 * already stands in for a profile Reddit will not list. A tap on the name under such a post
 * asks for that author's feed, and that is answered too, so reading through works.
 *
 * <p><b>One address, typed by the reader, and never a published one.</b> Kittygram publishes a
 * list of instances and this deliberately never consults it. Reading Instagram through somebody
 * else's server tells that server what is being read, and a post here is fetched rather than
 * merely linked, so the choice is made once and knowingly. With nothing set, every part of this
 * stands aside and links behave exactly as they did.
 *
 * <p><b>Nothing can be written.</b> A vote, a save or a reply would carry an id Reddit has never
 * heard of. Each is refused and the reader is offered Instagram's own app instead, which is the
 * only place the thing they are reading can be acted on.
 */
@Suppress("unused")
val instagramPatch = bytecodePatch(
    name = "Read Instagram posts in Sync",
    description = "Opens an Instagram post as a thread, with its caption, its picture, and its " +
            "comments, read from a Kittygram instance you host yourself. Nothing is fetched " +
            "until you set that address, nothing is ever asked of Instagram directly, and a " +
            "mirrored post cannot be voted on or replied to.",
    default = false,
) {
    category("2. Media")

    dependsOn(
        sharedExtensionPatch,
        interceptHttpRequests,
        instagramSettingsPatch,
        instagramChipPatch,
    )

    compatibleWith(*SyncForRedditCompatible)

    execute {
        requireExtensionMethods(
            "$LINKS_CLASS_DESCRIPTOR->$REWRITE_METHOD",
            "$LINKS_CLASS_DESCRIPTOR->$OPENS_ACCOUNT_METHOD",
            "$PROFILE_CLASS_DESCRIPTOR->$SETTLE_CHIPS_METHOD",
            "$ROWS_CLASS_DESCRIPTOR->$SETTLE_ROW_METHOD",
            "$ROWS_CLASS_DESCRIPTOR->$DRAWS_AS_A_MIRROR_METHOD",
            "$ROWS_CLASS_DESCRIPTOR->$SETTLE_STATS_METHOD",
            "$LINKS_CLASS_DESCRIPTOR->$OUTWARDS_TEXT_METHOD",
            "$LINKS_CLASS_DESCRIPTOR->$OUTWARDS_CHARS_METHOD",
            "$LINKS_CLASS_DESCRIPTOR->$TO_THE_INSTANCE_METHOD",
            "$BANNER_CLASS_DESCRIPTOR->$SCORE_WORD_METHOD",
            "$BANNER_CLASS_DESCRIPTOR->$FEED_PREFIX_METHOD",
            "$BANNER_CLASS_DESCRIPTOR->$KARMA_WORD_METHOD",
            "$BANNER_CLASS_DESCRIPTOR->$FOLLOWER_COUNT_METHOD",
            "$BANNER_CLASS_DESCRIPTOR->$HIDDEN_WORD_METHOD",
            "$BANNER_CLASS_DESCRIPTOR->$DELIMITER_WORD_METHOD",
            "$MENUS_CLASS_DESCRIPTOR->$DECLINES_METHOD",
            "$MENUS_CLASS_DESCRIPTOR->$TIDY_MENU_METHOD",
            "$MENUS_CLASS_DESCRIPTOR->$SETTLE_ROWS_METHOD",
            "$MENUS_CLASS_DESCRIPTOR->$DECLINES_SORT_METHOD",
            "$MENUS_CLASS_DESCRIPTOR->$DECLINES_SECTION_METHOD",
            "$CHIPS_CLASS_DESCRIPTOR->$SETTLE_CHIP_METHOD",
            "$CHIPS_CLASS_DESCRIPTOR->$SETTLE_SAVE_METHOD",
            "$VIEWS_CLASS_DESCRIPTOR->$SETTLE_REPLY_METHOD",
            "$VIEWS_CLASS_DESCRIPTOR->$DECLINES_REPLY_METHOD",
            "$VIEWS_CLASS_DESCRIPTOR->$SETTLE_SORT_LABEL_METHOD",
            "$VIEWS_CLASS_DESCRIPTOR->$SETTLE_BADGE_METHOD",
            "$VIEWS_CLASS_DESCRIPTOR->$READS_AS_REDDIT_VIDEO_METHOD",
            "$VIEWS_CLASS_DESCRIPTOR->$PLAYS_DIRECTLY_METHOD",
            "$VIEWS_CLASS_DESCRIPTOR->$SETTLE_COMMENT_ACTIONS_METHOD",
            "$VIEWS_CLASS_DESCRIPTOR->$ARCHIVED_BADGE_METHOD",
            "$VIEWS_CLASS_DESCRIPTOR->$LOCKED_BADGE_METHOD",
            "$SETTINGS_CLASS_DESCRIPTOR->$SETTLE_METHOD",
            "$BANNER_CLASS_DESCRIPTOR->$WORDING_METHOD",
            "$SCREEN_CLASS_DESCRIPTOR->screenFor(I)Lpa/d;",
            "$SCREEN_CLASS_DESCRIPTOR->titleFor(I)Ljava/lang/String;",
        )

        // The screen the switch leads to, answered before Sync looks the id up itself. More
        // than one patch does this to the same two methods; each declines what is not its own.
        answerTheScreenLookupWith(SCREEN_CLASS_DESCRIPTOR)

        // androidx rebuilds a fragment from its class name after the process has been away, so
        // the class and its constructor have to be public — and that does not fail until a
        // reader opens the screen, which is why it is checked here instead.
        classDefByOrNull(SCREEN_CLASS_DESCRIPTOR)?.let { screen ->
            if (screen.accessFlags and AccessFlags.PUBLIC.value == 0) {
                throw PatchException("$SCREEN_CLASS_DESCRIPTOR is not public")
            }
            val built = screen.methods.firstOrNull {
                it.name == "<init>" && it.parameters.isEmpty()
            } ?: throw PatchException("$SCREEN_CLASS_DESCRIPTOR has no empty constructor")
            if (built.accessFlags and AccessFlags.PUBLIC.value == 0) {
                throw PatchException("$SCREEN_CLASS_DESCRIPTOR's constructor is not public")
            }
        }

        // Sync's sheet helper builds a sheet with `Class.newInstance()`, and androidx rebuilds a
        // fragment from its class name after the process has been away. Both need the class and
        // its constructor public, and neither fails until a reader taps the row — so it is
        // checked here, where it is a patch failure instead.
        classDefByOrNull(INPUT_CLASS_DESCRIPTOR)?.let { sheet ->
            if (sheet.accessFlags and AccessFlags.PUBLIC.value == 0) {
                throw PatchException("$INPUT_CLASS_DESCRIPTOR is not public, so Sync cannot build it")
            }
            val builds = sheet.methods.firstOrNull { it.name == "<init>" && it.parameters.isEmpty() }
                ?: throw PatchException("$INPUT_CLASS_DESCRIPTOR has no no-argument constructor")
            if (builds.accessFlags and AccessFlags.PUBLIC.value == 0) {
                throw PatchException(
                    "$INPUT_CLASS_DESCRIPTOR's constructor is not public, so newInstance fails",
                )
            }
        } ?: throw PatchException("$INPUT_CLASS_DESCRIPTOR is not in the app to be shown")

        Fingerprint(
            definingClass = EXTENSION_CLASS_DESCRIPTOR,
            name = "isPatchIncluded",
        ).method.returnEarly(true)

        // Asked by the alerts, which have to tell a copy restored from a backup apart from one
        // where nothing was ever set up — and the keys saying a password is needed travel in a
        // backup whether or not the build they land in has this patch at all.
        Fingerprint(
            definingClass = INSTAGRAM_CLASS_DESCRIPTOR,
            name = "isPatchIncluded",
        ).method.returnEarly(true)

        // At the very top, where the address is still what was handed in: the method copies it
        // into the call a few instructions later, so rewriting the parameter in place is what
        // reaches everything downstream. Anything that is not an Instagram post, and everything
        // at all where no instance is set, comes back unchanged.
        openLinkFingerprint.method.addInstructions(
            0,
            """
                invoke-static { p1 }, $LINKS_CLASS_DESCRIPTOR->$REWRITE_METHOD
                move-result-object p1
            """,
        )

        // A tapped account is opened rather than rewritten, because there is no address that
        // reaches a mirrored feed — see `opensAccount`. Answered here, in front of the method
        // that decides what to do with a link, and the method returns before deciding anything.
        //
        // **What it returns does not matter.** Every caller of this one discards the answer:
        // `LinkHelper.y` calls it and returns void, the download receiver ignores it, and the
        // method's own recursive calls hand back a register of their own. So consuming the tap
        // is a matter of returning before Sync's dispatcher runs at all, not of the verdict.
        openLinkFingerprint.method.apply {
            addInstructionsWithLabels(
                0,
                """
                    invoke-static { p0, p1 }, $LINKS_CLASS_DESCRIPTOR->$OPENS_ACCOUNT_METHOD
                    move-result v0
                    if-eqz v0, :sync
                    const/4 v0, 0x0
                    return v0
                """,
                ExternalLabel("sync", getInstruction(0)),
            )
        }

        // The settings row, readied as a screen finishes loading its rows. Every screen comes
        // through here and one that does not hold the row is left alone.
        Fingerprint(
            definingClass = SETTINGS_SCREEN,
            name = "t3",
            parameters = listOf("I"),
            returnType = "V",
        ).method.apply {
            addInstructions(
                implementation!!.instructions.count() - 1,
                "invoke-static { p0 }, $SETTINGS_CLASS_DESCRIPTOR->$SETTLE_METHOD",
            )
        }

        // What a mirrored post cannot do, taken out of both kinds of menu Sync has. A sheet's
        // entry is answered as it is tapped and the reader told why; a row in the post's own
        // menu, which is a layout, is simply not drawn.
        val rowSays = optionSays(this)
        sheetTapFingerprints.forEach { fingerprint ->
            fingerprint.method.apply {
                val registers = implementation!!.registerCount
                if (registers < 3) {
                    throw PatchException("A sheet answers a tap with no register to borrow")
                }
                val sheet = registers - 2
                val row = registers - 1
                if (row > 15) {
                    throw PatchException("The row is in v$row, which a call cannot reach")
                }
                addInstructionsWithLabels(
                    0,
                    """
                        invoke-virtual { v$row }, $SELECTION_OPTION_CLASS->$rowSays()Ljava/lang/String;
                        move-result-object v0
                        invoke-static { v$sheet, v0 }, $MENUS_CLASS_DESCRIPTOR->$DECLINES_METHOD
                        move-result v0
                        if-eqz v0, :sync
                        return-void
                    """,
                    ExternalLabel("sync", getInstruction(0)),
                )
            }
        }

        // And which part of a profile to show, where a mirrored account has no comments of its
        // own: the instance knows its posts and nothing about comments it left elsewhere, so
        // that entry answered with `Error loading page: 404`. Its own sheet rather than the
        // list above, so the word `Comments` can never decline an entry in another one.
        if (profileSectionTitleFingerprint.method.definingClass != PROFILE_SECTION_CLASS) {
            throw PatchException("$PROFILE_SECTION_CLASS is not the profile's section sheet")
        }
        profileSectionFingerprint.method.apply {
            val registers = implementation!!.registerCount
            val sheet = registers - 2
            val row = registers - 1
            if (row > 15) {
                throw PatchException("The row is in v$row, which a call cannot reach")
            }
            addInstructionsWithLabels(
                0,
                """
                    invoke-virtual { v$row }, $SELECTION_OPTION_CLASS->$rowSays()Ljava/lang/String;
                    move-result-object v0
                    invoke-static { v$sheet, v0 }, $MENUS_CLASS_DESCRIPTOR->$DECLINES_SECTION_METHOD
                    move-result v0
                    if-eqz v0, :sync
                    return-void
                """,
                ExternalLabel("sync", getInstruction(0)),
            )
        }

        // And the order of the comments, which on a mirror is not a choice.
        if (commentSortTitleFingerprint.method.definingClass != COMMENT_SORT_CLASS) {
            throw PatchException("$COMMENT_SORT_CLASS is not the sheet that orders comments")
        }
        commentSortFingerprint.method.apply {
            val registers = implementation!!.registerCount
            val sheet = registers - 2
            val row = registers - 1
            if (row > 15) {
                throw PatchException("The row is in v$row, which a call cannot reach")
            }
            addInstructionsWithLabels(
                0,
                """
                    invoke-virtual { v$row }, $SELECTION_OPTION_CLASS->$rowSays()Ljava/lang/String;
                    move-result-object v0
                    invoke-static { v$sheet, v0 }, $MENUS_CLASS_DESCRIPTOR->$DECLINES_SORT_METHOD
                    move-result v0
                    if-eqz v0, :sync
                    invoke-virtual { v$sheet }, $COMMENT_SORT_CLASS->$CLOSE_SHEET
                    return-void
                """,
                ExternalLabel("sync", getInstruction(0)),
            )
        }

        // And the post's own menu, which is a layout: a row that cannot work is not drawn at
        // all. At the top, where `p1` is still the view that was handed in — it is reused as a
        // scratch local two instructions later, which once handed a patch the wrong object.
        postMenuFingerprint.method.apply {
            addInstructions(
                0,
                "invoke-static { p0, p1 }, $MENUS_CLASS_DESCRIPTOR->$TIDY_MENU_METHOD",
            )

            // And again, synchronously, the moment ButterKnife has bound the rows — before
            // anything has been measured. Hiding a row after that leaves Material settling the
            // sheet to the height it no longer has, so the menu opened tall and snapped down a
            // moment later. Every word this matches on is in the layout, under `rowTitle`, so
            // the rows can be read here; the feed row, whose words are written in code, is
            // reached by its field name instead. The deferred call above then finds its work
            // already done and only renames the author's row, which changes no heights.
            val bound = indexOfFirstInstructionOrThrow {
                opcode == Opcode.INVOKE_STATIC &&
                        getReference<MethodReference>()?.definingClass == BUTTER_KNIFE
            }
            addInstructions(
                bound + 1,
                "invoke-static { p0 }, $MENUS_CLASS_DESCRIPTOR->$SETTLE_ROWS_METHOD",
            )
        }

        // Every shape of feed row, settled where its description is written. That is the one
        // view all six holders bind and it is handed the post, so it is the way to reach a row
        // without knowing which of the six it is — the vote, save and reply buttons are
        // different classes on a card from the ones on a simple row, which is why the earlier
        // work reached only three of the six.
        //
        // The last of the five parameters is what decides whether Sync writes the score and the
        // comment count into the description at all: it is handed straight through to the
        // builder, where one `if-eqz` skips the line break, the score, the bullet and the count
        // together. Answering it is the whole of taking `0 points • 0 comments` off a mirror.
        postDescriptionFingerprint.method.apply {
            // **An instance method keeps `this` in a register of its own**, in front of the
            // parameters, and `parameters` does not count it — so the first register is one
            // lower than it is on a static. Reading it as a static put the flag at v14 of 14
            // and the class would not verify, which takes down every feed there is.
            val writes = implementation!!.registerCount - parameters.size - 1
            val post = writes + 1
            // The third parameter gates the subreddit and the fifth the counts. Both are handed
            // straight to the builder, where each is read in exactly one place.
            val feed = writes + 3
            val counts = writes + 5
            addInstructionsWithLabels(
                0,
                """
                    invoke-static { v$writes, v$post }, $ROWS_CLASS_DESCRIPTOR->$SETTLE_ROW_METHOD
                    invoke-static { v$post }, $ROWS_CLASS_DESCRIPTOR->$DRAWS_AS_A_MIRROR_METHOD
                    move-result v0
                    if-eqz v0, :sync
                    const/4 v$feed, 0x0
                    const/4 v$counts, 0x0
                """,
                ExternalLabel("sync", getInstruction(0)),
            )
        }

        // And the view a card or a slide keeps its counts in, which is not the description. It
        // is written last, so this goes in front of the return rather than at the top: the
        // words are read back and corrected, and there is only one return and nothing branching
        // to it.
        postStatsFingerprint.method.apply {
            val writes = implementation!!.registerCount - parameters.size - 1
            val returns = indexOfFirstInstructionOrThrow { opcode == Opcode.RETURN_VOID }
            addInstructions(
                returns,
                "invoke-static { v$writes, v${writes + 2} }, " +
                        "$ROWS_CLASS_DESCRIPTOR->$SETTLE_STATS_METHOD",
            )
        }

        // And whether the viewer is about to play a video of Reddit's, which it decides from
        // the address alone. A mirrored video borrows `v.redd.it` so that Sync draws it as
        // something to play at all, and the viewer reads the same borrowed host and goes
        // looking for a DASH manifest — answered 403, drawn as `COULD NOT LOAD VIDEO`, while
        // the very same file plays in the feed. Replaced rather than guarded, so the question
        // keeps its shape and every branch around it stays exactly where it was.
        videoSourceFingerprint.method.apply {
            val borrowed = indexOfFirstInstructionOrThrow {
                opcode == Opcode.CONST_STRING &&
                        getReference<StringReference>()?.string == A_REDDIT_VIDEO
            }
            val asks = indexOfFirstInstructionOrThrow(borrowed) {
                opcode == Opcode.INVOKE_VIRTUAL &&
                        getReference<MethodReference>()?.let {
                            it.definingClass == "Ljava/lang/String;" && it.name == "contains"
                        } == true
            }
            val address = (getInstruction(asks) as FiveRegisterInstruction).registerC
            replaceInstruction(
                asks,
                "invoke-static { v$address }, " +
                        "$VIEWS_CLASS_DESCRIPTOR->$READS_AS_REDDIT_VIDEO_METHOD",
            )
        }

        // And before the viewer dispatches by host at all. It knows Reddit, Twitter,
        // Streamable, Gfycat and Redgifs, and anything else falls through to being fetched as a
        // picture — which for a video is answered with `GLIDE FAILED TO GRAB THIS IMAGE`. A
        // mirrored video is a plain file on the reader's own instance, so it is sent straight
        // to the method the viewer already keeps for playing one.
        //
        // At index 0, where nothing can branch over it and the address is still the parameter.
        viewerDispatchFingerprint.method.apply {
            if (definingClass != THE_VIEWER) {
                throw PatchException("$THE_VIEWER is not the fragment that shows media")
            }
            addInstructionsWithLabels(
                0,
                """
                    invoke-static { p1 }, $VIEWS_CLASS_DESCRIPTOR->$PLAYS_DIRECTLY_METHOD
                    move-result v0
                    if-eqz v0, :sync
                    invoke-direct { p0, p1 }, $THE_VIEWER->$PLAYS_IT_PLAINLY(Ljava/lang/String;)V
                    return-void
                """,
                ExternalLabel("sync", getInstruction(0)),
            )
        }

        // And the chip that leaves a mirrored profile, wired as the row is dressed. At the
        // top, because `p1` is overwritten with the section chip's own text a few instructions
        // in; the row is dressed again on every change of sort, so this runs more than once.
        profileChipsDressedFingerprint.method.addInstructions(
            0,
            "invoke-static { p0, p1 }, $PROFILE_CLASS_DESCRIPTOR->$SETTLE_CHIPS_METHOD",
        )

        // And the `r/` a feed row writes in front of the name, which on a mirror is an
        // Instagram account rather than a subreddit.
        postHeaderFeedFingerprint.method.apply {
            val says = indexOfFirstInstructionOrThrow {
                opcode == Opcode.CONST_STRING &&
                        getReference<StringReference>()?.string == A_SUBREDDIT
            }
            val into = (getInstruction(says) as OneRegisterInstruction).registerA
            // The third parameter is the post. A static method keeps its parameters in the
            // registers above its locals, so they begin where the locals end.
            val post = implementation!!.registerCount - parameters.size + 2
            addInstructions(
                says + 1,
                "invoke-static/range { v$post .. v$post }, " +
                        "$BANNER_CLASS_DESCRIPTOR->$FEED_PREFIX_METHOD\n" +
                        "move-result-object v$into",
            )
        }

        // And the thread's own sheet, where Reply is the one thing that cannot work.
        commentActionsFingerprint.method.addInstructions(
            0,
            "invoke-static { p0, p1 }, $MENUS_CLASS_DESCRIPTOR->$TIDY_MENU_METHOD",
        )

        // And `karma` under a profile's name, which an Instagram account has none of.
        profileKarmaFingerprint.method.apply {
            val says = indexOfFirstInstructionOrThrow {
                opcode == Opcode.CONST_STRING &&
                        getReference<StringReference>()?.string == KARMA
            }
            val into = (getInstruction(says) as OneRegisterInstruction).registerA
            addInstructions(
                says + 1,
                "invoke-static { }, $BANNER_CLASS_DESCRIPTOR->$KARMA_WORD_METHOD\n" +
                        "move-result-object v$into",
            )

            // And the number in front of it, which this method appends raw. Right for karma
            // and unreadable for followers, so it is handed to Sync's own formatter first and
            // appended as a string instead. The register the count arrived in is written over,
            // since the method has none to spare — nothing reads it as a number afterwards.
            val appends = indexOfFirstInstructionOrThrow {
                opcode == Opcode.INVOKE_VIRTUAL &&
                        getReference<MethodReference>()?.let {
                            it.definingClass == STRING_BUILDER &&
                                    it.name == "append" &&
                                    it.parameterTypes.singleOrNull() == "I"
                        } == true
            }
            val builder = (getInstruction(appends) as FiveRegisterInstruction).registerC
            val count = (getInstruction(appends) as FiveRegisterInstruction).registerD
            replaceInstruction(
                appends,
                "invoke-virtual { v$builder, v$count }, " +
                        "$STRING_BUILDER->append(Ljava/lang/String;)$STRING_BUILDER",
            )
            addInstructions(
                appends,
                "invoke-static { v$count }, " +
                        "$BANNER_CLASS_DESCRIPTOR->$FOLLOWER_COUNT_METHOD\n" +
                        "move-result-object v$count",
            )
        }

        // The chip under a mirrored post, which should not look like something to press.
        // **At index 0, not before the return.** By the end of this method the register the
        // post arrived in holds a `Drawable`, so a call placed there is handed one where a post
        // is declared — which fails verification and takes the app down the moment any feed is
        // drawn, not at patch time. The extension defers its own work by a frame instead.
        votingChipFingerprint.method.addInstructions(
            0,
            "invoke-static { p0, p1 }, $CHIPS_CLASS_DESCRIPTOR->$SETTLE_CHIP_METHOD",
        )

        // The button that floats over the comments asking for a reply — the most inviting
        // control in the thread, for a reply that has nowhere to go. Taken away the moment it
        // is bound, which is the first point at which it exists: the thread was set while the
        // fragment was being created, so there is nothing to wait for.
        commentsBindingFingerprint.method.apply {
            val bound = indexOfFirstInstructionOrThrow {
                opcode == Opcode.IPUT_OBJECT &&
                    getReference<FieldReference>()?.name == THE_FAB_FIELD
            }
            val assignment = getInstruction<TwoRegisterInstruction>(bound)
            val fab = assignment.registerA
            val comments = assignment.registerB
            if (fab > 15 || comments > 15) {
                throw PatchException("The button is in v$fab, which a call cannot reach")
            }
            addInstructions(
                bound + 1,
                "invoke-static { v$comments, v$fab }, " +
                    "$VIEWS_CLASS_DESCRIPTOR->$SETTLE_REPLY_METHOD",
            )
        }

        // And the asking itself answered, since the navigation bar along the bottom raises the
        // same event from a view built somewhere else entirely.
        //
        // **The answer goes in `p1`, not `v0`.** The method holds two registers, so `v0` *is*
        // `p0` — writing a boolean there replaces the fragment itself and the class will not
        // verify. `p1` is the event, which Sync overwrites with its own first result two
        // instructions later, so it is free.
        replyAskedFingerprint.method.apply {
            addInstructionsWithLabels(
                0,
                """
                    invoke-static { p0 }, $VIEWS_CLASS_DESCRIPTOR->$DECLINES_REPLY_METHOD
                    move-result p1
                    if-eqz p1, :sync
                    return-void
                """,
                ExternalLabel("sync", getInstruction(0)),
            )
        }

        // The badges that follow the title. A mirrored post is marked locked and archived to
        // make Sync withhold voting, and then says so beside its own title — about a post that
        // nothing archived and nothing locked.
        //
        // **Each question is replaced, rather than the drawing skipped.** The method draws the
        // title first and the badges after, so a guard would have to sit between them — and the
        // branch that reaches that point is adjusted past whatever is inserted there, so a
        // guard put in the middle is jumped straight over. A call of the same shape in place of
        // the question leaves every branch exactly where it was.
        postBadgesFingerprint.method.apply {
            for ((asks, answer) in listOf(
                POST_IS_ARCHIVED to ARCHIVED_BADGE_METHOD,
                POST_IS_LOCKED to LOCKED_BADGE_METHOD,
            )) {
                val question = indexOfFirstInstructionOrThrow {
                    opcode == Opcode.INVOKE_VIRTUAL &&
                        getReference<MethodReference>()?.let {
                            it.definingClass == POST_CLASS && it.name == asks
                        } == true
                }
                val post = getInstruction<FiveRegisterInstruction>(question).registerC
                replaceInstruction(
                    question,
                    "invoke-static { v$post }, $VIEWS_CLASS_DESCRIPTOR->$answer",
                )
            }
        }

        // The badge drawn over the picture, which on a mirrored video reads "reddit" — the
        // price of handing the video to Sync under Reddit's own host so that it is played
        // rather than drawn as a link. At the top, before any of Sync's own tests.
        mediaBadgeFingerprint.method.apply {
            addInstructionsWithLabels(
                0,
                """
                    invoke-static { p0, p1 }, $VIEWS_CLASS_DESCRIPTOR->$SETTLE_BADGE_METHOD
                    move-result v0
                    if-eqz v0, :sync
                    return-void
                """,
                ExternalLabel("sync", getInstruction(0)),
            )
        }

        // The strip of buttons under a comment, which offers a vote, a save and a reply that
        // a mirror cannot carry.
        commentRowFingerprint.method.addInstructions(
            0,
            "invoke-static { p0, p1 }, " +
                "$VIEWS_CLASS_DESCRIPTOR->$SETTLE_COMMENT_ACTIONS_METHOD",
        )

        // The line under a feed's name saying how it is sorted, which above a mirrored post's
        // comments said "Top" — an order Instagram does not answer in. Every method that
        // writes the toolbar is covered, since any of them may be the last to run: a thread
        // says the feed it was opened from until its post arrives and is renamed afterwards.
        for (fills in listOf(
            toolbarFilledFingerprint,
            toolbarSortFingerprint,
            toolbarNamedFingerprint,
        )) {
            fills.method.addInstructions(
                0,
                "invoke-static { p0 }, $VIEWS_CLASS_DESCRIPTOR->$SETTLE_SORT_LABEL_METHOD",
            )
        }

        // And the save beside it, which Reddit stores against the account and so cannot hold.
        saveButtonFingerprint.method.addInstructions(
            0,
            "invoke-static { p0, p1 }, $CHIPS_CLASS_DESCRIPTOR->$SETTLE_SAVE_METHOD",
        )

        // The strip above the post, which says a mirrored one is archived. True about what the
        // reader cannot do and wrong about why, so the words are answered with the post in hand
        // and anything genuinely archived keeps Sync's own.
        threadNoticeFingerprint.method.apply {
            val says = indexOfFirstInstructionOrThrow {
                opcode == Opcode.CONST_STRING &&
                        getReference<StringReference>()?.string == ARCHIVED_NOTICE
            }
            val into = (getInstruction(says) as OneRegisterInstruction).registerA
            val thread = implementation!!.registerCount - parameters.size
            if (into != thread) {
                throw PatchException(
                    "The notice is built in v$into rather than over the thread in v$thread, " +
                            "so this no longer needs to keep it and the registers should be read " +
                            "again",
                )
            }

            // **The words are written over the thread's own register.** `const-string` here
            // targets the very register the thread arrived in, so a call placed after it is
            // handed the string twice and the class fails to verify — which takes the app down
            // the moment a thread is opened, not at patch time. The thread is copied into a
            // local that the branch just above has finished with, and the call reads that.
            val kept = 0
            addInstructions(says, "move-object v$kept, v$thread")
            val written = indexOfFirstInstructionOrThrow {
                opcode == Opcode.CONST_STRING &&
                        getReference<StringReference>()?.string == ARCHIVED_NOTICE
            }
            addInstructions(
                written + 1,
                "invoke-static { v$kept, v$into }, " +
                        "$BANNER_CLASS_DESCRIPTOR->$WORDING_METHOD\n" +
                        "move-result-object v$into",
            )
        }

        // A comment's score is written as "points", and a mirrored one carries likes. The same
        // method also writes what stands in where a score is not shown, which is where a
        // mirrored comment ends up when the instance has no session to read likes with.
        commentScoreFingerprint.method.apply {
            val hidden = indexOfFirstInstructionOrThrow {
                opcode == Opcode.CONST_STRING &&
                        getReference<StringReference>()?.string == SCORE_HIDDEN
            }
            val saidInstead = (getInstruction(hidden) as OneRegisterInstruction).registerA
            val about = (hidden downTo 0).firstNotNullOfOrNull { at ->
                val instruction = getInstruction(at)
                if (instruction.opcode == Opcode.INVOKE_VIRTUAL_RANGE &&
                    instruction.getReference<MethodReference>()?.name == ASKS_IF_HIDDEN
                ) {
                    (instruction as RegisterRangeInstruction).startRegister
                } else {
                    null
                }
            } ?: throw PatchException("Nothing asks whether the score is hidden")
            addInstructions(
                hidden + 1,
                "invoke-static/range { v$about .. v$about }, " +
                        "$BANNER_CLASS_DESCRIPTOR->$HIDDEN_WORD_METHOD\n" +
                        "move-result-object v$saidInstead",
            )
        }

        // And the bullet Sync writes in front of that score, which must go wherever the score
        // does. `Delimit comment scores` puts one there, and a mirrored comment with no likes
        // to show read `@name •  • 1h` — a bullet with nothing after it. Written over rather
        // than skipped, so the branch that already skips it when the setting is off stays
        // pointed exactly where it was.
        commentScoreFingerprint.method.apply {
            val delimits = indexOfFirstInstructionOrThrow {
                opcode == Opcode.CONST_STRING &&
                        getReference<StringReference>()?.string == DELIMITER
            }
            val into = (getInstruction(delimits) as OneRegisterInstruction).registerA
            val about = indexOfFirstInstructionOrThrow {
                opcode == Opcode.INVOKE_VIRTUAL_RANGE &&
                        getReference<MethodReference>()?.name == ASKS_IF_HIDDEN
            }.let { (getInstruction(it) as RegisterRangeInstruction).startRegister }
            addInstructions(
                delimits + 1,
                "invoke-static/range { v$about .. v$about }, " +
                        "$BANNER_CLASS_DESCRIPTOR->$DELIMITER_WORD_METHOD\n" +
                        "move-result-object v$into",
            )
        }

        commentScoreFingerprint.method.apply {
            val says = indexOfFirstInstructionOrThrow {
                opcode == Opcode.CONST_STRING &&
                        getReference<StringReference>()?.string == POINTS
            }
            // The model being drawn, taken from the instruction that reads its score rather
            // than from the parameters: the method is handed both the comment and its parent
            // and nothing says which way round they come.
            val drawn = (says downTo 0).firstNotNullOfOrNull { at ->
                val instruction = getInstruction(at)
                if (instruction.opcode == Opcode.INVOKE_VIRTUAL_RANGE &&
                    instruction.getReference<MethodReference>()?.name == READS_THE_SCORE
                ) {
                    (instruction as RegisterRangeInstruction).startRegister
                } else {
                    null
                }
            } ?: throw PatchException("Nothing reads the score before it is written")

            val into = (getInstruction(says) as OneRegisterInstruction).registerA
            // Range form, since the model sits well above v15 in a method of this size.
            addInstructions(
                says + 1,
                "invoke-static/range { v$drawn .. v$drawn }, " +
                        "$BANNER_CLASS_DESCRIPTOR->$SCORE_WORD_METHOD\n" +
                        "move-result-object v$into",
            )
        }

        // And the way out of the app, which *Open in browser* reaches. Rewritten rather than
        // blocked: an Instagram address handed over with no package named is taken by
        // Instagram's own app where it is installed, which is what the reader wanted.
        openExternallyFingerprint.method.addInstructions(
            0,
            """
                invoke-static { p1 }, $LINKS_CLASS_DESCRIPTOR->$TO_THE_INSTANCE_METHOD
                move-result-object p1
            """,
        )

        // And the link-post path, which does not pass through the method above. What it
        // answers is rewritten on the way out, at the single return every path reaches.
        postLinkFingerprint.method.apply {
            // **Every return, not the last instruction.** This one answers from four places
            // depending on what kind of post it is, so a call placed in front of the final
            // return would reach one of them and silently miss the rest — the same shape as
            // `M3`, where the branch that mattered jumped straight to the return.
            //
            // Taken from the end backwards, since inserting moves everything after it.
            val answers = implementation!!.instructions
                .withIndex()
                .filter { (_, instruction) -> instruction.opcode == Opcode.RETURN_OBJECT }
                .map { (at, _) -> at }
            if (answers.isEmpty()) {
                throw PatchException("The link-post address is answered from nowhere")
            }
            answers.reversed().forEach { at ->
                val answered = (getInstruction(at) as OneRegisterInstruction).registerA
                addInstructions(
                    at,
                    """
                        invoke-static { v$answered }, $LINKS_CLASS_DESCRIPTOR->$REWRITE_METHOD
                        move-result-object v$answered
                    """,
                )
            }
        }

        // And the other way: an address of ours names a post Reddit has never had, so it is
        // useless to whoever it is sent to. Every way Sync hands one out gets Instagram's own
        // address instead.
        handedOutFingerprints.forEach { (fingerprint, texts) ->
            val method = fingerprint.method
            val chars = method.parameters.map { it.type == "Ljava/lang/CharSequence;" }
            method.addInstructions(
                0,
                texts.joinToString("\n") { nth ->
                    val call = if (chars[nth]) OUTWARDS_CHARS_METHOD else OUTWARDS_TEXT_METHOD
                    """
                        invoke-static { p$nth }, $LINKS_CLASS_DESCRIPTOR->$call
                        move-result-object p$nth
                    """
                },
            )
        }
    }
}
