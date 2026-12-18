package com.example.jmreader.update;

import android.app.Activity;
import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

/**
 * 进程启动的钩子：第一个界面显示出来后自动查一次更新。
 *
 * 2026-10-25：自动检查间隔已降为 0（每次打开都查），另外每次回前台还会调用
 * {@link UpdateChecker#resume} 补装「被权限打断」的安装。
 */
public class UpdateBoot extends ContentProvider {

    private boolean fired = false;

    @Override
    public boolean onCreate() {
        try {
            Context c = getContext();
            if (c instanceof Application) {
                ((Application) c).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                    public void onActivityCreated(Activity a, Bundle b) {}
                    public void onActivityStarted(Activity a) {}
                    public void onActivityResumed(final Activity a) {
                        // 每次回前台都补一次：上次因为「允许安装未知应用」没开而中断的安装
                        try { UpdateChecker.resume(a); } catch (Throwable ignored) {}
                        if (fired) return;
                        fired = true;
                        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                            public void run() {
                                try { UpdateChecker.check(a, false); } catch (Throwable ignored) {}
                            }
                        }, 1800);
                    }
                    public void onActivityPaused(Activity a) {}
                    public void onActivityStopped(Activity a) {}
                    public void onActivitySaveInstanceState(Activity a, Bundle b) {}
                    public void onActivityDestroyed(Activity a) {}
                });
            }
        } catch (Throwable ignored) {}
        return true;
    }

    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
