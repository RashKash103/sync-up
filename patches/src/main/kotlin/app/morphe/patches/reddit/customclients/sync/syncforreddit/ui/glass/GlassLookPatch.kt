package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.glass

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.settings.GatheredSettings
import app.morphe.patches.reddit.customclients.sync.syncforreddit.settings.answerTheScreenLookupWith
import app.morphe.patches.reddit.customclients.sync.syncforreddit.settings.settingsSearchPatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.swipe.applicationStartsFingerprint
import app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.theme.themeColoursPatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patches.util.requireExtensionMethods
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import org.w3c.dom.Element

private const val EXTENSION_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/ui/glass/GlassLook;"

private const val WATCH_METHOD = "watch(Landroid/app/Application;)V"
private const val CHIP_METHOD = "chip(Landroid/view/View;)V"
private const val CHOSEN_CHIP_METHOD = "chosenChip(Landroid/view/View;)V"
private const val STATUS_METHOD = "statusBand(Landroid/view/View;)V"

private const val SHEETS = "Lapp/morphe/extension/syncforreddit/ui/glass/GlassSheets;"

private const val DIALOGS = "Lapp/morphe/extension/syncforreddit/ui/glass/GlassDialogs;"

private const val VOTES = "Lapp/morphe/extension/syncforreddit/ui/glass/GlassVotes;"

private const val MATERIAL_CHIP = "Lcom/google/android/material/chip/Chip;"
private const val CONTENT_CHIP = "Lcom/laurencedawson/reddit_sync/ui/views/responsive/chips/ContentChip;"
private const val COORDINATOR =
    "Lcom/laurencedawson/reddit_sync/ui/views/transparent_status/CustomCoordinatorLayout;"

/** Where Sync colors one of its chips: `ContentChip.l0(Z)V`, which hands Material its colors. */
private val chipIsColoredFingerprint = Fingerprint(
    definingClass = CONTENT_CHIP,
    name = "l0",
    parameters = listOf("Z"),
    returnType = "V",
)

/**
 * Where Sync colors its floating button: `MonetFab`'s one method that hands Material a
 * background tint, along with the icon's color and the ripple's.
 */
private val fabIsColoredFingerprint = Fingerprint(
    definingClass = "Lcom/laurencedawson/reddit_sync/ui/views/monet/MonetFab;",
    parameters = listOf(),
    returnType = "V",
    custom = { method, _ ->
        method.implementation?.instructions?.any {
            (it as? com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction)
                ?.reference?.toString()?.contains("->setBackgroundTintList(") == true
        } == true
    },
)

/** Where Sync colors a chip as the one chosen, in its callout colors. */
private val chosenChipIsColoredFingerprint = Fingerprint(
    definingClass = CONTENT_CHIP,
    name = "n0",
    parameters = listOf("Z"),
    returnType = "V",
)

/** Where Sync's coordinator colors the band it draws under the status bar. */
private val statusBandIsColoredFingerprint = Fingerprint(
    definingClass = COORDINATOR,
    name = "n0",
    parameters = emptyList(),
    returnType = "V",
)

/** Where it fades that band in or out as the header scrolls. */
private val statusBandIsFadedFingerprint = Fingerprint(
    definingClass = COORDINATOR,
    name = "l0",
    parameters = listOf("F"),
    returnType = "V",
)

private const val KEY = "sync_up_look"
private const val MAIN_KEY = "${KEY}_glass"

/** The wash's color, under a key that begins as the theme's do, which is what Sync's row asks. */
private const val WASH_KEY = "sync_up_theme_glass_wash"

private const val COLOUR_ROW =
    "com.laurencedawson.reddit_sync.ui.preferences.defaults.monet.MonetDarkColorOverridePreference"

private const val MAIN_TITLE = "Glass look"
private const val MAIN_SUMMARY = "Lays the feed, posts, comments, and settings over a soft wash " +
    "of the theme's color as panes of glass, and gives the viewer and the album dark glass " +
    "controls"

