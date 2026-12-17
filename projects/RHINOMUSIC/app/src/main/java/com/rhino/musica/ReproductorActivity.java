package com.rhino.musica;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.os.*;
import android.view.*;
import android.widget.*;

public class ReproductorActivity extends Activity {

    int ACENTO;
    LinearLayout root;
    ImageView portada;
    TextView titulo, artista, tPos, tDur, bPlay, bRepetir, bFav;
    SeekBar seek;
    Handler h = new Handler();
    boolean arrastrando = false;
    int ultimo = -2;
    Bitmap ultimaPortada = null;

    Runnable tick = new Runnable() {
        public void run() {
            actualizar();
            h.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        MusicService.repetir = getSharedPreferences("rhino", MODE_PRIVATE)
            .getBoolean("repetir", false);
        ACENTO = getSharedPreferences("rhino", MODE_PRIVATE)
            .getInt("t_acento", Color.parseColor("#E5002B"));

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(48, 80, 48, 48);
        fondo(ACENTO);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView cerrar = texto("⌄", 30, Color.WHITE);
        cerrar.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        top.addView(cerrar);
        TextView t = texto("RHINO MUSIC", 14, ACENTO);
        t.setGravity(Gravity.CENTER);
        top.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        bFav = texto("♡", 28, Color.WHITE);
        bFav.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                int act = MusicService.actual;
                if (act >= 0 && act < MusicService.ids.size()) {
                    Favoritos.alternar(ReproductorActivity.this, MusicService.ids.get(act));
                    ponerFav();
                }
            }
        });
        top.addView(bFav);
        root.addView(top);

        int lado = getResources().getDisplayMetrics().widthPixels - 96;
        portada = new ImageView(this);
        portada.setScaleType(ImageView.ScaleType.CENTER_CROP);
        portada.setBackgroundColor(Color.parseColor("#222222"));
        portada.setOutlineProvider(new ViewOutlineProvider() {
            public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), 40);
            }
        });
        portada.setClipToOutline(true);
        LinearLayout.LayoutParams lpP = new LinearLayout.LayoutParams(lado, lado);
        lpP.setMargins(0, 40, 0, 40);
        root.addView(portada, lpP);

        titulo = texto("Elige una canción", 22, Color.WHITE);
        titulo.setTypeface(null, Typeface.BOLD);
        titulo.setSingleLine(true);
        titulo.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE);
        titulo.setSelected(true);
        root.addView(titulo);

        artista = texto("", 14, Color.LTGRAY);
        artista.setSingleLine(true);
        root.addView(artista);

        root.addView(new View(this), new LinearLayout.LayoutParams(-1, 0, 1));

        seek = new SeekBar(this);
        seek.setProgressTintList(ColorStateList.valueOf(ACENTO));
        seek.setThumbTintList(ColorStateList.valueOf(ACENTO));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (user) tPos.setText(fmt(p));
            }
            public void onStartTrackingTouch(SeekBar s) { arrastrando = true; }
            public void onStopTrackingTouch(SeekBar s) {
                arrastrando = false;
                try {
                    if (MusicService.mp != null) MusicService.mp.seekTo(s.getProgress());
                } catch (Exception e) {}
            }
        });
        root.addView(seek);

        LinearLayout tiempos = new LinearLayout(this);
        tPos = texto("0:00", 12, Color.LTGRAY);
        tDur = texto("0:00", 12, Color.LTGRAY);
        tDur.setGravity(Gravity.RIGHT);
        tiempos.addView(tPos, new LinearLayout.LayoutParams(0, -2, 1));
        tiempos.addView(tDur, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(tiempos);

        LinearLayout fila = new LinearLayout(this);
        fila.setGravity(Gravity.CENTER_VERTICAL);
        fila.setPadding(0, 32, 0, 0);

        bRepetir = texto("↻", 26, Color.WHITE);
        bRepetir.setGravity(Gravity.CENTER);
        bRepetir.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                MusicService.guardarRepetir(ReproductorActivity.this, !MusicService.repetir);
                actualizar();
            }
        });
        fila.addView(bRepetir, new LinearLayout.LayoutParams(0, -2, 1));

        TextView ant = texto("|◀", 26, Color.WHITE);
        ant.setGravity(Gravity.CENTER);
        ant.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { enviar("PREV", 0); }
        });
        fila.addView(ant, new LinearLayout.LayoutParams(0, -2, 1));

        bPlay = texto("▶", 28, Color.WHITE);
        bPlay.setGravity(Gravity.CENTER);
        GradientDrawable aro = new GradientDrawable();
        aro.setShape(GradientDrawable.OVAL);
        aro.setStroke(5, Color.WHITE);
        aro.setColor(Color.TRANSPARENT);
        bPlay.setBackground(aro);
        bPlay.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (MusicService.actual >= 0 || MusicService.mp != null) enviar("TOGGLE", 0);
            }
        });
        fila.addView(bPlay, new LinearLayout.LayoutParams(170, 170));

        TextView sig = texto("▶|", 26, Color.WHITE);
        sig.setGravity(Gravity.CENTER);
        sig.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { enviar("NEXT", 0); }
        });
        fila.addView(sig, new LinearLayout.LayoutParams(0, -2, 1));

        TextView cola = texto("☰", 26, Color.WHITE);
        cola.setGravity(Gravity.CENTER);
        cola.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { mostrarLista(); }
        });
        fila.addView(cola, new LinearLayout.LayoutParams(0, -2, 1));

        root.addView(fila);
        setContentView(root);
    }

    TextView texto(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    void fondo(int color) {
        int oscuro = Color.rgb(
            (int) (Color.red(color) * 0.45),
            (int) (Color.green(color) * 0.45),
            (int) (Color.blue(color) * 0.45));
        GradientDrawable g = new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{oscuro, Color.parseColor("#0A0A0A")});
        root.setBackground(g);
    }

    void enviar(String accion, int i) {
        if ("PLAY".equals(accion) && MusicService.ids.isEmpty()) return;
        Intent s = new Intent(this, MusicService.class);
        s.setAction(accion);
        s.putExtra("i", i);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(s);
        else startService(s);
    }

    void mostrarLista() {
        String[] nombres = MusicService.titulos.toArray(new String[0]);
        new AlertDialog.Builder(this)
            .setTitle("Lista de canciones")
            .setItems(nombres, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int i) { enviar("PLAY", i); }
            })
            .show();
    }

    String fmt(int ms) {
        int s = ms / 1000;
        return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60);
    }

    void ponerFav() {
        int act = MusicService.actual;
        boolean f = act >= 0 && act < MusicService.ids.size()
            && Favoritos.es(this, MusicService.ids.get(act));
        bFav.setText(f ? "♥" : "♡");
        bFav.setTextColor(f ? ACENTO : Color.WHITE);
    }

    void actualizar() {
        int act = MusicService.actual;
        if (act != ultimo) {
            ultimo = act;
            if (act >= 0 && act < MusicService.titulos.size()) {
                titulo.setText(MusicService.titulos.get(act));
                String a = MusicService.artistas.get(act);
                artista.setText(a == null ? "" : a);
            } else {
                titulo.setText("Elige una canción");
                artista.setText("");
            }
            ponerFav();
        }

        Bitmap bmp = MusicService.caratula;
        if (bmp != ultimaPortada) {
            ultimaPortada = bmp;
            if (bmp != null) {
                portada.setImageBitmap(bmp);
                int px = Bitmap.createScaledBitmap(bmp, 1, 1, true).getPixel(0, 0);
                fondo(px);
            } else {
                portada.setImageDrawable(null);
                fondo(ACENTO);
            }
        }

        bRepetir.setText(MusicService.repetir ? "↻ 1" : "↻");
        bRepetir.setTextColor(MusicService.repetir ? ACENTO : Color.WHITE);

        MediaPlayer m = MusicService.mp;
        if (m == null || act < 0) {
            bPlay.setText("▶");
            return;
        }
        try {
            int pos = m.getCurrentPosition();
            int dur = m.getDuration();
            if (!arrastrando) {
                seek.setMax(dur);
                seek.setProgress(pos);
                tPos.setText(fmt(pos));
            }
            tDur.setText(fmt(dur));
            bPlay.setText(m.isPlaying() ? "❚❚" : "▶");
        } catch (Exception e) {}
    }

    @Override
    protected void onResume() {
        super.onResume();
        ultimo = -2;
        ultimaPortada = null;
        h.removeCallbacks(tick);
        h.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        h.removeCallbacks(tick);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        h.removeCallbacks(tick);
    }
}
