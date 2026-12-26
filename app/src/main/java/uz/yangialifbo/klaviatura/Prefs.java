package uz.yangialifbo.klaviatura;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/** Ilova sozlamalari. */
final class Prefs {

    private static final String FILE = "sozlamalar";
    private static final String KEY_CURRENT = "joriy_til";
    private static final String KEY_SUGGESTIONS = "takliflar";
    private static final String KEY_T9_PREDICTIVE = "t9_lugat";

    private Prefs() {}

    static SharedPreferences get(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static boolean langEnabled(Context c, String id) {
        return get(c).getBoolean("til_" + id, true);
    }

    static void setLangEnabled(Context c, String id, boolean on) {
        get(c).edit().putBoolean("til_" + id, on).apply();
    }

    static List<String> enabledLangs(Context c) {
        List<String> out = new ArrayList<>();
        for (String id : Lang.ALL) if (langEnabled(c, id)) out.add(id);
        if (out.isEmpty()) out.add(Lang.UZ);
        return out;
    }

    static String currentLang(Context c) {
        return get(c).getString(KEY_CURRENT, Lang.UZ);
    }

    static void setCurrentLang(Context c, String id) {
        get(c).edit().putString(KEY_CURRENT, id).apply();
    }

    static boolean suggestions(Context c) {
        return get(c).getBoolean(KEY_SUGGESTIONS, true);
    }

    static void setSuggestions(Context c, boolean on) {
        get(c).edit().putBoolean(KEY_SUGGESTIONS, on).apply();
    }

    static boolean t9Predictive(Context c) {
        return get(c).getBoolean(KEY_T9_PREDICTIVE, true);
    }

    static void setT9Predictive(Context c, boolean on) {
        get(c).edit().putBoolean(KEY_T9_PREDICTIVE, on).apply();
    }

    // ---- Özgarişlar hisoblagiçi (ranglar va joylaşuv özgarsa, klaviatura qayta quriladi) ----

    static int version(Context c) {
        return get(c).getInt("versiya", 0);
    }

    static void bumpVersion(Context c) {
        SharedPreferences p = get(c);
        p.edit().putInt("versiya", p.getInt("versiya", 0) + 1).apply();
    }

    // ---- Foydalanuvçi joylaşuvi ----

    /** Til uçun harf qatorlari; özgartirilmagan yoki buzilgan bölsa — asl joylaşuv. */
    static String[] layoutRows(Context c, String langId) {
        String[] def = Layouts.defaultRows(langId);
        if (def == null) return null;
        String saved = get(c).getString("joylasuv_" + langId, null);
        if (saved == null) return def;
        String[] rows = saved.split("\\|", -1);
        if (!Layouts.isPermutation(def, rows)) return def;
        return rows;
    }

    static void setLayoutRows(Context c, String langId, String[] rows) {
        get(c).edit().putString("joylasuv_" + langId, String.join("|", rows)).apply();
        bumpVersion(c);
    }

    static void resetLayout(Context c, String langId) {
        get(c).edit().remove("joylasuv_" + langId).apply();
        bumpVersion(c);
    }

    // ---- Ölçamlar ----

    static final String[] HEIGHT_IDS = {"ixcham", "oddiy", "baland"};
    static final String[] HEIGHT_NAMES = {"Ixçam", "Oddiy", "Baland"};
    private static final float[] HEIGHT_SCALES = {0.86f, 1f, 1.14f};
    static final int[] EXTRA_BOTTOM = {0, 8, 16, 24};

    static String height(Context c) {
        return get(c).getString("balandlik", "oddiy");
    }

    static float heightScale(Context c) {
        String h = height(c);
        for (int i = 0; i < HEIGHT_IDS.length; i++) if (HEIGHT_IDS[i].equals(h)) return HEIGHT_SCALES[i];
        return 1f;
    }

    static void setHeight(Context c, String id) {
        get(c).edit().putString("balandlik", id).apply();
        bumpVersion(c);
    }

    /** Pastdan qöşimça böşliq (dp) — tizim tugmalari ustma-ust tuşsa. */
    static int extraBottom(Context c) {
        return get(c).getInt("pastki_bosliq", 0);
    }

    static void setExtraBottom(Context c, int dp) {
        get(c).edit().putInt("pastki_bosliq", dp).apply();
        bumpVersion(c);
    }

    static boolean keyPreview(Context c) {
        return get(c).getBoolean("harf_korinishi", true);
    }

    static void setKeyPreview(Context c, boolean on) {
        get(c).edit().putBoolean("harf_korinishi", on).apply();
        bumpVersion(c);
    }

    /** Harflar ustida alohida raqamlar qatori (Gboard kabi). */
    static boolean numberRow(Context c) {
        return get(c).getBoolean("raqamlar_qatori", true);
    }

    static void setNumberRow(Context c, boolean on) {
        get(c).edit().putBoolean("raqamlar_qatori", on).apply();
        bumpVersion(c);
    }

    /** Özbekça joylaşuvda alohida w tugmasi (inglizça sözlar, nomlar uçun). */
    static boolean wKey(Context c) {
        return get(c).getBoolean("w_tugmasi", false);
    }

    static void setWKey(Context c, boolean on) {
        get(c).edit().putBoolean("w_tugmasi", on).apply();
        bumpVersion(c);
    }

    // ---- Tugmalar oralığı ----

    static final String[] GAP_NAMES = {"Tor", "Oddiy", "Keng"};
    /** {gorizontal, vertikal} dp. */
    private static final float[][] GAPS = {{3f, 5f}, {4.5f, 7f}, {6f, 9f}};

    static int gap(Context c) {
        return get(c).getInt("oraliq", 1);
    }

    static float[] gapValues(Context c) {
        int g = gap(c);
        return GAPS[Math.max(0, Math.min(GAPS.length - 1, g))];
    }

    static void setGap(Context c, int index) {
        get(c).edit().putInt("oraliq", index).apply();
        bumpVersion(c);
    }

    // ---- Söz çizib yoziş, emoji takliflari, bir qöl rejimi ----

    static boolean glide(Context c) {
        return get(c).getBoolean("chizib_yozish", true);
    }

    static void setGlide(Context c, boolean on) {
        get(c).edit().putBoolean("chizib_yozish", on).apply();
    }

    static boolean emojiSuggest(Context c) {
        return get(c).getBoolean("emoji_taklif", true);
    }

    static void setEmojiSuggest(Context c, boolean on) {
        get(c).edit().putBoolean("emoji_taklif", on).apply();
    }

    /** 0 — öçiq, 1 — çapda, 2 — öngda. */
    static int oneHand(Context c) {
        return get(c).getInt("bir_qol", 0);
    }

    static void setOneHand(Context c, int side) {
        get(c).edit().putInt("bir_qol", side).apply();
    }

    // ---- Qisqartmalar: "asa" → "Assalomu alaykum!" ----

    private static final String DEFAULT_SHORTCUTS =
            "asa\tAssalomu alaykum!\nrmt\tRahmat!\nxsb\tXayr, salomat böling!\n";

    static java.util.LinkedHashMap<String, String> shortcuts(Context c) {
        java.util.LinkedHashMap<String, String> m = new java.util.LinkedHashMap<>();
        String s = get(c).getString("qisqartmalar", DEFAULT_SHORTCUTS);
        for (String line : s.split("\n")) {
            int t = line.indexOf('\t');
            if (t > 0 && t < line.length() - 1) m.put(line.substring(0, t), line.substring(t + 1));
        }
        return m;
    }

    static void setShortcuts(Context c, java.util.Map<String, String> m) {
        StringBuilder b = new StringBuilder();
        for (java.util.Map.Entry<String, String> e : m.entrySet()) {
            String k = clean(e.getKey()).toLowerCase(java.util.Locale.ROOT).replace(" ", "");
            String v = clean(e.getValue());
            if (!k.isEmpty() && !v.isEmpty()) b.append(k).append('\t').append(v).append('\n');
        }
        get(c).edit().putString("qisqartmalar", b.toString()).apply();
    }

    static String shortcutsRaw(Context c) {
        return get(c).getString("qisqartmalar", DEFAULT_SHORTCUTS);
    }

    static void setShortcutsRaw(Context c, String raw) {
        get(c).edit().putString("qisqartmalar", raw).apply();
    }

    private static String clean(String s) {
        return s.replace('\t', ' ').replace('\n', ' ').trim();
    }

    // ---- Mahkamlangan bufer yozuvlari (foydalanuvçi tanlagani — telefonda saqlanadi) ----

    private static final String SEP = "\u0001";

    static List<String> pinned(Context c) {
        List<String> out = new ArrayList<>();
        String s = get(c).getString("mahkamlangan", "");
        if (s.isEmpty()) return out;
        for (String p : s.split(SEP)) if (!p.isEmpty()) out.add(p);
        return out;
    }

    static void setPinned(Context c, List<String> list) {
        get(c).edit().putString("mahkamlangan", String.join(SEP, list)).apply();
    }
}
