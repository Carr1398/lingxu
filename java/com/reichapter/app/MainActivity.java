package com.reichapter.app;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.content.pm.PackageManager;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.drawable.Icon;
import java.util.ArrayList;
import java.util.List;
import android.Manifest;
import android.database.Cursor;
import android.provider.MediaStore;
import android.graphics.BitmapFactory;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import java.io.File;
import java.io.FileOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Arrays;
import java.util.Comparator;
import org.json.JSONArray;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.JsResult;
import android.webkit.WebChromeClient;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.webkit.ValueCallback;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import android.graphics.Paint;
import android.graphics.BitmapFactory;
import android.graphics.RectF;
import android.net.Uri;
import android.content.ContentValues;
import android.os.Environment;
import android.provider.MediaStore;
import java.net.URLEncoder;
import android.text.TextUtils;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final java.util.ArrayDeque<String> LOG = new java.util.ArrayDeque<String>();
    static void logLine(String s) {
        synchronized (LOG) {
            LOG.addFirst(new SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA).format(new Date()) + "  " + s);
            while (LOG.size() > 300) LOG.removeLast();
        }
    }
    static String logText() {
        synchronized (LOG) {
            StringBuilder sb = new StringBuilder();
            for (String l : LOG) sb.append(l).append('\n');
            return sb.toString();
        }
    }

    private static final int REQ_COVER = 1001;
    private static final int REQ_EXPORT = 1002;
    private static final int REQ_IMPORT = 1003;
    private static final int REQ_PERM = 2001;
    private WebView web;
    private SharedPreferences sp;
    private String pendingPkg = null;
    private String exportPayload = null;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        sp = getSharedPreferences("reichapter", MODE_PRIVATE);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setTextZoom(sp.getInt("textZoom", 100));
        web.setBackgroundColor(Color.parseColor("#101014"));
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onJsConfirm(WebView v, String url, String message, final JsResult result) {
                try {
                    new AlertDialog.Builder(MainActivity.this)
                        .setMessage(message)
                        .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) { result.confirm(); }
                        })
                        .setNegativeButton("取消", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) { result.cancel(); }
                        })
                        .setOnCancelListener(new DialogInterface.OnCancelListener() {
                            public void onCancel(DialogInterface d) { result.cancel(); }
                        })
                        .show();
                    return true;
                } catch (Exception e) { result.cancel(); return true; }
            }

            @Override
            public boolean onJsAlert(WebView v, String url, String message, final JsResult result) {
                try {
                    new AlertDialog.Builder(MainActivity.this)
                        .setMessage(message)
                        .setPositiveButton("好", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) { result.confirm(); }
                        })
                        .show();
                    return true;
                } catch (Exception e) { result.confirm(); return true; }
            }
        });
        web.addJavascriptInterface(new Bridge(), "AndroidLib");
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.evaluateJavascript("window.__onResume&&window.__onResume()", null);
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("(window.__handleBack && window.__handleBack()) ? '1' : '0'", new ValueCallback<String>() {
            public void onReceiveValue(String v) {
                if (v == null || v.contains("0")) finish();
            }
        });
    }

    static String jsonEscape(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c == '"') sb.append("\\\"");
            else if (c == '\\') sb.append("\\\\");
            else if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
            else sb.append(c);
        }
        return sb.toString();
    }

    static String encode(Bitmap bm, int quality, boolean png) {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        if (png) bm.compress(Bitmap.CompressFormat.PNG, 100, bos);
        else bm.compress(Bitmap.CompressFormat.JPEG, quality, bos);
        return Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP);
    }

    private Icon appIcon(String pkg) {
        try {
            android.graphics.drawable.Drawable d = getPackageManager().getApplicationIcon(pkg);
            Bitmap bm = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(bm);
            d.setBounds(0, 0, 96, 96);
            d.draw(cv);
            return Icon.createWithBitmap(bm);
        } catch (Exception e) {
            return Icon.createWithResource(this, R.mipmap.ic_launcher);
        }
    }

    private String shoot(Uri u, int max, int q) {
        try {
            java.io.InputStream in = getContentResolver().openInputStream(u);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(in, null, o);
            if (in != null) in.close();
            int k = 1;
            while (o.outWidth / (k * 2) >= max && o.outHeight / (k * 2) >= max) k *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = k;
            in = getContentResolver().openInputStream(u);
            Bitmap bm = BitmapFactory.decodeStream(in, null, o2);
            if (in != null) in.close();
            if (bm == null) return "";
            int w = bm.getWidth(), h = bm.getHeight();
            if (w > max || h > max) {
                float sc = Math.min((float) max / w, (float) max / h);
                bm = Bitmap.createScaledBitmap(bm, Math.max(1, (int) (w * sc)), Math.max(1, (int) (h * sc)), true);
            }
            return "data:image/jpeg;base64," + encode(bm, q, false);
        } catch (Exception e) { return ""; }
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            if (out.size() > 8 * 1024 * 1024) break;
        }
        in.close();
        return out.toString("UTF-8");
    }

    private void eval(final String js) {
        runOnUiThread(new Runnable() { public void run() { web.evaluateJavascript(js, null); } });
    }

    private void toast(final String msg) {
        runOnUiThread(new Runnable() { public void run() {
            Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
        }});
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) { pendingPkg = null; exportPayload = null; return; }
        try {
            if (req == REQ_COVER && pendingPkg != null) {
                final String pkg = pendingPkg; pendingPkg = null;
                InputStream in = getContentResolver().openInputStream(data.getData());
                Bitmap bm = android.graphics.BitmapFactory.decodeStream(in);
                if (in != null) in.close();
                if (bm == null) return;
                int w = bm.getWidth(), h = bm.getHeight(), max = 640;
                if (w > max || h > max) {
                    float k = Math.min((float) max / w, (float) max / h);
                    bm = Bitmap.createScaledBitmap(bm, Math.max(1, (int) (w * k)), Math.max(1, (int) (h * k)), true);
                }
                final String url = "data:image/jpeg;base64," + encode(bm, 82, false);
                eval("window.__onCoverChosen && window.__onCoverChosen(" + JSONObject.quote(pkg) + "," + JSONObject.quote(url) + ")");
            } else if (req == REQ_EXPORT && exportPayload != null) {
                OutputStream os = getContentResolver().openOutputStream(data.getData());
                os.write(exportPayload.getBytes("UTF-8"));
                os.flush(); os.close();
                exportPayload = null;
                toast("已导出");
            } else if (req == REQ_IMPORT) {
                String json = readAll(getContentResolver().openInputStream(data.getData()));
                eval("window.__onImported && window.__onImported(" + JSONObject.quote(json) + ")");
            }
        } catch (Exception e) {
            toast("操作失败");
        }
    }

    private void autoBackup(String json) {
        try {
            long now = System.currentTimeMillis();
            if (now - sp.getLong("lastBackupAt", 0) < 60000) return;
            sp.edit().putLong("lastBackupAt", now).apply();
            File dir = new File(getExternalFilesDir(null), "backup");
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, "auto-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.CHINA).format(new Date()) + ".json");
            FileOutputStream fo = new FileOutputStream(f);
            fo.write(json.getBytes("UTF-8")); fo.close();
            File[] fs = dir.listFiles();
            if (fs != null && fs.length > 10) {
                Arrays.sort(fs, new Comparator<File>() { public int compare(File a, File b) { return Long.compare(a.lastModified(), b.lastModified()); } });
                for (int i = 0; i < fs.length - 10; i++) fs[i].delete();
            }
            sp.edit().putString("lastBackupFile", f.getName()).putLong("lastBackupTs", System.currentTimeMillis()).apply();
        } catch (Exception ignored) {}
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code == REQ_PERM) {
            boolean ok = res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED;
            eval("window.__onPermResult && window.__onPermResult(" + ok + ")");
        }
    }

    public class Bridge {
        @JavascriptInterface public String getData() { return sp.getString("data", "{}"); }

        @JavascriptInterface public void setData(String json) {
            sp.edit().putString("data", json).apply();
            try { WidgetProvider.updateAll(MainActivity.this); } catch (Exception ignored) {}
            autoBackup(json);
        }

        @JavascriptInterface public String listApps() {
            android.content.pm.PackageManager pm = getPackageManager();
            Intent main = new Intent(Intent.ACTION_MAIN);
            main.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> ris;
            try { ris = pm.queryIntentActivities(main, 0); } catch (Exception e) { return "[]"; }
            HashSet<String> seen = new HashSet<String>();
            final ArrayList<String[]> rows = new ArrayList<String[]>();
            for (ResolveInfo ri : ris) {
                if (ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (pkg == null || pkg.equals(getPackageName())) continue;
                if (!seen.add(pkg)) continue;
                CharSequence lab = ri.loadLabel(pm);
                rows.add(new String[]{pkg, lab == null ? pkg : lab.toString()});
            }
            Collections.sort(rows, new Comparator<String[]>() {
                public int compare(String[] a, String[] b) { return a[1].compareToIgnoreCase(b[1]); }
            });
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < rows.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append("{\"pkg\":\"").append(jsonEscape(rows.get(i)[0]))
                  .append("\",\"label\":\"").append(jsonEscape(rows.get(i)[1])).append("\"}");
            }
            return sb.append(']').toString();
        }

        @JavascriptInterface public String getIcon(String pkg) {
            try {
                Drawable d = getPackageManager().getApplicationIcon(pkg);
                int size = 96;
                Bitmap bm = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(bm);
                d.setBounds(0, 0, size, size);
                d.draw(c);
                return "data:image/png;base64," + encode(bm, 100, true);
            } catch (Exception e) { return ""; }
        }

        @JavascriptInterface public void pickCover(String pkg) {
            pendingPkg = pkg;
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("image/*");
            try { startActivityForResult(i, REQ_COVER); } catch (Exception e) { toast("打不开相册"); }
        }

        @JavascriptInterface public void exportData(String json) {
            exportPayload = json;
            String ver = "";
            try { ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception ignored) {}
            String name = "玲序备份-v" + ver + "-" + new SimpleDateFormat("yyyyMMdd-HHmm", Locale.CHINA).format(new Date()) + ".json";
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/json");
            i.putExtra(Intent.EXTRA_TITLE, name);
            try { startActivityForResult(i, REQ_EXPORT); } catch (Exception e) { toast("无法打开文件选择器"); }
        }

        @JavascriptInterface public void importData() {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            try { startActivityForResult(i, REQ_IMPORT); } catch (Exception e) { toast("无法打开文件选择器"); }
        }

        @JavascriptInterface public String fetchVnInfo(String title) {
            try {
                JSONObject body = new JSONObject();
                JSONArray f = new JSONArray(); f.put("search"); f.put("="); f.put(title);
                body.put("filters", f);
                body.put("fields", "title,released,rating,description,developers.name,image.url,extlinks.url,extlinks.label");
                body.put("results", 1);
                HttpURLConnection c = (HttpURLConnection) new URL("https://api.vndb.org/kana/vn").openConnection();
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                c.setRequestProperty("User-Agent", "lingxu/10");
                c.setConnectTimeout(8000);
                c.setReadTimeout(15000);
                OutputStream os = c.getOutputStream();
                os.write(body.toString().getBytes("UTF-8")); os.flush(); os.close();
                if (c.getResponseCode() != 200) return "{\"ok\":false,\"err\":\"查询失败\"}";
                JSONObject resp = new JSONObject(readAll(c.getInputStream()));
                JSONArray rs = resp.optJSONArray("results");
                if (rs == null || rs.length() == 0) return "{\"ok\":false,\"err\":\"没有匹配\"}";
                JSONObject v = rs.getJSONObject(0);
                JSONObject out = new JSONObject();
                out.put("ok", true);
                out.put("title", v.optString("title"));
                out.put("released", v.optString("released"));
                out.put("score", v.optDouble("rating", 0));
                String desc = v.optString("description", "");
                desc = desc.replaceAll("\\[url=[^\\]]*\\]", "").replaceAll("\\[/url\\]", "").replaceAll("\\[[a-z/]+\\]", "");
                out.put("desc", desc.trim());
                JSONArray devs = v.optJSONArray("developers");
                if (devs != null && devs.length() > 0) out.put("dev", devs.getJSONObject(0).optString("name"));
                JSONObject img = v.optJSONObject("image");
                out.put("imgUrl", img == null ? "" : img.optString("url", ""));
                JSONArray links = new JSONArray();
                JSONArray ex = v.optJSONArray("extlinks");
                if (ex != null) {
                    for (int i = 0; i < ex.length() && links.length() < 6; i++) {
                        JSONObject e = ex.getJSONObject(i);
                        String u = e.optString("url", "");
                        String lab = e.optString("label", "");
                        if (u.startsWith("https://") && !lab.isEmpty()) {
                            JSONObject l = new JSONObject();
                            l.put("label", lab); l.put("url", u);
                            links.put(l);
                        }
                    }
                }
                out.put("links", links);
                return out.toString();
            } catch (Exception e) {
                return "{\"ok\":false,\"err\":\"网络不通\"}";
            }
        }

        @JavascriptInterface public String fetchImage(String url) {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(8000); c.setReadTimeout(15000);
                c.setRequestProperty("User-Agent", "lingxu/10");
                if (c.getResponseCode() != 200) return "";
                Bitmap bm = android.graphics.BitmapFactory.decodeStream(c.getInputStream());
                if (bm == null) return "";
                int w = bm.getWidth(), h = bm.getHeight(), max = 640;
                if (w > max || h > max) {
                    float k = Math.min((float) max / w, (float) max / h);
                    bm = Bitmap.createScaledBitmap(bm, Math.max(1, (int) (w * k)), Math.max(1, (int) (h * k)), true);
                }
                return "data:image/jpeg;base64," + encode(bm, 82, false);
            } catch (Exception e) { return ""; }
        }

        @JavascriptInterface public String listBackups() {
            try {
                File dir = new File(getExternalFilesDir(null), "backup");
                File[] fs = dir.listFiles();
                if (fs == null) return "[]";
                Arrays.sort(fs, new Comparator<File>() { public int compare(File a, File b) { return Long.compare(b.lastModified(), a.lastModified()); } });
                StringBuilder sb = new StringBuilder("[");
                for (int i = 0; i < fs.length; i++) {
                    if (i > 0) sb.append(',');
                    sb.append("{\"name\":\"").append(jsonEscape(fs[i].getName()))
                      .append("\",\"ts\":").append(fs[i].lastModified())
                      .append(",\"size\":").append(fs[i].length()).append('}');
                }
                return sb.append(']').toString();
            } catch (Exception e) { return "[]"; }
        }

        @JavascriptInterface public String readBackup(String name) {
            try {
                File f = new File(new File(getExternalFilesDir(null), "backup"), name);
                if (!f.exists()) return "";
                return readAll(new java.io.FileInputStream(f));
            } catch (Exception e) { return ""; }
        }

        @JavascriptInterface public void log(String msg) {
            logLine("js · " + msg);
        }

        @JavascriptInterface public String readLog() {
            return logText();
        }

        @JavascriptInterface public void exportLog() {
            try {
                StringBuilder sb = new StringBuilder();
                sb.append("玲序诊断信息\n");
                sb.append("时间：").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(new Date())).append('\n');
                try {
                    android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
                    sb.append("版本：").append(pi.versionName).append(" (").append(pi.versionCode).append(")\n");
                } catch (Exception ignored) {}
                sb.append("设备：").append(android.os.Build.MANUFACTURER).append(' ').append(android.os.Build.MODEL)
                  .append(" · Android ").append(android.os.Build.VERSION.RELEASE).append('\n');
                sb.append("库内作品：").append(sp.getString("data", "{}").length()).append(" 字节数据\n\n");
                sb.append("—— 最近记录 ——\n").append(logText());
                exportPayload = sb.toString();
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("text/plain");
                i.putExtra(Intent.EXTRA_TITLE, "玲序诊断-" + new SimpleDateFormat("yyyyMMdd-HHmm", Locale.CHINA).format(new Date()) + ".txt");
                startActivityForResult(i, REQ_EXPORT);
            } catch (Exception e) { toast("导出失败"); }
        }

        @JavascriptInterface public void setTextZoom(int percent) {
            if (percent < 70 || percent > 150) percent = 100;
            sp.edit().putInt("textZoom", percent).apply();
            final int v = percent;
            runOnUiThread(new Runnable() { public void run() { web.getSettings().setTextZoom(v); } });
        }

        @JavascriptInterface public void setShortcuts(String json) {
            if (android.os.Build.VERSION.SDK_INT < 25) return;
            try {
                ShortcutManager sm = (ShortcutManager) getSystemService(SHORTCUT_SERVICE);
                if (sm == null) return;
                JSONArray arr = new JSONArray(json);
                ArrayList<ShortcutInfo> list = new ArrayList<ShortcutInfo>();
                for (int i = 0; i < arr.length() && i < 4; i++) {
                    JSONObject o = arr.getJSONObject(i);
                    String pkg = o.optString("pkg", "");
                    String title = o.optString("title", pkg);
                    Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
                    if (launch == null) continue;
                    ShortcutInfo si = new ShortcutInfo.Builder(MainActivity.this, "recent-" + i)
                        .setShortLabel(title.length() > 10 ? title.substring(0, 10) : title)
                        .setLongLabel(title)
                        .setIcon(appIcon(pkg))
                        .setIntent(launch)
                        .build();
                    list.add(si);
                }
                sm.setDynamicShortcuts(list);
            } catch (Exception e) { logLine("快捷方式更新失败"); }
        }

        @JavascriptInterface public String appVersion() {
            try {
                return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            } catch (Exception e) { return "?"; }
        }

        @JavascriptInterface public void openUrl(String url) {
            try {
                if (!url.startsWith("https://") && !url.startsWith("http://")) return;
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Exception e) { toast("打不开这个链接"); }
        }

        @JavascriptInterface public String exportShots(String idsJson, String title) {
            try {
                JSONArray ids = new JSONArray(idsJson);
                String folder = "玲序/" + (title == null || title.isEmpty() ? "未分类" : title.replaceAll("[\\\\/:*?\"<>|]", "_"));
                int ok = 0;
                for (int i = 0; i < ids.length(); i++) {
                    long id = ids.getLong(i);
                    Uri src = android.content.ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id);
                    java.io.InputStream in = getContentResolver().openInputStream(src);
                    if (in == null) continue;
                    ContentValues cv = new ContentValues();
                    cv.put("_display_name", "lingxu-" + System.currentTimeMillis() + "-" + i + ".jpg");
                    cv.put("mime_type", "image/jpeg");
                    cv.put("relative_path", Environment.DIRECTORY_PICTURES + "/" + folder);
                    Uri dst = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
                    if (dst == null) { in.close(); continue; }
                    OutputStream out = getContentResolver().openOutputStream(dst);
                    byte[] buf = new byte[8192]; int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    out.close(); in.close();
                    ok++;
                }
                return ok > 0 ? ("已复制 " + ok + " 张到相册 Pictures/" + folder) : "复制失败";
            } catch (Exception e) { logLine("截图导出失败"); return "复制失败"; }
        }

        @JavascriptInterface public String scanShots(long fromMs, long toMs) {
            StringBuilder sb = new StringBuilder("[");
            try {
                long fromSec = fromMs / 1000, toSec = toMs / 1000;
                Uri base = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
                String[] proj = {MediaStore.Images.Media._ID, MediaStore.Images.Media.DATE_ADDED};
                String sel = MediaStore.Images.Media.DATE_ADDED + " >= ? AND " + MediaStore.Images.Media.DATE_ADDED + " <= ?";
                Cursor c = getContentResolver().query(base, proj, sel, new String[]{String.valueOf(fromSec), String.valueOf(toSec)},
                        MediaStore.Images.Media.DATE_ADDED + " DESC");
                int n = 0;
                if (c != null) {
                    while (c.moveToNext() && n < 60) {
                        long id = c.getLong(0), sec = c.getLong(1);
                        Uri u = android.content.ContentUris.withAppendedId(base, id);
                        String thumb = shoot(u, 420, 75);
                        if (thumb.isEmpty()) continue;
                        if (n > 0) sb.append(',');
                        sb.append("{\"id\":").append(id).append(",\"t\":").append(sec * 1000)
                          .append(",\"thumb\":\"").append(thumb).append('"');
                        sb.append('}');
                        n++;
                    }
                    c.close();
                }
            } catch (Exception e) { }
            return sb.append(']').toString();
        }

        @JavascriptInterface public String viewShot(long id) {
            try {
                Uri u = android.content.ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id);
                Intent i = new Intent(Intent.ACTION_VIEW);
                i.setDataAndType(u, "image/*");
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(i);
                return "ok";
            } catch (Exception e) { return "没有能打开图片的应用"; }
        }

        @JavascriptInterface public String fullShot(long id) {
            try {
                Uri u = android.content.ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id);
                return shoot(u, 2600, 92);
            } catch (Exception e) { return ""; }
        }

        @JavascriptInterface public boolean hasMediaPermission() {
            if (android.os.Build.VERSION.SDK_INT >= 33)
                return checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED;
            return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
        }

        @JavascriptInterface public void requestMediaPermission() {
            if (android.os.Build.VERSION.SDK_INT >= 33)
                requestPermissions(new String[]{Manifest.permission.READ_MEDIA_IMAGES}, REQ_PERM);
            else
                requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, REQ_PERM);
        }

        @JavascriptInterface public String translate(String text) {
            try {
                StringBuilder out = new StringBuilder();
                int i = 0, n = text.length();
                while (i < n && out.length() < 12000) {
                    int end = Math.min(n, i + 450);
                    int cut = text.lastIndexOf(' ', end);
                    if (cut <= i) cut = end;
                    String part = text.substring(i, cut).trim();
                    i = cut;
                    if (part.isEmpty()) continue;
                    String u = "https://api.mymemory.translated.net/get?q=" + URLEncoder.encode(part, "UTF-8") + "&langpair=en|zh-CN";
                    HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
                    c.setConnectTimeout(8000); c.setReadTimeout(15000);
                    c.setRequestProperty("User-Agent", "lingxu/13");
                    if (c.getResponseCode() != 200) { out.append(part); continue; }
                    JSONObject r = new JSONObject(readAll(c.getInputStream()));
                    JSONObject rd = r.optJSONObject("responseData");
                    String t = rd == null ? "" : rd.optString("translatedText", "");
                    out.append(t.isEmpty() ? part : t);
                }
                return out.toString().replace("&amp;", "&").replace("&#39;", "'").replace("&quot;", "\"");
            } catch (Exception e) { return ""; }
        }

        @JavascriptInterface public String monthCard(String json) {
            try {
                JSONObject d = new JSONObject(json);
                int W = 1080, H = 1440;
                Bitmap bm = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
                Canvas cv = new Canvas(bm);
                cv.drawColor(Color.parseColor("#101014"));
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(Color.parseColor("#F2A4B8"));
                cv.drawRect(0, 0, W, 14, p);
                p.setColor(Color.parseColor("#ECECF1"));
                p.setTextSize(64); p.setFakeBoldText(true);
                cv.drawText("玲序 · 月度回顾", 80, 200, p);
                p.setColor(Color.parseColor("#8B8B9A")); p.setTextSize(38); p.setFakeBoldText(false);
                cv.drawText(d.optString("month", ""), 80, 262, p);
                String[][] metrics = {
                    {"本月时长", d.optString("monthTime", "-")},
                    {"总时长", d.optString("totalTime", "-")},
                    {"通关", d.optString("done", "0") + " 部"},
                    {"在玩", d.optString("playing", "0") + " 部"}
                };
                int bw = (W - 160 - 30) / 2, bh = 220;
                for (int i = 0; i < 4; i++) {
                    int x = 80 + (i % 2) * (bw + 30), y = 320 + (i / 2) * (bh + 30);
                    p.setColor(Color.parseColor("#1B1B22"));
                    cv.drawRoundRect(new RectF(x, y, x + bw, y + bh), 28, 28, p);
                    p.setColor(Color.parseColor("#8B8B9A")); p.setTextSize(30);
                    cv.drawText(metrics[i][0], x + 34, y + 62, p);
                    p.setColor(Color.parseColor("#F2A4B8")); p.setTextSize(54); p.setFakeBoldText(true);
                    cv.drawText(metrics[i][1], x + 34, y + 145, p);
                    p.setFakeBoldText(false);
                }
                p.setColor(Color.parseColor("#ECECF1")); p.setTextSize(40); p.setFakeBoldText(true);
                cv.drawText("玩得最多", 80, 960, p);
                p.setFakeBoldText(false);
                JSONArray top = d.optJSONArray("top");
                int y = 1030;
                if (top != null) {
                    for (int i = 0; i < Math.min(5, top.length()); i++) {
                        JSONObject g = top.getJSONObject(i);
                        p.setColor(Color.parseColor("#8B8B9A")); p.setTextSize(34);
                        cv.drawText(String.valueOf(i + 1), 80, y, p);
                        p.setColor(Color.parseColor("#ECECF1")); p.setTextSize(36);
                        cv.drawText(TextUtils.ellipsize(g.optString("t"), new android.text.TextPaint(p), 620, TextUtils.TruncateAt.END).toString(), 130, y, p);
                        p.setColor(Color.parseColor("#8B8B9A")); p.setTextSize(32);
                        cv.drawText(g.optString("d"), 820, y, p);
                        y += 72;
                    }
                }
                p.setColor(Color.parseColor("#8B8B9A")); p.setTextSize(28);
                cv.drawText("玲序 · 本地 Galgame 收藏库", 80, H - 60, p);

                File dir = new File(getExternalFilesDir(null), "card");
                if (!dir.exists()) dir.mkdirs();
                File f = new File(dir, "month-" + System.currentTimeMillis() + ".png");
                FileOutputStream fo = new FileOutputStream(f);
                bm.compress(Bitmap.CompressFormat.PNG, 100, fo);
                fo.close();
                Uri uri = null;
                if (android.os.Build.VERSION.SDK_INT >= 29) {
                    ContentValues cv2 = new ContentValues();
                    cv2.put("_display_name", "玲序月度回顾-" + d.optString("month", "") + ".png");
                    cv2.put("mime_type", "image/png");
                    cv2.put("relative_path", Environment.DIRECTORY_PICTURES + "/玲序");
                    Uri item = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv2);
                    if (item != null) {
                        OutputStream os = getContentResolver().openOutputStream(item);
                        bm.compress(Bitmap.CompressFormat.PNG, 100, os);
                        os.close();
                        uri = item;
                    }
                }
                return uri == null ? ("已保存到 " + f.getAbsolutePath()) : "已保存到相册「Pictures/玲序」";
            } catch (Exception e) { logLine("月度卡片失败"); return "生成失败"; }
        }

        @JavascriptInterface public String openApp(final String pkg) {
            final Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
            if (i == null) { logLine("启动失败：未安装 " + pkg); return "没找到这个游戏"; }
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            runOnUiThread(new Runnable() {
                public void run() {
                    try { startActivity(i); }
                    catch (Exception e) { Toast.makeText(MainActivity.this, "启动失败", Toast.LENGTH_SHORT).show(); }
                }
            });
            return "ok";
        }
    }
}