/** The page's id, which no screen of Sync's own uses, and which the extension answers to. */
private const val SCREEN_ID = "8600"
private const val SCREEN_REFERENCE = "SYNC_UP_GLASS"
private const val SCREEN_XML = "cat_sync_up_glass"
private const val SCREEN = "Lapp/morphe/extension/syncforreddit/ui/glass/GlassScreen;"
private const val ICON = "outline_color_lens_24"

private const val CATEGORY_HEADER =
    "com.laurencedawson.reddit_sync.ui.preferences.defaults.CategoryHeaderPreference"
private const val CHECK_BOX =
    "com.laurencedawson.reddit_sync.ui.preferences.defaults.SyncCheckBoxPreference"
private const val LIST =
    "com.laurencedawson.reddit_sync.ui.preferences.defaults.SyncListPreference"
private const val ROW = "com.laurencedawson.reddit_sync.ui.preferences.defaults.SyncPreference"
private const val ROOT_ROW = "com.laurencedawson.reddit_sync.ui.preferences.custom.RootPreference"
private const val HEADER = "com.laurencedawson.reddit_sync.ui.preferences.HeaderPreference"

/** A row of the page: a switch, or a list of choices with the first of them the default. */
private sealed class Row(val key: String, val title: String)
private class Switch(key: String, title: String, val summary: String, val default: Boolean) :
    Row(key, title)
/** One of Sync's own color rows, copied from Theme management's highlight row. */
private class ColorRow(key: String, title: String) : Row(key, title)
private class Choice(key: String, title: String, val choices: List<Pair<String, String>>,
    val default: String) : Row(key, title)
/** A row opening a choice of its own when tapped, wired up as the page loads. */
private class Tap(key: String, title: String) : Row(key, title)

/** Every choice, matching what `GlassConfig` reads. */
private val PAGE = listOf(
    "What is glass" to listOf(
        Switch("${KEY}_feed", "Posts", "Each post in a feed as a pane of its own", true),
        Switch("${KEY}_comments", "Comments", "Each comment in a thread as a pane", true),
        Switch("${KEY}_header", "Header buttons and chips",
            "The buttons and chips at the top of a feed, and the chips under a post", true),
        Switch("${KEY}_settings", "Settings", "Each category of a settings page as a card", true),
        Switch("${KEY}_media", "Viewer and album",
            "Dark glass controls over pictures and videos, and rounded tiles in an album", true),
        Choice("${KEY}_media_panes", "Viewer panes", listOf(
            "solid" to "Solid", "glass" to "Glass", "clear" to "Nearly clear",
            "none" to "Buttons only"), "glass"),
        Switch("${KEY}_sheets", "Menus and sheets",
            "Sync's sheets as glass panes floating a little in from the edges", true),
        Switch("${KEY}_dialogs", "Dialogs and pop-ups",
            "Sync's dialogs, and the ones these patches add, as panes of glass", true),
        Switch("${KEY}_writing", "Writing",
            "Writing a comment, a reply, or a message on a pane of glass, with the formatting " +
                "buttons floating beneath it", true),
    ),
    "Glass" to listOf(
        Choice("${KEY}_corners", "Corners", listOf(
            "square" to "Nearly square", "small" to "Slightly rounded", "medium" to "Rounded",
            "large" to "Very rounded", "extra_large" to "Round"), "medium"),
        Choice("${KEY}_opacity", "Opacity in light mode", listOf(
            "light" to "See-through", "medium" to "Balanced", "strong" to "Milky"), "medium"),
        Choice("${KEY}_dark_opacity", "Opacity in dark mode", listOf(
            "dimmest" to "Dimmest", "dim" to "Dim", "balanced" to "Balanced",
            "bright" to "Bright"), "dim"),
        Choice("${KEY}_spacing", "Spacing", listOf(
            "tight" to "Tight", "normal" to "Normal", "roomy" to "Roomy"), "normal"),
        Switch("${KEY}_edge", "Light edge", "A fine bright line around each pane", true),
        Switch("${KEY}_frosted", "Frosted posts",
            "Blurs what is behind each post. Android 17 QPR2 and later", false),
    ),
    "Wash" to listOf(
        Tap("${KEY}_wash_amount", "Strength"),
        ColorRow(WASH_KEY, "Color"),
    ),
    "Motion" to listOf(
        Switch("${KEY}_motion", "Motion", "Turn all of the movement below on or off", true),
        Switch("${KEY}_arrive", "Posts arriving",
            "Posts move into place as they come onto the screen", true),
        Choice("${KEY}_arrival", "How posts arrive", listOf(
            "rise_scale" to "Rise and grow", "rise" to "Rise", "scale" to "Grow",
            "fade" to "Fade"), "rise_scale"),
        Choice("${KEY}_speed", "Speed", listOf(
            "slow" to "Slow", "normal" to "Normal", "fast" to "Fast"), "normal"),
        Switch("${KEY}_press", "Press", "Cards, chips, and buttons sink as they are pressed", true),
        Switch("${KEY}_morphs", "Morphing icons",
            "A button whose icon changes, such as play and pause, morphs from one to the other",
            true),
        Switch("${KEY}_waves", "Ripples",
            "Voting or saving sends a ripple across the post, which comes back off its edges", true),
        Choice("${KEY}_depth", "How far a press sinks", listOf(
            "subtle" to "A little", "normal" to "Some", "deep" to "A lot"), "normal"),
    ),
)

