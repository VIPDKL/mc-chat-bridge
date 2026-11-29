package com.mc.chatbridge;

import android.content.Context;

public final class ConfigHolder {

    private static Config config;
    private static Context context;

    private ConfigHolder() {
    }

    public static void init(Context c) {
        context = c.getApplicationContext();
        config = Config.get(context);
    }

    public static Config config() {
        return config;
    }

    public static Context context() {
        return context;
    }
}
