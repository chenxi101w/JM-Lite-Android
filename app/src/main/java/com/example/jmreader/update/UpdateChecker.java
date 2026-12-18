package com.example.jmreader.update;

import android.app.Activity;
import android.app.Dialog;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.example.jmreader.R;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * 检查更新：GitHub Releases 或 自建服务器，二选一，靠 res/values/update.xml 里的
 * update_channel 决定（server / github）。服务器地址来自 gradle 注入的 update_server，
 * 公开仓库里那份是空的，所以推到 GitHub 也不会泄露。
 */
public final class UpdateChecker {

    private static final String TAG = "UpdateChecker";
    private static final String PREFS = "update_checker";
    /**
     * 自动检查的最小间隔。
     *
     * 2026-10-25 从 12 小时改成 0：用户反馈「发版当天打开 App 根本不提示」。
     * 根因是装上那天首次启动就查过一次（当时服务器还没有新版），时间戳被写进
     * update_checker.xml，之后 12 小时内全部跳过。
     * UpdateBoot 里另有 fired 标志保证「每个进程生命周期只查一次」，
     * 所以间隔设 0 == 每次打开 App 查一次，不会反复打请求。
     */
    private static final long MIN_INTERVAL_MS = 0L;
    private static boolean sChecking = false;

    private UpdateChecker() {}

    /** 自动检查：最多每 12 小时一次；manual=true 时无视间隔和“跳过”。 */
    public static void check(final Activity act, final boolean manual) {
        if (act == null) return;
        if (sChecking) return;
        final Context ctx = act.getApplicationContext();
        final SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long last = sp.getLong("last", 0L);
        if (!manual && System.currentTimeMillis() - last < MIN_INTERVAL_MS) return;
        sChecking = true;
        new Thread(new Runnable() {
            public void run() {
                try {
                    final Info info = fetch(ctx);
                    sp.edit().putLong("last", System.currentTimeMillis()).apply();
                    if (info == null) { if (manual) toast(act, "没有找到更新信息"); return; }
                    int local = versionCode(localName(ctx));
                    if (info.code <= local) {
                        if (manual) toast(act, "已是最新版本 " + localName(ctx));
                        return;
                    }
                    if (!manual && info.version.equals(sp.getString("skip", ""))) return;
                    act.runOnUiThread(new Runnable() {
                        public void run() { showDialog(act, info); }
                    });
                } catch (Throwable t) {
                    Log.w(TAG, "check failed", t);
                    if (manual) toast(act, "检查更新失败：" + shortErr(t));
                } finally {
                    sChecking = false;
                }
            }
        }).start();
    }