/** The page, the main switch on General, and the row there leading to the page. */
private val glassLookSettingsPatch = resourcePatch(
    description = "Adds the glass look's switch to General, and its page of choices.",
) {
    dependsOn(settingsSearchPatch)

    execute {
        GatheredSettings.page(
            MAIN_TITLE,
            "Turn on the glass look, and shape it",
            ICON,
            reference = SCREEN_REFERENCE,
            files = listOf("res/xml/$SCREEN_XML.xml"),
        )
        GatheredSettings.notGathered(MAIN_KEY)
        GatheredSettings.searchOn(SCREEN_XML, MAIN_TITLE, ICON, reference = SCREEN_REFERENCE)

        document("res/values/integers.xml").use { document ->
            val resources = document.getElementsByTagName("resources").item(0) as Element
            val id = document.createElement("integer")
            id.setAttribute("name", SCREEN_REFERENCE)
            id.appendChild(document.createTextNode(SCREEN_ID))
            resources.appendChild(id)
        }

        document("res/values/arrays.xml").use { document ->
            val resources = document.getElementsByTagName("resources").item(0) as Element
            fun array(name: String, items: List<String>) {
                val array = document.createElement("string-array")
                array.setAttribute("name", name)
                items.forEach {
                    val item = document.createElement("item")
                    item.appendChild(document.createTextNode(it))
                    array.appendChild(item)
                }
                resources.appendChild(array)
            }
            PAGE.flatMap { it.second }.filterIsInstance<Choice>().forEach {
                array("${it.key}_entries", it.choices.map { choice -> choice.second })
                array("${it.key}_values", it.choices.map { choice -> choice.first })
            }
        }

        // Built line by line: an indented template is trimmed after what goes into it, which
        // would put spaces in front of the declaration.
        get("res/xml/$SCREEN_XML.xml").writeText(
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
                "<PreferenceScreen xmlns:android=\"http://schemas.android.com/apk/res/android\"\n" +
                "    xmlns:app=\"http://schemas.android.com/apk/res-auto\">\n" +
                "    <$HEADER app:title=\"$MAIN_TITLE\" />\n" +
                "</PreferenceScreen>\n",
        )
        // Sync's own highlight row, whose attributes a color row of ours copies so that it is
        // drawn and behaves exactly as Sync's do.
        val model = document("res/xml/cat_monet_advanced.xml").use { theme ->
            val rows = theme.getElementsByTagName(COLOUR_ROW)
            val found = (0 until rows.length).map { rows.item(it) as Element }
                .firstOrNull { it.getAttribute("android:key") == "monet_override_dark_link_color" }
                ?: throw PatchException("Theme management has no highlight color row to copy")
            (0 until found.attributes.length).map { found.attributes.item(it) }
                .associate { it.nodeName to it.nodeValue }
        }

        document("res/xml/$SCREEN_XML.xml").use { document ->
            val screen = document.getElementsByTagName("PreferenceScreen").item(0) as Element
            fun Element.add(row: Row) {
                val element = when (row) {
                    is Switch -> document.createElement(CHECK_BOX).apply {
                        setAttribute("android:summary", row.summary)
                        setAttribute("android:defaultValue", row.default.toString())
                    }
                    is ColorRow -> document.createElement(COLOUR_ROW).apply {
                        model.forEach { (name, value) -> setAttribute(name, value) }
                        listOf("app:title", "android:title").filter { hasAttribute(it) }
                            .ifEmpty { listOf("android:title") }
                            .forEach { setAttribute(it, row.title) }
                        // The row leaves room for an icon whether it has one or not.
                        val drawn = "@drawable/$ICON"
                        listOf("app:icon", "android:icon").filter { hasAttribute(it) }
                            .ifEmpty { listOf("app:icon") }
                            .forEach { setAttribute(it, drawn) }
                    }
                    is Tap -> document.createElement(ROW).apply {
                        setAttribute("android:summary", " ")
                    }
                    is Choice -> document.createElement(LIST).apply {
                        setAttribute("android:summary", "%s")
                        setAttribute("android:entries", "@array/${row.key}_entries")
                        setAttribute("android:entryValues", "@array/${row.key}_values")
                        setAttribute("android:defaultValue", row.default)
                    }
                }
                element.setAttribute("android:key", row.key)
                element.setAttribute("android:title", row.title)
                if (row.key != MAIN_KEY) {
                    element.setAttribute("android:dependency", MAIN_KEY)
                }
                appendChild(element)
            }
            screen.add(Switch(MAIN_KEY, MAIN_TITLE, MAIN_SUMMARY, false))
            PAGE.forEach { (heading, rows) ->
                val category = document.createElement("PreferenceCategory")
                document.createElement(CATEGORY_HEADER).let { header ->
                    header.setAttribute("app:categoryTitle", heading)
                    category.appendChild(header)
                }
                rows.forEach { category.add(it) }
                screen.appendChild(category)
            }
        }

        document("res/xml/cat_general.xml").use { document ->
            val headers = document.getElementsByTagName(CATEGORY_HEADER)
            val gestures = (0 until headers.length).map { headers.item(it) as Element }
                .firstOrNull { it.getAttribute("app:categoryTitle") == "Gestures" }
                ?.parentNode as? Element
                ?: throw PatchException("No Gestures category to put the glass look's rows after")
            val category = document.createElement("PreferenceCategory")
            document.createElement(CATEGORY_HEADER).let { header ->
                header.setAttribute("app:categoryTitle", MAIN_TITLE)
                category.appendChild(header)
            }
            document.createElement(CHECK_BOX).let { row ->
                row.setAttribute("android:key", MAIN_KEY)
                row.setAttribute("android:title", MAIN_TITLE)
                row.setAttribute("android:summary", MAIN_SUMMARY)
                row.setAttribute("android:defaultValue", "false")
                category.appendChild(row)
            }
            document.createElement(ROOT_ROW).let { row ->
                row.setAttribute("android:title", "Customize the glass look")
                row.setAttribute("android:summary",
                    "Which parts are glass, corners, opacity, the wash, and motion")
                row.setAttribute("app:custom_icon", "@drawable/$ICON")
                row.setAttribute("app:preference_ref", "@integer/$SCREEN_REFERENCE")
                category.appendChild(row)
            }
            gestures.parentNode.insertBefore(category, gestures.nextSibling)
        }
    }
}

