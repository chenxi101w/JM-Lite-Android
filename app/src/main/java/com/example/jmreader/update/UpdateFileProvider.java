package com.example.jmreader.update;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/** 把下载好的 apk 用 content:// 交给安装器（不然 Android 7+ 会因 FileUriExposedException 崩）。 */
public class UpdateFileProvider extends ContentProvider {

    public static Uri uriFor(Context ctx, File file) {
        return new Uri.Builder().scheme("content")
                .authority(ctx.getPackageName() + ".update.file")
                .appendPath(file.getName()).build();
    }

    /**
     * 把 content://.../update-<版本>.apk 映射回磁盘文件。
     *
     * ⚠️ 2026-10-25 修的 bug：这里原来写的是 `getExternalFilesDir(null)/apk`，
     * 而下载器实际把包放在 `getExternalFilesDir(DIRECTORY_DOWNLOADS)/apk`
     * （即 `Android/data/<包名>/files/Download/apk/`）—— 少了一层「Download」，
     * 于是 openFile 每次都 FileNotFoundException，安装器拿到空内容，
     * 报**「解析软件包时出现问题」**（用户看到的就是这个）。
     *
     * 现在两个位置都找：先新路径，再旧路径兜底（老版本下载到 files/apk/ 的用户还能装）。
     */
    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String name = uri.getLastPathSegment();
        Context c = getContext();
        File primary = new File(new File(c.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "apk"), name);
        if (primary.exists()) {
            return ParcelFileDescriptor.open(primary, ParcelFileDescriptor.MODE_READ_ONLY);
        }
        File legacy = new File(new File(c.getExternalFilesDir(null), "apk"), name);
        if (legacy.exists()) {
            return ParcelFileDescriptor.open(legacy, ParcelFileDescriptor.MODE_READ_ONLY);
        }
        throw new FileNotFoundException("apk not found: " + name);
    }

    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri u) { return "application/vnd.android.package-archive"; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
