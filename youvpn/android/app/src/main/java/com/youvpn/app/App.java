package com.youvpn.app;

import android.app.Application;
import com.wireguard.android.backend.GoBackend;

public class App extends Application {
    private static GoBackend backend;
    public static GoBackend backend(android.content.Context c) {
        if (backend == null) backend = new GoBackend(c.getApplicationContext());
        return backend;
    }
}
