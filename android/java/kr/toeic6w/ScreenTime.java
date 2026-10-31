package kr.toeic6w;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.os.Process;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Approximate time spent in apps today (Seoul day), from the system's usage events. */
final class ScreenTime {
    private ScreenTime() {}

    static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    @SuppressWarnings("deprecation")
    static boolean granted(Context c) {
        try {
            AppOpsManager ops = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
            int mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName());
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) {
            return false;
        }
    }

    /** Minutes today, or -1 when usage access is not granted. */
    static int minutesToday(Context c) {
        if (!granted(c)) return -1;
        try {
            UsageStatsManager usm = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
            long now = System.currentTimeMillis();
            long start = LocalDate.now(SEOUL).atStartOfDay(SEOUL).toInstant().toEpochMilli();
            Set<String> skip = launchers(c);
            skip.add("com.android.systemui");

            UsageEvents ev = usm.queryEvents(start, now);
            UsageEvents.Event e = new UsageEvents.Event();
            Map<String, Long> open = new HashMap<String, Long>();
            Set<String> seen = new HashSet<String>();
            long total = 0;
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e);
                String pkg = e.getPackageName();
                int type = e.getEventType();
                long ts = e.getTimeStamp();
                if (skip.contains(pkg)) continue;
                if (type == 1) { // ACTIVITY_RESUMED
                    if (!open.containsKey(pkg)) open.put(pkg, ts);
                    seen.add(pkg);
                } else if (type == 2 || type == 23) { // ACTIVITY_PAUSED / ACTIVITY_STOPPED
                    Long s = open.remove(pkg);
                    if (s != null) total += ts - s;
                    else if (!seen.contains(pkg) && type == 2) total += ts - start; // open since midnight
                    seen.add(pkg);
                }
            }
            for (Long s : open.values()) total += now - s;
            return (int) Math.max(0, total / 60000L);
        } catch (Exception ex) {
            return -1;
        }
    }

    private static Set<String> launchers(Context c) {
        Set<String> out = new HashSet<String>();
        try {
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            List<ResolveInfo> l = c.getPackageManager().queryIntentActivities(i, 0);
            for (ResolveInfo r : l) out.add(r.activityInfo.packageName);
        } catch (Exception ignored) {
        }
        return out;
    }
}
