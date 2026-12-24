package app.morphe.extension.syncforreddit.ui.previews;

import androidx.annotation.NonNull;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.requests.PatchedditInterceptor;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * How many pictures each gallery holds, noted as Reddit's listings go past, for the media badge
 * to say. Sync keeps nothing of the kind: it stores a gallery's first picture and asks for the
 * rest only when the gallery is opened. Nothing is rewritten here, and an answer without a
 * gallery in it is handed on without being parsed.
 */
public final class GalleryCounts extends PatchedditInterceptor {
    private static final int KEEP = 2000;

    private static final Map<String, Integer> COUNTS = new LinkedHashMap<String, Integer>(256,
            0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Integer> eldest) {
            return size() > KEEP;
        }
    };

    /** @return How many pictures the gallery with this post id holds, or 0 where not known. */
    public static int of(String id) {
        synchronized (COUNTS) {
            Integer count = COUNTS.get(id);
            return count == null ? 0 : count;
        }
    }

    @Override
    public boolean isPatchIncluded() {
        return MediaBadges.isPatchIncluded();
    }

    @NonNull
    @Override
    protected Response doIntercept(@NonNull Chain chain) throws IOException {
        Request request = chain.request();
        if (!request.url().host().endsWith("reddit.com")
                || MediaBadges.SYNC.equals(MediaBadges.style())
                || !app.morphe.extension.syncforreddit.settings.SyncUpSettings.flag(
                        MediaBadges.DETAILS, true)) {
            return chain.proceed(request);
        }
        Response response = chain.proceed(request);
        ResponseBody body = response.body();
        if (!response.isSuccessful() || body == null) return response;
        MediaType type = body.contentType();
        if (type != null && !type.subtype().contains("json")) return response;
        String text = body.string();
        response.close();
        if (text.contains("\"gallery_data\"")) {
            try {
                note(text);
            } catch (Throwable ex) {
                Logger.printInfo(() -> "gallery counts: could not read a listing: " + ex);
            }
        }
        return response.newBuilder().request(request)
                .body(ResponseBody.create(text, type)).build();
    }

    static void note(String text) throws Exception {
        Object root = text.trim().startsWith("[") ? new JSONArray(text) : new JSONObject(text);
        walk(root, 0);
    }

    private static void walk(Object node, int depth) {
        if (depth > 12) return;
        if (node instanceof JSONArray) {
            JSONArray array = (JSONArray) node;
            for (int at = 0; at < array.length(); at++) walk(array.opt(at), depth + 1);
            return;
        }
        if (!(node instanceof JSONObject)) return;
        JSONObject object = (JSONObject) node;
        JSONObject gallery = object.optJSONObject("gallery_data");
        String id = object.optString("id", "");
        if (gallery != null && !id.isEmpty()) {
            JSONArray items = gallery.optJSONArray("items");
            if (items != null) {
                synchronized (COUNTS) {
                    COUNTS.put(id, items.length());
                }
            }
        }
        JSONObject data = object.optJSONObject("data");
        if (data != null) walk(data, depth + 1);
        JSONArray children = object.optJSONArray("children");
        if (children != null) walk(children, depth + 1);
    }
}
