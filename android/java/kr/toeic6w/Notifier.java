package kr.toeic6w;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Builds the always-on "today" notification and keeps it fresh. */
final class Notifier {
    private Notifier() {}

    static final String CH_TODAY = "today";
    static final String CH_ALERT = "screen";
    static final int ID_TODAY = 1;
    static final int ID_ALERT = 2;
    static final String ACT_TICK = "kr.toeic6w.TICK";
    static final String ACT_CHECK = "kr.toeic6w.CHECK";
    static final String ACT_REPOST = "kr.toeic6w.REPOST";
    static final int BRAND = 0xFFC2185B;
    static final int LIMIT_MIN = 240;
    static final ZoneId SEOUL = ScreenTime.SEOUL;

    static void ensureChannels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CH_TODAY) == null) {
            // Default importance (not "silent") so the lock screen shows it; sound and vibration off.
            NotificationChannel ch = new NotificationChannel(CH_TODAY, "오늘 할 일 (상단 고정)", NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("상단과 잠금화면에 오늘 할 일을 계속 보여 줍니다.");
            ch.setSound(null, null);
            ch.enableVibration(false);
            ch.setShowBadge(false);
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(ch);
        }
        if (nm.getNotificationChannel(CH_ALERT) == null) {
            NotificationChannel ch = new NotificationChannel(CH_ALERT, "화면 시간 4시간 알림", NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("하루 화면 시간이 4시간을 넘으면 한 번 알려 줍니다.");
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(ch);
        }
    }

    /** What the notification shows. */
    private static final class View {
        String title = "";
        String text = "";
        List<String> lines = new ArrayList<String>();
        String actKey;
        String actId;
        String actLabel;
        int left;
    }

    static synchronized void refresh(Context c) {
        try {
            doRefresh(c);
        } catch (Exception ignored) {
        }
        scheduleNext(c);
    }

    private static void doRefresh(Context c) throws Exception {
        ensureChannels(c);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        JSONObject plan = Store.plan(c);
        if (plan == null) return; // the app has not been opened yet
        JSONObject st = Store.state(c);

        LocalDate today = LocalDate.now(SEOUL);
        String todayS = today.toString();
        LocalDate exam = LocalDate.parse(plan.getString("exam"));
        LocalDate start = LocalDate.parse(plan.getString("start"));
        long dd = ChronoUnit.DAYS.between(today, exam);
        if (dd < 0) {
            nm.cancel(ID_TODAY);
            return;
        }
        String dTxt = dd == 0 ? "D-DAY" : "D-" + dd;
        JSONArray days = plan.getJSONArray("days");
        int idx = indexOf(days, todayS);
        View v = new View();

        if (today.isBefore(start)) {
            JSONObject prep = plan.getJSONObject("prep");
            int[] ct = fill(v, st, "prep", prep.getJSONArray("items"));
            v.title = "11/2(월) 시작 · 준비 " + ct[0] + "/" + ct[1] + " · " + dTxt;
            if (v.left == 0) v.text = "준비 끝. 월요일 9시에 시작해요.";
        } else if (idx >= 0) {
            JSONObject day = days.getJSONObject(idx);
            int[] ct = fill(v, st, todayS, day.getJSONArray("items"));
            v.title = day.getInt("w") + "주차 " + day.getInt("n") + "일차 · " + ct[0] + "/" + ct[1] + " 완료 · " + dTxt;
            if (v.left == 0) v.text = "오늘 할 일 끝! 이제 쉬어도 돼요.";
        } else if (today.getDayOfWeek() == DayOfWeek.SATURDAY
                && indexOf(days, today.minusDays(1).toString()) >= 0
                && days.getJSONObject(indexOf(days, today.minusDays(1).toString())).getInt("w") <= 5) {
            int w = days.getJSONObject(indexOf(days, today.minusDays(1).toString())).getInt("w");
            catchUp(v, st, plan, days, w);
            v.title = w + "주차 따라잡기 · 남은 " + v.left + "개 · " + dTxt;
            if (v.left == 0) v.text = "이번 주 할 일을 다 끝냈어요. 오늘은 쉬세요.";
            else v.text = "중요한 것부터 3시간만 · " + v.text;
        } else if (dd == 0) {
            v.title = "오늘 시험 · 9:20까지 입실";
            v.text = "신분증 챙기기 · 9:50 이후 입실 불가";
        } else if (dd == 1) {
            v.title = "내일 시험 · " + dTxt;
            v.text = "오늘은 쉬기 · 신분증·수험번호·시험장 확인";
        } else {
            JSONObject next = null;
            for (int i = 0; i < days.length(); i++) {
                if (days.getJSONObject(i).getString("d").compareTo(todayS) > 0) {
                    next = days.getJSONObject(i);
                    break;
                }
            }
            v.title = "쉬는 날 · " + dTxt;
            if (next != null) {
                boolean tomorrow = next.getString("d").equals(today.plusDays(1).toString());
                v.text = (tomorrow ? "내일: " : "다음: ") + next.getInt("w") + "주차 " + next.getInt("n") + "일차 · " + next.getString("head");
            } else {
                v.text = "푹 쉬세요.";
            }
        }

        // Optional fields the plan can carry, so behaviour changes without reinstalling.
        int limit = plan.optInt("limitMin", LIMIT_MIN);
        String banner = plan.optString("banner", "");
        if (banner.length() > 0) v.lines.add(0, banner);

        int min = ScreenTime.minutesToday(c);
        String sub = null;
        if (min >= 0) sub = "화면 약 " + hm(min) + " / " + hm(limit) + (min >= limit ? " 초과" : "");

        Notification.Builder b = new Notification.Builder(c, CH_TODAY)
                .setSmallIcon(R.drawable.ic_stat)
                .setColor(BRAND)
                .setContentTitle(v.title)
                .setContentText(v.text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(openApp(c))
                .setDeleteIntent(broadcast(c, 12, new Intent(c, Rx.class).setAction(ACT_REPOST)));
        if (sub != null) b.setSubText(sub);
        if (!v.lines.isEmpty()) {
            Notification.InboxStyle s = new Notification.InboxStyle().setBigContentTitle(v.title);
            for (String l : v.lines) s.addLine(l);
            if (v.left > v.lines.size()) s.setSummaryText("외 " + (v.left - v.lines.size()) + "개");
            b.setStyle(s);
        }
        if (v.actId != null) {
            Intent ci = new Intent(c, Rx.class).setAction(ACT_CHECK).putExtra("k", v.actKey).putExtra("id", v.actId);
            b.addAction(new Notification.Action.Builder(
                    Icon.createWithResource(c, R.drawable.ic_stat), v.actLabel, broadcast(c, 11, ci)).build());
        }
        b.addAction(new Notification.Action.Builder(
                Icon.createWithResource(c, R.drawable.ic_stat), "할 일 열기", openApp(c)).build());
        nm.notify(ID_TODAY, b.build());

        if (min >= limit && !todayS.equals(Store.getString(c, "alert4h"))) {
            Store.putString(c, "alert4h", todayS);
            Notification a = new Notification.Builder(c, CH_ALERT)
                    .setSmallIcon(R.drawable.ic_stat)
                    .setColor(BRAND)
                    .setContentTitle("오늘 화면 시간이 " + (limit / 60) + "시간을 넘었어요")
                    .setContentText(v.left > 0 ? "남은 할 일 " + v.left + "개. 폰 내려놓고 하나만 더." : "오늘은 여기까지 폰을 내려놓아요.")
                    .setAutoCancel(true)
                    .setContentIntent(openApp(c))
                    .build();
            nm.notify(ID_ALERT, a);
        }
    }

    /** Fills lines with unticked items of one day; returns {done, total}. */
    private static int[] fill(View v, JSONObject st, String key, JSONArray items) throws Exception {
        int done = 0;
        for (int i = 0; i < items.length(); i++) {
            JSONObject it = items.getJSONObject(i);
            if (Store.isDone(st, key, it.getString("id"))) {
                done++;
                continue;
            }
            v.left++;
            if (v.actId == null) {
                v.actKey = key;
                v.actId = it.getString("id");
                v.actLabel = "완료: " + shorten(it.getString("t"), 14);
                v.text = "다음 " + it.getString("time") + " · " + it.getString("t");
            }
            if (v.lines.size() < 6) v.lines.add(it.getString("time") + "  " + it.getString("t"));
        }
        return new int[] {done, items.length()};
    }

    /** Saturday: the week's unticked items, most important first. */
    private static void catchUp(View v, JSONObject st, JSONObject plan, JSONArray days, int week) throws Exception {
        final JSONArray pri = plan.getJSONArray("pri");
        final List<Object[]> left = new ArrayList<Object[]>(); // {date, item}
        for (int i = 0; i < days.length(); i++) {
            JSONObject d = days.getJSONObject(i);
            if (d.getInt("w") != week) continue;
            JSONArray items = d.getJSONArray("items");
            for (int j = 0; j < items.length(); j++) {
                JSONObject it = items.getJSONObject(j);
                if (!Store.isDone(st, d.getString("d"), it.getString("id"))) left.add(new Object[] {d.getString("d"), it});
            }
        }
        Collections.sort(left, new Comparator<Object[]>() {
            @Override
            public int compare(Object[] a, Object[] b) {
                int ra = rank(pri, ((JSONObject) a[1]).optString("id"));
                int rb = rank(pri, ((JSONObject) b[1]).optString("id"));
                if (ra != rb) return ra - rb;
                return ((String) a[0]).compareTo((String) b[0]);
            }
        });
        v.left = left.size();
        for (Object[] o : left) {
            String date = (String) o[0];
            JSONObject it = (JSONObject) o[1];
            String md = Integer.parseInt(date.substring(5, 7)) + "/" + Integer.parseInt(date.substring(8, 10));
            if (v.actId == null) {
                v.actKey = date;
                v.actId = it.getString("id");
                v.actLabel = "완료: " + shorten(it.getString("t"), 14);
                v.text = it.getString("t");
            }
            if (v.lines.size() < 6) v.lines.add(md + "  " + it.getString("t"));
        }
    }

    private static int rank(JSONArray pri, String id) {
        for (int i = 0; i < pri.length(); i++) if (id.equals(pri.optString(i))) return i;
        return 99;
    }

    private static int indexOf(JSONArray days, String d) {
        for (int i = 0; i < days.length(); i++) if (d.equals(days.optJSONObject(i).optString("d"))) return i;
        return -1;
    }

    private static String shorten(String s, int n) {
        return s.length() <= n ? s : s.substring(0, n) + "…";
    }

    static String hm(int m) {
        return (m / 60) + ":" + (m % 60 < 10 ? "0" : "") + (m % 60);
    }

    private static PendingIntent openApp(Context c) {
        Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c, 13, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent broadcast(Context c, int code, Intent i) {
        return PendingIntent.getBroadcast(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Next refresh: every 30 minutes (screen time), and right after midnight. */
    static void scheduleNext(Context c) {
        try {
            AlarmManager am = c.getSystemService(AlarmManager.class);
            PendingIntent pi = broadcast(c, 10, new Intent(c, Rx.class).setAction(ACT_TICK));
            JSONObject plan = Store.plan(c);
            if (plan != null && LocalDate.now(SEOUL).isAfter(LocalDate.parse(plan.getString("exam")))) {
                am.cancel(pi);
                return;
            }
            long now = System.currentTimeMillis();
            long next = now + 30L * 60L * 1000L;
            ZonedDateTime midnight = LocalDate.now(SEOUL).plusDays(1).atTime(LocalTime.of(0, 0, 30)).atZone(SEOUL);
            next = Math.min(next, midnight.toInstant().toEpochMilli());
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi);
        } catch (Exception ignored) {
        }
    }
}
