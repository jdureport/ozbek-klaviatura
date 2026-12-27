package uz.yangialifbo.klaviatura;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

/**
 * Klaviatura ranglari. Foydalanuvçi 4 ta asosiy rangni tanlaydi
 * (fon, tugma, harf, urğu), qolganlari ulardan hisoblanadi.
 */
final class Theme {

    /** Tayyor mavzular: id, nom, fon, tugma, harf, urğu. */
    static final String[] PRESET_IDS = {"auto", "yorug", "qorongi", "firuza", "tun", "anor", "osmon", "lola", "qum"};
    static final String[] PRESET_NAMES = {"Avtomatik", "Yoruğ", "Qoronği", "Firuza", "Tun", "Anor", "Osmon", "Lola", "Qum"};
    private static final int[][] PRESET_COLORS = {
            null,
            {0xFFDFE8FD, 0xFFFFFFFF, 0xFF0E1A4A, 0xFF1F5CF0},
            {0xFF0C1230, 0xFF34427C, 0xFFEEF2FF, 0xFF1F5CF0},
            {0xFFEDEFF2, 0xFFFFFFFF, 0xFF1A1C20, 0xFF0E7C86},
            {0xFF000000, 0xFF1C1C1E, 0xFFFFFFFF, 0xFF23A3AE},
            {0xFFF6E9EA, 0xFFFFFFFF, 0xFF2A1215, 0xFFB3263E},
            {0xFFE3ECF7, 0xFFFFFFFF, 0xFF13233A, 0xFF1F6FEB},
            {0xFFF8E8F0, 0xFFFFFFFF, 0xFF2E1424, 0xFFD63384},
            {0xFFEFE6D8, 0xFFFFFBF4, 0xFF2B2117, 0xFFB7791F},
    };
    /** Firuza mavzuning tungi körinişi. */
    private static final int[] TEAL_NIGHT = {0xFF141518, 0xFF2B2D31, 0xFFECEDEF, 0xFF23A3AE};
    static final String CUSTOM = "maxsus";

    /** Rang tanlaş oynasidagi tayyor ranglar. */
    static final int[] SWATCHES = {
            0xFFFFFFFF, 0xFFF1F2F4, 0xFFE6E8EC, 0xFFC8CDD5, 0xFF8A8F99,
            0xFF33353A, 0xFF1C1C1E, 0xFF000000, 0xFF0E7C86, 0xFF23A3AE,
            0xFF1F5CF0, 0xFF5B4BDB, 0xFFD63384, 0xFFB3263E, 0xFFE8590C,
            0xFFB7791F, 0xFF2F9E44, 0xFF0B7285, 0xFFF6E9EA, 0xFFEFE6D8,
    };

    final int background, key, text, accent;
    final int specialKey, pressed, specialPressed, shadow, hint, accentPressed, onAccent;
    /** Şişasimon mavzu: gradientli fon va tugmalar. false — bir tekis ranglar. */
    final boolean glass;
    final int bgTop, bgBottom, glow, keyTop, keyBottom, specialTop, specialBottom, stroke, specialStroke;
    final int accentStart, accentEnd, accentText, layerKey, icon, pill;

    Theme(int background, int key, int text, int accent) {
        this(background, key, text, accent, false);
    }

