package app.morphe.extension.syncforreddit.ui.profile;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.text.style.URLSpan;
import android.text.util.Linkify;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.laurencedawson.reddit_sync.ui.views.core.MaterialRow;

import java.lang.ref.WeakReference;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.syncforreddit.mirrored.Mirrored;
import app.morphe.extension.syncforreddit.mirrored.MirroredAbout;
import app.morphe.extension.syncforreddit.ui.Ids;
import app.morphe.extension.syncforreddit.ui.ScreenMap;
import app.morphe.extension.syncforreddit.ui.expressive.ProfileParts;
import app.morphe.extension.syncforreddit.ui.glass.GlassLook;

/**
 * The profile's pages of ours, drawn over the feed in the feed's own frame: About,
 * Communities, and Messages.
 *
 * <p>Each page is a scrolling view inside the frame Sync's app bar scrolls with, so scrolling it
 * collapses the header just as scrolling the feed does. The feed is left loaded underneath, and
 * a page is kept once made, so going from one tab to another and back finds each where it was
 * left.
 *
 * <p>What a page is made of is Sync's own: its rows, its chips, and its trophies sheet. How a
 * section of it is drawn is the style's: flat and across the screen in Stock, as a feed is; a
 * pane in Glass; and in Expressive a heading over a group of segments, as in the settings.
 */
final class ProfilePages {
    private static final String PAGES = "sync_up_profile_pages";

    private static final ExecutorService asking = Executors.newSingleThreadExecutor();

    /** The pages made for each app bar's profile, by what each is. */
    private static final Map<View, Map<String, ScrollView>> made = new ScreenMap<>();

    /** What is hidden under a page, for that and nothing else to be shown again. */
    private static final Map<View, Boolean> covered = new ScreenMap<>();

    private ProfilePages() {
    }

    static void hide(ViewGroup appBar) {
        ViewGroup frame = feedFrame(appBar);
        View pages = frame == null ? null : frame.findViewWithTag(PAGES);
        if (pages != null && pages.getVisibility() != View.GONE) {
            pages.setVisibility(View.GONE);
            feedShown(frame, true);
        }
    }

    /** Takes every page away, for another profile, another style, or no profile at all. */
    static void forget(ViewGroup appBar) {
        made.remove(appBar);
        ViewGroup frame = feedFrame(appBar);
        View pages = frame == null ? null : frame.findViewWithTag(PAGES);
        if (pages != null) {
            boolean covering = pages.getVisibility() == View.VISIBLE;
            frame.removeView(pages);
            if (covering) feedShown(frame, true);
        }
    }

    /**
     * Puts the feed away while a page is over it, and back after. The page has no background of
     * its own, so a style's backdrop shows through it rather than the feed.
     */
    private static void feedShown(ViewGroup frame, boolean shown) {
        for (int i = 0; i < frame.getChildCount(); i++) {
            View child = frame.getChildAt(i);
            if (PAGES.equals(child.getTag())) {
                continue;
            }
            // The inbox shares the frame, and is put away and shown by Sync, so only what was
            // hidden here is shown again, and only where Sync has not put it away since.
            if (!shown && child.getVisibility() == View.VISIBLE) {
                child.setVisibility(View.INVISIBLE);
                covered.put(child, true);
            } else if (shown && covered.remove(child) != null
                    && child.getVisibility() == View.INVISIBLE) {
                child.setVisibility(View.VISIBLE);
            }
        }
    }

    static boolean glass() {
        try {
            return app.morphe.extension.syncforreddit.ui.glass.GlassConfig.styled();
        } catch (Throwable ex) {
            return false;
        }
    }

