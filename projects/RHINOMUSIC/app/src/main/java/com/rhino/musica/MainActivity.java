package com.rhino.musica;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.LruCache;
import android.util.Size;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {

    int ACENTO = Tema.ROJO;

    List<Long> ids = MusicService.ids;
    List<String> titulos = MusicService.titulos;
    List<String> artistas = MusicService.artistas;
    List<Integer> duraciones = new ArrayList<Integer>();

    List<Integer> visibles = new ArrayList<Integer>();
    Set<String> favs = new HashSet<String>();
    String consulta = "";
    boolean soloFav = false;

    LruCache<Long, Bitmap> cache = new LruCache<Long, Bitmap>(300);
    ExecutorService pool = Executors.newFixedThreadPool(3);

    BaseAdapter adapter;
    TextView contador, btnFav, fab, miniTitulo, miniArtista, miniPlay;
    ImageView miniImg;
    LinearLayout mini, filaBusqueda;
    EditText buscar;
    FrameLayout.LayoutParams lpF;

    Handler h = new Handler();
    int ultimo = -2;
    int miniActual = -2;
    Bitmap miniCaratula = null;
    boolean miniVisible = false;

    long idBorrando = -1;
    long idSonando = -1;

    Runnable tick = new Runnable() {
        public void run() {
            if (MusicService.actual != ultimo) {
                ultimo = MusicService.actual;
                adapter.notifyDataSetChanged();
            }
            actualizarMini();
            h.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        Tema.cargar(this);
        ACENTO = Tema.acento;
        favs = Favoritos.todos(this);

        FrameLayout marco = new FrameLayout(this);
        Tema.ponerFondo(marco, this);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, 48, 0, 0);

        LinearLayout barra = new LinearLayout(this);
        barra.setGravity(Gravity.CENTER_VERTICAL);
        barra.setPadding(32, 16, 12, 16);

        TextView titulo = new TextView(this);
        titulo.setText("RHINO MUSIC");
        titulo.setTextColor(ACENTO);
        titulo.setTextSize(22);
        titulo.setTypeface(null, Typeface.BOLD);
        barra.addView(titulo, new LinearLayout.LayoutParams(0, -2, 1));

        barra.addView(icono("🔍", new View.OnClickListener() {
            public void onClick(View v) { alternarBusqueda(); }
        }));

        btnFav = icono("♡", new View.OnClickListener() {
            public void onClick(View v) {
                soloFav = !soloFav;
                btnFav.setText(soloFav ? "♥" : "♡");
                btnFav.setTextColor(soloFav ? ACENTO : Color.WHITE);
                filtrar();
            }
        });
        barra.addView(btnFav);

        barra.addView(icono("⚙", new View.OnClickListener() {
            public void onClick(View v) {
                startActivityForResult(
                    new Intent(MainActivity.this, AjustesActivity.class), 20);
            }
        }));
        col.addView(barra);

        filaBusqueda = new LinearLayout(this);
        filaBusqueda.setVisibility(View.GONE);
        buscar = new EditText(this);
        buscar.setHint("Buscar canción o artista");
        buscar.setHintTextColor(Color.GRAY);
        buscar.setTextColor(Color.WHITE);
        buscar.setTextSize(16);
        buscar.setSingleLine(true);
        buscar.setPadding(40, 24, 40, 24);
        GradientDrawable gb = new GradientDrawable();
        gb.setColor(Color.argb(70, 255, 255, 255));
        gb.setCornerRadius(40);
        buscar.setBackground(gb);
        buscar.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            public void onTextChanged(CharSequence s, int a, int c, int d) {}
            public void afterTextChanged(Editable s) {
                consulta = s.toString();
                filtrar();
            }
        });
        filaBusqueda.addView(buscar, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams lpB = new LinearLayout.LayoutParams(-1, -2);
        lpB.setMargins(32, 0, 32, 8);
        col.addView(filaBusqueda, lpB);

        LinearLayout info = new LinearLayout(this);
        info.setPadding(32, 16, 32, 16);
        contador = new TextView(this);
        contador.setText("0 canciones");
        contador.setTextColor(Color.GRAY);
        contador.setTextSize(14);
        info.addView(contador, new LinearLayout.LayoutParams(0, -2, 1));
        TextView orden = new TextView(this);
        orden.setText("Título ↓");
        orden.setTextColor(Color.GRAY);
        orden.setTextSize(14);
        info.addView(orden);
        col.addView(info);

        ListView lista = new ListView(this);
        lista.setDividerHeight(0);
        adapter = new BaseAdapter() {
            public int getCount() { return visibles.size(); }
            public Object getItem(int p) { return visibles.get(p); }
            public long getItemId(int p) { return p; }
            public View getView(int p, View v, ViewGroup parent) {
                final int i = visibles.get(p);

                LinearLayout fila = new LinearLayout(MainActivity.this);
                fila.setGravity(Gravity.CENTER_VERTICAL);
                fila.setPadding(32, 14, 8, 14);

                ImageView img = new ImageView(MainActivity.this);
                img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                img.setBackgroundColor(Color.parseColor("#1E1E1E"));
                img.setOutlineProvider(new ViewOutlineProvider() {
                    public void getOutline(View vw, Outline o) {
                        o.setRoundRect(0, 0, vw.getWidth(), vw.getHeight(), 16);
                    }
                });
                img.setClipToOutline(true);
                img.setTag(Long.valueOf(ids.get(i)));
                cargarMini(img, ids.get(i));
                LinearLayout.LayoutParams lpI = new LinearLayout.LayoutParams(140, 140);
                lpI.setMargins(0, 0, 32, 0);
                fila.addView(img, lpI);

                LinearLayout txt = new LinearLayout(MainActivity.this);
                txt.setOrientation(LinearLayout.VERTICAL);

                TextView t = new TextView(MainActivity.this);
                t.setText(titulos.get(i));
                t.setTextColor(i == MusicService.actual ? ACENTO : Color.WHITE);
                t.setTextSize(16);
                t.setSingleLine(true);
                t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                txt.addView(t);

                String art = artistas.get(i) == null ? "" : artistas.get(i);
                TextView a = new TextView(MainActivity.this);
                a.setText(art + "  •  " + fmt(duraciones.get(i)));
                a.setTextColor(Color.GRAY);
                a.setTextSize(12);
                a.setSingleLine(true);
                a.setEllipsize(android.text.TextUtils.TruncateAt.END);
                a.setPadding(0, 6, 0, 0);
                txt.addView(a);
                fila.addView(txt, new LinearLayout.LayoutParams(0, -2, 1));

                if (favs.contains(String.valueOf(ids.get(i)))) {
                    TextView cor = new TextView(MainActivity.this);
                    cor.setText("♥");
                    cor.setTextColor(ACENTO);
                    cor.setTextSize(16);
                    cor.setPadding(8, 0, 0, 0);
                    fila.addView(cor);
                }

                TextView mas = new TextView(MainActivity.this);
                mas.setText("⋮");
                mas.setTextColor(Color.GRAY);
                mas.setTextSize(22);
                mas.setGravity(Gravity.CENTER);
                mas.setPadding(28, 20, 28, 20);
                mas.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View vw) { menu(vw, i); }
                });
                fila.addView(mas);
                return fila;
            }
        };
        lista.setAdapter(adapter);
        lista.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> a, View v, int p, long id) {
                reproducir(visibles.get(p));
            }
        });
        col.addView(lista, new LinearLayout.LayoutParams(-1, 0, 1));

        mini = new LinearLayout(this);
        mini.setGravity(Gravity.CENTER_VERTICAL);
        mini.setPadding(20, 0, 8, 0);
        mini.setVisibility(View.GONE);
        GradientDrawable gm = new GradientDrawable();
        gm.setColor(Color.argb(215, 28, 28, 28));
        gm.setCornerRadius(36);
        mini.setBackground(gm);
        mini.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, ReproductorActivity.class));
            }
        });

        miniImg = new ImageView(this);
        miniImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        miniImg.setBackgroundColor(Color.parseColor("#1E1E1E"));
        miniImg.setOutlineProvider(new ViewOutlineProvider() {
            public void getOutline(View vw, Outline o) {
                o.setRoundRect(0, 0, vw.getWidth(), vw.getHeight(), 16);
            }
        });
        miniImg.setClipToOutline(true);
        LinearLayout.LayoutParams lpMI = new LinearLayout.LayoutParams(120, 120);
        lpMI.setMargins(0, 0, 24, 0);
        mini.addView(miniImg, lpMI);

        LinearLayout mt = new LinearLayout(this);
        mt.setOrientation(LinearLayout.VERTICAL);
        miniTitulo = new TextView(this);
        miniTitulo.setTextColor(Color.WHITE);
        miniTitulo.setTextSize(15);
        miniTitulo.setSingleLine(true);
        miniTitulo.setEllipsize(android.text.TextUtils.TruncateAt.END);
        mt.addView(miniTitulo);
        miniArtista = new TextView(this);
        miniArtista.setTextColor(Color.GRAY);
        miniArtista.setTextSize(12);
        miniArtista.setSingleLine(true);
        mt.addView(miniArtista);
        mini.addView(mt, new LinearLayout.LayoutParams(0, -2, 1));

        miniPlay = new TextView(this);
        miniPlay.setText("▶");
        miniPlay.setTextColor(ACENTO);
        miniPlay.setTextSize(26);
        miniPlay.setGravity(Gravity.CENTER);
        miniPlay.setPadding(32, 20, 32, 20);
        miniPlay.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { enviar("TOGGLE", 0); }
        });
        mini.addView(miniPlay);

        LinearLayout.LayoutParams lpMini = new LinearLayout.LayoutParams(-1, 170);
        lpMini.setMargins(24, 8, 24, 24);
        col.addView(mini, lpMini);

        marco.addView(col, new FrameLayout.LayoutParams(-1, -1));

        fab = new TextView(this);
        fab.setText("▶");
        fab.setTextSize(28);
        fab.setTextColor(sobre(ACENTO));
        fab.setGravity(Gravity.CENTER);
        GradientDrawable circ = new GradientDrawable();
        circ.setShape(GradientDrawable.OVAL);
        circ.setColor(ACENTO);
        fab.setBackground(circ);
        fab.setElevation(12);
        fab.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { accionPlay(); }
        });
        lpF = new FrameLayout.LayoutParams(150, 150, Gravity.BOTTOM | Gravity.RIGHT);
        lpF.setMargins(0, 0, 48, 64);
        marco.addView(fab, lpF);

        setContentView(marco);
        pedirPermiso();
    }

    TextView icono(String s, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(Color.WHITE);
        t.setTextSize(24);
        t.setPadding(20, 8, 20, 8);
        t.setOnClickListener(l);
        return t;
    }

    int sobre(int c) {
        double l = (0.299 * Color.red(c) + 0.587 * Color.green(c)
            + 0.114 * Color.blue(c)) / 255.0;
        return l > 0.6 ? Color.BLACK : Color.WHITE;
    }

    void alternarBusqueda() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (filaBusqueda.getVisibility() != View.VISIBLE) {
            filaBusqueda.setVisibility(View.VISIBLE);
            buscar.requestFocus();
            imm.showSoftInput(buscar, 0);
        } else {
            buscar.setText("");
            filaBusqueda.setVisibility(View.GONE);
            imm.hideSoftInputFromWindow(buscar.getWindowToken(), 0);
        }
    }

    void filtrar() {
        visibles.clear();
        String q = consulta.trim().toLowerCase();
        for (int i = 0; i < titulos.size(); i++) {
            if (soloFav && !favs.contains(String.valueOf(ids.get(i)))) continue;
            if (q.length() > 0) {
                String t = titulos.get(i) == null ? "" : titulos.get(i).toLowerCase();
                String a = artistas.get(i) == null ? "" : artistas.get(i).toLowerCase();
                if (!t.contains(q) && !a.contains(q)) continue;
            }
            visibles.add(i);
        }
        String etiqueta = q.length() > 0 ? " resultados"
            : (soloFav ? " favoritas" : " canciones");
        contador.setText(visibles.size() + etiqueta);
        adapter.notifyDataSetChanged();
    }

    void accionPlay() {
        if (titulos.isEmpty()) return;
        if (MusicService.actual >= 0 && MusicService.mp != null) {
            enviar("TOGGLE", 0);
        } else if (!visibles.isEmpty()) {
            enviar("PLAY", visibles.get(0));
        }
    }

    void actualizarMini() {
        int act = MusicService.actual;
        boolean hay = act >= 0 && act < titulos.size() && MusicService.mp != null;
        boolean suena = false;
        try { suena = hay && MusicService.mp.isPlaying(); } catch (Exception e) {}

        if (hay != miniVisible) {
            miniVisible = hay;
            mini.setVisibility(hay ? View.VISIBLE : View.GONE);
            lpF.bottomMargin = hay ? 250 : 64;
            fab.setLayoutParams(lpF);
        }
        fab.setText(suena ? "❚❚" : "▶");
        if (!hay) return;

        if (act != miniActual) {
            miniActual = act;
            miniTitulo.setText(titulos.get(act));
            String art = artistas.get(act);
            miniArtista.setText(art == null ? "" : art);
        }
        if (MusicService.caratula != miniCaratula) {
            miniCaratula = MusicService.caratula;
            if (miniCaratula != null) miniImg.setImageBitmap(miniCaratula);
            else miniImg.setImageDrawable(null);
        }
        miniPlay.setText(suena ? "❚❚" : "▶");
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 20) {
            recreate();
        } else if (req == 50) {
            terminarEliminar(res == RESULT_OK);
        }
    }

    void reproducir(int i) {
        enviar("PLAY", i);
        startActivity(new Intent(this, ReproductorActivity.class));
    }

    void menu(View ancla, final int i) {
        final boolean esFav = favs.contains(String.valueOf(ids.get(i)));
        PopupMenu pm = new PopupMenu(this, ancla);
        pm.getMenu().add(0, 1, 0, "Reproducir");
        pm.getMenu().add(0, 2, 1, esFav ? "Quitar de favoritas" : "Añadir a favoritas");
        pm.getMenu().add(0, 3, 2, "Información");
        pm.getMenu().add(0, 4, 3, "Eliminar del dispositivo");
        pm.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            public boolean onMenuItemClick(MenuItem it) {
                int op = it.getItemId();
                if (op == 1) {
                    reproducir(i);
                } else if (op == 2) {
                    Favoritos.alternar(MainActivity.this, ids.get(i));
                    favs = Favoritos.todos(MainActivity.this);
                    filtrar();
                } else if (op == 3) {
                    String art = artistas.get(i) == null ? "Desconocido" : artistas.get(i);
                    new AlertDialog.Builder(MainActivity.this)
                        .setTitle(titulos.get(i))
                        .setMessage("Artista: " + art + "\nDuración: " + fmt(duraciones.get(i)))
                        .setPositiveButton("Cerrar", null)
                        .show();
                } else {
                    pedirEliminar(i);
                }
                return true;
            }
        });
        pm.show();
    }

    void pedirEliminar(final int i) {
        new AlertDialog.Builder(this)
            .setTitle("Eliminar canción")
            .setMessage("Se borrará \"" + titulos.get(i)
                + "\" del dispositivo. Esta acción no se puede deshacer.")
            .setPositiveButton("Eliminar", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { eliminar(i); }
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    void eliminar(int i) {
        idBorrando = ids.get(i);
        int act = MusicService.actual;
        idSonando = (act >= 0 && act < ids.size()) ? ids.get(act) : -1;
        Uri uri = ContentUris.withAppendedId(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, idBorrando);
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                List<Uri> lista = new ArrayList<Uri>();
                lista.add(uri);
                Method m = MediaStore.class.getMethod(
                    "createDeleteRequest", ContentResolver.class, Collection.class);
                PendingIntent pi = (PendingIntent) m.invoke(null, getContentResolver(), lista);
                startIntentSenderForResult(pi.getIntentSender(), 50, null, 0, 0, 0);
            } else {
                int n = getContentResolver().delete(uri, null, null);
                terminarEliminar(n > 0);
            }
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo eliminar: " + e.getMessage(),
                Toast.LENGTH_LONG).show();
        }
    }

    void terminarEliminar(boolean ok) {
        if (!ok) {
            Toast.makeText(this, "No se eliminó la canción", Toast.LENGTH_SHORT).show();
            return;
        }
        if (idSonando == idBorrando) {
            Intent s = new Intent(this, MusicService.class);
            s.setAction("STOP");
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(s);
            else startService(s);
        }
        if (Favoritos.es(this, idBorrando)) Favoritos.alternar(this, idBorrando);
        favs = Favoritos.todos(this);

        cargarCanciones();
        ultimo = -2;
        Toast.makeText(this, "Canción eliminada", Toast.LENGTH_SHORT).show();
    }

    void cargarMini(final ImageView img, final long id) {
        Bitmap c = cache.get(id);
        if (c != null) { img.setImageBitmap(c); return; }
        img.setImageDrawable(null);
        if (Build.VERSION.SDK_INT < 29) return;
        pool.execute(new Runnable() {
            public void run() {
                Bitmap bm = null;
                try {
                    Uri u = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id);
                    bm = getContentResolver().loadThumbnail(u, new Size(160, 160), null);
                } catch (Exception e) {}
                if (bm == null) return;
                cache.put(id, bm);
                final Bitmap fin = bm;
                runOnUiThread(new Runnable() {
                    public void run() {
                        Object tag = img.getTag();
                        if (tag != null && ((Long) tag).longValue() == id) {
                            img.setImageBitmap(fin);
                        }
                    }
                });
            }
        });
    }

    String fmt(int ms) {
        int s = ms / 1000;
        return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60);
    }

    void enviar(String accion, int i) {
        if ("PLAY".equals(accion) && MusicService.ids.isEmpty()) return;
        Intent s = new Intent(this, MusicService.class);
        s.setAction(accion);
        s.putExtra("i", i);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(s);
        else startService(s);
    }

    void pedirPermiso() {
        List<String> faltan = new ArrayList<String>();
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission("android.permission.READ_MEDIA_AUDIO")
                != PackageManager.PERMISSION_GRANTED) {
                faltan.add("android.permission.READ_MEDIA_AUDIO");
            }
            if (checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED) {
                faltan.add("android.permission.POST_NOTIFICATIONS");
            }
        } else if (Build.VERSION.SDK_INT >= 23) {
            if (checkSelfPermission("android.permission.READ_EXTERNAL_STORAGE")
                != PackageManager.PERMISSION_GRANTED) {
                faltan.add("android.permission.READ_EXTERNAL_STORAGE");
            }
        }
        if (faltan.isEmpty()) {
            cargarCanciones();
        } else {
            requestPermissions(faltan.toArray(new String[0]), 1);
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        boolean audioOk = false;
        for (int i = 0; i < p.length; i++) {
            if ((p[i].equals("android.permission.READ_MEDIA_AUDIO")
                 || p[i].equals("android.permission.READ_EXTERNAL_STORAGE"))
                && r[i] == PackageManager.PERMISSION_GRANTED) {
                audioOk = true;
            }
        }
        if (audioOk) {
            cargarCanciones();
        } else {
            Toast.makeText(this,
                "Sin permiso de audio no se pueden cargar canciones",
                Toast.LENGTH_LONG).show();
            contador.setText("0 canciones");
        }
    }

    void cargarCanciones() {
        ids.clear(); titulos.clear(); artistas.clear(); duraciones.clear();
        try {
            Cursor c = getContentResolver().query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                new String[]{
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.DURATION},
                MediaStore.Audio.Media.IS_MUSIC + " != 0",
                null,
                MediaStore.Audio.Media.TITLE + " COLLATE NOCASE ASC");
            if (c != null) {
                while (c.moveToNext()) {
                    ids.add(c.getLong(0));
                    titulos.add(c.getString(1));
                    artistas.add(c.getString(2));
                    duraciones.add(c.getInt(3));
                }
                c.close();
            }
        } catch (SecurityException e) {
            Toast.makeText(this, "Permiso denegado para leer música", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
        if (titulos.isEmpty()) {
            Toast.makeText(this,
                "No se encontraron canciones. Revisa el permiso de la app.",
                Toast.LENGTH_LONG).show();
        }
        filtrar();
    }

    @Override
    protected void onResume() {
        super.onResume();
        ultimo = -2;
        miniActual = -2;
        favs = Favoritos.todos(this);
        filtrar();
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
        pool.shutdownNow();
    }
}