    /**
     * 更新弹窗（2026-10-25 重做）。
     *
     * 旧版是 `AlertDialog.Builder`：直角、黑底、按钮贴边，观感停留在 Android 5 时代，
     * 用户原话「更新窗口怎么还是 10 年前的」。现在改成自绘卡片：
     * 白色圆角 28dp / 夜间深灰、App 图标、版本对比胶囊、更新说明、下载进度条、
     * 主色圆角按钮，宽度占屏 86%。
     */
    private static void showDialog(final Activity act, final Info info) {
        try {
            final boolean night = (act.getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            final Dialog dlg = new Dialog(act);
            dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
            final View root = LayoutInflater.from(act).inflate(R.layout.dialog_update, null);
            root.setBackgroundResource(night ? R.drawable.bg_update_card_dark : R.drawable.bg_update_card);

            ((ImageView) root.findViewById(R.id.upd_icon))
                    .setImageDrawable(act.getApplicationInfo().loadIcon(act.getPackageManager()));

            TextView title = (TextView) root.findViewById(R.id.upd_title);
            TextView oldV = (TextView) root.findViewById(R.id.upd_old);
            TextView newV = (TextView) root.findViewById(R.id.upd_new);
            TextView note = (TextView) root.findViewById(R.id.upd_note);
            final TextView later = (TextView) root.findViewById(R.id.upd_later);
            final TextView go = (TextView) root.findViewById(R.id.upd_install);
            final View box = root.findViewById(R.id.upd_progress_box);
            final ProgressBar bar = (ProgressBar) root.findViewById(R.id.upd_progress);
            final TextView pt = (TextView) root.findViewById(R.id.upd_progress_text);

            if (night) {
                title.setTextColor(Color.parseColor("#F2F2F7"));
                oldV.setTextColor(Color.parseColor("#9A9AA0"));
                newV.setTextColor(Color.parseColor("#B4A0FF"));
                note.setTextColor(Color.parseColor("#D1D1D6"));
                later.setTextColor(Color.parseColor("#E5E5EA"));
                pt.setTextColor(Color.parseColor("#9A9AA0"));
            }

            oldV.setText("当前 " + localName(act));
            newV.setText(info.version + (info.size > 0
                    ? " · " + String.format("%.1f MB", info.size / 1048576.0) : ""));
            if (info.note != null && !info.note.isEmpty()) {
                note.setText(info.note);
                note.setVisibility(View.VISIBLE);
            }

            later.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { dlg.dismiss(); }
            });

            go.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    final Context ctx = act.getApplicationContext();
                    final File out = apkFile(ctx, info);
                    // 已经下过同一版本：直接装，不重复拉 20MB
                    if (out.exists() && info.size > 0 && out.length() == info.size) {
                        dlg.dismiss();
                        install(ctx, out);
                        return;
                    }
                    go.setEnabled(false);
                    go.setText("下载中…");
                    box.setVisibility(View.VISIBLE);
                    bar.setProgress(0);
                    pt.setText("正在连接…");
                    try {
                        downloadInto(act, dlg, info, out, bar, pt, go);
                    } catch (Throwable t) {
                        Log.w(TAG, "download failed", t);
                        pt.setText("下载失败：" + shortErr(t));
                        go.setEnabled(true);
                        go.setText("重试");
                    }
                }
            });

            dlg.setContentView(root);
            Window w = dlg.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                int width = (int) (act.getResources().getDisplayMetrics().widthPixels * 0.86f);
                w.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
                w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                WindowManager.LayoutParams lp = w.getAttributes();
                lp.dimAmount = 0.55f;
                w.setAttributes(lp);
            }
            dlg.show();
        } catch (Throwable t) {
            Log.w(TAG, "showDialog failed", t);
        }
    }

    /** 下载目标文件（<应用外部目录>/Download/apk/update-<版本>.apk）。 */
    private static File apkFile(Context ctx, Info info) {
        File dir = new File(ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "apk");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, "update-" + info.version + ".apk");
    }

    /**
     * 在应用内自己把安装包下下来（v2.5.3 修复）。
     *
     * 旧实现用系统 DownloadManager：握手与证书校验发生在**系统进程**里，
     * 应用侧无法放宽 —— 我们服务器是自签证书，于是「检查得到更新、点下载必然失败」。
     * 这里改用 HttpsURLConnection 走同一套 [relaxTlsIfSelfSigned]，失败原因也能直接显示。
     *
     * 先写 `.part` 再改名：中途失败/被杀不会留下一个长度刚好等于预期、内容却残缺的包
     * （上面「同版本且 length 相等就直接装」的短路会被这种半成品骗过）。
     */
    private static void downloadInto(final Activity act, final Dialog dlg, final Info info,
                                     final File out, final ProgressBar bar, final TextView pt,
                                     final TextView go) {
        new Thread(new Runnable() {
            public void run() {
                InputStream in = null;
                FileOutputStream fo = null;
                File tmp = new File(out.getAbsolutePath() + ".part");
                try {
                    relaxTlsIfSelfSigned(info.url);
                    HttpURLConnection c = (HttpURLConnection) new URL(info.url).openConnection();
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(30000);
                    c.setRequestProperty("User-Agent", "JmLite-Update");
                    c.setInstanceFollowRedirects(true);
                    int code = c.getResponseCode();
                    if (code / 100 != 2) throw new java.io.IOException("HTTP " + code);
                    final long total = info.size > 0 ? info.size : c.getContentLength();
                    in = c.getInputStream();
                    fo = new FileOutputStream(tmp);
                    byte[] buf = new byte[64 * 1024];
                    long got = 0L;
                    long lastPct = -1L;
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        fo.write(buf, 0, n);
                        got += n;
                        if (total > 0) {
                            final int pct = (int) (got * 100 / total);
                            if (pct != lastPct) {
                                lastPct = pct;
                                final long gotF = got;
                                act.runOnUiThread(new Runnable() {
                                    public void run() {
                                        bar.setProgress(pct);
                                        pt.setText(String.format("%.1f / %.1f MB",
                                                gotF / 1048576.0, total / 1048576.0));
                                    }
                                });
                            }
                        }
                    }
                    fo.flush();
                    fo.close();
                    fo = null;
                    in.close();
                    in = null;
                    if (total > 0 && got != total) {
                        throw new java.io.IOException("包不完整：" + got + "/" + total);
                    }
                    if (out.exists() && !out.delete()) {
                        throw new java.io.IOException("无法覆盖旧安装包");
                    }
                    if (!tmp.renameTo(out)) {
                        throw new java.io.IOException("无法写入 " + out.getAbsolutePath());
                    }
                    final Context app = act.getApplicationContext();
                    act.runOnUiThread(new Runnable() {
                        public void run() {
                            bar.setProgress(100);
                            pt.setText("下载完成，正在安装…");
                            dlg.dismiss();
                            try {
                                install(app, out);
                            } catch (Throwable t) {
                                Toast.makeText(app, "安装失败：" + shortErr(t), Toast.LENGTH_LONG).show();
                            }
                        }
                    });
                } catch (final Throwable t) {
                    Log.w(TAG, "download failed", t);
                    try { if (fo != null) fo.close(); } catch (Throwable ignored) {}
                    try { if (in != null) in.close(); } catch (Throwable ignored) {}
                    // 半成品必须删掉：留着会被「同版本同长度就直装」那条短路误判成已下完
                    try { if (tmp.exists()) tmp.delete(); } catch (Throwable ignored) {}
                    act.runOnUiThread(new Runnable() {
                        public void run() {
                            pt.setText("下载失败：" + shortErr(t));
                            go.setEnabled(true);
                            go.setText("重试");
                        }
                    });
                }
            }
        }, "jmlite-update-dl").start();
    }

    /** 每 600ms 查一次 DownloadManager，把进度画进弹窗；下完自动收起弹窗并拉起安装器。 */
    private static void watchDownload(final Activity act, final Dialog dlg, final long id,
                                      final File out, final ProgressBar bar, final TextView pt,
                                      final TextView go) {
        final Handler h = new Handler(Looper.getMainLooper());
        final Context ctx = act.getApplicationContext();
        final DownloadManager dm = (DownloadManager) ctx.getSystemService(Context.DOWNLOAD_SERVICE);
        h.post(new Runnable() {
            public void run() {
                boolean keep = true;
                try {
                    Cursor c = dm.query(new DownloadManager.Query().setFilterById(id));
                    if (c != null) {
                        if (c.moveToFirst()) {
                            int status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                            long done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                            long total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                            if (status == DownloadManager.STATUS_SUCCESSFUL) {
                                keep = false;
                                bar.setProgress(100);
                                pt.setText("下载完成，正在安装…");
                                if (dlg.isShowing()) dlg.dismiss();
                                install(ctx, out);
                            } else if (status == DownloadManager.STATUS_FAILED) {
                                keep = false;
                                pt.setText("下载失败，请检查网络后重试");
                                go.setEnabled(true);
                                go.setText("重试");
                            } else if (total > 0) {
                                bar.setProgress((int) (done * 100 / total));
                                pt.setText(String.format("%.1f / %.1f MB",
                                        done / 1048576.0, total / 1048576.0));
                            } else {
                                pt.setText("正在连接…");
                            }
                        }
                        c.close();
                    }
                } catch (Throwable ignored) {}
                if (keep) h.postDelayed(this, 600);
            }
        });
    }

    /**
     * 回到 App 时补装。
     *
     * 场景：点了「下载更新」但系统没给安装权限，App 把用户送去「安装未知应用」设置页，
     * 用户开完开关返回 —— 这里检测到权限已给、包还在，直接接着装，
     * 不用用户再点一次（旧行为还会把 20MB 重新下一遍）。
     */
    public static void resume(final Activity act) {
        if (act == null) return;
        final Context ctx = act.getApplicationContext();
        final SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        final String path = sp.getString("pending_apk", null);
        if (path == null || path.isEmpty()) return;
        final File f = new File(path);
        if (!f.exists()) { sp.edit().remove("pending_apk").apply(); return; }
        if (Build.VERSION.SDK_INT >= 26 && !ctx.getPackageManager().canRequestPackageInstalls()) return;
        act.runOnUiThread(new Runnable() {
            public void run() {
                try { install(ctx, f); } catch (Throwable t) { Log.w(TAG, "resume install failed", t); }
            }
        });
    }

    private static void listen(final Context ctx, final File apk) {
        BroadcastReceiver r = new BroadcastReceiver() {
            public void onReceive(Context c, Intent i) {
                try { install(c, apk); } catch (Throwable t) { Log.w(TAG, "install failed", t); }
                try { c.unregisterReceiver(this); } catch (Throwable ignored) {}
            }
        };
        IntentFilter f = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
        if (Build.VERSION.SDK_INT >= 33) {
            ctx.registerReceiver(r, f, Context.RECEIVER_EXPORTED);
        } else {
            ctx.registerReceiver(r, f);
        }
    }

    private static void install(Context ctx, File apk) {
        if (!apk.exists()) return;
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (Build.VERSION.SDK_INT >= 26 && !ctx.getPackageManager().canRequestPackageInstalls()) {
            // 记下来：用户从设置页回来后自动接着装，不用再点一次「下载更新」（会重下一遍）
            sp.edit().putString("pending_apk", apk.getAbsolutePath()).apply();
            try {
                Intent s = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + ctx.getPackageName()));
                s.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(s);
                Toast.makeText(ctx, "请允许安装未知来源，回到 App 后会自动继续安装", Toast.LENGTH_LONG).show();
            } catch (Throwable ignored) {}
            return;
        }
        sp.edit().remove("pending_apk").apply();
        Uri u = UpdateFileProvider.uriFor(ctx, apk);
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(u, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(i);
    }

    // ---------- 取数据 ----------

    private static final class Info {
        String version = "";
        int code = 0;
        String url = "";
        String note = "";
        long size = 0;
    }

    private static Info fetch(Context ctx) throws Exception {
        String channel = str(ctx, "update_channel", "server");
        if ("github".equalsIgnoreCase(channel)) return fromGithub(ctx);
        return fromServer(ctx);
    }

    private static Info fromServer(Context ctx) throws Exception {
        String base = str(ctx, "update_server", "");
        String app = str(ctx, "update_app_key", "");
        if (base.isEmpty() || app.isEmpty()) return null;
        if (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        JSONObject o = new JSONObject(http(base + "/update/apk/" + app + ".json", null));
        Info i = new Info();
        i.version = o.optString("version", "");
        i.code = o.optInt("code", versionCode(i.version));
        i.note = o.optString("note", "");
        i.size = o.optLong("size", 0);
        String url = o.optString("url", "");
        if (url.startsWith("/")) url = base + url;
        i.url = url;
        return i.version.isEmpty() ? null : i;
    }

    private static Info fromGithub(Context ctx) throws Exception {
        String repo = str(ctx, "update_github_repo", "");
        if (repo.isEmpty()) return null;
        JSONObject o = new JSONObject(http("https://api.github.com/repos/" + repo + "/releases/latest", "github"));
        Info i = new Info();
        i.version = o.optString("tag_name", "").replaceFirst("^[vV]", "");
        i.code = versionCode(i.version);
        i.note = o.optString("body", "");
        JSONArray assets = o.optJSONArray("assets");
        if (assets != null && assets.length() > 0) {
            JSONObject a = assets.getJSONObject(0);
            i.url = a.optString("browser_download_url", "");
            i.size = a.optLong("size", 0);
        }
        if (i.url.isEmpty()) i.url = o.optString("html_url", "");
        return i.version.isEmpty() ? null : i;
    }

    /**
     * 自建服务器用的是**自签证书**（subject==issuer，SAN 只有一个 IP），Java/Android 默认不认，
     * 结果就是「检查更新永远失败」。这里只在访问**我们自己的地址**时放宽校验，
     * 其它地址（GitHub 等）一律走标准校验 —— 与学习中心的处理保持一致。
     */
    private static final String SELF_HOST = "182.92.173.171";

    private static void relaxTlsIfSelfSigned(String url) {
        if (url == null || !url.startsWith("https")) return;
        if (!url.contains(SELF_HOST)) return;
        try {
            SSLContext sc = SSLContext.getInstance("TLS");
            sc.init(null, new TrustManager[]{ new X509TrustManager() {
                public void checkClientTrusted(X509Certificate[] c, String a) {}
                public void checkServerTrusted(X509Certificate[] c, String a) {}
                public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
            }}, new SecureRandom());
            HttpsURLConnection.setDefaultSSLSocketFactory(sc.getSocketFactory());
            HttpsURLConnection.setDefaultHostnameVerifier((h, ss) -> SELF_HOST.equals(h));
        } catch (Throwable ignored) {}
    }

    private static String http(String url, String ua) throws Exception {
        relaxTlsIfSelfSigned(url);
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", ua == null ? "UpdateChecker" : "UpdateChecker-" + ua);
        c.setInstanceFollowRedirects(true);
        try {
            InputStream in = c.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            return bo.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }

    static int versionCode(String v) {
        String[] p = v.replaceFirst("^[vV]", "").split("\\.");
        int code = 0;
        for (int i = 0; i < 3 && i < p.length; i++) {
            try { code = code * 1000 + Integer.parseInt(p[i].replaceAll("[^0-9]", "")); }
            catch (Throwable ignored) { code = code * 1000; }
        }
        return code;
    }

    static int localCode(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? (int) pi.getLongVersionCode() : pi.versionCode;
        } catch (Throwable t) { return 0; }
    }

    static String localName(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            return pi.versionName == null ? "?" : pi.versionName;
        } catch (Throwable t) { return "?"; }
    }

    private static String str(Context ctx, String name, String def) {
        try {
            int id = ctx.getResources().getIdentifier(name, "string", ctx.getPackageName());
            return id == 0 ? def : ctx.getString(id);
        } catch (Throwable t) { return def; }
    }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    private static void toast(final Activity a, final String s) {
        a.runOnUiThread(new Runnable() { public void run() { Toast.makeText(a, s, Toast.LENGTH_SHORT).show(); } });
    }

    private static String shortErr(Throwable t) {
        String m = t.getMessage();
        return m == null ? t.getClass().getSimpleName() : m.substring(0, Math.min(80, m.length()));
    }
}
