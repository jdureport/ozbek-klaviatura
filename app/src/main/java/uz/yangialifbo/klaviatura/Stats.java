package uz.yangialifbo.klaviatura;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Yoziş statistikasi — faqat telefonda, heç qayerga yuborilmaydi.
 * Sanoqlar xotirada yiğiladi va vaqti-vaqti bilan saqlanadi.
 */
final class Stats {

    private Stats() {}

    static final String WORDS = "sozlar";
    static final String PICKS = "takliflar";
    static final String FIXES = "tuzatishlar";
    static final String GLIDE = "chizib";
    static final String CONVERT = "alifbo";
    static final String SHORTCUT = "qisqartma";
    static final String EMOJI = "emoji";

    private static final String FILE = "statistika";
    private static final Map<String, Long> pending = new HashMap<>();
    private static final Map<String, Integer> typos = new HashMap<>();
    private static int unsaved;

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static synchronized void add(Context c, String key) {
        Long v = pending.get(key);
        pending.put(key, (v == null ? 0 : v) + 1);
        if (++unsaved >= 25) flush(c);
    }

    /** Tuzatilgan xato: "maktb" → "maktab". */
    static synchronized void typo(Context c, String typed, String fixed) {
        if (typed.length() > 30 || fixed.length() > 30) return;
        String k = typed + "→" + fixed;
        Integer v = typos.get(k);
        typos.put(k, v == null ? 1 : v + 1);
        add(c, FIXES);
    }

    static synchronized void flush(Context c) {
        if (pending.isEmpty() && typos.isEmpty()) return;
        SharedPreferences p = prefs(c);
        SharedPreferences.Editor e = p.edit();
        for (Map.Entry<String, Long> en : pending.entrySet()) {
            e.putLong(en.getKey(), p.getLong(en.getKey(), 0) + en.getValue());
        }
        if (!typos.isEmpty()) {
            Map<String, Integer> all = readTypos(p);
            for (Map.Entry<String, Integer> en : typos.entrySet()) {
                Integer v = all.get(en.getKey());
                all.put(en.getKey(), (v == null ? 0 : v) + en.getValue());
            }
            // eng köp uçraganlari 40 tasini saqlaymiz
            List<Map.Entry<String, Integer>> list = new ArrayList<>(all.entrySet());
            Collections.sort(list, (a, b) -> b.getValue() - a.getValue());
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < Math.min(40, list.size()); i++) {
                sb.append(list.get(i).getKey()).append('\t').append(list.get(i).getValue()).append('\n');
            }
            e.putString("xatolar", sb.toString());
        }
        e.apply();
        pending.clear();
        typos.clear();
        unsaved = 0;
    }

    static long get(Context c, String key) {
        flush(c);
        return prefs(c).getLong(key, 0);
    }

    static List<String> topTypos(Context c, int max) {
        flush(c);
        List<Map.Entry<String, Integer>> list = new ArrayList<>(readTypos(prefs(c)).entrySet());
        Collections.sort(list, (a, b) -> b.getValue() - a.getValue());
        List<String> out = new ArrayList<>();
        for (int i = 0; i < Math.min(max, list.size()); i++) {
            out.add(list.get(i).getKey() + "  ×" + list.get(i).getValue());
        }
        return out;
    }

    static void clear(Context c) {
        synchronized (Stats.class) {
            pending.clear();
            typos.clear();
            unsaved = 0;
        }
        prefs(c).edit().clear().apply();
    }

    private static Map<String, Integer> readTypos(SharedPreferences p) {
        Map<String, Integer> m = new HashMap<>();
        String s = p.getString("xatolar", "");
        for (String line : s.split("\n")) {
            int t = line.lastIndexOf('\t');
            if (t <= 0) continue;
            try {
                m.put(line.substring(0, t), Integer.parseInt(line.substring(t + 1)));
            } catch (NumberFormatException ignored) {
                // buzilgan qator
            }
        }
        return m;
    }
}
