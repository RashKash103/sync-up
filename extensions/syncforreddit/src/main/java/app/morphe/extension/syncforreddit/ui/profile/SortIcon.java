package app.morphe.extension.syncforreddit.ui.profile;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.Nullable;

import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Map;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.syncforreddit.ui.Ids;
import app.morphe.extension.syncforreddit.ui.ScreenMap;

/**
 * Draws a profile's toolbar sort button with the picture of the sort in use, the same one Sync's
 * sort sheet and sort chip give it, so the sort can be told at a glance once the header with
 * the chip has scrolled away.
 */
final class SortIcon {
    /** Sync's own button, which every feed but a profile has. */
    private static final class Stock {
        final Drawable icon;
        final CharSequence says;

        Stock(Drawable icon, CharSequence says) {
            this.icon = icon;
            this.says = says;
        }
    }

    private static final Map<View, Stock> stock = new ScreenMap<>();

    private SortIcon() {
    }

    private static void giveBack(ViewGroup appBar, MenuItem item) {
        Stock was;
        synchronized (stock) {
            was = stock.remove(appBar);
        }
        if (was == null) {
            return;
        }
        // In the color of the one it replaces, which may have changed with the theme since.
        Integer color = item.getIcon() == null ? null : inkOf(item.getIcon());
        if (color != null) {
            was.icon.setColorFilter(color, android.graphics.PorterDuff.Mode.SRC_ATOP);
        }
        item.setIcon(was.icon);
        item.setTitle(was.says);
    }

    static void show(ViewGroup group, String access, @Nullable String sort) {
        try {
            if (!access.startsWith("user###")) {
                return;
            }
            ViewGroup appBar = ProfileTabs.ancestorNamed(group, "PostsAppBarLayout");
            Menu menu = appBar == null || !ProfileLeft.here(group, appBar)
                    ? null : toolbarMenu(appBar);
            if (menu == null) {
                return;
            }
            Context context = appBar.getContext();
            notTheInbox(menu);
            int id = context.getResources().getIdentifier("menu_sort", "id",
                    context.getPackageName());
            MenuItem item = menu.findItem(id);
            if (item == null) {
                return;
            }
            String picture = pictureOf(sort);
            int drawable = context.getResources().getIdentifier(picture, "drawable",
                    context.getPackageName());
            Drawable was = item.getIcon();
            if (drawable == 0 || was == null) {
                return;
            }
            Drawable now = context.getDrawable(drawable);
            if (now == null) {
                return;
            }
            now = now.mutate();
            // Painted the color Sync painted the one it replaces, read off that one's pixels,
            // since the color reaches it in more than one way depending on the style.
            Integer color = inkOf(was);
            if (color != null) {
                now.setTint(color);
            }
            synchronized (stock) {
                if (!stock.containsKey(appBar)) stock.put(appBar, new Stock(was, item.getTitle()));
            }
            ProfileLeft.when(appBar, group, "sort", () -> giveBack(appBar, item));
            item.setIcon(now);
            item.setTitle("Sort: " + (sort == null || sort.isEmpty() ? "New" : sort));
        } catch (Throwable ex) {
            Logger.printInfo(() -> "profile: could not draw the sort: " + ex);
        }
    }

    /**
     * Puts search and the sort back where the inbox was the last thing shown. Sync swaps them for
     * *Mark all as read* there, and swaps them back for a feed but never for a profile.
     */
    private static void notTheInbox(Menu menu) {
        MenuItem read = menu.findItem(Ids.id("menu_mark_as_read"));
        if (read == null || !read.isVisible()) {
            return;
        }
        read.setVisible(false);
        for (String name : new String[]{"menu_search", "menu_sort"}) {
            MenuItem item = menu.findItem(Ids.id(name));
            if (item != null) item.setVisible(true);
        }
    }

    /** @return The color of the most solid pixel of a drawing, or null where it has none. */
    @Nullable
    private static Integer inkOf(Drawable drawing) {
        int width = Math.max(1, drawing.getIntrinsicWidth());
        int height = Math.max(1, drawing.getIntrinsicHeight());
        android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(width, height,
                android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Rect bounds = drawing.copyBounds();
        drawing.setBounds(0, 0, width, height);
        drawing.draw(new android.graphics.Canvas(bitmap));
        drawing.setBounds(bounds);
        int best = 0;
        Integer found = null;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int pixel = bitmap.getPixel(x, y);
                int alpha = pixel >>> 24;
                if (alpha > best) {
                    best = alpha;
                    found = pixel | 0xFF000000;
                }
            }
        }
        bitmap.recycle();
        return found;
    }

    /** The picture Sync's own sort sheet gives each sort. */
    private static String pictureOf(@Nullable String sort) {
        switch (sort == null ? "new" : sort.toLowerCase(Locale.ENGLISH)) {
            case "hot":
                return "outline_whatshot_24";
            case "top":
                return "outline_bar_chart_24";
            case "controversial":
                return "outline_trending_down_24";
            default:
                return "outline_new_24";
        }
    }

    /** @return The menu of the toolbar in the app bar, through androidx's renamed accessor. */
    @Nullable
    private static Menu toolbarMenu(View view) {
        if (view.getClass().getSimpleName().equals("MaterialYouToolbar")) {
            for (Class<?> type = view.getClass(); type != null; type = type.getSuperclass()) {
                for (Method method : type.getDeclaredMethods()) {
                    if (method.getParameterTypes().length == 0
                            && Menu.class.isAssignableFrom(method.getReturnType())) {
                        try {
                            method.setAccessible(true);
                            Object menu = method.invoke(view);
                            if (menu instanceof Menu) {
                                return (Menu) menu;
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
            return null;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                Menu found = toolbarMenu(group.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
