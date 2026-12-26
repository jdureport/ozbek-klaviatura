package uz.yangialifbo.klaviatura;

/**
 * Matnni 2026-yilgi yangi alifboga öğiriş:
 * <ul>
 *   <li>kirill: "Тошкент шаҳри" → "Toşkent şahri", "ўқиш" → "öqiş";</li>
 *   <li>1995-yilgi lotin: "O'zbekiston" → "Özbekiston", "choy" → "çoy", "g'alaba" → "ğalaba",
 *       "ma'lum" → "maʼlum".</li>
 * </ul>
 * Matn bir marta, harfma-harf köriladi: kirilldan çiqqan "sh" (сҳ) qaytadan "ş" ga aylanmaydi.
 */
final class Translit {

    private Translit() {}

    private static final String APOS = "'’‘`ʻʼ´";
    private static final String CYR_VOWELS = "аеёиоуэюяўАЕЁИОУЭЮЯЎ";

    static String toNew(CharSequence src) {
        String s = src.toString();
        int n = s.length();
        StringBuilder b = new StringBuilder(n + 8);
        for (int i = 0; i < n; i++) {
            char ch = s.charAt(i);
            char next = i + 1 < n ? s.charAt(i + 1) : 0;
            char prev = i > 0 ? s.charAt(i - 1) : 0;

            // ---- Kirill ----
            String cyr = cyrillic(ch, prev, next);
            if (cyr != null) {
                appendCased(b, cyr, Character.isUpperCase(ch), next, prev);
                continue;
            }

            // ---- Eski lotin ----
            char lo = Character.toLowerCase(ch);
            if ((lo == 'o' || lo == 'g') && APOS.indexOf(next) >= 0 && next != 0) {
                char r = lo == 'o' ? 'ö' : 'ğ';
                b.append(Character.isUpperCase(ch) ? Character.toUpperCase(r) : r);
                i++;
                continue;
            }
            if ((lo == 's' || lo == 'c') && (next == 'h' || next == 'H')) {
                char r = lo == 's' ? 'ş' : 'ç';
                b.append(Character.isUpperCase(ch) ? Character.toUpperCase(r) : r);
                i++;
                continue;
            }
            // Harflar orasidagi tutuq belgisi → ʼ (maʼlum, sanʼat)
            if (APOS.indexOf(ch) >= 0 && Character.isLetter(prev) && Character.isLetter(next)) {
                b.append('ʼ');
                continue;
            }
            b.append(ch);
        }
        return b.toString();
    }

    private static boolean isCyrVowel(char c) {
        return c != 0 && CYR_VOWELS.indexOf(c) >= 0;
    }

    /** Kirill harfi örniga kiçik lotin şakli; kirill bölmasa — null. */
    private static String cyrillic(char ch, char prev, char next) {
        char c = Character.toLowerCase(ch);
        switch (c) {
            case 'а': return "a";
            case 'б': return "b";
            case 'в': return "v";
            case 'г': return "g";
            case 'д': return "d";
            case 'е':
                // söz boşida, unli va ъ/ь dan keyin — "ye"
                return (!Character.isLetter(prev) || isCyrVowel(prev) || prev == 'ъ' || prev == 'ь'
                        || prev == 'Ъ' || prev == 'Ь') ? "ye" : "e";
            case 'ё': return "yo";
            case 'ж': return "j";
            case 'з': return "z";
            case 'и': return "i";
            case 'й': return "y";
            case 'к': return "k";
            case 'л': return "l";
            case 'м': return "m";
            case 'н': return "n";
            case 'о': return "o";
            case 'п': return "p";
            case 'р': return "r";
            case 'с': return "s";
            case 'т': return "t";
            case 'у': return "u";
            case 'ф': return "f";
            case 'х': return "x";
            case 'ц': return isCyrVowel(prev) ? "ts" : "s";
            case 'ч': return "ç";
            case 'ш': return "ş";
            case 'щ': return "şç";
            case 'ъ': return "ʼ";
            case 'ы': return "i";
            case 'ь': return "";
            case 'э': return "e";
            case 'ю': return "yu";
            case 'я': return "ya";
            case 'ў': return "ö";
            case 'қ': return "q";
            case 'ғ': return "ğ";
            case 'ҳ': return "h";
            default: return null;
        }
    }

    /** Katta harf: "Ш" → "Ş", "Ё" → "Yo", "ЁЛ" → "YOL" (keyingi/oldingi harf ham katta bölsa). */
    private static void appendCased(StringBuilder b, String lat, boolean upper, char next, char prev) {
        if (!upper || lat.isEmpty()) {
            b.append(lat);
            return;
        }
        if (lat.length() == 1 || lat.equals("ʼ")) {
            b.append(lat.toUpperCase(java.util.Locale.ROOT));
            return;
        }
        boolean allCaps = (Character.isLetter(next) && Character.isUpperCase(next))
                || (!Character.isLetter(next) && Character.isLetter(prev) && Character.isUpperCase(prev));
        if (allCaps) b.append(lat.toUpperCase(java.util.Locale.ROOT));
        else b.append(Character.toUpperCase(lat.charAt(0))).append(lat.substring(1));
    }
}
