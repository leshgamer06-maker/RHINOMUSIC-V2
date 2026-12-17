package com.rhino.musica;

import android.content.Context;
import java.util.HashSet;
import java.util.Set;

public class Favoritos {
    public static Set<String> todos(Context c) {
        return c.getSharedPreferences("rhino_favs", Context.MODE_PRIVATE)
            .getStringSet("ids", new HashSet<String>());
    }

    public static boolean es(Context c, long id) {
        return todos(c).contains(String.valueOf(id));
    }

    public static void alternar(Context c, long id) {
        Set<String> set = new HashSet<String>(todos(c));
        String k = String.valueOf(id);
        if (set.contains(k)) set.remove(k);
        else set.add(k);
        c.getSharedPreferences("rhino_favs", Context.MODE_PRIVATE)
            .edit().putStringSet("ids", set).apply();
    }
}