    private Theme(int background, int key, int text, int accent, boolean glass) {
        this.glass = glass;
        this.background = background;
        this.key = key;
        this.text = text;
        this.accent = accent;
        boolean light = luminance(background) > 0.4;
        specialKey = mix(background, text, light ? 0.09f : 0.08f);
        pressed = mix(key, text, 0.10f);
        specialPressed = mix(specialKey, text, 0.12f);
        if (glass) {
            bgTop = light ? 0xFFEDF2FF : 0xFF121A40;
            bgBottom = light ? 0xFFD3DFFC : 0xFF080C22;
            glow = light ? 0xBFA8C3FF : 0xBF1C2A68;
            keyTop = light ? 0xFFFFFFFF : 0xFF37457F;
            keyBottom = light ? 0xFFF5F8FF : 0xFF2D3A70;
            specialTop = light ? 0xFFF3F7FF : 0xFF232E61;
            specialBottom = light ? 0xFFD9E4FD : 0xFF1D2752;
            stroke = light ? 0xFFFFFFFF : 0x33A0B6FA;
            specialStroke = light ? 0xE6FFFFFF : 0x24A0B6FA;
            accentStart = 0xFF2A72F0;
            accentEnd = 0xFF3A3BE0;
            accentText = light ? 0xFF1D4ED8 : 0xFFA8C4FF;
            layerKey = light ? 0xFFCFDCFF : 0xFF2B3F8F;
            icon = light ? 0xFF33406D : 0xFFC6D0F2;
            shadow = light ? 0x423A5CBE : 0x73000000;
            hint = light ? 0xFF4A5783 : 0xFFA9B5E0;
        } else {
            bgTop = bgBottom = background;
            glow = stroke = specialStroke = 0;
            keyTop = keyBottom = key;
            specialTop = specialBottom = specialKey;
            accentStart = accentEnd = accentText = accent;
            layerKey = mix(specialKey, accent, 0.16f);
            shadow = 0;
            hint = mix(text, key, 0.52f);
            icon = hint;
        }
        pill = (accentText & 0x00FFFFFF) | (light ? 0x1C000000 : 0x2B000000);
        accentPressed = mix(accent, 0xFF000000, 0.18f);
        onAccent = luminance(accent) > 0.55 ? 0xFF111214 : 0xFFFFFFFF;
    }

    // ---- Yuklaş va saqlaş ----

    static Theme load(Context c) {
        SharedPreferences p = Prefs.get(c);
        String mode = p.getString("mavzu", "auto");
        if (CUSTOM.equals(mode)) {
            int[] d = PRESET_COLORS[1];
            return new Theme(p.getInt("rang_fon", d[0]), p.getInt("rang_tugma", d[1]),
                    p.getInt("rang_harf", d[2]), p.getInt("rang_urgu", d[3]));
        }
        return preset(mode, c);
    }

    static Theme preset(String id, Context c) {
        int i = indexOf(id);
        boolean night = (c.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        if (i <= 0) i = night ? 2 : 1;
        int[] v = "firuza".equals(PRESET_IDS[i]) && night ? TEAL_NIGHT : PRESET_COLORS[i];
        return new Theme(v[0], v[1], v[2], v[3], i <= 2);
    }

    static String mode(Context c) {
        return Prefs.get(c).getString("mavzu", "auto");
    }

    static void setPreset(Context c, String id) {
        Prefs.get(c).edit().putString("mavzu", id).apply();
        Prefs.bumpVersion(c);
    }

    /** Bitta rangni özgartiriş; mavzu "maxsus"ga ötadi. which: 0 fon, 1 tugma, 2 harf, 3 urğu. */
    static void setColor(Context c, int which, int color) {
        Theme t = load(c);
        int[] v = {t.background, t.key, t.text, t.accent};
        v[which] = color;
        Prefs.get(c).edit()
                .putString("mavzu", CUSTOM)
                .putInt("rang_fon", v[0]).putInt("rang_tugma", v[1])
                .putInt("rang_harf", v[2]).putInt("rang_urgu", v[3])
                .apply();
        Prefs.bumpVersion(c);
    }

    int base(int which) {
        switch (which) {
            case 0: return background;
            case 1: return key;
            case 2: return text;
            default: return accent;
        }
    }

    private static int indexOf(String id) {
        for (int i = 0; i < PRESET_IDS.length; i++) if (PRESET_IDS[i].equals(id)) return i;
        return 0;
    }

    // ---- Rang hisob-kitobi ----

    static int mix(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    static double luminance(int c) {
        double r = ((c >> 16) & 0xFF) / 255.0, g = ((c >> 8) & 0xFF) / 255.0, b = (c & 0xFF) / 255.0;
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    static String hex(int c) {
        return String.format("#%06X", c & 0xFFFFFF);
    }

    /** "#0E7C86" yoki "0E7C86" → rang; nötöğri bölsa null. */
    static Integer parseHex(String s) {
        s = s.trim();
        if (s.startsWith("#")) s = s.substring(1);
        if (s.length() != 6) return null;
        try {
            return 0xFF000000 | Integer.parseInt(s, 16);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
