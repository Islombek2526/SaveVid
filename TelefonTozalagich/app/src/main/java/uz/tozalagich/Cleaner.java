package uz.tozalagich;

import android.Manifest;
import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import rikka.shizuku.Shizuku;

/** Tozalashni boshqaradi: Shizuku bo'lsa shell huquqi bilan, bo'lmasa cheklangan rejimda. */
public final class Cleaner {
    private Cleaner() {}

    public interface Callback { void onDone(String output); }
    private interface ServiceTask { void run(IUserService svc); }

    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static IUserService service;
    private static boolean binding;
    private static final List<ServiceTask> pending = new ArrayList<>();
    public static volatile boolean busy;

    public static final String PREFS = "tozalagich";

    // ---------- holat ----------
    public static boolean shizukuRunning() {
        try { return Shizuku.pingBinder() && !Shizuku.isPreV11(); } catch (Throwable t) { return false; }
    }

    public static boolean shizukuGranted() {
        try { return shizukuRunning() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED; }
        catch (Throwable t) { return false; }
    }

    public static boolean storageGranted(Context c) {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return c.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    /** Natijadan "Tozalandi: 120 MB" qatoridagi miqdorni ajratib oladi. */
    public static String summary(String out) {
        if (out == null) return null;
        for (String line : out.split("\n")) {
            int i = line.indexOf("Tozalandi (taxminan):");
            if (i < 0) i = line.indexOf("Tozalash mumkin:");
            if (i >= 0) return line.substring(line.indexOf(':', i) + 1).trim();
        }
        return null;
    }

    // ---------- ishga tushirish ----------
    public static void run(Context ctx, String mode, Callback cb) {
        final Context app = ctx.getApplicationContext();
        final String script = loadScript(app);
        busy = true;
        final Callback finish = out -> {
            busy = false;
            app.getSharedPreferences(PREFS, 0).edit()
                    .putString("last_output", out)
                    .putLong("last_time", System.currentTimeMillis()).apply();
            if ("tozala".equals(mode)) {
                String s = summary(out);
                RocketWidget.updateAll(app, s != null ? "−" + s.replace(" + ichki keshlar", "+") : "Tozalandi");
            }
            UI.post(() -> cb.onDone(out));
        };

        whenBinderReady(() -> {
            if (shizukuGranted()) {
                withService(svc -> new Thread(() -> {
                    String res;
                    if (svc == null) res = Runner.exec(script, mode);
                    else {
                        try { res = svc.run(script, mode); }
                        catch (Throwable t) { service = null; res = Runner.exec(script, mode); }
                    }
                    finish.onDone(res);
                }).start());
            } else {
                new Thread(() -> finish.onDone(Runner.exec(script, mode))).start();
            }
        });
    }

    /** Ilova endi ishga tushgan bo'lsa, Shizuku ulanishini biroz kutadi. */
    private static void whenBinderReady(Runnable r) {
        if (shizukuRunning()) { r.run(); return; }
        final AtomicBoolean once = new AtomicBoolean();
        final Shizuku.OnBinderReceivedListener[] holder = new Shizuku.OnBinderReceivedListener[1];
        holder[0] = () -> UI.post(() -> {
            if (once.compareAndSet(false, true)) { Shizuku.removeBinderReceivedListener(holder[0]); r.run(); }
        });
        try { Shizuku.addBinderReceivedListenerSticky(holder[0]); } catch (Throwable ignored) {}
        UI.postDelayed(() -> {
            if (once.compareAndSet(false, true)) { Shizuku.removeBinderReceivedListener(holder[0]); r.run(); }
        }, 1500);
    }

    private static final ServiceConnection CONN = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName n, IBinder b) {
            service = IUserService.Stub.asInterface(b);
            binding = false;
            flush(service);
        }
        @Override public void onServiceDisconnected(ComponentName n) { service = null; }
    };

    private static void flush(IUserService svc) {
        List<ServiceTask> copy = new ArrayList<>(pending);
        pending.clear();
        for (ServiceTask t : copy) t.run(svc);
    }

    private static void withService(ServiceTask task) {
        if (service != null && service.asBinder().pingBinder()) { task.run(service); return; }
        service = null;
        final AtomicBoolean once = new AtomicBoolean();
        ServiceTask guarded = svc -> { if (once.compareAndSet(false, true)) task.run(svc); };
        pending.add(guarded);
        // Xizmat ishga tushmasa — 10 soniyadan keyin cheklangan rejimga o'tamiz
        UI.postDelayed(() -> { if (pending.remove(guarded)) guarded.run(null); }, 10000);
        if (binding) return;
        binding = true;
        try {
            Shizuku.bindUserService(new Shizuku.UserServiceArgs(
                    new ComponentName(BuildConfig.APPLICATION_ID, UserService.class.getName()))
                    .daemon(false).processNameSuffix("cleaner")
                    .debuggable(BuildConfig.DEBUG).version(BuildConfig.VERSION_CODE), CONN);
        } catch (Throwable t) {
            binding = false;
            flush(null);
        }
    }

    static String loadScript(Context c) {
        try (InputStream in = c.getAssets().open("tozala.sh")) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            return b.toString("UTF-8");
        } catch (Exception e) { return "echo 'Skript topilmadi'"; }
    }
}
