package uz.tozalagich;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

/** Uy ekranidagi raketa vidjeti: bosilsa ilovaga kirmasdan tozalaydi. */
public class RocketWidget extends AppWidgetProvider {

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        String text = c.getSharedPreferences(Cleaner.PREFS, 0).getString("widget_text", "Tozalash");
        for (int id : ids) m.updateAppWidget(id, views(c, text));
    }

    static RemoteViews views(Context c, String text) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_rocket);
        v.setTextViewText(R.id.widget_text, text);
        Intent i = new Intent(c, RocketActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        v.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(c, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        return v;
    }

    static void updateAll(Context c, String text) {
        c.getSharedPreferences(Cleaner.PREFS, 0).edit().putString("widget_text", text).apply();
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, RocketWidget.class));
        for (int id : ids) m.updateAppWidget(id, views(c, text));
    }
}
