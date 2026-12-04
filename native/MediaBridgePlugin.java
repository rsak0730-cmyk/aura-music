package com.aura.music;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

@CapacitorPlugin(name = "MediaBridge")
public class MediaBridgePlugin extends Plugin {
    static MediaBridgePlugin inst;

    @Override
    public void load() { inst = this; }

    @PluginMethod
    public void update(PluginCall call) {
        Intent i = new Intent(getContext(), MediaService.class);
        i.setAction(MediaService.A_UPDATE);
        i.putExtra("title", call.getString("title", ""));
        i.putExtra("artist", call.getString("artist", ""));
        i.putExtra("playing", Boolean.TRUE.equals(call.getBoolean("playing", false)));
        i.putExtra("newTrack", Boolean.TRUE.equals(call.getBoolean("newTrack", false)));
        i.putExtra("art", call.getString("art", ""));
        Double pos = call.getDouble("position", 0.0);
        Double dur = call.getDouble("duration", 0.0);
        i.putExtra("position", pos == null ? 0L : pos.longValue());
        i.putExtra("duration", dur == null ? 0L : dur.longValue());
        try {
            if (Build.VERSION.SDK_INT >= 26) ContextCompat.startForegroundService(getContext(), i);
            else getContext().startService(i);
        } catch (Exception ignored) { }
        call.resolve();
    }

    @PluginMethod
    public void stop(PluginCall call) {
        try { getContext().stopService(new Intent(getContext(), MediaService.class)); } catch (Exception ignored) { }
        call.resolve();
    }

    @PluginMethod
    public void requestNotifications(PluginCall call) {
        if (Build.VERSION.SDK_INT >= 33 && getActivity() != null
                && ContextCompat.checkSelfPermission(getContext(), Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(getActivity(), new String[]{Manifest.permission.POST_NOTIFICATIONS}, 4242);
        }
        call.resolve();
    }

    static void emit(String action, long position) {
        if (inst == null) return;
        JSObject o = new JSObject();
        o.put("action", action);
        o.put("position", position);
        inst.notifyListeners("action", o);
    }
}
