package com.onesmus.netpulse.notification;

import android.content.Context;

public class AppContext {
    private static Context context;

    public static void init(Context ctx) {
        context = ctx.getApplicationContext();
    }

    public static Context getContext() {
        return context;
    }
}