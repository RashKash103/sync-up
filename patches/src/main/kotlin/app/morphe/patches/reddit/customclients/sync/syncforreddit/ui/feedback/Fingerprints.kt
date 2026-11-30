package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.feedback

import app.morphe.patcher.Fingerprint

/** Where Sync shows its sheets from. Every one of them is handed a fragment manager. */
internal const val SHEET_HELPER_CLASS = "Ls9/g;"

internal const val FRAGMENT_MANAGER = "Landroidx/fragment/app/FragmentManager;"

/** The post menu, after its rows exist and after it has finished hiding the ones it hides. */
internal val postMenuBuiltFingerprint = Fingerprint(
    definingClass =
        "Lcom/laurencedawson/reddit_sync/ui/fragment_dialogs/bottom/PostMoreBottomSheetFragment;",
    name = "o2",
    parameters = listOf("Landroid/view/View;", "Landroid/os/Bundle;"),
)

internal const val SELECTION_OPTION_CLASS =
    "Lcom/laurencedawson/reddit_sync/ui/fragment_dialogs/bottom/material_dialogs/base/" +
            "AbstractSelectionDialogBottomSheet${'$'}h;"

/**
 * Where the selection sheet answers a tapped row.
 *
 * <p>This is the same method `Offer reasons when reporting` hooks, and both inject at the top.
 * Whichever lands second is simply asked first, and each declines a row that is not its own —
 * which is why no two of our lists may ever offer the same words.
 */
internal val rowChosenFingerprint = Fingerprint(
    definingClass = "Lt9/z1;",
    name = "r0",
    parameters = listOf(SELECTION_OPTION_CLASS),
    returnType = "V",
)

/** The sheet's own heading, which says "Report reasons" and is wrong while ours is up. */
internal val sheetTitleFingerprint = Fingerprint(
    definingClass = "Lt9/z1;",
    name = "getTitle",
    parameters = emptyList(),
    returnType = "Ljava/lang/String;",
)
