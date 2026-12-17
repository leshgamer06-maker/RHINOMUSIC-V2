package com.rhino.musica;

import android.app.*;
import android.content.*;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.MediaMetadata;
import android.media.MediaPlayer;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.provider.MediaStore;
import android.util.Size;
import android.widget.Toast;
import java.util.*;

public class MusicService extends Service {

    static final String CANAL = "rhino_music";
    static final int NOTIF_ID = 1;

    static List<Long> ids = new ArrayList<Long>();
    static List<String> titulos = new ArrayList<String>();
    static List<String> artistas = new ArrayList<String>();
    static MediaPlayer mp;
    static int actual = -1;
    static Bitmap caratula;
    static boolean repetir = false;

    NotificationManager nm;
    MediaSession sesion;

    public IBinder onBind(Intent i) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        repetir = getSharedPreferences("rhino", MODE_PRIVATE).getBoolean("repetir", false);

        nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel c = new NotificationChannel(
                CANAL, "Reproductor", NotificationManager.IMPORTANCE_LOW);
            c.setShowBadge(false);
            c.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(c);
        }

        sesion = new MediaSession(this, "RhinoMusic");
        sesion.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS
                      | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        sesion.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() {
                if (mp != null && !mp.isPlaying()) { mp.start(); refrescar(); }
            }
            @Override public void onPause() {
                if (mp != null && mp.isPlaying()) { mp.pause(); refrescar(); }
            }
            @Override public void onSkipToNext() {
                if (actual + 1 < ids.size()) reproducir(actual + 1);
                refrescar();
            }
            @Override public void onSkipToPrevious() {
                if (actual > 0) reproducir(actual - 1);
                refrescar();
            }
            @Override public void onSeekTo(long pos) {
                if (mp != null) { mp.seekTo((int) pos); refrescar(); }
            }
        });
        sesion.setActive(true);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            if (actual >= 0 && actual < ids.size() && mp == null) {
                reproducir(actual);
            }
            Notification n = crearNotificacion();
            startForegroundCompat(n);
            refrescar();
            return START_STICKY;
        }

        String accion = intent.getAction();

        if ("STOP".equals(accion)) {
            detener();
            return START_NOT_STICKY;
        }

        Notification n = crearNotificacion();
        startForegroundCompat(n);

        if ("PLAY".equals(accion)) {
            reproducir(intent.getIntExtra("i", 0));
        } else if ("TOGGLE".equals(accion)) {
            alternar();
        } else if ("NEXT".equals(accion)) {
            if (actual + 1 < ids.size()) reproducir(actual + 1);
        } else if ("PREV".equals(accion)) {
            if (actual > 0) reproducir(actual - 1);
        }

        refrescar();
        return START_STICKY;
    }

    void startForegroundCompat(Notification n) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, 2);
        } else {
            startForeground(NOTIF_ID, n);
        }
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        super.onTaskRemoved(rootIntent);
        if (mp != null && actual >= 0) {
            nm.notify(NOTIF_ID, crearNotificacion());
        } else {
            stopSelf();
        }
    }

    void reproducir(int i) {
        if (i < 0 || i >= ids.size()) return;
        try {
            if (mp != null) { mp.release(); mp = null; }
            actual = i;
            Uri uri = ContentUris.withAppendedId(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, ids.get(i));
            mp = new MediaPlayer();
            mp.setLooping(repetir);
            mp.setWakeMode(getApplicationContext(), PowerManager.PARTIAL_WAKE_LOCK);
            mp.setDataSource(this, uri);
            mp.prepare();
            mp.start();
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                public void onCompletion(MediaPlayer m) {
                    if (actual + 1 < ids.size()) reproducir(actual + 1);
                    refrescar();
                }
            });
            cargarCaratula(uri);
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo reproducir: " + e.getMessage(),
                Toast.LENGTH_LONG).show();
        }
    }

    void cargarCaratula(Uri uri) {
        caratula = null;
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                caratula = getContentResolver().loadThumbnail(uri, new Size(512, 512), null);
            } catch (Exception e) {
                caratula = null;
            }
        }
    }

    static void guardarRepetir(Context c, boolean v) {
        repetir = v;
        c.getSharedPreferences("rhino", Context.MODE_PRIVATE)
            .edit().putBoolean("repetir", v).apply();
        try { if (mp != null) mp.setLooping(v); } catch (Exception e) {}
    }

    void alternar() {
        if (mp == null) {
            if (actual >= 0 && actual < ids.size()) reproducir(actual);
            return;
        }
        try {
            if (mp.isPlaying()) mp.pause(); else mp.start();
        } catch (Exception e) {}
    }

    void detener() {
        if (mp != null) { mp.release(); mp = null; }
        actual = -1;
        stopForeground(true);
        stopSelf();
    }

    void actualizarSesion() {
        boolean suena = false;
        int pos = 0, dur = 0;
        try {
            if (mp != null) {
                suena = mp.isPlaying();
                pos = mp.getCurrentPosition();
                dur = mp.getDuration();
            }
        } catch (Exception e) {}

        MediaMetadata.Builder md = new MediaMetadata.Builder();
        if (actual >= 0 && actual < titulos.size()) {
            md.putString(MediaMetadata.METADATA_KEY_TITLE, titulos.get(actual));
            String art = artistas.get(actual);
            md.putString(MediaMetadata.METADATA_KEY_ARTIST, art == null ? "" : art);
            md.putLong(MediaMetadata.METADATA_KEY_DURATION, dur);
            if (caratula != null) {
                md.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, caratula);
            }
        }
        sesion.setMetadata(md.build());

        long acciones = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
            | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT
            | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO;

        PlaybackState ps = new PlaybackState.Builder()
            .setActions(acciones)
            .setState(suena ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
                      pos, suena ? 1f : 0f)
            .build();
        sesion.setPlaybackState(ps);
    }

    void refrescar() {
        actualizarSesion();
        nm.notify(NOTIF_ID, crearNotificacion());
    }

    PendingIntent pi(String accion) {
        Intent i = new Intent(this, MusicService.class);
        i.setAction(accion);
        return PendingIntent.getService(this, accion.hashCode(), i,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    Notification crearNotificacion() {
        boolean suena = false;
        try { suena = (mp != null && mp.isPlaying()); } catch (Exception e) {}

        String titulo = "RHINO MUSIC";
        String artista = "";
        if (actual >= 0 && actual < titulos.size()) {
            titulo = titulos.get(actual);
            artista = artistas.get(actual) == null ? "" : artistas.get(actual);
        }

        int acento = getSharedPreferences("rhino", MODE_PRIVATE)
            .getInt("t_acento", Color.parseColor("#E5002B"));

        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CANAL)
            : new Notification.Builder(this);

        Intent abrir = new Intent(this, MainActivity.class);
        abrir.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pAbrir = PendingIntent.getActivity(this, 0, abrir,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        b.setSmallIcon(android.R.drawable.ic_media_play)
         .setColor(acento)
         .setContentTitle(titulo)
         .setContentText(artista)
         .setContentIntent(pAbrir)
         .setOnlyAlertOnce(true)
         .setOngoing(suena)
         .setVisibility(Notification.VISIBILITY_PUBLIC)
         .addAction(android.R.drawable.ic_media_previous, "Anterior", pi("PREV"))
         .addAction(suena ? android.R.drawable.ic_media_pause
                          : android.R.drawable.ic_media_play,
                    suena ? "Pausa" : "Play", pi("TOGGLE"))
         .addAction(android.R.drawable.ic_media_next, "Siguiente", pi("NEXT"))
         .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cerrar", pi("STOP"))
         .setStyle(new Notification.MediaStyle()
             .setMediaSession(sesion.getSessionToken())
             .setShowActionsInCompactView(0, 1, 2));
        if (caratula != null) b.setLargeIcon(caratula);
        return b.build();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (mp != null) {
            try {
                if (!mp.isPlaying()) { mp.release(); mp = null; }
            } catch (Exception e) {}
        }
        if (sesion != null) {
            try { sesion.setActive(false); sesion.release(); } catch (Exception e) {}
        }
    }
}
