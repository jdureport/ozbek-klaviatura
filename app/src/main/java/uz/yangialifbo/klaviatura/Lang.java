package uz.yangialifbo.klaviatura;

import android.content.Context;

import java.util.List;
import java.util.Locale;

/** Klaviatura tili: joylaşuv, luğat va harflarning katta-kiçikligi. */
final class Lang {

    static final String UZ = "uz";
    static final String UZ_T9 = "uz_t9";
    static final String KAA = "kaa";
    static final String EN = "en";
    static final String RU = "ru";

    /** Tillar tartibi (🌐 tugmasi şu tartibda almaştiradi). */
    static final String[] ALL = {UZ, UZ_T9, KAA, EN, RU};

    final String id;
    /** Böş joy tugmasidagi nom. */
    final String label;
    /** Sozlamalardagi nom. */
    final String settingsName;
    /** Belgilardan harflarga qaytiş tugmasi. */
    final String abc;
    /** Luğat fayli (assets/dict/...); null — luğatsiz. */
    final String dict;
    final boolean t9;
    final List<List<Key>> letters;
    /** E-mail va sayt manzili maydonlari uçun (ʼ örnida w, vergul örnida @); null — oddiysi. */
    final List<List<Key>> lettersWeb;
    final List<List<Key>> symbols;
    final List<List<Key>> numberPad;
    final List<List<Key>> phonePad;

    private Lang(String id, String label, String settingsName, String abc, String dict,
                 boolean t9, List<List<Key>> letters, List<List<Key>> lettersWeb) {
        this.id = id;
        this.label = label;
        this.settingsName = settingsName;
        this.abc = abc;
        this.dict = dict;
        this.t9 = t9;
        this.letters = letters;
        this.lettersWeb = lettersWeb;
        this.symbols = Layouts.symbols(abc);
        String letterLabel = t9 ? "T9" : abc;
        this.numberPad = Layouts.numberPad(letterLabel);
        this.phonePad = Layouts.phonePad(letterLabel);
    }

    static Lang create(Context c, String id) {
        boolean nr = Prefs.numberRow(c);
        switch (id) {
            case UZ_T9:
                return new Lang(UZ_T9, "Özbek T9", "Özbekça T9 (12 tugma)", "T9", "uz", true,
                        Layouts.uzT9(), null);
            case KAA:
            case EN:
            case RU: {
                String[] rows = Prefs.layoutRows(c, id);
                String label = EN.equals(id) ? "English" : RU.equals(id) ? "Русский" : "Qaraqalpaqsha";
                String abc = EN.equals(id) ? "ABC" : RU.equals(id) ? "АБВ" : "ABD";
                return new Lang(id, label, settingsName(id), abc, id, false,
                        Layouts.letters(id, rows, nr, false), Layouts.letters(id, rows, nr, true));
            }
            case UZ:
            default: {
                String[] rows = Prefs.layoutRows(c, UZ);
                if (Prefs.wKey(c)) rows = Layouts.withW(rows);
                return new Lang(UZ, "Özbek", "Özbekça", "ABD", "uz", false,
                        Layouts.letters(UZ, rows, nr, false),
                        Layouts.letters(UZ, Layouts.webRows(rows), nr, true));
            }
        }
    }

    static String settingsName(String id) {
        switch (id) {
            case UZ_T9: return "Özbekça T9 (12 tugma)";
            case KAA: return "Qoraqalpoqça";
            case EN: return "Inglizça";
            case RU: return "Rusça";
            default: return "Özbekça";
        }
    }

    // ---- Katta / kiçik harflar ----
    // Qoraqalpoq alifbosida: i ↔ I, ı ↔ Í.

    String upper(String s) {
        if (!KAA.equals(id)) return s.toUpperCase(Locale.ROOT);
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            b.append(c == 'ı' ? 'Í' : Character.toUpperCase(c));
        }
        return b.toString();
    }

    String lower(String s) {
        if (!KAA.equals(id)) return s.toLowerCase(Locale.ROOT);
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            b.append(c == 'Í' ? 'ı' : Character.toLowerCase(c));
        }
        return b.toString();
    }

    String capitalize(String s) {
        if (s.isEmpty()) return s;
        return upper(s.substring(0, 1)) + s.substring(1);
    }

    /** Yozilgan söz şakliga moslaş: "Sal" → "Salom", "SAL" → "SALOM". */
    String matchCase(String typed, String word) {
        if (typed.isEmpty()) return word;
        boolean firstUpper = !typed.substring(0, 1).equals(lower(typed.substring(0, 1)));
        boolean allUpper = typed.length() > 1 && typed.equals(upper(typed));
        if (allUpper) return upper(word);
        if (firstUpper) return capitalize(word);
        return word;
    }

    boolean isWordChar(char c) {
        if (Character.isLetter(c)) return true;
        if (c == 'ʼ') return UZ.equals(id) || UZ_T9.equals(id);
        if (c == '\'') return EN.equals(id);
        return false;
    }
}
