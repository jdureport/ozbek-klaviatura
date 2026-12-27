package uz.yangialifbo.klaviatura;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.SparseArray;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.os.Build;
import android.view.View;
import android.view.WindowInsets;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Tugmalarni çizadigan va bosişlarni qabul qiladigan view. */
public class KlaviaturaView extends View {

    public interface Listener {
        void onKeyDown(Key key);
        void onKeyUp(Key key);
        void onKeyTap(Key key);
        boolean onKeyLongPress(Key key);
        /** Böş joyni surib til almaştiriş: +1 — keyingi, -1 — oldingi. */
        void onSpaceSwipe(int direction);
        /** Böş joyni bosib turib surish: kursor {@code steps} belgiga suriladi. */
        void onCursorMove(int steps);
        /** ⌫ ni çapga surish: oxirgi {@code words} ta söz belgilanadi (0 — heç narsa). */
        void onDeleteSwipe(int words);
        /** ⌫ qöyib yuborildi — belgilangan matn öçiriladi. */
        void onDeleteSwipeEnd();
        /** Harflar ustidan çizilgan yöl (söz çizib yoziş). */
        void onGlide(float[] xs, float[] ys, int n);
    }

    public static final int SHIFT_OFF = 0;
    public static final int SHIFT_ONCE = 1;
    public static final int SHIFT_LOCK = 2;

    private static final long LONG_PRESS_MS = 380;

    private Theme c;
    private final Paint keyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shiftPath = new Path();
    private final Path lockBarPath = new Path();
    private final Path deletePath = new Path();
    private final Path deleteXPath = new Path();
    private final Path enterPath = new Path();
    private final Path tmpPath = new Path();
    private final Matrix matrix = new Matrix();
    private final RectF drawRect = new RectF();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SparseArray<Press> presses = new SparseArray<>();

    private List<List<Key>> rows = new ArrayList<>();
    /** Takliflar qatori: odatda 3 ta, emoji qidiruvida 8 tagaça. */
    private final Key[] suggestionKeys = new Key[8];
    private List<String> suggestions = new ArrayList<>();
    private boolean stripVisible = true;
    private float letterRows, stretch = 1f;
    private final Key[] toolKeys = {
            new Key(Key.TOOL_CLIP, "", null, 1f), new Key(Key.TOOL_CONVERT, "", null, 1f),
            new Key(Key.TOOL_ONEHAND, "", null, 1f),
            new Key(Key.TOOL_SETTINGS, "", null, 1f)};
    private final Key moreKey = new Key(Key.TOOL_MORE, "", null, 1f);
    private final Key micKey = new Key(Key.TOOL_MIC, "", null, 1f);
    /** Yuqori qator çetlarida ▦ va 🎤 turadimi; ▦ paneli oçiqmi. */
    private boolean edgesVisible = true, menuOpen;
    private final Path gridPath = new Path();
    private final Path swapPath = new Path();
    private final Path boltPath = new Path();
    /** Birlik katakdagi gradientlar — har tugmaga matritsa bilan moslanadi. */
    private Shader keyShade, specialShade, accentShade, bgShade, glowShade;
    private Typeface regular, medium, bold;
    private final Path micPath = new Path();
    private final Path oneHandPath = new Path();
    private final Path chevronLeft = new Path();
    private final Path chevronRight = new Path();
    private final Path expandPath = new Path();
    /** Bir qöl rejimi: 0 — öçiq, 1 — çapda, 2 — öngda. */
    private int oneHand;
    private final Key[] sideKeys = {
            new Key(Key.ONEHAND_SWAP, "", null, 1f), new Key(Key.ONEHAND_EXIT, "", null, 1f)};
    private boolean glideEnabled;
    private final Paint trailPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path trailPath = new Path();
    private float cursorStep, deleteStep;
    private final Path clipPath = new Path();
    private final Path gearPath = new Path();
    private final Path smilePath = new Path();
    private float emojiSize, emojiCatSize, swipeSlop;
    /** Tizim navigatsiya paneli balandligi (Android 15+ da klaviatura uning ostigaça çizadi). */
    private int navInset;
    private boolean previewOn = true;
    private float previewSize;
    private final RectF bubble = new RectF();
    private Lang lang;
    private String modeLabel = "T9";
    private final Path globePath = new Path();
    private final Paint stripPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Listener listener;
    private int shiftState = SHIFT_OFF;
    private boolean symbols;
    private String enterLabel;
    private String spaceLabel = "Özbek";

    private float rowHeight, sidePad, topPad, bottomPad, gapH, gapV, radius, shadowDy,
            letterSize, specialSize, spaceSize, hintSize, iconSize, hintInset, stripHeight,
            suggestionSize, t9DigitSize, t9LettersSize;

    private final class Press implements Runnable {
        Key key;
        float startX, startY, lastX;
        boolean consumed;
        boolean cursorMode, cursorMoved;   // böş joy: bosib turib surish
        boolean deleteSwipe;               // ⌫: çapga surish
        int delWords;
        boolean glide;                     // harflar ustidan çiziş
        float[] xs = new float[64], ys = new float[64];
        int n;

        void addPoint(float x, float y) {
            if (n == xs.length) {
                xs = java.util.Arrays.copyOf(xs, n * 2);
                ys = java.util.Arrays.copyOf(ys, n * 2);
            }
            xs[n] = x;
            ys[n] = y;
            n++;
        }

        Press(Key key) {
            this.key = key;
        }

        @Override
        public void run() {
            if (consumed || listener == null || glide || deleteSwipe) return;
            if (key.type == Key.SPACE) {
                // Bosib turiş — kursor rejimi; qimirlatilmasa, qöyib yuborilganda klaviatura tanlaş.
                cursorMode = true;
                consumed = true;
                lastX = startX;
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                invalidate();
                return;
            }
            if (listener.onKeyLongPress(key)) {
                consumed = true;
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                invalidate();
            }
        }
    }

