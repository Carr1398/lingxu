package com.reichapter.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.RemoteViews;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;

public class WidgetProvider extends AppWidgetProvider {

    static void updateAll(Context c) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(c);
        ComponentName cn = new ComponentName(c, WidgetProvider.class);
        int[] ids = mgr.getAppWidgetIds(cn);
        for (int id : ids) {
            int h = mgr.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110);
            int rows = Math.max(2, Math.min(6, h / 34));
            mgr.updateAppWidget(id, build(c, rows));
        }
    }

    static RemoteViews build(Context c, int maxRows) {
        RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.widget);
        SharedPreferences sp = c.getSharedPreferences("reichapter", Context.MODE_PRIVATE);
        ArrayList<String[]> rows = new ArrayList<String[]>();
        int total = 0, playing = 0, done = 0;
        try {
            JSONObject root = new JSONObject(sp.getString("data", "{}"));
            if (root.has("games")) {
                JSONObject games = root.getJSONObject("games");
                total = games.length();
                Iterator<String> it = games.keys();
                final ArrayList<JSONObject> list = new ArrayList<JSONObject>();
                while (it.hasNext()) {
                    JSONObject g = games.getJSONObject(it.next());
                    if ("在玩".equals(g.optString("status"))) playing++;
                    if ("通关".equals(g.optString("status"))) done++;
                    list.add(g);
                }
                Collections.sort(list, new Comparator<JSONObject>() {
                    public int compare(JSONObject a, JSONObject b) { return b.optLong("added", 0) > a.optLong("added", 0) ? 1 : -1; }
                });
                for (int i = 0; i < Math.min(6, list.size()); i++) {
                    JSONObject g = list.get(i);
                    rows.add(new String[]{g.optString("pkg"), g.optString("title", g.optString("pkg"))});
                }
            }
        } catch (Exception ignored) {}
        rv.setTextViewText(R.id.widget_head, "玲序 · 共 " + total + " 部 · 在玩 " + playing + " · 通关 " + done);
        int[] rowIds = {R.id.widget_row1, R.id.widget_row2, R.id.widget_row3, R.id.widget_row4, R.id.widget_row5, R.id.widget_row6};
        int[] rowWrap = {R.id.wrow1, R.id.wrow2, R.id.wrow3, R.id.wrow4, R.id.wrow5, R.id.wrow6};
        int[] iconIds = {R.id.wicon1, R.id.wicon2, R.id.wicon3, R.id.wicon4, R.id.wicon5, R.id.wicon6};
        for (int i = 0; i < rowIds.length; i++) {
            if (i < rows.size() && i < maxRows) {
                String pkg = rows.get(i)[0], title = rows.get(i)[1];
                rv.setViewVisibility(rowWrap[i], android.view.View.VISIBLE);
                rv.setTextViewText(rowIds[i], title);
                try {
                    android.graphics.drawable.Drawable d = c.getPackageManager().getApplicationIcon(pkg);
                    android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888);
                    android.graphics.Canvas cv = new android.graphics.Canvas(bm);
                    d.setBounds(0, 0, 64, 64);
                    d.draw(cv);
                    rv.setImageViewBitmap(iconIds[i], bm);
                } catch (Exception ignored) {}
                Intent launch = c.getPackageManager().getLaunchIntentForPackage(pkg);
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    PendingIntent pi = PendingIntent.getActivity(c, 100 + i, launch,
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                    rv.setOnClickPendingIntent(rowWrap[i], pi);
                }
            } else {
                rv.setViewVisibility(rowWrap[i], android.view.View.GONE);
            }
        }
        Intent open = new Intent(c, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        rv.setOnClickPendingIntent(R.id.widget_head, PendingIntent.getActivity(c, 99, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        return rv;
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager mgr, int id, android.os.Bundle newOptions) {
        int h = newOptions.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110);
        int rows = Math.max(2, Math.min(6, h / 34));
        mgr.updateAppWidget(id, build(c, rows));
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager mgr, int[] ids) {
        for (int id : ids) {
            int h = mgr.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110);
            int rows = Math.max(2, Math.min(6, h / 34));
            mgr.updateAppWidget(id, build(c, rows));
        }
    }
}
