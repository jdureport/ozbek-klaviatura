package uz.yangialifbo.klaviatura;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Söz luğati: takliflar va T9 uçun.
 * Asosiy luğat assets/dict/&lt;til&gt;.txt (sözlar köp işlatiliş tartibida),
 * foydalanuvçi yozgan sözlar filesDir/user_&lt;til&gt;.txt da saqlanadi.
 */
final class Dictionary {

    private final String name;
    private final boolean withT9;

    private String[] words = new String[0];   // alifbo tartibida
    private int[] scores = new int[0];        // katta — köp işlatiladi
    private String[] t9Seq = new String[0];   // T9 raqamlar ketma-ketligi, saralangan
    private int[] t9Word = new int[0];        // t9Seq[i] → words dagi indeks
    private final Map<String, Integer> user = new HashMap<>();
    /** Keyingi söz: boşlanğiç baza (assets/dict/<til>_next.txt) va foydalanuvçidan örganilgan juftliklar. */
    private final Map<String, String[]> seedNext = new HashMap<>();
    private final Map<String, Map<String, Integer>> userNext = new HashMap<>();
    private int boost = 1000;
    private volatile boolean ready;
    private boolean dirty;

    Dictionary(String name, boolean withT9) {
        this.name = name;
        this.withT9 = withT9;
    }

    boolean isReady() {
        return ready;
    }

