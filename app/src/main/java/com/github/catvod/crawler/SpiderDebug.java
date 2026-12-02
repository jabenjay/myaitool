package com.github.catvod.crawler;

import android.util.Log;

public class SpiderDebug {
    public static void log(Throwable th) {
        if (th != null) Log.d("SpiderDebug", th.getMessage() != null ? th.getMessage() : th.toString());
    }
    public static void log(String msg) {
        if (msg != null) Log.d("SpiderDebug", msg);
    }
}
