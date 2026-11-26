package com.nia.mylog;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 홈 화면 위젯이 쓰는 작은 저장소예요.
 * - snapshot: 앱 화면이 보내 준 오늘~모레 목록 (앱의 기록 원본은 앱 화면의 localStorage에 있어요)
 * - pending: 위젯에서 체크한 것. 앱을 열면 앱 화면이 가져가서 원본에 반영해요.
 */
public final class WidgetStore {
    private static final String PREFS = "mylog_widget";
    private static final String KEY_SNAPSHOT = "snapshot";
    private static final String KEY_PENDING = "pending";

    private WidgetStore() {}

    public static final class Item {
        public String id = "";
        public String text = "";
        public String sym = "•";
        public String state = "open";
        public boolean toggle;
        public boolean pri;

        public boolean isDone() { return "done".equals(state); }
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    public static synchronized void saveSnapshot(Context c, String json) {
        prefs(c).edit().putString(KEY_SNAPSHOT, json).apply();
    }

    private static JSONObject snapshot(Context c) {
        try {
            return new JSONObject(prefs(c).getString(KEY_SNAPSHOT, "{}"));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    public static synchronized List<Item> items(Context c, String date) {
        List<Item> out = new ArrayList<>();
        JSONObject days = snapshot(c).optJSONObject("days");
        JSONArray arr = days == null ? null : days.optJSONArray(date);
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            Item it = new Item();
            it.id = o.optString("id");
            it.text = o.optString("text");
            it.sym = o.optString("sym", "•");
            it.state = o.optString("state", "open");
            it.toggle = o.optBoolean("toggle");
            it.pri = o.optBoolean("pri");
            out.add(it);
        }
        return out;
    }

    /** 위젯에서 누른 항목을 완료 ↔ 미완료로 바꾸고, 앱이 가져갈 목록에 남겨요. */
    public static synchronized void toggle(Context c, String date, String id) {
        if (date == null || id == null) return;
        JSONObject snap = snapshot(c);
        JSONObject days = snap.optJSONObject("days");
        JSONArray arr = days == null ? null : days.optJSONArray(date);
        if (arr == null) return;
        String newState = null;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null && id.equals(o.optString("id")) && o.optBoolean("toggle")) {
                newState = "done".equals(o.optString("state")) ? "open" : "done";
                try { o.put("state", newState); } catch (JSONException ignored) { }
                break;
            }
        }
        if (newState == null) return;
        try {
            JSONArray pending = new JSONArray(prefs(c).getString(KEY_PENDING, "[]"));
            JSONArray next = new JSONArray();
            for (int i = 0; i < pending.length(); i++) {
                JSONObject p = pending.optJSONObject(i);
                if (p != null && !(date.equals(p.optString("date")) && id.equals(p.optString("id")))) next.put(p);
            }
            next.put(new JSONObject().put("date", date).put("id", id).put("state", newState));
            prefs(c).edit()
                    .putString(KEY_SNAPSHOT, snap.toString())
                    .putString(KEY_PENDING, next.toString())
                    .apply();
        } catch (JSONException ignored) { }
    }

    /** 앱 화면이 위젯에서 바뀐 것을 가져갈 때 불러요. 가져간 뒤에는 비워요. */
    public static synchronized String takePending(Context c) {
        String s = prefs(c).getString(KEY_PENDING, "[]");
        prefs(c).edit().remove(KEY_PENDING).apply();
        return s;
    }
}
