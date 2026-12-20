package uz.tozalagich;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.WindowManager;

/** Shaffof oyna: raketa uchadi va telefon tozalanadi — ilovaga kirmasdan. */
public class RocketActivity extends Activity {
    private boolean needPermission;

    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        overridePendingTransition(0, 0);

        RocketView view = new RocketView(this);
        setContentView(view);
        view.setOnClickListener(v -> view.skip());
        view.setListener(() -> {
            if (needPermission) {
                startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
            finish();
            overridePendingTransition(0, 0);
        });

        if (Cleaner.busy) { view.setResult("⏳ Tozalanmoqda", "Biroz kuting"); return; }

        Cleaner.run(this, "tozala", out -> {
            boolean full = out.contains("To'liq rejim");
            String amount = Cleaner.summary(out);
            if (amount != null) amount = amount.replace(" + ichki keshlar", "");
            if (!full && !Cleaner.storageGranted(this)) {
                needPermission = true;
                view.setResult("🔒 Ruxsat kerak", "Ilova ochiladi — ruxsat bering");
            } else if (full) {
                view.setResult("🚀 " + amount + " bo'shatildi", "+ barcha ilovalar keshi tozalandi");
            } else if (amount == null || amount.startsWith("0 ")) {
                view.setResult("✨ Telefon toza", "To'liq tozalash uchun Shizuku'ni ulang");
            } else {
                view.setResult("🚀 " + amount + " bo'shatildi", "To'liq tozalash uchun Shizuku'ni ulang");
            }
        });
    }

    @Override public void onBackPressed() { finish(); overridePendingTransition(0, 0); }
}
