package com.aura.music;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Base64;

public class MediaService extends Service {
    static final String A_UPDATE = "aura.UPDATE", A_TOGGLE = "aura.TOGGLE", A_NEXT = "aura.NEXT", A_PREV = "aura.PREV", A_STOP = "aura.STOP";
    private static final String CH = "aura_playback";
    private static final int ID = 4711;

    private MediaSession session;
    private PowerManager.WakeLock wl;
    private Bitmap art;
    private String title = "", artist = "";
    private boolean playing = false, started = false;
    private long pos = 0, dur = 0;

    @Override
    public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel c = new NotificationChannel(CH, "Music playback", NotificationManager.IMPORTANCE_LOW);
            c.setShowBadge(false);
            ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).createNotificationChannel(c);
        }
        session = new MediaSession(this, "AuraMusic");
        session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { MediaBridgePlugin.emit("play", 0); }
            @Override public void onPause() { MediaBridgePlugin.emit("pause", 0); }
            @Override public void onSkipToNext() { MediaBridgePlugin.emit("next", 0); }
            @Override public void onSkipToPrevious() { MediaBridgePlugin.emit("prev", 0); }
            @Override public void onSeekTo(long p) { MediaBridgePlugin.emit("seek", p); }
            @Override public void onStop() { MediaBridgePlugin.emit("pause", 0); }
        });
        session.setActive(true);
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "aura:playback");
        wl.setReferenceCounted(false);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent == null ? null : intent.getAction();
        if (a == null) { stopSelf(); return START_NOT_STICKY; }
        switch (a) {
            case A_UPDATE:
                title = intent.getStringExtra("title");
                artist = intent.getStringExtra("artist");
                playing = intent.getBooleanExtra("playing", false);
                pos = intent.getLongExtra("position", 0);
                dur = intent.getLongExtra("duration", 0);
                if (intent.getBooleanExtra("newTrack", false)) {
                    art = null;
                    String b64 = intent.getStringExtra("art");
                    if (b64 != null && !b64.isEmpty()) {
                        try { byte[] d = Base64.decode(b64, Base64.DEFAULT); art = BitmapFactory.decodeByteArray(d, 0, d.length); } catch (Exception ignored) { }
                    }
                }
                render();
                break;
            case A_TOGGLE: MediaBridgePlugin.emit(playing ? "pause" : "play", 0); break;
            case A_NEXT: MediaBridgePlugin.emit("next", 0); break;
            case A_PREV: MediaBridgePlugin.emit("prev", 0); break;
            case A_STOP:
                MediaBridgePlugin.emit("pause", 0);
                stopForeground(true);
                stopSelf();
                break;
            default: break;
        }
        return START_NOT_STICKY;
    }

    private PendingIntent act(String action, int code) {
        Intent i = new Intent(this, MediaService.class).setAction(action);
        int f = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT : PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 26) return PendingIntent.getForegroundService(this, code, i, f);
        return PendingIntent.getService(this, code, i, f);
    }

    private void render() {
        MediaMetadata.Builder md = new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, dur);
        if (art != null) md.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art);
        session.setMetadata(md.build());
        long actions = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_STOP;
        session.setPlaybackState(new PlaybackState.Builder().setActions(actions)
                .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, pos, playing ? 1f : 0f, SystemClock.elapsedRealtime()).build());

        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        Intent launch = getPackageManager().getLaunchIntentForPackage(getPackageName());
        PendingIntent content = PendingIntent.getActivity(this, 0, launch, Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        b.setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(title).setContentText(artist)
                .setContentIntent(content)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOnlyAlertOnce(true).setShowWhen(false).setOngoing(playing)
                .setDeleteIntent(act(A_STOP, 9))
                .addAction(android.R.drawable.ic_media_previous, "Previous", act(A_PREV, 1))
                .addAction(playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play, playing ? "Pause" : "Play", act(A_TOGGLE, 2))
                .addAction(android.R.drawable.ic_media_next, "Next", act(A_NEXT, 3))
                .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0, 1, 2));
        if (art != null) b.setLargeIcon(art);
        Notification n = b.build();

        if (playing || !started) {
            // startForeground must always follow startForegroundService, even if we are paused
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(ID, n);
            started = true;
        }
        if (playing) {
            if (!wl.isHeld()) wl.acquire();
        } else {
            if (wl.isHeld()) wl.release();
            stopForeground(false);
            ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).notify(ID, n);
        }
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        stopForeground(true);
        stopSelf();
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        if (wl != null && wl.isHeld()) wl.release();
        if (session != null) { session.setActive(false); session.release(); }
        super.onDestroy();
    }
}
