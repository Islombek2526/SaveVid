package uz.gameboost;

import android.app.ActivityManager;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;
import android.view.Display;
import android.hardware.display.DisplayManager;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** O'yin uchun tezlashtirish va keyin hammasini avvalgi holiga qaytarish. Fon oqimidan chaqiring. */
public final class Booster {
    private Booster() {}

    public static SharedPreferences prefs(Context c) { return c.getSharedPreferences("boost", 0); }

    public static long availMem(Context c) {
        ActivityManager am = c.getSystemService(ActivityManager.class);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        return mi.availMem;
    }

    public static long totalMem(Context c) {
        ActivityManager am = c.getSystemService(ActivityManager.class);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        return mi.totalMem;
    }

    public static String mb(long bytes) {
        long m = bytes / (1024 * 1024);
        if (m >= 1024) return String.format(Locale.US, "%.1f GB", m / 1024f);
        return m + " MB";
    }

    private static String trim(String s) { return s == null ? "" : s.trim(); }

    /** O'yindan tashqari fon ilovalarini yopadi. Bo'shagan baytlarni qaytaradi. */
    public static long cleanRam(Context c, String gamePkg) {
        SharedPreferences sp = prefs(c);
        long before = availMem(c);
        boolean sh = Shell.ready();
        Set<String> others = otherApps(c, gamePkg);
        if (sh) {
            StringBuilder cmd = new StringBuilder("am kill-all;");
            String verb = sp.getBoolean("force", false) ? "am force-stop " : "am kill ";
            for (String p : others) cmd.append(verb).append(p).append(" 2>/dev/null;");
            Shell.exec(cmd.toString());
        } else {
            ActivityManager am = c.getSystemService(ActivityManager.class);
            for (String p : others) { try { am.killBackgroundProcesses(p); } catch (Exception ignored) {} }
        }
        try { Thread.sleep(600); } catch (InterruptedException ignored) {}
        return Math.max(0, availMem(c) - before);
    }

    /** Yopilmasligi kerak bo'lganlar: o'yin, shu ilova, Shizuku, launcher, klaviatura. */
    private static Set<String> otherApps(Context c, String gamePkg) {
        PackageManager pm = c.getPackageManager();
        Set<String> keep = new HashSet<>();
        keep.add(gamePkg); keep.add(c.getPackageName()); keep.add("moe.shizuku.privileged.api");
        ResolveInfo home = pm.resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0);
        if (home != null) keep.add(home.activityInfo.packageName);
        String ime = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        if (ime != null && ime.contains("/")) keep.add(ime.substring(0, ime.indexOf('/')));
        Set<String> out = new HashSet<>();
        List<ApplicationInfo> apps = pm.getInstalledApplications(0);
        for (ApplicationInfo a : apps) {
            if ((a.flags & ApplicationInfo.FLAG_SYSTEM) != 0) continue;
            if (keep.contains(a.packageName)) continue;
            out.add(a.packageName);
        }
        return out;
    }

    public static float maxRefresh(Context c) {
        Display d = c.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
        float max = 60;
        if (d != null) for (Display.Mode m : d.getSupportedModes()) max = Math.max(max, m.getRefreshRate());
        return max;
    }

    /** Tezlashtirish. Natija: bo'shagan RAM (bayt). */
    public static long boost(Context c, String pkg) {
        SharedPreferences sp = prefs(c);
        if (sp.getBoolean("active", false)) restore(c); // oldingi o'yin sozlamalarini tiklab olamiz
        SharedPreferences.Editor e = sp.edit();
        boolean sh = Shell.ready();

        if (sp.getBoolean("cache", false) && sh) Shell.exec("pm trim-caches 999G");

        long freed = sp.getBoolean("kill", true) ? cleanRam(c, pkg) : 0;

        if (sp.getBoolean("dnd", true)) {
            if (sh) {
                e.putString("old_zen", trim(Shell.exec("settings get global zen_mode")));
                Shell.exec("cmd notification set_dnd priority");
            } else {
                NotificationManager nm = c.getSystemService(NotificationManager.class);
                if (nm.isNotificationPolicyAccessGranted()) {
                    e.putInt("old_filter", nm.getCurrentInterruptionFilter());
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY);
                }
            }
        }
        if (sh && sp.getBoolean("gamemode", true)) {
            Shell.exec("cmd game mode performance " + pkg + " 2>/dev/null");
            e.putBoolean("did_gamemode", true);
        }
        if (sh && sp.getBoolean("brightness", true)) {
            e.putString("old_bright_mode", trim(Shell.exec("settings get system screen_brightness_mode")));
            Shell.exec("settings put system screen_brightness_mode 0");
        }
        if (sh && sp.getBoolean("hz", false)) {
            String hz = String.format(Locale.US, "%.1f", maxRefresh(c));
            e.putString("old_peak", trim(Shell.exec("settings get system peak_refresh_rate")));
            e.putString("old_min", trim(Shell.exec("settings get system min_refresh_rate")));
            Shell.exec("settings put system peak_refresh_rate " + hz + "; settings put system min_refresh_rate " + hz);
        }
        e.putBoolean("active", true).putString("active_pkg", pkg)
                .putLong("boost_count", sp.getLong("boost_count", 0) + 1)
                .putLong("freed_total", sp.getLong("freed_total", 0) + freed)
                .commit();
        return freed;
    }

    private static void restoreSetting(String key, String old) {
        if (old == null || old.isEmpty()) return;
        if ("null".equals(old)) Shell.exec("settings delete system " + key);
        else Shell.exec("settings put system " + key + " " + old);
    }

    /** O'yindan keyin hammasini avvalgi holiga qaytaradi. */
    public static void restore(Context c) {
        SharedPreferences sp = prefs(c);
        if (!sp.getBoolean("active", false)) return;
        boolean sh = Shell.ready();
        String pkg = sp.getString("active_pkg", "");
        if (sh) {
            String zen = sp.getString("old_zen", null);
            if (zen != null && (zen.equals("0") || zen.equals("null"))) Shell.exec("cmd notification set_dnd off");
            if (sp.getBoolean("did_gamemode", false) && !pkg.isEmpty())
                Shell.exec("cmd game mode standard " + pkg + " 2>/dev/null");
            restoreSetting("screen_brightness_mode", sp.getString("old_bright_mode", null));
            restoreSetting("peak_refresh_rate", sp.getString("old_peak", null));
            restoreSetting("min_refresh_rate", sp.getString("old_min", null));
        }
        if (sp.contains("old_filter")) {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm.isNotificationPolicyAccessGranted()) nm.setInterruptionFilter(sp.getInt("old_filter", NotificationManager.INTERRUPTION_FILTER_ALL));
        }
        sp.edit().putBoolean("active", false).remove("active_pkg").remove("old_zen").remove("old_filter")
                .remove("did_gamemode").remove("old_bright_mode").remove("old_peak").remove("old_min").commit();
    }

    /** Hozirgi DND holatini almashtiradi; yangi holat: true = yoqilgan. */
    public static boolean toggleDnd(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        boolean on = nm.getCurrentInterruptionFilter() != NotificationManager.INTERRUPTION_FILTER_ALL;
        if (Shell.ready()) Shell.exec("cmd notification set_dnd " + (on ? "off" : "priority"));
        else if (nm.isNotificationPolicyAccessGranted())
            nm.setInterruptionFilter(on ? NotificationManager.INTERRUPTION_FILTER_ALL : NotificationManager.INTERRUPTION_FILTER_PRIORITY);
        return !on;
    }
}
