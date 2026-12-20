package uz.gameboost;

import android.content.ComponentName;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import rikka.shizuku.Shizuku;

/** Shizuku orqali shell buyruqlarini bajaradi. Faqat fon oqimidan chaqiring. */
public final class Shell {
    private Shell() {}

    private static volatile IUserService svc;
    private static volatile CountDownLatch latch;

    private static final ServiceConnection CONN = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName n, IBinder b) {
            svc = IUserService.Stub.asInterface(b);
            CountDownLatch l = latch; if (l != null) l.countDown();
        }
        @Override public void onServiceDisconnected(ComponentName n) { svc = null; }
    };

    public static boolean running() {
        try { return Shizuku.pingBinder() && !Shizuku.isPreV11(); } catch (Throwable t) { return false; }
    }

    public static boolean ready() {
        try { return running() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED; }
        catch (Throwable t) { return false; }
    }

    /** Ilova endi ochilgan bo'lsa, Shizuku ulanishini biroz kutadi. */
    public static boolean waitReady(long ms) {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            if (ready()) return true;
            try { Thread.sleep(100); } catch (InterruptedException e) { return false; }
        }
        return ready();
    }

    private static synchronized IUserService service() {
        IUserService s = svc;
        if (s != null && s.asBinder().pingBinder()) return s;
        svc = null;
        latch = new CountDownLatch(1);
        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                Shizuku.bindUserService(new Shizuku.UserServiceArgs(
                        new ComponentName(BuildConfig.APPLICATION_ID, UserService.class.getName()))
                        .daemon(false).processNameSuffix("shell")
                        .debuggable(BuildConfig.DEBUG).version(BuildConfig.VERSION_CODE), CONN);
            } catch (Throwable t) { latch.countDown(); }
        });
        try { latch.await(8, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
        return svc;
    }

    /** Buyruqni bajaradi; Shizuku yo'q bo'lsa null qaytaradi. */
    public static String exec(String cmd) {
        if (!waitReady(1500)) return null;
        IUserService s = service();
        if (s == null) return null;
        try { return s.run(cmd, ""); } catch (Throwable t) { svc = null; return null; }
    }
}
