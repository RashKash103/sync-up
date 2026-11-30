package com.laurencedawson.reddit_sync.ui.fragment_dialogs.bottom.material_dialogs.base;

/**
 * Sync's own bottom sheet for typing one thing in: a heading, a labelled field, and a button.
 *
 * <p>Sync's <i>Report</i> box (<code>Lt9/y1;</code>) is one of these and overrides exactly four
 * members, which is the whole contract. Three of them — {@code getTitle}, {@code b} and
 * {@code c} — are abstract on the interface this class carries (<code>Lv9/b;</code>) and are
 * left unimplemented here, so a subclass must supply all three.
 *
 * <p>It is shown the way every one of Sync's sheets is shown, through {@link s9.g}, which
 * reaches a class by {@code Class.newInstance()} and tags it by its simple name. So a sheet of
 * ours needs nothing of Sync's beyond being public with a public no-argument constructor.
 *
 * <p>Compile only, and named as the app names it. Only what is used is declared.
 */
public abstract class AbstractInputDialogBottomSheet {
    /**
     * Called with what was typed, once the reader has pressed the button or the keyboard's
     * action. Sync's own report box sends the report from here and then closes itself.
     */
    public void F4(String typed) {
        throw new UnsupportedOperationException("Stub");
    }

    /** @return What the sheet was given when it was shown. */
    public String V3() {
        throw new UnsupportedOperationException("Stub");
    }

    /** Closes the sheet. Declared on the androidx base, which the minifier renamed. */
    public void x3() {
        throw new UnsupportedOperationException("Stub");
    }
}
