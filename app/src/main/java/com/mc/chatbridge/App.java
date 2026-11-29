package com.mc.chatbridge;

import android.app.Application;

public class App extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        ConfigHolder.init(this);
        ChatStore.get().init(this);
    }
}
