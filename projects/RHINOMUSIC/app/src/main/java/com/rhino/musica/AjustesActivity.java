package com.rhino.musica;

import android.app.Activity;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.graphics.Color;

public class AjustesActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundColor(Color.BLACK);
        TextView t = new TextView(this);
        t.setText("Ajustes RHINO MUSIC");
        t.setTextColor(Color.WHITE);
        t.setTextSize(20);
        l.addView(t);
        setContentView(l);
    }
}