    /**
     * @param moved Whether a tab was tapped to get here, which fades the page in.
     * @param chips The chip row of the profile, for what is still done by a chip of Sync's.
     */
    static void show(ViewGroup appBar, String page, String name, boolean moved,
                     @Nullable View chips) {
        ViewGroup frame = feedFrame(appBar);
        if (frame == null) {
            Logger.printInfo(() -> "profile tabs: no feed frame to draw " + page + " in");
            return;
        }
        Context context = frame.getContext();
        FrameLayout pages = frame.findViewWithTag(PAGES);
        if (pages == null) {
            pages = new FrameLayout(context);
            pages.setTag(PAGES);
            pages.setClickable(true);
            frame.addView(pages, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        if (pages.getVisibility() != View.VISIBLE) pages.setVisibility(View.VISIBLE);
        if (frame.getChildAt(frame.getChildCount() - 1) != pages) pages.bringToFront();
        feedShown(frame, false);

        Map<String, ScrollView> kept = made.get(appBar);
        if (kept == null) {
            kept = new HashMap<>();
            made.put(appBar, kept);
        }
        ScrollView scroll = kept.get(page);
        if (scroll == null) {
            scroll = make(context, page, name, chips);
            pages.addView(scroll, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            kept.put(page, scroll);
        }
        for (ScrollView other : kept.values()) {
            other.setVisibility(other == scroll ? View.VISIBLE : View.GONE);
        }
        if (moved) {
            scroll.setAlpha(0f);
            scroll.animate().alpha(1f).setDuration(180).start();
        }
    }

    /** The page showing goes back to its top, or is asked for again where it is there already. */
    static void toTheTop(ViewGroup appBar) {
        Map<String, ScrollView> kept = made.get(appBar);
        if (kept == null) {
            return;
        }
        for (ScrollView page : kept.values()) {
            if (page.getVisibility() == View.VISIBLE) {
                page.smoothScrollTo(0, 0);
            }
        }
    }

    /**
     * A page, which takes a drag up or down wherever it begins. Android's own leaves one that
     * begins on a link or a button alone where everything already fits, there being nothing to
     * scroll, and the header could then be neither closed nor opened from a short page.
     */
    private static final class Page extends ScrollView {
        Page(Context context) {
            super(context);
        }

        @Override
        public boolean onInterceptTouchEvent(android.view.MotionEvent event) {
            asking = true;
            try {
                return super.onInterceptTouchEvent(event);
            } finally {
                asking = false;
            }
        }

        private boolean asking;

        @Override
        public boolean canScrollVertically(int direction) {
            return asking || super.canScrollVertically(direction);
        }
    }

    private static ScrollView make(Context context, String page, String name,
                                   @Nullable View chips) {
        ScrollView scroll = new Page(context);
        scroll.setFillViewport(true);
        scroll.setNestedScrollingEnabled(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        // Room under the last of it for whatever floats over the foot of the screen.
        column.setPadding(0, 0, 0, ProfileTabs.dp(context, 120));
        scroll.addView(column, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        switch (page) {
            case ProfileTabs.ABOUT:
                about(column, name, chips);
                break;
            case ProfileTabs.COMMUNITIES:
                communities(column, name);
                break;
            case ProfileTabs.CONVERSATION:
                messages(column, name);
                break;
            default:
                break;
        }
        return scroll;
    }

    // ---- About ----

    private static void about(LinearLayout column, String name, @Nullable View chips) {
        Context context = column.getContext();
        if (ProfileTabs.isMirrored(name)) {
            aboutMirrored(column, name);
            return;
        }
        View waiting = waiting(column);
        // Not kept by the page: the chip row belongs to Sync, which may make another.
        WeakReference<View> row = new WeakReference<>(chips);

        asking.execute(() -> {
            ProfileData.About about = ProfileData.about(name);
            List<ProfileData.Trophy> trophies = ProfileData.trophies(name);
            ProfileData.Activity activity = ProfileData.activity(name);
            column.post(() -> {
                column.removeView(waiting);
                if (about == null) {
                    LinearLayout none = section(column, "Account");
                    words(none, "Reddit didn't say anything about this account.", true);
                    settle(none);
                } else {
                    if (!about.bio.trim().isEmpty()) {
                        LinearLayout bio = section(column, "Bio");
                        linkify(words(bio, "", false), about.bio.trim());
                        settle(bio);
                    }
                    account(section(column, "Account"), about, trophies, activity, row);
                }
                note(section(column, "Private note"), context, name);
            });
        });
    }

    private static void account(LinearLayout account, ProfileData.About about,
                                List<ProfileData.Trophy> trophies,
                                @Nullable ProfileData.Activity activity,
                                WeakReference<View> chips) {
        if (about.created > 0) {
            row(account, "outline_cake_24", "On Reddit for " + Ages.span(about.created),
                    "Since " + DateFormat.getDateInstance(DateFormat.LONG)
                            .format(new Date(about.created * 1000)), null);
        }
        if (activity != null && activity.newest > 0) {
            row(account, "outline_access_time_24", "Last active " + Ages.ago(activity.newest),
                    "Their latest public post or comment", null);
        }
        row(account, "outline_trending_up_24",
                Ages.count(about.postKarma + about.commentKarma) + " karma",
                Ages.count(about.postKarma) + " from posts, "
                        + Ages.count(about.commentKarma) + " from comments", null);
        if (!trophies.isEmpty()) {
            StringBuilder names = new StringBuilder();
            for (ProfileData.Trophy trophy : trophies) {
                if (names.length() > 0) names.append(", ");
                names.append(trophy.name);
                if (names.length() > 120) break;
            }
            // Sync's own sheet of them, through its own chip.
            row(account, "trophy_variant_outline",
                    trophies.size() + (trophies.size() == 1 ? " trophy" : " trophies"),
                    names.toString(), () -> {
                        View group = chips.get();
                        View chip = group instanceof ViewGroup
                                ? ProfileMenu.chipNamed((ViewGroup) group, "chipTrophy") : null;
                        if (chip != null) chip.performClick();
                    });
        }
        settle(account);
    }

    /** How long to wait for the instance, which the profile's header asked as it opened. */
    private static final long MIRROR_WAIT_MS = 20_000;

    /** An account on X or Instagram, from everything the mirror said about it. */
    private static void aboutMirrored(LinearLayout column, String name) {
        Context context = column.getContext();
        View waiting = waiting(column);
        asking.execute(() -> {
            MirroredAbout about = MirroredAbout.waitFor(name, MIRROR_WAIT_MS);
            column.post(() -> {
                column.removeView(waiting);
                if (about == null) {
                    LinearLayout none = section(column, "Account");
                    words(none, "Your mirror didn't say anything about this account.", true);
                    settle(none);
                } else {
                    if (!about.bio.isEmpty()) {
                        LinearLayout bio = section(column, "Bio");
                        linkify(words(bio, "", false), about.bio, about.source);
                        settle(bio);
                    }
                    mirroredAccount(section(column, "On " + about.source.named), name, about);
                }
                note(section(column, "Private note"), context, name);
            });
        });
    }

    private static void mirroredAccount(LinearLayout account, String name, MirroredAbout about) {
        String called = about.fullname.isEmpty() ? name : about.fullname;
        row(account, about.verified.isEmpty() ? "outline_person_24" : "outline_check_circle_24",
                called, (about.verified.isEmpty() ? name : name + ", " + lowered(about.verified))
                        + (about.pronouns.isEmpty() ? "" : ", " + about.pronouns),
                () -> outside(account.getContext(), about.source.accountAt(name.substring(1))));
        if (about.isPrivate) {
            row(account, "outline_lock_24", "Private account",
                    "Only the followers it approves see its posts", null);
        }
        if (about.followers >= 0) {
            row(account, "outline_supervisor_account_24",
                    Ages.count(about.followers) + (about.followers == 1 ? " follower" : " followers"),
                    about.following < 0 ? "" : "Following " + Ages.count(about.following), null);
        }
        if (about.posts >= 0) {
            List<String> also = new ArrayList<>();
            if (about.media > 0) also.add(Ages.count(about.media) + " photos and videos");
            if (about.likes > 0) also.add(Ages.count(about.likes) + " likes given");
            row(account, "outline_bar_chart_24",
                    Ages.count(about.posts) + (about.posts == 1 ? " post" : " posts"),
                    android.text.TextUtils.join(", ", also), null);
        }
        if (!about.joined.isEmpty()) {
            row(account, "outline_cake_24", about.joined, "", null);
        }
        if (!about.location.isEmpty()) {
            row(account, "sync_up_ic_place", about.location, "", null);
        }
        for (MirroredAbout.Link link : about.links) {
            String address = link.address.replaceFirst("^https?://(www\\.)?", "");
            row(account, "outline_link_24", link.says,
                    address.equals(link.says) || address.equals(link.says + "/") ? "" : address,
                    () -> open(account.getContext(), link.address));
        }
        settle(account);
    }

    private static String lowered(String words) {
        return Character.toLowerCase(words.charAt(0)) + words.substring(1);
    }

    /** Hands an account's own page to whatever opens that service, as *Open on X* does. */
    private static void outside(Context context, String address) {
        try {
            y7.a.X(context, address);
        } catch (Throwable ex) {
            Logger.printInfo(() -> "profile: could not leave for " + address + ": " + ex);
        }
    }

    private static void note(LinearLayout section, Context context, String name) {
        TextView note = words(section, "", false);
        TextView edit = chip(section, "Add a note", "format_text_variant_outline");
        Runnable show = () -> {
            String written = noteFor(name);
            if (written == null || written.isEmpty()) {
                note.setText("Only you can see this. Notes and tags are kept on this phone.");
                note.setTextColor(gb.i.L(ProfileTabs.dark()));
                edit.setText("Add a note");
            } else {
                linkify(note, written);
                note.setTextColor(gb.i.E(ProfileTabs.dark()));
                edit.setText("Edit note");
            }
        };
        show.run();
        edit.setOnClickListener(tapped -> {
            try {
                d8.m.K(context, name);
            } catch (Throwable ex) {
                Logger.printInfo(() -> "profile: could not open the note: " + ex);
            }
        });
        // Sync's note box is a window of its own, so the page hears it close by getting focus.
        section.getViewTreeObserver().addOnWindowFocusChangeListener(focused -> {
            if (focused) {
                show.run();
            }
        });
        settle(section);
    }

    @Nullable
    private static String noteFor(String name) {
        try {
            d8.m tags = d8.m.o();
            return tags.v(name) ? tags.p(name) : null;
        } catch (Throwable ex) {
            return null;
        }
    }

    // ---- Communities ----

    private static void communities(LinearLayout column, String name) {
        View waiting = waiting(column);
        asking.execute(() -> {
            // The archive has everything the account ever wrote; Reddit only the latest.
            List<ProfileData.Community> whole = ProfileData.wholeHistory(name);
            ProfileData.Activity recent = whole == null || whole.isEmpty()
                    ? ProfileData.activity(name) : null;
            column.post(() -> {
                column.removeView(waiting);
                LinearLayout section = section(column, "Where they post and comment");
                List<ProfileData.Community> list = new ArrayList<>();
                String from;
                if (whole != null && !whole.isEmpty()) {
                    list = whole;
                    from = "From everything they have written, as Project Arctic Shift"
                            + " recorded it.";
                } else if (recent == null) {
                    from = "Reddit didn't answer.";
                } else if (recent.communities.isEmpty()) {
                    from = "Nothing public to go by.";
                } else {
                    list = recent.communities;
                    from = (whole == null
                            ? "The archive isn't answering, so this is from their last "
                            : "From their last ")
                            + recent.looked + " posts and comments only.";
                }
                words(section, from, true);
                for (ProfileData.Community community : list) {
                    MaterialRow row = row(section, null, "r/" + community.name,
                            describe(community), () -> open(section.getContext(),
                                    "https://www.reddit.com/r/" + community.name));
                    row.i(community.name);
                    row.j();
                }
                settle(section);
            });
        });
    }

    private static String describe(ProfileData.Community community) {
        if (community.together > 0) {
            return community.together + (community.together == 1
                    ? " post or comment" : " posts and comments");
        }
        List<String> parts = new ArrayList<>();
        if (community.posts > 0) {
            parts.add(community.posts + (community.posts == 1 ? " post" : " posts"));
        }
        if (community.comments > 0) {
            parts.add(community.comments + (community.comments == 1 ? " comment" : " comments"));
        }
        return String.join(" · ", parts);
    }

    // ---- Messages ----

    private static void messages(LinearLayout column, String name) {
        LinearLayout top = section(column, "Messages with u/" + name);
        TextView status = words(top, "Looking through your messages…", true);
        LinearLayout buttons = new LinearLayout(column.getContext());
        TextView send = chip(buttons, "Send a message", "outline_email_24");
        TextView further = chip(buttons, "Look further", "outline_history_24");
        further.setVisibility(View.GONE);
        top.addView(buttons);
        settle(top);
        send.setOnClickListener(tapped -> {
            try {
                Object bus = Class.forName("j9.a").getMethod("a").invoke(null);
                Object event = Class.forName("m7.b").getConstructor().newInstance();
                bus.getClass().getMethod("i", Object.class).invoke(bus, event);
            } catch (Throwable ex) {
                Logger.printInfo(() -> "profile: could not start a message: " + ex);
            }
        });

        LinearLayout list = new LinearLayout(column.getContext());
        list.setOrientation(LinearLayout.VERTICAL);
        column.addView(list);

        ProfileData.Conversation conversation = ProfileData.conversation(name);
        Runnable[] look = new Runnable[1];
        look[0] = () -> {
            further.setVisibility(View.GONE);
            status.setText("Looking through your messages…");
            asking.execute(() -> {
                boolean signedIn = ProfileData.lookFurther(name, conversation);
                column.post(() -> {
                    if (!signedIn) {
                        status.setText("Sign in to see the messages you have exchanged.");
                        return;
                    }
                    drawMessages(list, conversation, name);
                    status.setText(summary(conversation, name));
                    offerMore(further, conversation);
                });
            });
        };
        further.setOnClickListener(tapped -> look[0].run());

        if (conversation.looked > 0) {
            drawMessages(list, conversation, name);
            status.setText(summary(conversation, name));
            offerMore(further, conversation);
        } else {
            look[0].run();
        }
    }

    /** The button under the count: the next few pages, or the same ones again after a failure. */
    private static void offerMore(TextView further, ProfileData.Conversation conversation) {
        further.setText(conversation.failed ? "Try again" : "Look further");
        further.setVisibility(conversation.done() ? View.GONE : View.VISIBLE);
    }

    private static String summary(ProfileData.Conversation conversation, String name) {
        int found;
        synchronized (conversation.found) {
            found = conversation.found.size();
        }
        if (conversation.failed) {
            return "Reddit did not answer, so some of your messages could not be checked.";
        }
        if (conversation.looked == 0) {
            return "You have no messages.";
        }
        String looked = conversation.done()
                ? "all " + Ages.count(conversation.looked) + " of your messages"
                : "your latest " + Ages.count(conversation.looked) + " messages";
        if (found == 0) {
            return "None with u/" + name + " in " + looked + ".";
        }
        return found + (found == 1 ? " message" : " messages") + " with u/" + name + " in "
                + looked + ".";
    }

    private static void drawMessages(LinearLayout list, ProfileData.Conversation conversation,
                                     String name) {
        list.removeAllViews();
        List<ProfileData.Message> found;
        synchronized (conversation.found) {
            found = new ArrayList<>(conversation.found);
        }
        for (ProfileData.Message message : found) {
            LinearLayout card = section(list, null);
            LinearLayout written = new LinearLayout(list.getContext());
            written.setOrientation(LinearLayout.VERTICAL);
            TextView who = words(written, (message.fromThem ? "From u/" + name : "From you")
                    + " • " + Ages.ago(message.created), true);
            if (message.fromThem) who.setTextColor(gb.i.q());
            if (!message.subject.isEmpty()) {
                TextView subject = words(written, message.subject, false);
                Typeface medium = typeface(2);
                if (medium != null) subject.setTypeface(medium);
            }
            TextView body = words(written, "", false);
            linkify(body, message.body);
            body.setTextIsSelectable(true);
            card.addView(written);
            settle(card);
        }
    }

    // ---- Parts ----

    /**
     * A section of a page, drawn as the style draws one, with its heading where the style puts
     * it. Whatever is put in it is dressed by {@link #settle}, once it is all there.
     */
    private static LinearLayout section(LinearLayout parent, @Nullable String heading) {
        Context context = parent.getContext();
        boolean dark = ProfileTabs.dark();
        LinearLayout section = new LinearLayout(context);
        section.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (ProfileParts.on()) {
            int side = ProfileTabs.dp(context, 16);
            if (heading != null) {
                TextView over = heading(parent, heading);
                over.setPadding(side, ProfileTabs.dp(context, 16), side,
                        ProfileTabs.dp(context, 8));
            } else {
                at.topMargin = ProfileTabs.dp(context, 8);
            }
            at.leftMargin = side;
            at.rightMargin = side;
        } else {
            int side = 0;
            int gap = ProfileTabs.dp(context, 8);
            GradientDrawable shape = new GradientDrawable();
            if (glass()) {
                // A pane like Glass's own, in the shape the reader gave them.
                side = ProfileTabs.dp(context, GlassLook.paneSideDp());
                gap = ProfileTabs.dp(context, GlassLook.paneGapDp() * 2);
                shape.setColor(GlassLook.paneFill(dark));
                int edge = GlassLook.paneEdge(dark);
                if ((edge >>> 24) != 0) {
                    shape.setStroke(Math.max(1, ProfileTabs.dp(context, 1)), edge);
                }
                shape.setCornerRadius(ProfileTabs.dp(context, GlassLook.paneCornerDp()));
                // A row's press stays inside the pane's corners.
                section.setClipToOutline(true);
            } else {
                shape.setColor(gb.i.g(dark));
            }
            section.setBackground(shape);
            at.leftMargin = side;
            at.rightMargin = side;
            at.bottomMargin = gap;
            section.setPadding(0, ProfileTabs.dp(context, 8), 0, ProfileTabs.dp(context, 8));
            if (heading != null) {
                int in = ProfileTabs.dp(context, 16);
                heading(section, heading).setPadding(in, ProfileTabs.dp(context, 8), in,
                        ProfileTabs.dp(context, 4));
            }
        }
        parent.addView(section, at);
        return section;
    }

    /** Draws what a section holds: in Expressive, each part of it a segment of one group. */
    private static void settle(LinearLayout section) {
        if (!ProfileParts.on()) {
            return;
        }
        // Words and the chips under them are one segment, and each of Sync's rows is one.
        List<View> parts = new ArrayList<>();
        LinearLayout open = null;
        for (View child : childrenOf(section)) {
            if (child instanceof MaterialRow) {
                parts.add(child);
                open = null;
                continue;
            }
            if (open == null) {
                open = new LinearLayout(section.getContext());
                open.setOrientation(LinearLayout.VERTICAL);
                int pad = ProfileTabs.dp(section.getContext(), 6);
                open.setPadding(0, pad, 0, pad);
                section.addView(open, section.indexOfChild(child));
                parts.add(open);
            }
            ViewGroup.LayoutParams at = child.getLayoutParams();
            section.removeView(child);
            open.addView(child, at);
        }
        for (int at = 0; at < parts.size(); at++) {
            ProfileParts.segment(parts.get(at), at == 0, at == parts.size() - 1);
        }
    }

    private static List<View> childrenOf(ViewGroup group) {
        List<View> children = new ArrayList<>();
        for (int i = 0; i < group.getChildCount(); i++) {
            children.add(group.getChildAt(i));
        }
        return children;
    }

    /** Something turning while a page is fetched, where the page is about to be. */
    private static View waiting(LinearLayout column) {
        Context context = column.getContext();
        int size = ProfileTabs.dp(context, 48);
        View turning;
        if (ProfileParts.on()) {
            turning = new View(context);
            turning.setBackground(ProfileParts.loading());
        } else {
            ProgressBar bar = new ProgressBar(context);
            bar.setIndeterminateTintList(ColorStateList.valueOf(gb.i.q()));
            turning = bar;
        }
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(size, size);
        at.gravity = Gravity.CENTER_HORIZONTAL;
        at.topMargin = ProfileTabs.dp(context, 48);
        column.addView(turning, at);
        return turning;
    }

    private static TextView heading(LinearLayout parent, String says) {
        TextView heading = new TextView(parent.getContext());
        heading.setText(says);
        heading.setTextSize(TypedValue.COMPLEX_UNIT_PX, sizes(parent.getContext())[1]);
        heading.setTextColor(gb.i.q());
        Typeface medium = typeface(2);
        if (medium != null) heading.setTypeface(medium);
        parent.addView(heading, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return heading;
    }

    private static TextView words(LinearLayout parent, String says, boolean quiet) {
        Context context = parent.getContext();
        TextView words = new TextView(context);
        words.setText(says);
        words.setTextSize(TypedValue.COMPLEX_UNIT_PX, sizes(context)[quiet ? 1 : 0]);
        words.setTextColor(quiet ? gb.i.L(ProfileTabs.dark()) : gb.i.E(ProfileTabs.dark()));
        Typeface regular = typeface(9);
        if (regular != null) words.setTypeface(regular);
        int side = ProfileTabs.dp(context, 16);
        int room = ProfileTabs.dp(context, 4);
        words.setPadding(side, room, side, room);
        parent.addView(words, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return words;
    }

    /**
     * How large Sync draws a row's title and the line beneath it, read off a row of its own, so
     * the reader's base font size reaches the words here as it does everywhere else.
     */
    private static float[] sizes(Context context) {
        float scaled = context.getResources().getDisplayMetrics().scaledDensity;
        float[] sizes = {15 * scaled, 13 * scaled};
        try {
            List<TextView> lines = new ArrayList<>();
            linesIn(new MaterialRow(context), lines);
            if (lines.size() > 1) {
                sizes[0] = lines.get(0).getTextSize();
                sizes[1] = lines.get(1).getTextSize();
            }
        } catch (Throwable ex) {
            // Drawn at the usual size.
        }
        return sizes;
    }

    private static void linesIn(View view, List<TextView> lines) {
        if (view instanceof TextView) {
            lines.add((TextView) view);
        } else if (view instanceof ViewGroup) {
            for (View child : childrenOf((ViewGroup) view)) linesIn(child, lines);
        }
    }

    private static TextView chip(LinearLayout parent, String says, String icon) {
        Context context = parent.getContext();
        TextView chip = TabRow.chip(context, says, Ids.drawable(icon));
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        at.leftMargin = ProfileTabs.dp(context, parent.getChildCount() > 0
                && parent.getOrientation() == LinearLayout.HORIZONTAL ? 8 : 16);
        parent.addView(chip, at);
        return chip;
    }

    /** One of Sync's own rows, with a picture, a title, and a line beneath it. */
    private static MaterialRow row(LinearLayout section, @Nullable String icon, String title,
                                   String under, @Nullable Runnable tapped) {
        MaterialRow row = new MaterialRow(section.getContext());
        row.p(ProfileTabs.dark());
        int picture = icon == null ? 0 : Ids.drawable(icon);
        if (picture != 0) row.d(picture);
        row.k(title);
        if (!under.isEmpty()) row.h(under);
        if (tapped != null) {
            row.setOnClickListener(view -> tapped.run());
        } else {
            row.setClickable(false);
            row.setFocusable(false);
        }
        section.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    /**
     * Writes words with every address in them, and every account or community they name, made
     * into something that opens. Each goes through Sync's own link handling, so a Reddit one
     * opens in the app and an Instagram or X one goes to a mirror where one is set up.
     */
    /** A handle written as every service writes one, where it is known which service this is. */
    private static final java.util.regex.Pattern A_HANDLE =
            java.util.regex.Pattern.compile("(?<![\\w@/.])@([A-Za-z0-9_](?:[A-Za-z0-9_.]*[A-Za-z0-9_])?)");

    private static void linkify(TextView view, String words) {
        linkify(view, words, null);
    }

    /** @param on The service the words were written on, whose handles are written bare. */
    private static void linkify(TextView view, String words, @Nullable Mirrored.Source on) {
        SpannableString text = new SpannableString(words);
        Linkify.addLinks(text, Linkify.WEB_URLS);
        for (URLSpan span : text.getSpans(0, text.length(), URLSpan.class)) {
            int start = text.getSpanStart(span);
            int end = text.getSpanEnd(span);
            text.removeSpan(span);
            text.setSpan(new Opens(span.getURL()), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        java.util.regex.Matcher handle = on == null ? null : A_HANDLE.matcher(words);
        while (handle != null && handle.find()) {
            if (text.getSpans(handle.start(), handle.end(), ClickableSpan.class).length == 0) {
                text.setSpan(new Opens(on.accountAt(handle.group(1))), handle.start(),
                        handle.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        for (Handles.Found found : Handles.in(words)) {
            if (text.getSpans(found.start, found.end, ClickableSpan.class).length > 0) {
                continue;
            }
            text.setSpan(new Opens(found.address), found.start, found.end,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        view.setText(text);
        view.setMovementMethod(LinkMovementMethod.getInstance());
        view.setLinkTextColor(gb.i.q());
    }

    private static final class Opens extends ClickableSpan {
        private final String address;

        Opens(String address) {
            this.address = address;
        }

        @Override
        public void onClick(@NonNull View widget) {
            open(widget.getContext(), address);
        }

        @Override
        public void updateDrawState(@NonNull TextPaint paint) {
            paint.setColor(gb.i.q());
            paint.setUnderlineText(false);
        }
    }

    private static void open(Context context, String address) {
        try {
            y7.b.b(context, address);
        } catch (Throwable ex) {
            Logger.printInfo(() -> "profile: could not open " + address + ": " + ex);
        }
    }

    @Nullable
    private static Typeface typeface(int number) {
        try {
            return t7.r0.d(number);
        } catch (Throwable ex) {
            return null;
        }
    }

    /** The frame Sync shows the feed in, which the app bar's scrolling follows. */
    @Nullable
    static ViewGroup feedFrame(ViewGroup appBar) {
        ViewParent coordinator = appBar.getParent();
        if (!(coordinator instanceof ViewGroup)) {
            return null;
        }
        ViewGroup parent = (ViewGroup) coordinator;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child.getClass().getSimpleName().equals("PostsFragmentFrameLayout")) {
                return (ViewGroup) child;
            }
        }
        return null;
    }
}
