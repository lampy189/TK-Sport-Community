package com.tksport.app.di;

import android.app.Application;
import com.tksport.app.data.remote.ApiClient;

public final class DebugApplication extends Application {
    @Override public void onCreate() {
        super.onCreate();
        ApiClient.updateDebugRoute(this);
    }
}