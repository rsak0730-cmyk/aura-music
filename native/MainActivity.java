package com.aura.music;

import android.os.Bundle;
import android.webkit.WebView;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(MediaBridgePlugin.class);
        super.onCreate(savedInstanceState);
    }

    // Keep the WebView (and its audio) alive when the app is backgrounded or the screen is off.
    private void keepAlive() {
        try {
            WebView w = getBridge().getWebView();
            w.onResume();
            w.resumeTimers();
        } catch (Exception ignored) { }
    }

    @Override
    public void onPause() { super.onPause(); keepAlive(); }

    @Override
    public void onStop() { super.onStop(); keepAlive(); }
}
