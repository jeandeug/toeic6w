package kr.toeic6w;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

/** Check state and the exported plan, kept in one SharedPreferences file. */
final class Store {
    private Store() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("toeic6w", Context.MODE_PRIVATE);
    }

    static synchronized String stateRaw(Context c) {
        return prefs(c).getString("state", "{}");
    }

    static synchronized void saveState(Context c, String json) {
        prefs(c).edit().putString("state", json).commit();
    }

    static synchronized JSONObject state(Context c) {
        try {
            return new JSONObject(stateRaw(c));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    static synchronized JSONObject plan(Context c) {
        String raw = prefs(c).getString("plan", null);
        if (raw == null) return null;
        try {
            return new JSONObject(raw);
        } catch (Exception e) {
            return null;
        }
    }

    static synchronized void savePlan(Context c, String json) {
        prefs(c).edit().putString("plan", json).commit();
    }

    /** True when item `id` of day `key` is ticked. */
    static boolean isDone(JSONObject state, String key, String id) {
        JSONObject day = state.optJSONObject(key);
        if (day == null) return false;
        JSONObject done = day.optJSONObject("done");
        return done != null && done.optBoolean(id, false);
    }

    static synchronized void markDone(Context c, String key, String id) {
        try {
            JSONObject st = state(c);
            JSONObject day = st.optJSONObject(key);
            if (day == null) {
                day = new JSONObject();
                st.put(key, day);
            }
            JSONObject done = day.optJSONObject("done");
            if (done == null) {
                done = new JSONObject();
                day.put("done", done);
            }
            done.put(id, true);
            saveState(c, st.toString());
        } catch (Exception ignored) {
        }
    }

    static String getString(Context c, String k) {
        return prefs(c).getString(k, null);
    }

    static void putString(Context c, String k, String v) {
        prefs(c).edit().putString(k, v).apply();
    }
}
