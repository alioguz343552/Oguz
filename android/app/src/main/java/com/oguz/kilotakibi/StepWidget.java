package com.oguz.kilotakibi;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import org.json.JSONObject;

import java.text.NumberFormat;
import java.util.Locale;

/** Ana ekran widget'ı: bugünkü adımlar, kalan kalori ve su. */
public class StepWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context ctx, AppWidgetManager m, int[] ids) { for (int id : ids) m.updateAppWidget(id, views(ctx)); }

    static void updateAll(Context ctx) {
        AppWidgetManager m = AppWidgetManager.getInstance(ctx);
        int[] ids = m.getAppWidgetIds(new ComponentName(ctx, StepWidget.class));
        if (ids.length > 0) m.updateAppWidget(ids, views(ctx));
    }

    private static RemoteViews views(Context ctx) {
        NumberFormat nf = NumberFormat.getIntegerInstance(new Locale("tr", "TR"));
        RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget);
        long steps = 0;
        try { steps = new JSONObject(StepStore.history(ctx)).optLong(StepStore.today(), 0); } catch (Exception ignored) { }
        v.setTextViewText(R.id.wSteps, nf.format(steps));
        v.setProgressBar(R.id.wBar, 100, (int) Math.min(100, steps / 100), false);
        String kcal = "–", water = "–";
        try {
            android.content.SharedPreferences p = ctx.getSharedPreferences("widget", Context.MODE_PRIVATE);
            if (StepStore.today().equals(p.getString("day", ""))) {
                JSONObject s = new JSONObject(p.getString("sum", "{}"));
                if (!s.isNull("left")) { long l = s.getLong("left"); kcal = l >= 0 ? nf.format(l) + " kcal kaldı" : nf.format(-l) + " kcal fazla"; }
                water = s.optInt("water") + " / " + s.optInt("wg") + " bardak su";
            } else { kcal = "Bugün henüz kayıt yok"; water = "0 bardak su"; }
        } catch (Exception ignored) { }
        v.setTextViewText(R.id.wKcal, kcal);
        v.setTextViewText(R.id.wWater, water);
        Intent open = new Intent(ctx, MainActivity.class);
        v.setOnClickPendingIntent(R.id.wRoot, PendingIntent.getActivity(ctx, 1, open, PendingIntent.FLAG_IMMUTABLE));
        return v;
    }
}
