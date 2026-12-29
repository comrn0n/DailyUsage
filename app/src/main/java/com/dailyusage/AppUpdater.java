package com.dailyusage;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/** Consulta a última Release no GitHub e baixa/instala o APK de atualização. */
final class AppUpdater {

    private static final String LATEST_API = "https://api.github.com/repos/comrn0n/DailyUsage/releases/latest";
    static final int REQ_INSTALL_UNKNOWN = 200;

    static final class ReleaseInfo {
        final String version;
        final String notes;
        final String apkUrl;
        final long sizeBytes;

        ReleaseInfo(String version, String notes, String apkUrl, long sizeBytes) {
            this.version = version;
            this.notes = notes;
            this.apkUrl = apkUrl;
            this.sizeBytes = sizeBytes;
        }
    }

    interface ProgressCallback {
        void onProgress(int percent);
    }

    private AppUpdater() {}

    static ReleaseInfo fetchLatest() throws Exception {
        return fetchLatest(null);
    }

    /**
     * Consulta a última release usando ETag (If-None-Match) quando informado.
     * Retorna null se o servidor responder 304 Not Modified (não consome o limite da API do GitHub).
     */
    static ReleaseInfo fetchLatestIfModified(Context ctx) throws Exception {
        android.content.SharedPreferences prefs = ctx.getSharedPreferences("update_check", Context.MODE_PRIVATE);
        String etag = prefs.getString("last_etag", null);
        return fetchLatest(new EtagStore(prefs, etag));
    }

    private static final class EtagStore {
        final android.content.SharedPreferences prefs;
        final String etag;
        EtagStore(android.content.SharedPreferences prefs, String etag) {
            this.prefs = prefs;
            this.etag = etag;
        }
    }

    private static ReleaseInfo fetchLatest(EtagStore etagStore) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(LATEST_API).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(12_000);
        conn.setReadTimeout(15_000);
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        conn.setRequestProperty("User-Agent", "DailyUsage-Android");
        if (etagStore != null && etagStore.etag != null && !etagStore.etag.isEmpty()) {
            conn.setRequestProperty("If-None-Match", etagStore.etag);
        }

        int code = conn.getResponseCode();
        if (code == 304) {
            conn.disconnect();
            return null;
        }
        if (code != 200) {
            conn.disconnect();
            throw new IOException("HTTP " + code);
        }

        if (etagStore != null) {
            String newEtag = conn.getHeaderField("ETag");
            if (newEtag != null && !newEtag.isEmpty()) {
                etagStore.prefs.edit().putString("last_etag", newEtag).apply();
            }
        }

        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
        } finally {
            conn.disconnect();
        }

        JSONObject root = new JSONObject(sb.toString());
        String tag = root.optString("tag_name", "").trim();
        String version = tag.startsWith("v") || tag.startsWith("V") ? tag.substring(1) : tag;
        String notes = root.optString("body", "").trim();

        String apkUrl = null;
        long size = 0;
        JSONArray assets = root.optJSONArray("assets");
        if (assets != null) {
            for (int i = 0; i < assets.length(); i++) {
                JSONObject a = assets.getJSONObject(i);
                String name = a.optString("name", "");
                if (name.endsWith(".apk")) {
                    apkUrl = a.optString("browser_download_url", null);
                    size = a.optLong("size", 0);
                    break;
                }
            }
        }
        return new ReleaseInfo(version, notes, apkUrl, size);
    }

    static boolean isNewer(String candidate, String current) {
        String[] a = candidate.split("\\.");
        String[] b = current.split("\\.");
        int len = Math.max(a.length, b.length);
        for (int i = 0; i < len; i++) {
            int va = i < a.length ? parseIntSafe(a[i]) : 0;
            int vb = i < b.length ? parseIntSafe(b[i]) : 0;
            if (va != vb) return va > vb;
        }
        return false;
    }

    private static int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s.replaceAll("[^0-9]", ""));
        } catch (Exception e) {
            return 0;
        }
    }

    static File downloadApk(Context ctx, String urlStr, long expectedSize, ProgressCallback cb) throws Exception {
        HttpURLConnection conn = openFollowingRedirects(urlStr, 5);
        long total = conn.getContentLengthLong();
        if (total <= 0) total = expectedSize;

        File tmp = new File(ctx.getCacheDir(), ApkFileProvider.APK_NAME + ".part");
        File target = ApkFileProvider.getApkFile(ctx);

        try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(tmp)) {
            byte[] buf = new byte[16 * 1024];
            long readSum = 0;
            int lastPct = -1;
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
                readSum += n;
                if (total > 0 && cb != null) {
                    int pct = (int) Math.min(100, (readSum * 100L) / total);
                    if (pct != lastPct) {
                        lastPct = pct;
                        cb.onProgress(pct);
                    }
                }
            }
            out.flush();
        } finally {
            conn.disconnect();
        }

        if (target.exists()) target.delete();
        if (!tmp.renameTo(target)) throw new IOException("Falha ao salvar o APK");
        return target;
    }

    private static HttpURLConnection openFollowingRedirects(String urlStr, int maxRedirects) throws IOException {
        String current = urlStr;
        for (int i = 0; i <= maxRedirects; i++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(15_000);
            conn.setReadTimeout(30_000);
            conn.setRequestProperty("User-Agent", "DailyUsage-Android");
            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_MOVED_TEMP
                    || code == HttpURLConnection.HTTP_MOVED_PERM
                    || code == HttpURLConnection.HTTP_SEE_OTHER
                    || code == 307 || code == 308) {
                String next = conn.getHeaderField("Location");
                conn.disconnect();
                if (next == null) throw new IOException("Redirecionamento inválido");
                current = next;
                continue;
            }
            if (code != 200) {
                conn.disconnect();
                throw new IOException("HTTP " + code);
            }
            return conn;
        }
        throw new IOException("Muitos redirecionamentos");
    }

    /** Abre o instalador do Android para atualizar o app, pedindo permissão se necessário. */
    static boolean installApk(Activity activity) {
        if (Build.VERSION.SDK_INT >= 26 && !activity.getPackageManager().canRequestPackageInstalls()) {
            Intent perm = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + activity.getPackageName()));
            activity.startActivityForResult(perm, REQ_INSTALL_UNKNOWN);
            return false;
        }
        Intent install = new Intent(Intent.ACTION_VIEW);
        install.setDataAndType(ApkFileProvider.getApkUri(), "application/vnd.android.package-archive");
        install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        activity.startActivity(install);
        return true;
    }
}