    /** Fon oqimida çaqiriladi. */
    void load(Context context) {
        List<String> list = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                context.getAssets().open("dict/" + name + ".txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty()) list.add(line);
            }
        } catch (IOException ignored) {
            // Luğat bölmasa ham klaviatura işlayveradi.
        }
        Map<String, Integer> learned = readUserFile(context);
        Map<String, String[]> seeds = new HashMap<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                context.getAssets().open("dict/" + name + "_next.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                int tab = line.indexOf('\t');
                if (tab > 0) seeds.put(line.substring(0, tab), line.substring(tab + 1).trim().split(" "));
            }
        } catch (IOException ignored) {
            // bu til uçun boşlanğiç baza yöq
        }
        install(list, learned, seeds, readPairsFile(context));
    }

    /** Öqilgan maʼlumotlarni örnatiş (sinovlarda ham işlatiladi). */
    void install(List<String> list, Map<String, Integer> learned, Map<String, String[]> seeds,
                 Map<String, Map<String, Integer>> learnedNext) {
        int n = list.size();
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) order[i] = i;
        final List<String> src = list;
        Arrays.sort(order, (a, b) -> src.get(a).compareTo(src.get(b)));
        String[] w = new String[n];
        int[] s = new int[n];
        for (int i = 0; i < n; i++) {
            w[i] = list.get(order[i]);
            s[i] = n - order[i];
        }
        String[] seq = new String[0];
        int[] seqWord = new int[0];
        if (withT9) {
            final String[] codes = new String[n];
            int count = 0;
            for (int i = 0; i < n; i++) {
                codes[i] = t9Code(w[i]);
                if (codes[i] != null) count++;
            }
            Integer[] idx = new Integer[count];
            int k = 0;
            for (int i = 0; i < n; i++) if (codes[i] != null) idx[k++] = i;
            Arrays.sort(idx, (a, b) -> codes[a].compareTo(codes[b]));
            seq = new String[count];
            seqWord = new int[count];
            for (int i = 0; i < count; i++) {
                seq[i] = codes[idx[i]];
                seqWord[i] = idx[i];
            }
        }
        synchronized (this) {
            words = w;
            scores = s;
            t9Seq = seq;
            t9Word = seqWord;
            boost = Math.max(1000, n / 8);
            user.putAll(learned);
            seedNext.putAll(seeds);
            for (Map.Entry<String, Map<String, Integer>> e : learnedNext.entrySet()) {
                userNext.put(e.getKey(), e.getValue());
            }
        }
        ready = true;
    }

    /** Söz → T9 raqamlari ("salom" → "72566"); mos kelmasa null. */
    static String t9Code(String word) {
        StringBuilder b = new StringBuilder(word.length());
        outer:
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            for (int d = 1; d < Layouts.T9_LETTERS.length; d++) {
                if (Layouts.T9_LETTERS[d].indexOf(c) >= 0) {
                    b.append((char) ('0' + d));
                    continue outer;
                }
            }
            return null;
        }
        return b.toString();
    }

    /** Kiçik harfdagi boşlanişga mos eng köp işlatiladigan sözlar. */
    synchronized List<String> complete(String prefix, int max) {
        List<String> out = new ArrayList<>();
        List<Integer> outScore = new ArrayList<>();
        if (prefix.isEmpty()) return out;
        int i = lowerBound(words, prefix);
        for (; i < words.length && words[i].startsWith(prefix); i++) {
            Integer u = user.get(words[i]);
            int score = scores[i] + (u == null ? 0 : u * boost);
            insert(out, outScore, words[i], score, max);
        }
        for (Map.Entry<String, Integer> e : user.entrySet()) {
            String w = e.getKey();
            if (w.startsWith(prefix) && Arrays.binarySearch(words, w) < 0) {
                insert(out, outScore, w, e.getValue() * boost, max);
            }
        }
        return out;
    }

    // ---- Aqlli takliflar: boşlanişni tugatiş + xatoni tuzatiş + oldingi söz ----

    /**
     * Yozilayotgan söz uçun takliflar.
     * <ul>
     *   <li>{@code digraphs} — özbekça: "sh" → "ş", "ch" → "ç" (eski yoziş: "shahar" → "şahar").</li>
     *   <li>Söz luğatda bölmasa — xatosi tuzatilgan yaqin sözlar ("maktb" → "maktab", "boladi" → "böladi").</li>
     *   <li>Oldingi söz ({@code prev}) bilan köp keladigan sözlar oldinga çiqadi.</li>
     * </ul>
     */
    synchronized List<String> suggest(String typed, String prev, boolean digraphs, int max) {
        List<String> out = new ArrayList<>();
        if (typed.isEmpty()) return out;
        Map<String, Integer> ctx = contextScores(prev);

        // 1) sh → ş, ch → ç
        String conv = digraphs ? uzDigraphs(typed) : null;
        if (conv != null && conv.equals(typed)) conv = null;
        if (conv != null && contains(conv)) out.add(conv);

        // 2) Boşlanişni tugatiş (oldingi sözni hisobga olib)
        List<String> comp = completeScored(typed, max, ctx);
        if (conv != null) {
            for (String w : completeScored(conv, max, ctx)) {
                if (!out.contains(w) && out.size() < max) out.add(w);
            }
        }

        // 3) Xatoni tuzatiş — faqat söz luğatda bölmasa
        List<String> fix = typed.length() >= 3 && !contains(typed)
                ? corrections(typed, max + 2, ctx) : new ArrayList<>();
        fix.removeAll(comp);
        fix.removeAll(out);

        boolean typedKnown = contains(typed);
        int ci = 0, fi = 0;
        // Söz notöğri va tugatiş variantlari kam bölsa — tuzatiş birinçi.
        boolean fixFirst = !fix.isEmpty() && (comp.isEmpty()
                || (!typedKnown && fixBeatsCompletion(fix.get(0), comp.get(0), ctx)));
        boolean turnFix = fixFirst;
        while (out.size() < max && (ci < comp.size() || fi < fix.size())) {
            String w;
            if (turnFix && fi < fix.size()) w = fix.get(fi++);
            else if (ci < comp.size()) w = comp.get(ci++);
            else w = fix.get(fi++);
            if (!out.contains(w)) out.add(w);
            // Söz luğatda bölmasa — tugatiş va tuzatiş navbat bilan
            if (!typedKnown) turnFix = !turnFix;
        }
        return out;
    }

    private boolean fixBeatsCompletion(String fix, String comp, Map<String, Integer> ctx) {
        return freq(fix, ctx) > freq(comp, ctx) * 4L;
    }

    private long freq(String w, Map<String, Integer> ctx) {
        int i = Arrays.binarySearch(words, w);
        long s = i >= 0 ? scores[i] : 0;
        Integer u = user.get(w);
        if (u != null) s += (long) u * boost;
        Integer c = ctx.get(w);
        if (c != null) s += c;
        return s;
    }

    /** "shahar" → "şahar", "choy" → "çoy". */
    static String uzDigraphs(String s) {
        if (s.indexOf('h') < 0) return s;
        return s.replace("sh", "ş").replace("ch", "ç");
    }

    /** Oldingi sözdan keyin keladigan sözlarning qöşimça balli. */
    private Map<String, Integer> contextScores(String prev) {
        Map<String, Integer> m = new HashMap<>();
        if (prev == null || prev.isEmpty()) return m;
        int big = boost * 60;
        String[] s = seedNext.get(prev);
        if (s != null) {
            for (int i = 0; i < s.length; i++) m.put(s[i], big - i * (big / 40));
        }
        Map<String, Integer> u = userNext.get(prev);
        if (u != null) {
            for (Map.Entry<String, Integer> e : u.entrySet()) {
                Integer old = m.get(e.getKey());
                m.put(e.getKey(), (old == null ? 0 : old) + big + e.getValue() * boost * 10);
            }
        }
        return m;
    }

    private List<String> completeScored(String prefix, int max, Map<String, Integer> ctx) {
        List<String> out = new ArrayList<>();
        List<Integer> outScore = new ArrayList<>();
        int i = lowerBound(words, prefix);
        for (; i < words.length && words[i].startsWith(prefix); i++) {
            Integer u = user.get(words[i]);
            Integer c = ctx.get(words[i]);
            long score = scores[i] + (u == null ? 0L : (long) u * boost) + (c == null ? 0 : c);
            insert(out, outScore, words[i], clamp(score), max);
        }
        for (Map.Entry<String, Integer> e : user.entrySet()) {
            String w = e.getKey();
            if (w.startsWith(prefix) && Arrays.binarySearch(words, w) < 0) {
                Integer c = ctx.get(w);
                insert(out, outScore, w, clamp((long) e.getValue() * boost + (c == null ? 0 : c)), max);
            }
        }
        return out;
    }

    private static int clamp(long v) {
        return (int) Math.min(Integer.MAX_VALUE / 2, v);
    }

    // Xatolarni tuzatiş uçun işçi massivlar (synchronized içida işlatiladi).
    private int[] dpA = new int[64], dpB = new int[64], dpC = new int[64];

    /**
     * Yozilgan sözga yaqin sözlar (Damerau–Levenştayn masofasi).
     * Narxlar 2 barobar: oddiy xato = 2, öxşaş harf (o/ö, g/ğ, s/ş, c/ç, i/ı) = 1,
     * "sh" → "ş" va "ch" → "ç" = 1. Söz boşlanişiga yaqinlik ham hisoblanadi
     * ("kitpbx" → "kitobxon").
     */
    private List<String> corrections(String typed, int max, Map<String, Integer> ctx) {
        int n = typed.length();
        if (n > 40) return new ArrayList<>();
        // Ruxsat etilgan masofa (2 barobar ölçovda): qisqa sözda 1 xato, uzunida köproq.
        int maxS = n <= 4 ? 2 : (n <= 6 ? 3 : (n <= 9 ? 4 : 5));
        if (dpA.length < n + 2) {
            dpA = new int[n + 2];
            dpB = new int[n + 2];
            dpC = new int[n + 2];
        }
        char[] a = typed.toCharArray();
        List<String> out = new ArrayList<>();
        List<Integer> outScore = new ArrayList<>();
        for (int k = 0; k < words.length; k++) {
            scoreCandidate(words[k], a, maxS, scores[k], ctx, out, outScore, max);
        }
        for (Map.Entry<String, Integer> e : user.entrySet()) {
            if (Arrays.binarySearch(words, e.getKey()) >= 0) continue;
            scoreCandidate(e.getKey(), a, maxS, 0, ctx, out, outScore, max);
        }
        return out;
    }

    private void scoreCandidate(String w, char[] a, int maxS, int base, Map<String, Integer> ctx,
                                List<String> out, List<Integer> outScore, int max) {
        int n = a.length;
        int len = w.length();
        if (len < n - 2) return;                    // juda qisqa
        // Birinçi harf ham xato bölsa — kamdan-kam; faqat öxşaş harflar yoki örin almaşişi.
        char w0 = w.charAt(0), a0 = a[0];
        if (w0 != a0 && !similar(w0, a0) && !(n > 1 && w0 == a[1])) return;
        int full = distance(w, a, maxS);            // töliq söz bilan
        int pref = lastPrefix;                      // söz boşlanişi bilan
        int cost;
        if (full <= maxS) cost = full;              // töliq söz — afzal
        else if (len > n && pref <= maxS - 1) cost = pref + 2;
        else return;
        Integer u = user.get(w);
        Integer c = ctx.get(w);
        long freq = base + (u == null ? 0L : (long) u * boost) + (c == null ? 0 : c);
        // Masofa asosiy, ayni masofada köp işlatiladigan söz oldinda.
        long score = (long) (12 - cost) * 40_000_000L + Math.min(freq, 39_999_999L);
        insert(out, outScore, w, clamp(score), max);
    }

    /** {@link #distance} oxirgi çaqiruvda topgan "söz boşlanişi" masofasi. */
    private int lastPrefix;

    /**
     * Cheklangan Damerau–Levenştayn (2 barobar ölçovda): w — luğat sözi, a — yozilgan.
     * maxS dan oşsa — maxS+1. lastPrefix ga w boşlanişi bilan eng yaxşi masofani yozadi.
     */
    private int distance(String w, char[] a, int maxS) {
        int n = a.length;
        int len = Math.min(w.length(), n + maxS / 2 + 1);
        int[] pp = dpC, p = dpA, c = dpB;           // i-2, i-1, i qatorlar
        for (int j = 0; j <= n; j++) p[j] = j * 2;
        int prefMin = Integer.MAX_VALUE;
        boolean cut = false;
        char wPrev = 0;
        int i = 1;
        for (; i <= len; i++) {
            char wc = w.charAt(i - 1);
            c[0] = i * 2;
            int rowMin = c[0];
            for (int j = 1; j <= n; j++) {
                char ac = a[j - 1];
                int v = p[j - 1] + (wc == ac ? 0 : (similar(wc, ac) ? 1 : 2));
                int del = p[j] + 2;
                if (del < v) v = del;
                int ins = c[j - 1] + 2;
                if (ins < v) v = ins;
                // ikki harf örni almaşgan: "kitbo" ↔ "kitob"
                if (i > 1 && j > 1 && wc == a[j - 2] && wPrev == ac && wc != ac) {
                    int t = pp[j - 2] + 2;
                    if (t < v) v = t;
                }
                // eski yoziş: "sh" → ş, "ch" → ç
                if (j > 1 && ac == 'h' && ((wc == 'ş' && a[j - 2] == 's') || (wc == 'ç' && a[j - 2] == 'c'))) {
                    int t = p[j - 2] + 1;
                    if (t < v) v = t;
                }
                c[j] = v;
                if (v < rowMin) rowMin = v;
            }
            if (i >= n - 1 && c[n] < prefMin) prefMin = c[n];
            int[] t = pp;
            pp = p;
            p = c;
            c = t;
            wPrev = wc;
            if (rowMin > maxS) {
                cut = true;
                break;
            }
        }
        lastPrefix = prefMin;
        if (cut || w.length() > len) return maxS + 1;
        int d = p[n];                                 // oxirgi qator — töliq söz
        return d > maxS ? maxS + 1 : d;
    }

    // ---- Söz çizib yoziş (glide) ----

    private static final int GN = 40;   // yöl nuqtalari soni (qayta tanlangandan keyin)

    /**
     * Barmoq yöliga mos sözlar. Har söz uçun harf tugmalari markazlaridan "ideal yöl" quriladi
     * va barmoq yöli bilan solişiriladi (SHARK² usuli, soddalaştirilgan):
     * boşlanğiç/oxirgi harf yaqinligi, har harf yöl yaqinidan ötişi, şakl masofasi va söz
     * işlatiliş darajasi hisobga olinadi.
     */
    synchronized List<String> glide(float[] xs, float[] ys, int n, Map<Character, float[]> centers,
                                    float keyW, String prev, int max) {
        List<String> out = new ArrayList<>();
        if (n < 2 || centers.isEmpty() || keyW <= 0) return out;
        float[][] upath = resample(xs, ys, n, GN);
        float userLen = pathLen(xs, ys, n);
        if (userLen < keyW * 0.8f) return out;
        Map<String, Integer> ctx = contextScores(prev);
        List<Character> starts = nearKeys(centers, xs[0], ys[0], keyW * 1.25f);
        List<Character> ends = nearKeys(centers, xs[n - 1], ys[n - 1], keyW * 1.25f);
        if (starts.isEmpty() || ends.isEmpty()) return out;
        double maxLog = Math.log(1 + words.length + boost * 50.0);

        List<String> best = new ArrayList<>();
        List<Double> bestCost = new ArrayList<>();
        float[] ix = new float[32], iy = new float[32];
        for (char f : starts) {
            String fs = String.valueOf(f);
            int i = lowerBound(words, fs);
            for (; i < words.length && words[i].charAt(0) == f; i++) {
                String w = words[i];
                Integer u = user.get(w);
                tryGlideWord(w, scores[i] + (u == null ? 0 : u * boost), ctx, ends, centers, keyW,
                        upath, userLen, maxLog, ix, iy, best, bestCost, max);
            }
        }
        for (Map.Entry<String, Integer> e : user.entrySet()) {
            String w = e.getKey();
            if (w.isEmpty() || !starts.contains(w.charAt(0)) || Arrays.binarySearch(words, w) >= 0) continue;
            tryGlideWord(w, e.getValue() * boost, ctx, ends, centers, keyW,
                    upath, userLen, maxLog, ix, iy, best, bestCost, max);
        }
        return best;
    }

    private void tryGlideWord(String w, long freq, Map<String, Integer> ctx, List<Character> ends,
                              Map<Character, float[]> centers, float keyW, float[][] user, float userLen,
                              double maxLog, float[] ix, float[] iy, List<String> best,
                              List<Double> bestCost, int max) {
        int len = w.length();
        if (len < 2 || len > 30 || !ends.contains(w.charAt(len - 1))) return;
        // Ideal yöl: harflar markazlari (ketma-ket bir xil harflar bitta nuqta)
        int m = 0;
        char last = 0;
        for (int k = 0; k < len; k++) {
            char ch = w.charAt(k);
            if (ch == last) continue;
            float[] c = centers.get(ch);
            if (c == null) return;
            ix[m] = c[0];
            iy[m] = c[1];
            m++;
            last = ch;
        }
        if (m < 2) return;
        // Har harf barmoq yöli yaqinidan ötgan bölişi kerak
        float tol = keyW * 0.95f, tol2 = tol * tol;
        for (int k = 1; k < m - 1; k++) {
            float bestD = Float.MAX_VALUE;
            for (float[] p : user) {
                float dx = p[0] - ix[k], dy = p[1] - iy[k];
                float d = dx * dx + dy * dy;
                if (d < bestD) bestD = d;
            }
            if (bestD > tol2) return;
        }
        float idealLen = pathLen(ix, iy, m);
        if (idealLen > 0) {
            float ratio = userLen / idealLen;
            if (ratio < 0.55f || ratio > 1.9f) return;
        }
        float[][] ideal = resample(ix, iy, m, GN);
        double sum = 0;
        for (int k = 0; k < GN; k++) {
            float dx = ideal[k][0] - user[k][0], dy = ideal[k][1] - user[k][1];
            sum += Math.sqrt(dx * dx + dy * dy);
        }
        double shape = sum / GN / keyW;
        Integer c = ctx.get(w);
        double f = Math.log(1 + freq + (c == null ? 0 : c)) / maxLog;
        double cost = shape + 0.45 * (1 - f);
        int at = 0;
        while (at < bestCost.size() && bestCost.get(at) <= cost) at++;
        if (at >= max) return;
        best.add(at, w);
        bestCost.add(at, cost);
        if (best.size() > max) {
            best.remove(best.size() - 1);
            bestCost.remove(bestCost.size() - 1);
        }
    }

    private static List<Character> nearKeys(Map<Character, float[]> centers, float x, float y, float r) {
        List<Character> out = new ArrayList<>();
        float r2 = r * r;
        for (Map.Entry<Character, float[]> e : centers.entrySet()) {
            float dx = e.getValue()[0] - x, dy = (e.getValue()[1] - y) * 0.8f;
            if (dx * dx + dy * dy <= r2) out.add(e.getKey());
        }
        return out;
    }

    private static float pathLen(float[] xs, float[] ys, int n) {
        float s = 0;
        for (int i = 1; i < n; i++) s += (float) Math.hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1]);
        return s;
    }

    /** Yölni teng oraliqli {@code count} nuqtaga keltiriş. */
    static float[][] resample(float[] xs, float[] ys, int n, int count) {
        float[][] out = new float[count][2];
        float total = pathLen(xs, ys, n);
        if (total <= 0) {
            for (float[] p : out) {
                p[0] = xs[0];
                p[1] = ys[0];
            }
            return out;
        }
        float step = total / (count - 1);
        int seg = 1;
        float segStart = 0;  // seg boşigaça bosib ötilgan masofa
        for (int k = 0; k < count; k++) {
            float target = k * step;
            while (seg < n - 1) {
                float sl = (float) Math.hypot(xs[seg] - xs[seg - 1], ys[seg] - ys[seg - 1]);
                if (segStart + sl >= target) break;
                segStart += sl;
                seg++;
            }
            float sl = (float) Math.hypot(xs[seg] - xs[seg - 1], ys[seg] - ys[seg - 1]);
            float t = sl > 0 ? Math.min(1f, Math.max(0f, (target - segStart) / sl)) : 0f;
            out[k][0] = xs[seg - 1] + (xs[seg] - xs[seg - 1]) * t;
            out[k][1] = ys[seg - 1] + (ys[seg] - ys[seg - 1]) * t;
        }
        return out;
    }

    /** Foydalanuvçi eng köp yozgan sözlar (statistika uçun). */
    synchronized List<String> topLearned(int max) {
        List<String> out = new ArrayList<>();
        List<Integer> sc = new ArrayList<>();
        for (Map.Entry<String, Integer> e : user.entrySet()) insert(out, sc, e.getKey(), e.getValue(), max);
        return out;
    }

    synchronized int learnedCount(String w) {
        Integer u = user.get(w);
        return u == null ? 0 : u;
    }

    /** Köp adaştiriladigan harflar. */
    private static boolean similar(char x, char y) {
        return pair(x, y, 'o', 'ö') || pair(x, y, 'g', 'ğ') || pair(x, y, 's', 'ş')
                || pair(x, y, 'c', 'ç') || pair(x, y, 'i', 'ı') || pair(x, y, 'u', 'ú')
                || pair(x, y, 'a', 'á') || pair(x, y, 'n', 'ń') || pair(x, y, 'е', 'ё')
                || pair(x, y, 'ь', 'ъ') || pair(x, y, 'x', 'h') || pair(x, y, 'q', 'k');
    }

    private static boolean pair(char x, char y, char p, char q) {
        return (x == p && y == q) || (x == q && y == p);
    }

    /** T9: raqamlar ketma-ketligiga mos sözlar. Aynan uzunligi teng sözlar oldinda. */
    synchronized List<String> t9(String seq, int max) {
        return t9(seq, max, null);
    }

    /** T9 — oldingi söz bilan köp keladigan sözlar oldinda. */
    synchronized List<String> t9(String seq, int max, String prev) {
        Map<String, Integer> ctx = contextScores(prev);
        List<String> out = new ArrayList<>();
        List<Integer> outScore = new ArrayList<>();
        if (seq.isEmpty()) return out;
        int big = Integer.MAX_VALUE / 4;
        int i = lowerBound(t9Seq, seq);
        for (; i < t9Seq.length && t9Seq[i].startsWith(seq); i++) {
            int wi = t9Word[i];
            Integer u = user.get(words[wi]);
            Integer cx = ctx.get(words[wi]);
            int score = scores[wi] + (u == null ? 0 : u * boost) + (cx == null ? 0 : cx);
            if (t9Seq[i].length() == seq.length()) score += big;
            insert(out, outScore, words[wi], score, max);
        }
        for (Map.Entry<String, Integer> e : user.entrySet()) {
            String w = e.getKey();
            String code = t9Code(w);
            if (code != null && code.startsWith(seq) && Arrays.binarySearch(words, w) < 0) {
                Integer cx = ctx.get(w);
                int score = e.getValue() * boost + (cx == null ? 0 : cx)
                        + (code.length() == seq.length() ? big : 0);
                insert(out, outScore, w, score, max);
            }
        }
        return out;
    }

    /** Oldingi sözdan keyin kelişi mumkin bölgan sözlar. */
    synchronized List<String> next(String prev, int max) {
        List<String> out = new ArrayList<>();
        List<Integer> outScore = new ArrayList<>();
        Map<String, Integer> u = userNext.get(prev);
        if (u != null) {
            for (Map.Entry<String, Integer> e : u.entrySet()) {
                insert(out, outScore, e.getKey(), 1000 + e.getValue() * 100, max);
            }
        }
        String[] s = seedNext.get(prev);
        if (s != null) {
            for (int i = 0; i < s.length; i++) insert(out, outScore, s[i], 500 - i, max);
        }
        // Bazada davomi kam bölsa — qoida böyiça töldiriladi: takliflar heç qaçon uzilib qolmaydi.
        // "Assalomu alaykum" kabi turğun iboralarga heç narsa qöşilmaydi.
        boolean fixed = "assalomu".equals(prev) || "vaalaykum".equals(prev);
        if (out.size() < max && !(fixed && s != null)) {
            for (String w : fallback(prev)) {
                if (out.size() >= max) break;
                if (!w.equals(prev) && !out.contains(w)) out.add(w);
            }
        }
        return out;
    }

    /** Özbekça qöşimçalar va ulardan keyin tez-tez keladigan sözlar (uzun qöşimçalar oldinda). */
    private static final String[][] UZ_ENDINGS = {
            {"moqçiman", "lekin", "agar", "va"},
            {"moqçi", "bölsangiz", "edim", "bölgan"},
            {"yapman", "hozir", "lekin", "va"},
            {"yapti", "hozir", "lekin", "va"},
            {"yapsiz", "hozir", "bugun", "ham"},
            {"ganda", "ham", "men", "u"},
            {"gandan", "keyin", "söng", "ham"},
            {"kandan", "keyin", "söng", "ham"},
            {"qandan", "keyin", "söng", "ham"},
            {"larni", "ham", "olib", "körib"},
            {"ning", "özi", "ham", "hammasi"},
            {"aman", "keyin", "hozir", "va"},
            {"yman", "keyin", "hozir", "va"},
            {"amiz", "keyin", "birga", "va"},
            {"dim", "lekin", "endi", "va"},
            {"dik", "lekin", "endi", "va"},
            {"dingiz", "rahmat", "lekin", "endi"},
            {"adi", "lekin", "keyin", "va"},
            {"ydi", "lekin", "keyin", "va"},
            {"gan", "edi", "ekan", "bölsa"},
            {"kan", "edi", "ekan", "bölsa"},
            {"qan", "edi", "ekan", "bölsa"},
            {"dan", "keyin", "ham", "boşlab"},
            {"iş", "kerak", "uçun", "mumkin"},
            {"ib", "bering", "keldim", "ketdi"},
            {"ni", "ham", "olib", "körib"},
            {"ga", "ham", "keldim", "boraman"},
            {"da", "ham", "bor", "edi"},
            {"sa", "ham", "kerak", "yaxşi"},
    };
    private static final String[] UZ_COMMON = {"ham", "va", "bilan", "uçun"};
    private static final String[] KAA_COMMON = {"hám", "menen", "ushın", "da"};
    private static final String[] EN_COMMON = {"and", "is", "to", "the"};
    private static final String[] RU_COMMON = {"и", "в", "не", "на"};

    private String[] fallback(String prev) {
        switch (name) {
            case "uz":
                for (String[] e : UZ_ENDINGS) {
                    // Qisqa sözlarda oxirgi harflar qöşimça bölmasligi mumkin ("oda", "yangi").
                    if (prev.length() >= e[0].length() + 2 && prev.endsWith(e[0])) {
                        return Arrays.copyOfRange(e, 1, e.length);
                    }
                }
                return UZ_COMMON;
            case "kaa": return KAA_COMMON;
            case "en": return EN_COMMON;
            case "ru": return RU_COMMON;
            default: return new String[0];
        }
    }

    /** "prev word" juftligini eslab qoliş. */
    synchronized void learnPair(String prev, String w) {
        if (prev.isEmpty() || w.length() < 1 || prev.length() > 40 || w.length() > 40) return;
        Map<String, Integer> m = userNext.get(prev);
        if (m == null) {
            if (userNext.size() > 20000) return;
            m = new HashMap<>();
            userNext.put(prev, m);
        }
        Integer c = m.get(w);
        m.put(w, c == null ? 1 : Math.min(c + 1, 50));
        if (m.size() > 12) {
            // eng kam işlatilganini olib taşlaymiz
            String min = null;
            for (Map.Entry<String, Integer> e : m.entrySet()) {
                if (!e.getKey().equals(w) && (min == null || e.getValue() < m.get(min))) min = e.getKey();
            }
            if (min != null) m.remove(min);
        }
        dirty = true;
    }

    synchronized boolean contains(String w) {
        return Arrays.binarySearch(words, w) >= 0 || user.containsKey(w);
    }

    /** Foydalanuvçi yozgan sözni eslab qoliş. */
    synchronized void learn(String w) {
        if (w.length() < 2 || w.length() > 40) return;
        Integer c = user.get(w);
        user.put(w, c == null ? 1 : Math.min(c + 1, 50));
        dirty = true;
    }

    synchronized void clearLearned(Context context) {
        user.clear();
        userNext.clear();
        dirty = false;
        //noinspection ResultOfMethodCallIgnored
        userFile(context).delete();
        //noinspection ResultOfMethodCallIgnored
        pairsFile(context).delete();
    }

    /** Fon oqimida çaqiriladi. */
    void save(Context context) {
        Map<String, Integer> copy;
        StringBuilder pairs = new StringBuilder();
        synchronized (this) {
            if (!dirty) return;
            copy = new HashMap<>(user);
            for (Map.Entry<String, Map<String, Integer>> e : userNext.entrySet()) {
                for (Map.Entry<String, Integer> n : e.getValue().entrySet()) {
                    pairs.append(e.getKey()).append('\t').append(n.getKey()).append('\t')
                            .append(n.getValue()).append('\n');
                }
            }
            dirty = false;
        }
        File pf = pairsFile(context);
        File ptmp = new File(pf.getPath() + ".tmp");
        try (Writer out = new OutputStreamWriter(new FileOutputStream(ptmp), StandardCharsets.UTF_8)) {
            out.write(pairs.toString());
        } catch (IOException ignored) {
            // juftliklarni saqlab bölmasa — keyingi safar
        }
        //noinspection ResultOfMethodCallIgnored
        ptmp.renameTo(pf);
        File f = userFile(context);
        File tmp = new File(f.getPath() + ".tmp");
        try (Writer out = new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8)) {
            for (Map.Entry<String, Integer> e : copy.entrySet()) {
                out.write(e.getKey());
                out.write('\t');
                out.write(Integer.toString(e.getValue()));
                out.write('\n');
            }
        } catch (IOException e) {
            return;
        }
        //noinspection ResultOfMethodCallIgnored
        tmp.renameTo(f);
    }

    private Map<String, Integer> readUserFile(Context context) {
        Map<String, Integer> m = new HashMap<>();
        File f = userFile(context);
        if (!f.exists()) return m;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                int tab = line.indexOf('\t');
                if (tab <= 0) continue;
                try {
                    m.put(line.substring(0, tab), Integer.parseInt(line.substring(tab + 1).trim()));
                } catch (NumberFormatException ignored) {
                    // buzilgan qatorni tuşirib qoldiramiz
                }
            }
        } catch (IOException ignored) {
            // fayl öqilmasa — böş
        }
        return m;
    }

    private Map<String, Map<String, Integer>> readPairsFile(Context context) {
        Map<String, Map<String, Integer>> m = new HashMap<>();
        File f = pairsFile(context);
        if (!f.exists()) return m;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                String[] p = line.split("\t");
                if (p.length != 3) continue;
                try {
                    Map<String, Integer> inner = m.get(p[0]);
                    if (inner == null) {
                        inner = new HashMap<>();
                        m.put(p[0], inner);
                    }
                    inner.put(p[1], Integer.parseInt(p[2].trim()));
                } catch (NumberFormatException ignored) {
                    // buzilgan qator
                }
            }
        } catch (IOException ignored) {
            // fayl öqilmasa — böş
        }
        return m;
    }

    private File pairsFile(Context context) {
        return new File(context.getFilesDir(), "juft_" + name + ".txt");
    }

    private File userFile(Context context) {
        return new File(context.getFilesDir(), "user_" + name + ".txt");
    }

    private static int lowerBound(String[] a, String key) {
        int lo = 0, hi = a.length;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (a[mid].compareTo(key) < 0) lo = mid + 1;
            else hi = mid;
        }
        return lo;
    }

    private static void insert(List<String> out, List<Integer> outScore, String w, int score, int max) {
        int pos = out.indexOf(w);
        if (pos >= 0) {
            if (outScore.get(pos) >= score) return;
            out.remove(pos);
            outScore.remove(pos);
        }
        int at = 0;
        while (at < outScore.size() && outScore.get(at) >= score) at++;
        if (at >= max) return;
        out.add(at, w);
        outScore.add(at, score);
        if (out.size() > max) {
            out.remove(out.size() - 1);
            outScore.remove(outScore.size() - 1);
        }
    }

    static List<String> empty() {
        return Collections.emptyList();
    }
}