    public KlaviaturaView(Context context) {
        super(context);
        DisplayMetrics dm = getResources().getDisplayMetrics();
        loadSizes();
        for (int i = 0; i < suggestionKeys.length; i++) {
            suggestionKeys[i] = new Key(Key.SUGGESTION, "", null, 1f);
            suggestionKeys[i].index = i;
        }
        stripPaint.setStrokeWidth(dp(dm, 1));

        c = Theme.load(context);
        buildShaders();
        regular = Fonts.regular(context);
        medium = Fonts.medium(context);
        bold = Fonts.bold(context);

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(medium);
        hintPaint.setTypeface(regular);
        hintPaint.setTextAlign(Paint.Align.RIGHT);
        hintPaint.setTextSize(hintSize);
        hintPaint.setColor(c.hint);
        iconPaint.setStrokeWidth(dp(dm, 1.7f));
        iconPaint.setStrokeJoin(Paint.Join.ROUND);
        iconPaint.setStrokeCap(Paint.Cap.ROUND);

        // Ikonkalar 24x24 katakda çizilgan.
        shiftPath.moveTo(12, 3.5f);
        shiftPath.lineTo(20.5f, 12.5f);
        shiftPath.lineTo(15.5f, 12.5f);
        shiftPath.lineTo(15.5f, 19);
        shiftPath.lineTo(8.5f, 19);
        shiftPath.lineTo(8.5f, 12.5f);
        shiftPath.lineTo(3.5f, 12.5f);
        shiftPath.close();
        lockBarPath.moveTo(8.5f, 22);
        lockBarPath.lineTo(15.5f, 22);

        deletePath.moveTo(8, 5);
        deletePath.lineTo(21, 5);
        deletePath.lineTo(21, 19);
        deletePath.lineTo(8, 19);
        deletePath.lineTo(2, 12);
        deletePath.close();
        deleteXPath.moveTo(11.5f, 9);
        deleteXPath.lineTo(17.5f, 15);
        deleteXPath.moveTo(17.5f, 9);
        deleteXPath.lineTo(11.5f, 15);

        enterPath.moveTo(19, 5.5f);
        enterPath.lineTo(19, 13);
        enterPath.lineTo(5, 13);
        enterPath.moveTo(9.5f, 8.5f);
        enterPath.lineTo(5, 13);
        enterPath.lineTo(9.5f, 17.5f);

        globePath.addCircle(12, 12, 9, Path.Direction.CW);
        globePath.addOval(8, 3, 16, 21, Path.Direction.CW);
        globePath.moveTo(3, 12);
        globePath.lineTo(21, 12);

        clipPath.addRoundRect(new RectF(5, 4.5f, 19, 21.5f), 2, 2, Path.Direction.CW);
        clipPath.addRoundRect(new RectF(9, 2.5f, 15, 6.5f), 1.2f, 1.2f, Path.Direction.CW);
        clipPath.moveTo(8.5f, 11);
        clipPath.lineTo(15.5f, 11);
        clipPath.moveTo(8.5f, 15);
        clipPath.lineTo(13.5f, 15);

        smilePath.addCircle(12, 12, 9, Path.Direction.CW);
        smilePath.addCircle(9, 10, 0.6f, Path.Direction.CW);
        smilePath.addCircle(15, 10, 0.6f, Path.Direction.CW);
        smilePath.moveTo(8, 14);
        smilePath.quadTo(12, 18, 16, 14);

        // Sozlamalar: ikki sürgiç
        gearPath.moveTo(4, 7);
        gearPath.lineTo(13, 7);
        gearPath.moveTo(18, 7);
        gearPath.lineTo(20, 7);
        gearPath.addCircle(15.5f, 7, 2.5f, Path.Direction.CW);
        gearPath.moveTo(4, 17);
        gearPath.lineTo(6, 17);
        gearPath.moveTo(11, 17);
        gearPath.lineTo(20, 17);
        gearPath.addCircle(8.5f, 17, 2.5f, Path.Direction.CW);

        // ▦ — barça imkoniyatlar
        for (int gx = 0; gx < 2; gx++) {
            for (int gy = 0; gy < 2; gy++) {
                gridPath.addRoundRect(new RectF(4 + gx * 9, 4 + gy * 9, 11 + gx * 9, 11 + gy * 9),
                        2, 2, Path.Direction.CW);
            }
        }
        // Harf joylari: ikki yönaliş
        swapPath.moveTo(4, 8.5f);
        swapPath.lineTo(20, 8.5f);
        swapPath.moveTo(16, 4.5f);
        swapPath.lineTo(20, 8.5f);
        swapPath.lineTo(16, 12.5f);
        swapPath.moveTo(20, 16.5f);
        swapPath.lineTo(4, 16.5f);
        swapPath.moveTo(8, 12.5f);
        swapPath.lineTo(4, 16.5f);
        swapPath.lineTo(8, 20.5f);
        // Qisqartmalar: çaqmoq
        boltPath.moveTo(13, 2.5f);
        boltPath.lineTo(5, 13.5f);
        boltPath.lineTo(11.5f, 13.5f);
        boltPath.lineTo(11, 21.5f);
        boltPath.lineTo(19, 10.5f);
        boltPath.lineTo(12.5f, 10.5f);
        boltPath.close();

        // Mikrofon
        micPath.addRoundRect(new RectF(9, 3, 15, 14), 3, 3, Path.Direction.CW);
        micPath.moveTo(5.5f, 11);
        micPath.cubicTo(5.5f, 19, 18.5f, 19, 18.5f, 11);
        micPath.moveTo(12, 17.5f);
        micPath.lineTo(12, 21);
        // Bir qöl: telefon va çetdagi klaviatura
        oneHandPath.addRoundRect(new RectF(6, 2.5f, 18, 21.5f), 2.5f, 2.5f, Path.Direction.CW);
        oneHandPath.addRoundRect(new RectF(8.5f, 12, 15.5f, 18.5f), 1, 1, Path.Direction.CW);
        chevronLeft.moveTo(14.5f, 6);
        chevronLeft.lineTo(8.5f, 12);
        chevronLeft.lineTo(14.5f, 18);
        chevronRight.moveTo(9.5f, 6);
        chevronRight.lineTo(15.5f, 12);
        chevronRight.lineTo(9.5f, 18);
        expandPath.moveTo(4, 9);
        expandPath.lineTo(4, 4);
        expandPath.lineTo(9, 4);
        expandPath.moveTo(15, 20);
        expandPath.lineTo(20, 20);
        expandPath.lineTo(20, 15);
        expandPath.moveTo(4, 4);
        expandPath.lineTo(10, 10);
        expandPath.moveTo(20, 20);
        expandPath.lineTo(14, 14);

        trailPaint.setStyle(Paint.Style.STROKE);
        trailPaint.setStrokeCap(Paint.Cap.ROUND);
        trailPaint.setStrokeJoin(Paint.Join.ROUND);
        trailPaint.setStrokeWidth(dp(dm, 5));

        setHapticFeedbackEnabled(true);
    }

