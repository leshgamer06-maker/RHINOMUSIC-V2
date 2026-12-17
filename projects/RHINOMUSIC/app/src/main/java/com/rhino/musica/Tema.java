package com.rhino.musica;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.View;

public class Tema {
    public static final int ROJO = Color.parseColor("#E5002B");
    public static int acento = ROJO;

    public static void cargar(Context c) {
        acento = c.getSharedPreferences("rhino", Context.MODE_PRIVATE)
            .getInt("t_acento", ROJO);
    }

    public static void ponerFondo(View v, Context c) {
        GradientDrawable g = new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{Color.parseColor("#121212"), Color.parseColor("#000000")});
        v.setBackground(g);
    }
}