/** Adds a call to the extension before every return of a method that returns nothing. */
internal fun MutableMethod.callBeforeEachReturn(call: String) {
    val returns = instructions
        .withIndex()
        .filter { it.value.opcode == Opcode.RETURN_VOID }
        .map { it.index }
        .reversed()
    returns.forEach { addInstruction(it, call) }
}

@Suppress("unused")
val glassLookPatch = bytecodePatch(
    name = "Glass look",
    description = "Adds a setting under Settings > General that redraws Sync in glass: posts, " +
            "comments, and settings as panes over a soft wash of the theme's color, glass " +
            "buttons and chips, dark glass controls in the viewer and the album, and gentle " +
            "motion, each of which can be shaped or turned off. Off until turned on.",
    default = true,
) {
    category("5. Interface")

    // The wash's color row is one of Sync's own, which only knows a key of ours where the
    // theme's colors have taught it.
    dependsOn(sharedExtensionPatch, glassLookSettingsPatch, themeColoursPatch)

    compatibleWith(*SyncForRedditCompatible)

    execute {
        requireExtensionMethods(
            "$SCREEN->screenFor(I)Lpa/d;",
            "$SCREEN->titleFor(I)Ljava/lang/String;",
            "$EXTENSION_CLASS_DESCRIPTOR->$WATCH_METHOD",
            "$EXTENSION_CLASS_DESCRIPTOR->$CHIP_METHOD",
            "$EXTENSION_CLASS_DESCRIPTOR->$CHOSEN_CHIP_METHOD",
            "$EXTENSION_CLASS_DESCRIPTOR->fab(Landroid/view/View;)V",
            "$EXTENSION_CLASS_DESCRIPTOR->$STATUS_METHOD",
            "$SHEETS->sheet(Ljava/lang/Object;Landroid/view/View;)V",
            "$SHEETS->dialog(Ljava/lang/Object;Landroid/view/View;)V",
            "$SHEETS->composer(Ljava/lang/Object;Landroid/view/View;)V",
            "$DIALOGS->dress(Landroid/app/Dialog;)V",
            "$VOTES->tapped(Landroid/view/View;)V",
            "$VOTES->colored(Landroid/view/View;Z)V",
        )

        // Built by the settings by name, so it has to be public with a public constructor.
        classDefByOrNull(SCREEN)?.takeIf { AccessFlags.PUBLIC.isSet(it.accessFlags) }
            ?: throw PatchException("$SCREEN is not public, so it cannot be built")
        answerTheScreenLookupWith(SCREEN)

        // The extension calls Material's chip through a compile-only stub, so a build where any
        // of the three has moved fails here rather than on a device.
        val chip = classDefByOrNull(MATERIAL_CHIP)
            ?: throw PatchException("Material's chip is not there")
        listOf(
            "N" to "Landroid/content/res/ColorStateList;",
            "S" to "Landroid/content/res/ColorStateList;",
            "T" to "F",
        ).forEach { (name, parameter) ->
            if (chip.methods.none {
                    it.name == name && it.returnType == "V" &&
                        it.parameterTypes.joinToString("") == parameter &&
                        it.accessFlags and AccessFlags.PUBLIC.value != 0
                }
            ) {
                throw PatchException("$MATERIAL_CHIP->$name($parameter)V is not there")
            }
        }

        // A chip ignores a background given from outside, so it is given glass through its own
        // setters, straight after Sync colors it.
        chipIsColoredFingerprint.method.callBeforeEachReturn(
            "invoke-static { p0 }, $EXTENSION_CLASS_DESCRIPTOR->$CHIP_METHOD",
        )
        chosenChipIsColoredFingerprint.method.callBeforeEachReturn(
            "invoke-static { p0 }, $EXTENSION_CLASS_DESCRIPTOR->$CHOSEN_CHIP_METHOD",
        )

        // The floating button, in the bottom bar's color, straight after Sync colors it.
        fabIsColoredFingerprint.method.callBeforeEachReturn(
            "invoke-static { p0 }, $EXTENSION_CLASS_DESCRIPTOR->fab(Landroid/view/View;)V",
        )

        // The band Sync's coordinator draws under the status bar, as it is colored and as it is
        // faded in with the header scrolling away. Both set the paints' opacity afresh.
        listOf(statusBandIsColoredFingerprint, statusBandIsFadedFingerprint).forEach {
            it.method.callBeforeEachReturn(
                "invoke-static { p0 }, $EXTENSION_CLASS_DESCRIPTOR->$STATUS_METHOD",
            )
        }

        // Every one of Sync's sheets, as it is given its view. A sheet is a window of its own,
        // which the watching of screens does not reach.
        Fingerprint(
            definingClass = "Ls9/f;",
            name = "o2",
            parameters = listOf("Landroid/view/View;", "Landroid/os/Bundle;"),
            returnType = "V",
        ).method.addInstruction(
            0,
            "invoke-static { p0, p1 }, $SHEETS->sheet(Ljava/lang/Object;Landroid/view/View;)V",
        )

        // The account switcher, a dialog of its own rather than one of Sync's sheets, as it
        // builds its view: before each return, handing over the fragment and the view returned.
        Fingerprint(
            definingClass = "Lcom/laurencedawson/reddit_sync/ui/fragment_dialogs/AccountPickerFragment;",
            name = "T1",
            returnType = "Landroid/view/View;",
        ).method.apply {
            instructions.withIndex()
                .filter { it.value.opcode == Opcode.RETURN_OBJECT }
                .map { it.index to (it.value as OneRegisterInstruction).registerA }
                .reversed()
                .forEach { (index, register) ->
                    addInstruction(
                        index,
                        "invoke-static { p0, v$register }, " +
                            "$SHEETS->dialog(Ljava/lang/Object;Landroid/view/View;)V",
                    )
                }
        }

        // Sync's writing screens, a window of their own, as their view is made.
        Fingerprint(
            definingClass = "Lcom/laurencedawson/reddit_sync/ui/fragment_dialogs/EditFragment;",
            name = "o2",
            parameters = listOf("Landroid/view/View;", "Landroid/os/Bundle;"),
            returnType = "V",
        ).method.addInstruction(
            0,
            "invoke-static { p0, p1 }, $SHEETS->composer(Ljava/lang/Object;Landroid/view/View;)V",
        )

        // A vote on a card, the moment it is tapped: Sync plays its flash first and votes
        // after, and the vote is shown at once instead.
        Fingerprint(
            definingClass = "Lcom/laurencedawson/reddit_sync/ui/util/animation/recycler/helper/AnimationHelper;",
            name = "performAnimatedPostAction",
            parameters = listOf("Landroid/content/Context;", "Lxa/d;", "I", "Landroid/view/View;",
                "Landroid/widget/ImageButton;"),
            returnType = "V",
        ).method.addInstruction(0, "invoke-static { p4 }, $VOTES->tapped(Landroid/view/View;)V")

        // The same from the buttons that open under a row in List, Compact, and Smaller cards.
        Fingerprint(
            definingClass = "Lcom/laurencedawson/reddit_sync/ui/viewholders/posts/compact/CompactHolder;",
            name = "onExpandedButtonPressed",
            parameters = listOf("Landroid/view/View;"),
            returnType = "V",
        ).method.addInstruction(0, "invoke-static { p1 }, $VOTES->tapped(Landroid/view/View;)V")

        // What Sync last colored each vote arrow for, so a tap knows which way it goes.
        listOf("UpvoteButton", "DownvoteButton").forEach { button ->
            Fingerprint(
                definingClass = "Lcom/laurencedawson/reddit_sync/ui/views/buttons/$button;",
                name = "f",
                parameters = listOf("Z"),
                returnType = "V",
            ).method.addInstruction(
                0,
                "invoke-static { p0, p1 }, $VOTES->colored(Landroid/view/View;Z)V",
            )
        }

        // Every dialog of Sync's, as its builder makes it, after Material has given it its own
        // background: Material's builder, and the plain one Sync uses a few times.
        listOf(
            "Lcom/google/android/material/dialog/MaterialAlertDialogBuilder;",
            "Landroidx/appcompat/app/b\$a;",
        ).forEach { builder ->
            Fingerprint(
                definingClass = builder,
                name = "a",
                parameters = listOf(),
                returnType = "Landroidx/appcompat/app/b;",
            ).method.apply {
                instructions.withIndex()
                    .filter { it.value.opcode == Opcode.RETURN_OBJECT }
                    .map { it.index to (it.value as OneRegisterInstruction).registerA }
                    .reversed()
                    .forEach { (index, register) ->
                        addInstruction(
                            index,
                            "invoke-static { v$register }, $DIALOGS->dress(Landroid/app/Dialog;)V",
                        )
                    }
            }
        }

        // Before any window exists, so the first screen is watched too.
        applicationStartsFingerprint.method.addInstruction(
            0,
            "invoke-static { p0 }, $EXTENSION_CLASS_DESCRIPTOR->$WATCH_METHOD",
        )
    }
}