    /** Ölçamlarni sozlamalardan yuklaş (balandlik, pastki böşliq). */
    public void loadSizes() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        boolean landscape = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        float scale = Prefs.heightScale(getContext());
        rowHeight = dp(dm, (landscape ? 44 : 54) * scale);
        float[] gap = Prefs.gapValues(getContext());
        sidePad = dp(dm, gap[0] * 0.75f);
        topPad = dp(dm, 4);
        bottomPad = dp(dm, 6 + Prefs.extraBottom(getContext()));
        gapH = dp(dm, gap[0]);
        gapV = dp(dm, gap[1] * Math.min(1.1f, scale));
        radius = dp(dm, 11);
        shadowDy = dp(dm, 1.5f);
        letterSize = sp(dm, 21);
        specialSize = sp(dm, 14);
        spaceSize = sp(dm, 13);
        hintSize = sp(dm, 9);
        iconSize = dp(dm, 20);
        hintInset = dp(dm, 3.5f);
        stripHeight = dp(dm, 44);
        suggestionSize = sp(dm, 16);
        t9DigitSize = sp(dm, 22);
        t9LettersSize = sp(dm, 13);
        previewOn = Prefs.keyPreview(getContext());
        emojiSize = sp(dm, 27);
        emojiCatSize = sp(dm, 19);
        swipeSlop = dp(dm, 28);
        previewSize = sp(dm, 30);
        cursorStep = dp(dm, 9);
        deleteStep = dp(dm, 26);
        oneHand = Prefs.oneHand(getContext());
        if (getWidth() > 0) layoutKeys(getWidth());
        requestLayout();
        invalidate();
    }

    private static float dp(DisplayMetrics dm, float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, dm);
    }

    private static float sp(DisplayMetrics dm, float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, dm);
    }

    // ---- Holatni özgartiriş ----

    /** Ranglarni yangilaş (sozlamalar özgarganda yoki oldindan körişda). */
    public void applyTheme(Theme theme) {
        c = theme;
        hintPaint.setColor(c.hint);
        buildShaders();
        invalidate();
    }

    private void buildShaders() {
        keyShade = c.glass ? vertical(c.keyTop, c.keyBottom) : null;
        specialShade = c.glass ? vertical(c.specialTop, c.specialBottom) : null;
        bgShade = c.glass ? vertical(c.bgTop, c.bgBottom) : null;
        accentShade = c.glass ? new LinearGradient(0, 0, 1, 1,
                new int[]{c.accentStart, c.accent, c.accentEnd}, new float[]{0, 0.48f, 1}, Shader.TileMode.CLAMP) : null;
        glowShade = c.glass ? new RadialGradient(0, 0, 1, c.glow, c.glow & 0x00FFFFFF, Shader.TileMode.CLAMP) : null;
    }

    private static Shader vertical(int top, int bottom) {
        return new LinearGradient(0, 0, 0, 1, top, bottom, Shader.TileMode.CLAMP);
    }

    /** Birlik gradientni {@code r} ga moslab, tugmani böyaydi; şeyder bölmasa — bir tekis rang. */
    private void fill(Canvas canvas, RectF r, float rad, Shader s, int color) {
        keyPaint.setColor(s != null ? 0xFF000000 : color);
        if (s != null) {
            matrix.setScale(r.width(), r.height());
            matrix.postTranslate(r.left, r.top);
            s.setLocalMatrix(matrix);
            keyPaint.setShader(s);
        }
        canvas.drawRoundRect(r, rad, rad, keyPaint);
        keyPaint.setShader(null);
    }

    private void drawBackground(Canvas canvas) {
        if (!c.glass) {
            canvas.drawColor(c.background);
            return;
        }
        drawRect.set(0, 0, getWidth(), getHeight());
        fill(canvas, drawRect, 0, bgShade, c.background);
        // Öng yuqori burçakdagi yumşoq yoğdu
        matrix.setScale(getWidth() * 0.67f, getHeight() * 0.7f);
        matrix.postTranslate(getWidth(), 0);
        glowShade.setLocalMatrix(matrix);
        keyPaint.setColor(0xFF000000);
        keyPaint.setShader(glowShade);
        canvas.drawRect(drawRect, keyPaint);
        keyPaint.setShader(null);
    }

    public void setListener(Listener l) {
        listener = l;
    }

    public void setRows(List<List<Key>> newRows, boolean isSymbols, Lang language) {
        cancelAllPresses();
        rows = newRows;
        // Belgilar, emoji va panellar harflar qatlami bilan bir balandlikda — klaviatura sakramaydi.
        float sum = 0;
        for (List<Key> row : newRows) sum += rowFactor(row);
        if (!isSymbols) letterRows = sum;
        stretch = isSymbols && letterRows > sum && sum > 0 ? letterRows / sum : 1f;
        symbols = isSymbols;
        lang = language;
        layoutKeys(getWidth());
        requestLayout();
        invalidate();
    }

    public void setShiftState(int state) {
        if (shiftState != state) {
            shiftState = state;
            invalidate();
        }
    }

    public void setEnterLabel(String label) {
        enterLabel = label;
        invalidate();
    }

    public void setSpaceLabel(String label) {
        spaceLabel = label;
        invalidate();
    }

    public void setModeLabel(String label) {
        modeLabel = label;
        invalidate();
    }

    public void setSuggestions(List<String> list) {
        setSuggestions(list, true);
    }

    /** {@code edges} — çetlarda ▦ va 🎤 turadi; false bölsa röyxat butun qatorni egallaydi. */
    public void setSuggestions(List<String> list, boolean edges) {
        boolean relayout = edgesVisible != edges;
        edgesVisible = edges;
        int before = slotCount();
        suggestions = list == null ? new ArrayList<>() : new ArrayList<>(list);
        if (suggestions.size() > suggestionKeys.length) {
            suggestions = new ArrayList<>(suggestions.subList(0, suggestionKeys.length));
        }
        if (relayout || slotCount() != before) layoutKeys(getWidth());
        invalidate();
    }

    public void setMenuOpen(boolean open) {
        menuOpen = open;
        invalidate();
    }

    private int slotCount() {
        return Math.max(3, suggestions.size());
    }

    /** Söz çizib yoziş faqat harflar qatlamida va luğatli tilda. */
    public void setGlideEnabled(boolean on) {
        glideEnabled = on;
    }

    public void setOneHand(int side) {
        if (oneHand != side) {
            oneHand = side;
            layoutKeys(getWidth());
            invalidate();
        }
    }

    public int oneHand() {
        return oneHand;
    }

    /** Harf tugmalari markazlari (söz çiziş uçun). */
    public java.util.Map<Character, float[]> letterCenters() {
        java.util.Map<Character, float[]> m = new java.util.HashMap<>();
        for (List<Key> row : rows) {
            for (Key k : row) {
                if (k.type == Key.CHAR && k.text.length() == 1 && Character.isLetter(k.text.charAt(0))
                        || (k.type == Key.CHAR && "ʼ".equals(k.text))) {
                    m.put(k.text.charAt(0), new float[]{k.rect.centerX(), k.rect.centerY()});
                }
            }
        }
        return m;
    }

    /** Oddiy harf tugmasi kengligi. */
    public float letterKeyWidth() {
        for (List<Key> row : rows) {
            for (Key k : row) if (k.type == Key.CHAR && !k.small) return k.rect.width();
        }
        return 0;
    }

    public void setStripVisible(boolean visible) {
        if (stripVisible != visible) {
            stripVisible = visible;
            layoutKeys(getWidth());
            requestLayout();
            invalidate();
        }
    }

    private float keysTop() {
        return (stripVisible ? stripHeight : 0) + topPad;
    }

    // ---- Ölçov va joylaşuv ----

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = (int) Math.ceil(keysTop() + bottomPad + keysHeight()) + navInset;
        setMeasuredDimension(w, h);
    }

    @Override
    public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        // Android 15 (API 35) dan boşlab klaviatura oynasi navigatsiya paneli ostigaça çiziladi.
        int bottom = 0;
        if (Build.VERSION.SDK_INT >= 35 && getContext() instanceof android.inputmethodservice.InputMethodService) {
            // navigationBars — tizim paneli; tappableElement — klaviatura oçiqligida
            // çiqadigan ∨ (yopiş) va 🌐 (klaviaturani almaştiriş) tugmalari.
            bottom = Math.max(insets.getInsets(WindowInsets.Type.navigationBars()).bottom,
                    insets.getInsets(WindowInsets.Type.tappableElement()).bottom);
        }
        if (bottom != navInset) {
            navInset = bottom;
            requestLayout();
        }
        return insets;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        requestApplyInsets();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        layoutKeys(w);
    }

    private void layoutKeys(int width) {
        if (width <= 0 || rows.isEmpty()) return;
        int slots = slotCount();
        float left = edgesVisible ? stripHeight * 1.05f : 0;
        float stripBottom = stripVisible ? stripHeight : 0;
        moreKey.rect.set(0, 0, left, stripBottom);
        micKey.rect.set(width - left, 0, width, stripBottom);
        float slot = (width - 2 * left) / slots;
        for (int i = 0; i < suggestionKeys.length; i++) {
            if (i < slots) suggestionKeys[i].rect.set(left + i * slot, 0, left + (i + 1) * slot, stripVisible ? stripHeight : 0);
            else suggestionKeys[i].rect.setEmpty();
        }
        // Asboblar ▦ va 🎤 orasida teng oraliqda (Gboard kabi)
        float tool = (width - 2 * left) / toolKeys.length;
        for (int i = 0; i < toolKeys.length; i++) {
            toolKeys[i].rect.set(left + i * tool, 0, left + (i + 1) * tool, stripBottom);
        }
        // Bir qöl rejimi: klaviatura 80% kenglikda, yon tomonda ikki tugma
        float kbLeft = 0, kbWidth = width;
        if (oneHand != 0) {
            kbWidth = width * 0.8f;
            kbLeft = oneHand == 2 ? width - kbWidth : 0;
            float sx = oneHand == 2 ? 0 : kbWidth;
            float top = keysTop(), h = keysHeight();
            sideKeys[0].rect.set(sx, top, sx + width - kbWidth, top + h / 2f);
            sideKeys[1].rect.set(sx, top + h / 2f, sx + width - kbWidth, top + h);
        }
        float maxUnits = 0;
        for (List<Key> row : rows) maxUnits = Math.max(maxUnits, units(row));
        float unit = (kbWidth - 2 * sidePad) / maxUnits;
        for (int i = 0; i < rows.size(); i++) {
            List<Key> row = rows.get(i);
            float x = kbLeft + sidePad + (maxUnits - units(row)) * unit / 2f;
            float top = keysTop() + rowTop(i);
            for (Key k : row) {
                k.rect.set(x, top, x + k.width * unit, top + rowH(row));
                x = k.rect.right;
            }
        }
    }

    /** Qator balandligi: raqamlar qatori pastroq. */
    private float rowH(List<Key> row) {
        return rowHeight * rowFactor(row) * stretch;
    }

    private static float rowFactor(List<Key> row) {
        if (row.isEmpty()) return 1f;
        return row.get(0).small ? 0.8f : row.get(0).rowScale;
    }

    private float rowTop(int index) {
        float t = 0;
        for (int i = 0; i < index; i++) t += rowH(rows.get(i));
        return t;
    }

    private float keysHeight() {
        if (rows.isEmpty()) return rowHeight;
        return rowTop(rows.size());
    }

    private static float units(List<Key> row) {
        float u = 0;
        for (Key k : row) u += k.width;
        return u;
    }

    private Key findKey(float x, float y) {
        if (rows.isEmpty()) return null;
        if (stripVisible && y < stripHeight) {
            if (edgesVisible && x < moreKey.rect.right) return moreKey;
            if (edgesVisible && x >= micKey.rect.left) return micKey;
            if (suggestions.isEmpty()) {
                for (Key t : toolKeys) if (x >= t.rect.left && x < t.rect.right) return t;
                return null;
            }
            for (int i = 0; i < suggestions.size(); i++) {
                if (x < suggestionKeys[i].rect.right) return suggestionKeys[i];
            }
            return null;
        }
        if (oneHand != 0) {
            for (Key s : sideKeys) if (s.rect.contains(x, y)) return s;
            if (sideKeys[0].rect.left <= x && x < sideKeys[0].rect.right) return y < sideKeys[1].rect.top ? sideKeys[0] : sideKeys[1];
        }
        int ri = rows.size() - 1;
        for (int i = 0; i < rows.size(); i++) {
            if (y < keysTop() + rowTop(i) + rowH(rows.get(i))) {
                ri = i;
                break;
            }
        }
        Key best = null;
        float bestD = Float.MAX_VALUE;
        for (Key k : rows.get(ri)) {
            if (x >= k.rect.left && x < k.rect.right) return k;
            float d = Math.min(Math.abs(x - k.rect.left), Math.abs(x - k.rect.right));
            if (d < bestD) {
                bestD = d;
                best = k;
            }
        }
        return best;
    }

    // ---- Çiziş ----

    @Override
    protected void onDraw(Canvas canvas) {
        drawBackground(canvas);
        if (stripVisible) drawStrip(canvas);
        for (List<Key> row : rows) {
            for (Key k : row) drawKey(canvas, k, isPressed(k));
        }
        if (oneHand != 0) drawSideKeys(canvas);
        if (previewOn) drawPreview(canvas);
        drawTrail(canvas);
    }

    private void drawSideKeys(Canvas canvas) {
        for (int i = 0; i < sideKeys.length; i++) {
            Key k = sideKeys[i];
            drawRect.set(k.rect.left + gapH, k.rect.top + gapV, k.rect.right - gapH, k.rect.bottom - gapV);
            if (isPressed(k)) {
                keyPaint.setColor(c.pressed);
                canvas.drawRoundRect(drawRect, radius, radius, keyPaint);
            }
            iconPaint.setStyle(Paint.Style.STROKE);
            iconPaint.setColor(c.hint);
            if (i == 0) drawIcon(canvas, oneHand == 2 ? chevronLeft : chevronRight);
            else drawIcon(canvas, expandPath);
        }
    }

    /** Söz çizilayotganda barmoq izi. */
    private void drawTrail(Canvas canvas) {
        for (int i = 0; i < presses.size(); i++) {
            Press p = presses.valueAt(i);
            if (!p.glide || p.n < 2) continue;
            trailPath.reset();
            int from = Math.max(0, p.n - 60);
            trailPath.moveTo(p.xs[from], p.ys[from]);
            for (int k = from + 1; k < p.n; k++) trailPath.lineTo(p.xs[k], p.ys[k]);
            trailPaint.setColor((c.accent & 0x00FFFFFF) | 0xB0000000);
            canvas.drawPath(trailPath, trailPaint);
        }
    }

    /** Bosilgan harfni tugma ustida kattalaştirib körsatiş (Gboard kabi). */
    private void drawPreview(Canvas canvas) {
        Press p = null;
        for (int i = 0; i < presses.size(); i++) {
            Press q = presses.valueAt(i);
            if (!q.consumed && q.key.type == Key.CHAR) p = q;
        }
        if (p == null) return;
        Key k = p.key;
        float kw = k.rect.width() - gapH;
        float w = Math.max(kw * 1.3f, previewSize * 1.6f);
        float h = (k.rect.height() - gapV) * 1.45f;
        float cx = k.rect.centerX();
        float left = Math.max(0, Math.min(getWidth() - w, cx - w / 2f));
        float bottom = k.rect.top + gapV / 2f + (k.rect.height() - gapV) * 0.35f;
        float top = Math.max(0, bottom - h);
        bubble.set(left, top, left + w, bottom);
        keyPaint.setColor(c.glass ? c.shadow : Theme.mix(c.background, 0xFF000000, 0.18f));
        canvas.drawRoundRect(bubble.left, bubble.top + 2, bubble.right,
                bubble.bottom + 3, radius * 1.5f, radius * 1.5f, keyPaint);
        fill(canvas, bubble, radius * 1.5f, accentShade, c.key);
        String label = (!symbols && shiftState != SHIFT_OFF) ? upper(k.text) : k.text;
        textPaint.setTextSize(previewSize);
        textPaint.setColor(c.glass ? c.onAccent : c.text);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        canvas.drawText(label, bubble.centerX(),
                bubble.top + (bubble.height() * 0.62f) - (fm.ascent + fm.descent) / 2f - bubble.height() * 0.12f,
                textPaint);
    }

    /** Yuqori qatordagi ikonka; bosilganda yoki yoqiq bölsa — dumaloq fon ustida. */
    private void drawStripIcon(Canvas canvas, Key t, Path icon, boolean on) {
        boolean edge = t == moreKey || t == micKey;   // çetdagilar doim doira içida
        if (on || edge || isPressed(t)) {
            keyPaint.setColor(on ? c.accent : t == moreKey ? c.layerKey : t == micKey ? c.keyTop : c.pill);
            canvas.drawCircle(t.rect.centerX(), t.rect.centerY(), stripHeight * 0.41f, keyPaint);
            if (edge && isPressed(t)) keyPaint.setColor(c.pill);
            canvas.drawCircle(t.rect.centerX(), t.rect.centerY(), stripHeight * 0.41f, keyPaint);
        }
        drawRect.set(t.rect);
        int color = on ? c.onAccent : t == moreKey ? c.accentText : c.icon;
        if (icon != null) {
            iconPaint.setStyle(Paint.Style.STROKE);
            iconPaint.setColor(color);
            drawIcon(canvas, icon, iconSize * 1.1f);
        } else {
            // Yangi alifboga öğiriş: "Ö" harfi
            textPaint.setTypeface(bold);
            drawText(canvas, "Ö", suggestionSize * 1.15f, color);
            textPaint.setTypeface(medium);
        }
    }

    private void drawStrip(Canvas canvas) {
        if (edgesVisible) {
            drawStripIcon(canvas, moreKey, gridPath, menuOpen);
            drawStripIcon(canvas, micKey, micPath, false);
        }
        if (suggestions.isEmpty()) {
            Path[] icons = {clipPath, null, oneHandPath, gearPath};
            for (int i = 0; i < toolKeys.length; i++) {
                drawStripIcon(canvas, toolKeys[i], icons[i], i == 2 && oneHand != 0);
            }
            return;
        }
        for (int i = 0; i < slotCount(); i++) {
            Key k = suggestionKeys[i];
            if (i >= suggestions.size()) continue;
            // Birinçi taklif (yoki bosilgani) — yumşoq rangli katakda
            boolean best = i == 0 && slotCount() <= 3;
            if (best || isPressed(k)) {
                float in = stripHeight * 0.1f;
                keyPaint.setColor(c.pill);
                canvas.drawRoundRect(k.rect.left + in / 2f, k.rect.top + in, k.rect.right - in / 2f,
                        k.rect.bottom - in, radius, radius, keyPaint);
            }
            drawRect.set(k.rect);
            String s = suggestions.get(i);
            textPaint.setTypeface(i == 0 ? bold : medium);
            float size = suggestionSize;
            textPaint.setTextSize(size);
            float max = k.rect.width() - hintInset * 4;
            while (size > suggestionSize * 0.6f && textPaint.measureText(s) > max) {
                size -= 1f;
                textPaint.setTextSize(size);
            }
            drawText(canvas, s, size, best ? c.accentText : c.text);
            textPaint.setTypeface(medium);
        }
    }

    private boolean isPressed(Key k) {
        for (int i = 0; i < presses.size(); i++) {
            if (presses.valueAt(i).key == k) return true;
        }
        return false;
    }

    private void drawKey(Canvas canvas, Key k, boolean pressed) {
        drawRect.set(k.rect.left + gapH / 2f, k.rect.top + gapV / 2f,
                k.rect.right - gapH / 2f, k.rect.bottom - gapV / 2f);

        if (k.type == Key.MENU) {
            drawMenuTile(canvas, k, pressed);
            return;
        }
        if (k.type == Key.EMOJI || k.type == Key.EMOJI_CAT) {
            boolean selected = k.type == Key.EMOJI_CAT && "1".equals(k.alt);
            if (pressed || selected) {
                keyPaint.setColor(selected ? c.layerKey : c.pressed);
                float rr = Math.min(drawRect.height(), drawRect.width()) / 2f;
                canvas.drawRoundRect(drawRect, rr, rr, keyPaint);
            }
            if (!k.text.isEmpty()) {
                drawText(canvas, k.text, k.type == Key.EMOJI ? emojiSize : emojiCatSize, c.text);
            }
            return;
        }

        boolean accent = k.type == Key.ENTER || (k.type == Key.SHIFT && shiftState == SHIFT_LOCK);
        boolean special = k.type != Key.CHAR && k.type != Key.SPACE && k.type != Key.T9
                && k.type != Key.CLIP;
        boolean layer = k.type == Key.TO_SYMBOLS || k.type == Key.TO_LETTERS;
        int bg;
        Shader shade = null;
        if (accent) {
            bg = c.accent;
            shade = accentShade;
        } else if (layer) {
            bg = c.layerKey;
        } else if (special) {
            bg = c.specialKey;
            shade = specialShade;
        } else {
            bg = c.key;
            shade = keyShade;
        }
        int fg = accent ? c.onAccent : (layer && c.glass ? c.accentText : c.text);
        // Bir tekis mavzularda ?123 va ↵ — dumaloq (pill) şaklda, şişasimonda — hamma tugma bir xil.
        float r = !c.glass && (k.type == Key.ENTER || layer) && !t9Like(k) ? drawRect.height() / 2f : radius;

        if (c.shadow != 0) {
            keyPaint.setColor(c.shadow);
            canvas.drawRoundRect(drawRect.left, drawRect.top + shadowDy, drawRect.right,
                    drawRect.bottom + shadowDy, r, r, keyPaint);
        }
        fill(canvas, drawRect, r, shade, bg);
        if (c.stroke != 0 && !accent) {
            stripPaint.setStyle(Paint.Style.STROKE);
            stripPaint.setColor(special ? c.specialStroke : c.stroke);
            float h = stripPaint.getStrokeWidth() / 2f;
            canvas.drawRoundRect(drawRect.left + h, drawRect.top + h, drawRect.right - h,
                    drawRect.bottom - h, r - h, r - h, stripPaint);
        }
        if (pressed) {
            keyPaint.setColor(accent ? 0x33000000 : (c.text & 0x00FFFFFF) | 0x21000000);
            canvas.drawRoundRect(drawRect, r, r, keyPaint);
        }

        switch (k.type) {
            case Key.CHAR: {
                String label = (!symbols && shiftState != SHIFT_OFF)
                        ? upper(k.text) : k.text;
                // Burçakdagi belgi bölsa — harf biroz pastroqda, belgi kiçik va burçakda:
                // ular bir-biriga tegmaydi.
                // Harflar qatorida burçak belgilari körsatilmaydi (bosib turilganda baribir çiqadi).
                boolean showHint = k.alt != null && symbols;
                float shiftDown = showHint ? hintSize * 0.35f : 0f;
                drawRect.offset(0, shiftDown);
                drawText(canvas, label, k.small ? letterSize * 0.86f : letterSize, fg);
                drawRect.offset(0, -shiftDown);
                if (showHint) {
                    Paint.FontMetrics hm = hintPaint.getFontMetrics();
                    canvas.drawText(k.alt, drawRect.right - hintInset,
                            drawRect.top + hintInset - hm.ascent * 0.92f, hintPaint);
                }
                break;
            }
            case Key.SHIFT: {
                if (shiftState == SHIFT_OFF) {
                    iconPaint.setStyle(Paint.Style.STROKE);
                    iconPaint.setColor(fg);
                } else {
                    iconPaint.setStyle(Paint.Style.FILL_AND_STROKE);
                    iconPaint.setColor(shiftState == SHIFT_ONCE ? c.accentText : fg);
                }
                drawIcon(canvas, shiftPath);
                if (shiftState == SHIFT_LOCK) {
                    iconPaint.setStyle(Paint.Style.STROKE);
                    drawIcon(canvas, lockBarPath);
                }
                break;
            }
            case Key.DELETE:
                iconPaint.setStyle(Paint.Style.STROKE);
                iconPaint.setColor(fg);
                drawIcon(canvas, deletePath);
                drawIcon(canvas, deleteXPath);
                break;
            case Key.ENTER:
                if (enterLabel == null) {
                    iconPaint.setStyle(Paint.Style.STROKE);
                    iconPaint.setColor(fg);
                    drawIcon(canvas, enterPath);
                } else {
                    drawText(canvas, enterLabel, specialSize, fg);
                }
                break;
            case Key.SPACE:
                if (!symbols) drawText(canvas, spaceLabel, spaceSize, c.hint);
                else if (!k.text.trim().isEmpty()) drawText(canvas, k.text, specialSize, c.hint);
                break;
            case Key.LANG:
                iconPaint.setStyle(Paint.Style.STROKE);
                iconPaint.setColor(fg);
                drawIcon(canvas, globePath);
                break;
            case Key.EMOJI_KEY:
                iconPaint.setStyle(Paint.Style.STROKE);
                iconPaint.setColor(fg);
                drawIcon(canvas, smilePath);
                break;
            case Key.T9MODE:
                drawText(canvas, modeLabel, specialSize, fg);
                break;
            case Key.CLIP: {
                textPaint.setTextSize(spaceSize + 1);
                textPaint.setColor(k.index < 0 ? c.hint : fg);
                textPaint.setTextAlign(Paint.Align.LEFT);
                float max = drawRect.width() - hintInset * 4;
                String s = (k.alt != null ? "📌 " : "") + k.text.replace('\n', ' ');
                if (textPaint.measureText(s) > max) {
                    int n = textPaint.breakText(s, true, max - textPaint.measureText("…"), null);
                    s = s.substring(0, Math.max(0, n)) + "…";
                }
                Paint.FontMetrics fm = textPaint.getFontMetrics();
                canvas.drawText(s, drawRect.left + hintInset * 2,
                        drawRect.centerY() - (fm.ascent + fm.descent) / 2f, textPaint);
                textPaint.setTextAlign(Paint.Align.CENTER);
                break;
            }
            case Key.T9: {
                float cx = drawRect.centerX();
                textPaint.setTextSize(t9DigitSize);
                textPaint.setColor(fg);
                Paint.FontMetrics fm = textPaint.getFontMetrics();
                float digitBase = drawRect.centerY() - dp(getResources().getDisplayMetrics(), 1);
                canvas.drawText(k.text, cx, digitBase, textPaint);
                textPaint.setTextSize(t9LettersSize);
                textPaint.setColor(c.hint);
                String letters = shiftState != SHIFT_OFF ? upper(k.alt) : k.alt;
                canvas.drawText(letters, cx, digitBase - fm.ascent * 0.75f, textPaint);
                break;
            }
            default:
                drawText(canvas, k.text, specialSize, fg);
                break;
        }
    }

    /** ▦ panelidagi katak: ikonka va ostida nomi. */
    private void drawMenuTile(Canvas canvas, Key k, boolean pressed) {
        float r = radius * 1.4f;
        float left = drawRect.left, top = drawRect.top, right = drawRect.right, bottom = drawRect.bottom;
        fill(canvas, drawRect, r, keyShade, c.key);
        boolean on = k.index == Key.MENU_ONEHAND && oneHand != 0;
        if (pressed || on) {
            keyPaint.setColor(on ? c.pill : c.pressed);
            canvas.drawRoundRect(drawRect, r, r, keyPaint);
        }
        float h = bottom - top;
        drawRect.set(left, top + h * 0.12f, right, top + h * 0.62f);
        iconPaint.setStyle(Paint.Style.STROKE);
        iconPaint.setColor(c.accentText);
        Path[] icons = {clipPath, null, smilePath, oneHandPath, null, boltPath, swapPath, gearPath};
        if (icons[k.index] != null) {
            drawIcon(canvas, icons[k.index], iconSize * 1.2f);
        } else {
            textPaint.setTypeface(bold);
            drawText(canvas, k.index == Key.MENU_CONVERT ? "Ö" : "123", suggestionSize * 1.15f, c.accentText);
            textPaint.setTypeface(medium);
        }
        drawRect.set(left, top + h * 0.58f, right, bottom - h * 0.08f);
        float size = spaceSize;
        textPaint.setTextSize(size);
        while (size > spaceSize * 0.7f && textPaint.measureText(k.text) > right - left - hintInset * 2) {
            size -= 1f;
            textPaint.setTextSize(size);
        }
        drawText(canvas, k.text, size, c.text);
    }

    /** T9 va raqamli klaviaturadagi katta tugmalar uçun pill şakl kerak emas. */
    private boolean t9Like(Key k) {
        return k.rect.width() > k.rect.height() * 1.6f && k.type != Key.ENTER;
    }

    private String upper(String s) {
        return lang != null ? lang.upper(s) : s.toUpperCase(Locale.ROOT);
    }

    private void drawText(Canvas canvas, String s, float size, int color) {
        textPaint.setTextSize(size);
        textPaint.setColor(color);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float y = drawRect.centerY() - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(s, drawRect.centerX(), y, textPaint);
    }

    private void drawIcon(Canvas canvas, Path p) {
        drawIcon(canvas, p, iconSize);
    }

    private void drawIcon(Canvas canvas, Path p, float size) {
        float s = size / 24f;
        matrix.setScale(s, s);
        matrix.postTranslate(drawRect.centerX() - size / 2f, drawRect.centerY() - size / 2f);
        tmpPath.reset();
        p.transform(matrix, tmpPath);
        canvas.drawPath(tmpPath, iconPaint);
    }

    // ---- Bosişlar ----

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                int idx = e.getActionIndex();
                Key k = findKey(e.getX(idx), e.getY(idx));
                if (k == null) return true;
                // Tez yozişda: oldingi barmoq hali turgan bölsa, uning harfini darhol yozamiz.
                for (int i = 0; i < presses.size(); i++) {
                    Press o = presses.valueAt(i);
                    if (!o.consumed && !o.glide && (o.key.type == Key.CHAR || o.key.type == Key.SPACE
                            || o.key.type == Key.SHIFT || o.key.type == Key.T9)) {
                        handler.removeCallbacks(o);
                        o.consumed = true;
                        if (listener != null) listener.onKeyTap(o.key);
                    }
                }
                Press p = new Press(k);
                p.startX = e.getX(idx);
                p.startY = e.getY(idx);
                p.addPoint(p.startX, p.startY);
                presses.put(e.getPointerId(idx), p);
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                if (listener != null) listener.onKeyDown(k);
                handler.postDelayed(p, LONG_PRESS_MS);
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                for (int i = 0; i < e.getPointerCount(); i++) {
                    Press p = presses.get(e.getPointerId(i));
                    if (p == null) continue;
                    float x = e.getX(i), y = e.getY(i);
                    if (p.key.type == Key.SPACE) {
                        moveSpace(p, x);
                        continue;
                    }
                    if (p.key.type == Key.DELETE) {
                        moveDelete(p, x);
                        continue;
                    }
                    if (p.key.type != Key.CHAR) continue;
                    if (p.glide) {
                        p.addPoint(x, y);
                        invalidate();
                        continue;
                    }
                    if (p.consumed) continue;
                    p.addPoint(x, y);
                    float kw = Math.max(1f, letterKeyWidth());
                    if (glideEnabled && presses.size() == 1
                            && Math.hypot(x - p.startX, y - p.startY) > kw * 0.9f) {
                        // Söz çiziş boşlandi
                        handler.removeCallbacks(p);
                        p.glide = true;
                        p.consumed = true;
                        invalidate();
                        continue;
                    }
                    Key k = findKey(x, y);
                    if (k != null && k != p.key && k.type == Key.CHAR) {
                        handler.removeCallbacks(p);
                        p.key = k;
                        handler.postDelayed(p, LONG_PRESS_MS);
                        invalidate();
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP: {
                int id = e.getPointerId(e.getActionIndex());
                Press p = presses.get(id);
                presses.remove(id);
                if (p != null) {
                    handler.removeCallbacks(p);
                    if (listener != null) {
                        if (p.glide) {
                            p.addPoint(e.getX(e.getActionIndex()), e.getY(e.getActionIndex()));
                            listener.onGlide(p.xs, p.ys, p.n);
                        } else if (p.deleteSwipe) {
                            listener.onDeleteSwipeEnd();
                        } else if (p.cursorMode) {
                            if (!p.cursorMoved) listener.onKeyLongPress(p.key);
                        } else if (!p.consumed) {
                            listener.onKeyTap(p.key);
                        }
                        listener.onKeyUp(p.key);
                    }
                }
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                cancelAllPresses();
                return true;
            default:
                return true;
        }
    }

    /** Böş joy: tez surish — til almaşadi; bosib turib surish — kursor yuradi. */
    private void moveSpace(Press p, float x) {
        if (p.cursorMode) {
            int steps = (int) ((x - p.lastX) / cursorStep);
            if (steps != 0) {
                p.lastX += steps * cursorStep;
                p.cursorMoved = true;
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                if (listener != null) listener.onCursorMove(steps);
            }
            return;
        }
        if (p.consumed) return;
        float dx = x - p.startX;
        if (Math.abs(dx) > swipeSlop) {
            handler.removeCallbacks(p);
            p.consumed = true;
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            if (listener != null) listener.onSpaceSwipe(dx > 0 ? 1 : -1);
            invalidate();
        }
    }

    /** ⌫ ni çapga surish: har {@code deleteStep} da bitta söz belgilanadi. */
    private void moveDelete(Press p, float x) {
        float dx = p.startX - x;
        if (!p.deleteSwipe) {
            if (dx < swipeSlop) return;
            p.deleteSwipe = true;
            p.consumed = true;
            handler.removeCallbacks(p);
            if (listener != null) listener.onKeyUp(p.key);   // takroriy öçirişni töxtatiş
        }
        int words = Math.max(0, (int) Math.floor((dx - swipeSlop) / deleteStep) + 1);
        if (words != p.delWords) {
            p.delWords = words;
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            if (listener != null) listener.onDeleteSwipe(words);
        }
    }

    private void cancelAllPresses() {
        for (int i = 0; i < presses.size(); i++) {
            Press p = presses.valueAt(i);
            handler.removeCallbacks(p);
            if (listener != null) listener.onKeyUp(p.key);
        }
        presses.clear();
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        cancelAllPresses();
        handler.removeCallbacksAndMessages(null);
    }
}
