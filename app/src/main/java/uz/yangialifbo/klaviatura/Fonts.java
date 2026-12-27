package uz.yangialifbo.klaviatura;

import android.content.Context;
import android.graphics.Typeface;

/** Onest şrifti (assets/fonts/onest.ttf, OFL): bitta özgaruvçan fayldan kerakli qalinliklar. */
final class Fonts {

    private static Typeface regular, medium, bold;

    private Fonts() {}

    static synchronized Typeface regular(Context c) {
        if (regular == null) regular = load(c, 400, Typeface.DEFAULT);
        return regular;
    }

    static synchronized Typeface medium(Context c) {
        if (medium == null) medium = load(c, 500, Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return medium;
    }

    static synchronized Typeface bold(Context c) {
        if (bold == null) bold = load(c, 700, Typeface.DEFAULT_BOLD);
        return bold;
    }

    private static Typeface load(Context c, int weight, Typeface fallback) {
        try {
            Typeface t = new Typeface.Builder(c.getAssets(), "fonts/onest.ttf")
                    .setFontVariationSettings("'wght' " + weight)
                    .build();
            return t == null ? fallback : t;
        } catch (RuntimeException e) {
            return fallback;
        }
    }
}
