package uz.yangialifbo.klaviatura;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.PersistableBundle;
import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodSubtype;
import android.widget.Toast;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Klaviatura servisi: tugma bosişlarini matnga aylantiradi. */
public class KlaviaturaService extends InputMethodService implements KlaviaturaView.Listener {

    private static final long DOUBLE_TAP_MS = 400;
    private static final long REPEAT_START_MS = 400;
    private static final long REPEAT_MS = 50;
    private static final long MULTITAP_MS = 900;
    private static final String PUNCT = ".,?!-:;";
    private static final int SHOWN = 3;

    // ---- Luğatlar (barça oynalar uçun umumiy) ----
    private static final Map<String, Dictionary> DICTS = new HashMap<>();
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();

    /** Luğatsiz tillar (kod rejimi) uçun böş luğat. */
    private static final Dictionary NONE = new Dictionary("none", false);

    static synchronized Dictionary dictionary(Context context, String name) {
        if (name == null) return NONE;
        Dictionary d = DICTS.get(name);
        if (d == null) {
            d = new Dictionary(name, "uz".equals(name));
            DICTS.put(name, d);
            final Dictionary fd = d;
            final Context app = context.getApplicationContext();
            IO.execute(() -> fd.load(app));
        }
        return d;
    }

    static void clearLearned(Context context) {
        final Context app = context.getApplicationContext();
        for (String name : new String[]{"uz", "kaa", "en", "ru"}) {
            dictionary(app, name);
        }
        IO.execute(() -> {
            synchronized (KlaviaturaService.class) {
                for (Dictionary d : DICTS.values()) d.clearLearned(app);
            }
        });
    }

    /** Zaxira nusxa olişdan oldin: xotiradagi sözlarni diskka yoziş. */
    static void saveAllNow(Context context) {
        Context app = context.getApplicationContext();
        synchronized (KlaviaturaService.class) {
            for (Dictionary d : DICTS.values()) d.save(app);
        }
    }

    /** Zaxiradan tiklangandan keyin: luğatlar qaytadan öqiladi. */
    static void reloadAll() {
        synchronized (KlaviaturaService.class) {
            DICTS.clear();
        }
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    /** Bosib turilganda takrorlanadigan tugma (⌫, ←, →). */
    private Key repeatKey;
    private final Runnable repeatDelete = new Runnable() {
        @Override
        public void run() {
            if (repeatKey != null) repeatAction(repeatKey);
            handler.postDelayed(this, REPEAT_MS);
        }
    };

    private KlaviaturaView view;
    private final Map<String, Lang> langs = new HashMap<>();
    private Lang lang;
    private Dictionary dict;
    private boolean symbols;
    private int shift = KlaviaturaView.SHIFT_OFF;
    private long lastShiftTap;
    private long lastSpaceTap;

    // Joriy maydon
    private boolean suggestOn;      // takliflar körsatiladimi
    private boolean learnOn;        // sözlar eslab qolinadimi
    private boolean forceMultitap;  // parol maydonida T9 luğatsiz
    private boolean webField;       // e-mail yoki sayt manzili
    private String t9Prev = "";     // T9 da yozilayotgan sözdan oldingi söz
    /** Raqamli klaviatura: 0 — yöq, 1 — son/sana/kod, 2 — telefon. */
    private int pad;
    private boolean padOff;         // foydalanuvçi harflarga ötdi
    private int builtVersion = -1;  // ranglar va joylaşuv versiyasi

    // T9 holati
    private boolean t9Predictive = true;
    private final StringBuilder t9Seq = new StringBuilder();
    private List<String> t9Cands = new ArrayList<>();
    private String t9Raw = "";
    private boolean capFirst, capAll;
    private final StringBuilder mtWord = new StringBuilder();
    private char mtLastDigit;
    private int mtIndex;
    private long mtTime;
    private long lastPunctTime;
    private int punctIndex;
    private boolean punctActive;

    /** Takliflar qatoridagi sözlar (kiçik harfda). */
    private List<String> shownRaw = new ArrayList<>();

    // Söz çizib yoziş
    private boolean glidePref = true;
    private boolean glideActive;            // takliflar qatorida çizilgan sözning variantlari
    private List<String> glideAlts = new ArrayList<>();
    private String glideWord = "";          // matnga qöyilgan söz (böş joysiz)
    private int glideCase;                  // 0 — kiçik, 1 — Boş harf, 2 — KATTA

    // Yangi alifboga öğiriş va uni bekor qiliş
    private boolean undoActive;
    private String undoOldBefore = "", undoOldAfter = "", undoNewBefore = "", undoNewAfter = "";

    // Emoji qidiruvi
    private boolean emojiSearch;
    private final StringBuilder emojiQuery = new StringBuilder();

    // Qisqartmalar, emoji takliflari
    private Map<String, String> shortcuts = new HashMap<>();
    private boolean emojiSuggestOn = true;
    /** Taklif tanlanganda qöyilgan böş joy: keyin tinis belgisi yozilsa, böş joy olib taşlanadi. */
    private boolean autoSpace;

    // ⌫ ni surib öçiriş
    private int delCursor = -1;             // -1 — yöq, -2 — maydon belgilaşni qöllamaydi
    private String delBefore = "";
    private int delChars;

    // ---- Bufer (nusxalangan matnlar faqat xotirada, diskka yozilmaydi) ----
    private static final int CLIP_MAX = 20;
    private final java.util.LinkedList<String> clips = new java.util.LinkedList<>();
    private ClipboardManager clipboard;
    private boolean clipMode;
    /** ▦ paneli: barça imkoniyatlar nomi bilan. */
    private boolean menuMode;
    private List<String> clipItems = new ArrayList<>();
    private boolean emojiMode;
    private int emojiCat = 1;
    private final ClipboardManager.OnPrimaryClipChangedListener clipListener = this::captureClip;

    // ---- Hayot sikli ----

    @Override
    public void onCreate() {
        super.onCreate();
        clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard != null) clipboard.addPrimaryClipChangedListener(clipListener);
    }

    @Override
    public void onDestroy() {
        if (clipboard != null) clipboard.removePrimaryClipChangedListener(clipListener);
        super.onDestroy();
    }

    /** Joriy buferdagi matnni röyxatga qöşiş (parol kabi maxfiy belgilangan matnlardan taşqari). */
    private void captureClip() {
        if (clipboard == null) return;
        try {
            ClipData clip = clipboard.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return;
            ClipDescription desc = clip.getDescription();
            if (desc != null && Build.VERSION.SDK_INT >= 24) {
                PersistableBundle extras = desc.getExtras();
                if (extras != null && extras.getBoolean("android.content.extra.IS_SENSITIVE", false)) return;
            }
            CharSequence t = clip.getItemAt(0).coerceToText(this);
            if (t == null) return;
            String s = t.toString();
            if (s.trim().isEmpty()) return;
            clips.remove(s);
            clips.addFirst(s);
            while (clips.size() > CLIP_MAX) clips.removeLast();
        } catch (RuntimeException ignored) {
            // bufer öqib bölmasa — eʼtiborsiz
        }
    }

    private List<List<Key>> clipRows() {
        captureClip();
        List<String> pins = Prefs.pinned(this);
        clipItems = new ArrayList<>(pins);
        for (String c : clips) if (!pins.contains(c)) clipItems.add(c);
        List<List<Key>> rows = new ArrayList<>();
        int shown = Math.min(6, clipItems.size());
        if (shown == 0) {
            Key empty = new Key(Key.CLIP, "Bufer böş. Nusxalangan matnlar şu yerda çiqadi", null, 2f);
            empty.index = -1;
            List<Key> r = new ArrayList<>();
            r.add(empty);
            rows.add(r);
            rows.add(new ArrayList<>(java.util.Collections.singletonList(blankClip())));
            rows.add(new ArrayList<>(java.util.Collections.singletonList(blankClip())));
        } else {
            for (int r = 0; r < 3; r++) {
                List<Key> row = new ArrayList<>();
                for (int c = 0; c < 2; c++) {
                    int i = r * 2 + c;
                    if (i < shown) {
                        String item = clipItems.get(i);
                        Key k = new Key(Key.CLIP, item, pins.contains(item) ? "1" : null, 1f);
                        k.index = i;
                        row.add(k);
                    } else {
                        Key k = new Key(Key.CLIP, "", null, 1f);
                        k.index = -1;
                        row.add(k);
                    }
                }
                rows.add(row);
            }
        }
        List<Key> bottom = new ArrayList<>();
        bottom.add(Key.special(Key.TO_LETTERS, lang.t9 ? "T9" : lang.abc, 1f));
        bottom.add(Key.special(Key.CLIP_CLEAR, "Tozalaş", 1f));
        rows.add(bottom);
        return rows;
    }

    /** Emoji paneli: 4×8 emoji va pastda bölimlar. */
    private List<List<Key>> emojiRows() {
        List<String> list = Emoji.category(this, emojiCat);
        List<List<Key>> rows = new ArrayList<>();
        for (int r = 0; r < 4; r++) {
            List<Key> row = new ArrayList<>();
            for (int c = 0; c < 8; c++) {
                int i = r * 8 + c;
                row.add(new Key(Key.EMOJI, i < list.size() ? list.get(i) : "", null, 1.25f));
            }
            rows.add(row);
        }
        List<Key> bottom = new ArrayList<>();
        bottom.add(Key.special(Key.TO_LETTERS, lang.t9 ? "T9" : lang.abc, 1f));
        bottom.add(Key.special(Key.EMOJI_SEARCH, "🔍", 1f));
        for (int i = 0; i < Emoji.ICONS.length; i++) {
            Key k = new Key(Key.EMOJI_CAT, Emoji.ICONS[i], i == emojiCat ? "1" : null, 1f);
            k.index = i;
            bottom.add(k);
        }
        bottom.add(Key.special(Key.DELETE, "", 1f));
        rows.add(bottom);
        return rows;
    }

    private static Key blankClip() {
        Key k = new Key(Key.CLIP, "", null, 2f);
        k.index = -1;
        return k;
    }

    /** Tizimning ∨ va 🌐 belgilari yoruğ fonda qoramtir, qoronğida oq bölsin. */
    private void tintNavigationBar() {
        if (Build.VERSION.SDK_INT < 30 || getWindow() == null || getWindow().getWindow() == null) return;
        android.view.Window w = getWindow().getWindow();
        android.view.WindowInsetsController c = w.getDecorView().getWindowInsetsController();
        if (c == null) return;
        int light = android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        c.setSystemBarsAppearance(Theme.luminance(Theme.load(this).background) > 0.4 ? light : 0, light);
    }

    private void openSettings() {
        openScreen(SettingsActivity.class);
    }

    private void openScreen(Class<?> screen) {
        finishComposing();
        Intent i = new Intent(this, screen);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(i);
        requestHideSelf(0);
    }

    @Override
    public View onCreateInputView() {
        view = new KlaviaturaView(this);
        view.setListener(this);
        tintNavigationBar();
        builtVersion = Prefs.version(this);
        selectLang(Prefs.currentLang(this), false);
        return view;
    }

    @Override
    public boolean onEvaluateFullscreenMode() {
        return false;
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        tintNavigationBar();
        resetComposingState();
        int cls = info.inputType & InputType.TYPE_MASK_CLASS;
        int variation = info.inputType & InputType.TYPE_MASK_VARIATION;
        boolean password = isPassword(info);
        symbols = false;
        padOff = false;
        clipMode = false;
        menuMode = false;
        emojiMode = false;
        pad = cls == InputType.TYPE_CLASS_PHONE ? 2
                : (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_DATETIME) ? 1 : 0;
        forceMultitap = password;
        glidePref = Prefs.glide(this);
        emojiSuggestOn = Prefs.emojiSuggest(this);
        shortcuts = Prefs.shortcuts(this);
        glideActive = undoActive = emojiSearch = autoSpace = false;
        delCursor = -1;
        if (view != null) view.setOneHand(Prefs.oneHand(this));
        webField = cls == InputType.TYPE_CLASS_TEXT
                && (variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                || variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
                || variation == InputType.TYPE_TEXT_VARIATION_URI);
        updateSuggestFlags(info);
        t9Predictive = Prefs.t9Predictive(this);
        shift = KlaviaturaView.SHIFT_OFF;

        // Sozlamalarda ranglar yoki joylaşuv özgargan bölsa — qayta quramiz.
        int v = Prefs.version(this);
        if (v != builtVersion) {
            builtVersion = v;
            langs.clear();
            if (view != null) {
                view.applyTheme(Theme.load(this));
                tintNavigationBar();
                view.loadSizes();
            }
        }

        String current = Prefs.currentLang(this);
        if (!Prefs.enabledLangs(this).contains(current)) current = Prefs.enabledLangs(this).get(0);
        selectLang(current, false);
        if (view != null) view.setEnterLabel(enterLabel(info));
        updateAutoCaps();
        refreshSuggestions();
    }

    @Override
    public void onFinishInputView(boolean finishingInput) {
        super.onFinishInputView(finishingInput);
        handler.removeCallbacks(repeatDelete);
        finishComposing();
        saveDictionaries();
        Stats.flush(this);
    }

    @Override
    public void onUpdateSelection(int oldSelStart, int oldSelEnd, int newSelStart, int newSelEnd,
                                  int candidatesStart, int candidatesEnd) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd,
                candidatesStart, candidatesEnd);
        if (isComposing()) {
            // Foydalanuvçi kursorni boşqa joyga surdi — sözni tugatamiz.
            // (candidatesEnd < 0 — eski, keçikib kelgan xabar, uni eʼtiborsiz qoldiramiz.)
            if (candidatesEnd >= 0 && (newSelStart != candidatesEnd || newSelEnd != candidatesEnd)) {
                InputConnection ic = getCurrentInputConnection();
                if (ic != null) ic.finishComposingText();
                resetComposingState();
                updateAutoCaps();
                refreshSuggestions();
            }
            return;
        }
        updateAutoCaps();
        refreshSuggestions();
    }

    /**
     * Haqiqiy parol maydoni. Köp ilovalar takliflarni öçiriş uçun "körinadigan parol" turini
     * işlatadi — köp qatorli bölsa, bu parol emas.
     */
    private static boolean isPassword(EditorInfo info) {
        if (info == null) return false;
        int cls = info.inputType & InputType.TYPE_MASK_CLASS;
        int variation = info.inputType & InputType.TYPE_MASK_VARIATION;
        if (cls == InputType.TYPE_CLASS_NUMBER) {
            return variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD;
        }
        if (cls != InputType.TYPE_CLASS_TEXT) return false;
        if (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD
                || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD) return true;
        return variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                && (info.inputType & InputType.TYPE_TEXT_FLAG_MULTI_LINE) == 0;
    }

    /**
     * Takliflar qayerda çiqadi. Instagram, Telegram kabi ilovalar xabar maydonida ham
     * "taklifsiz" (NO_SUGGESTIONS) belgisini qöyadi — Gboard kabi, biz baribir taklif körsatamiz.
     * Faqat parol, raqam va "maxfiy" (inkognito) rejimda öçiq.
     */
    private void updateSuggestFlags(EditorInfo info) {
        boolean textClass = info != null
                && (info.inputType & InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT;
        boolean password = isPassword(info);
        suggestOn = Prefs.suggestions(this) && textClass && !password;
        boolean incognito = info != null
                && (info.imeOptions & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0;
        learnOn = suggestOn && !webField && !incognito;
    }

    // ---- Til ----

    private void selectLang(String id, boolean remember) {
        Lang l = langs.get(id);
        if (l == null) {
            l = Lang.create(this, id);
            langs.put(id, l);
        }
        lang = l;
        dict = dictionary(this, l.dict);
        if (remember) Prefs.setCurrentLang(this, l.id);
        applyLayer();
    }

    private boolean inPad() {
        return pad != 0 && !padOff;
    }

    private void nextLang(int dir) {
        finishComposing();
        List<String> enabled = Prefs.enabledLangs(this);
        if (enabled.size() <= 1) return;
        int i = enabled.indexOf(lang.id);
        if (i < 0) i = 0;
        String next = enabled.get(((i + dir) % enabled.size() + enabled.size()) % enabled.size());
        selectLang(next, true);
        updateSuggestFlags(getCurrentInputEditorInfo());
        updateAutoCaps();
        refreshSuggestions();
    }

    private boolean t9Layout() {
        return lang.t9 && !symbols && !inPad() && !clipMode && !emojiMode && !menuMode;
    }

    private boolean predictive() {
        return t9Predictive && !forceMultitap;
    }

    // ---- KlaviaturaView.Listener ----

    @Override
    public void onKeyDown(Key key) {
        if (key.type != Key.SUGGESTION) {
            if (key.type == Key.DELETE && glideActive && deleteGlidedWord()) {
                glideActive = false;
                return;
            }
            glideActive = false;
            if (undoActive) {
                undoActive = false;
                if (key.type != Key.TOOL_CONVERT) refreshSuggestions();
            }
        }
        if (key.type == Key.DELETE || key.type == Key.LEFT || key.type == Key.RIGHT) {
            repeatAction(key);
            repeatKey = key;
            handler.removeCallbacks(repeatDelete);
            handler.postDelayed(repeatDelete, REPEAT_START_MS);
        }
    }

    @Override
    public void onKeyUp(Key key) {
        if (key == repeatKey) {
            handler.removeCallbacks(repeatDelete);
            repeatKey = null;
        }
    }

    private void repeatAction(Key key) {
        if (key.type == Key.DELETE) {
            deleteOne();
        } else {
            finishComposing();
            sendDownUpKeyEvents(key.type == Key.LEFT ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT);
        }
    }

    @Override
    public void onKeyTap(Key key) {
        if (key.type != Key.T9) punctActive = false;
        boolean auto = autoSpace;
        autoSpace = false;
        if (emojiSearch && (key.type == Key.TO_SYMBOLS || key.type == Key.EMOJI_KEY
                || key.type == Key.ENTER)) {
            exitEmojiSearch(true);
            return;
        }
        if (emojiSearch && key.type == Key.SPACE) {
            if (emojiQuery.length() > 0) emojiQuery.append(' ');
            refreshSuggestions();
            return;
        }
        if (menuMode && key.type != Key.TOOL_MORE && key.type != Key.TO_LETTERS) {
            closeMenu();   // panel ustidan istalgan amal tanlansa — panel yopiladi
        }
        switch (key.type) {
            case Key.TOOL_MORE:
                finishComposing();
                if (menuMode) {
                    closeMenu();
                } else {
                    menuMode = true;
                    clipMode = false;
                    emojiMode = false;
                    applyLayer();
                    refreshSuggestions();
                }
                break;
            case Key.MENU:
                menuAction(key.index);
                break;
            case Key.CHAR:
                typeChar(key.text, auto);
                break;
            case Key.T9:
                t9Digit(key.text.charAt(0));
                break;
            case Key.SHIFT:
                tapShift();
                break;
            case Key.TO_SYMBOLS:
                finishComposing();
                symbols = true;
                applyLayer();
                refreshSuggestions();
                break;
            case Key.TO_LETTERS:
                symbols = false;
                if (!clipMode && !emojiMode && !menuMode) padOff = true;
                clipMode = false;
                menuMode = false;
                emojiMode = false;
                applyLayer();
                updateAutoCaps();
                refreshSuggestions();
                break;
            case Key.LANG:
                nextLang(1);
                break;
            case Key.EMOJI_KEY:
                finishComposing();
                emojiMode = true;
                emojiCat = Emoji.recent(this).isEmpty() ? 1 : 0;
                applyLayer();
                refreshSuggestions();
                break;
            case Key.EMOJI:
                if (!key.text.isEmpty()) {
                    commit(key.text);
                    Emoji.addRecent(this, key.text);
                }
                break;
            case Key.EMOJI_CAT:
                emojiCat = key.index;
                applyLayer();
                break;
            case Key.T9MODE:
                finishComposing();
                t9Predictive = !t9Predictive;
                Prefs.setT9Predictive(this, t9Predictive);
                applyLayer();
                refreshSuggestions();
                break;
            case Key.SPACE:
                handleSpace();
                break;
            case Key.ENTER:
                finishComposing();
                handleEnter();
                break;
            case Key.SUGGESTION:
                pickSuggestion(key.index);
                break;
            case Key.TOOL_CLIP:
                finishComposing();
                clipMode = true;
                applyLayer();
                break;
            case Key.TOOL_SETTINGS:
                openSettings();
                break;
            case Key.CLIP:
                if (key.index >= 0 && key.index < clipItems.size()) {
                    commit(clipItems.get(key.index));
                    clipMode = false;
                    applyLayer();
                    updateAutoCaps();
                    refreshSuggestions();
                }
                break;
            case Key.CLIP_CLEAR:
                clips.clear();
                applyLayer();
                break;
            case Key.TOOL_CONVERT:
                convertText();
                break;
            case Key.TOOL_MIC:
                voiceInput();
                break;
            case Key.TOOL_ONEHAND:
                setOneHand(view != null && view.oneHand() == 0 ? 2 : 0);
                break;
            case Key.ONEHAND_SWAP:
                if (view != null) setOneHand(view.oneHand() == 2 ? 1 : 2);
                break;
            case Key.ONEHAND_EXIT:
                setOneHand(0);
                break;
            case Key.EMOJI_SEARCH:
                emojiSearch = true;
                emojiMode = false;
                emojiQuery.setLength(0);
                setShift(KlaviaturaView.SHIFT_OFF);
                applyLayer();
                refreshSuggestions();
                break;
            default:
                // DELETE bosilgan zahoti bajariladi (onKeyDown).
                break;
        }
    }

    @Override
    public void onSpaceSwipe(int direction) {
        if (emojiSearch) return;
        nextLang(direction);
    }

    // ---- Kursor, ⌫ surish, söz çiziş ----

    @Override
    public void onCursorMove(int steps) {
        finishComposing();
        int code = steps > 0 ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT;
        for (int i = 0; i < Math.abs(steps); i++) sendDownUpKeyEvents(code);
    }

    @Override
    public void onDeleteSwipe(int words) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null || emojiSearch) return;
        if (delCursor == -1) {
            finishComposing();
            ExtractedText et = ic.getExtractedText(new ExtractedTextRequest(), 0);
            CharSequence b = ic.getTextBeforeCursor(3000, 0);
            delBefore = b == null ? "" : b.toString();
            delCursor = et != null && et.selectionStart == et.selectionEnd && et.selectionStart >= 0
                    ? et.startOffset + et.selectionEnd : -2;
        }
        delChars = charsForWords(delBefore, words);
        if (delCursor >= 0) ic.setSelection(delCursor - delChars, delCursor);
    }

    @Override
    public void onDeleteSwipeEnd() {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null && delChars > 0) {
            if (delCursor >= 0) ic.commitText("", 1);
            else ic.deleteSurroundingText(delChars, 0);
        }
        delCursor = -1;
        delChars = 0;
        updateAutoCaps();
        refreshSuggestions();
    }

    /** Matn oxiridan {@code words} ta söz (böş joylari bilan) uzunligi. */
    private static int charsForWords(String s, int words) {
        int i = s.length();
        for (int w = 0; w < words && i > 0; w++) {
            while (i > 0 && Character.isWhitespace(s.charAt(i - 1))) i--;
            if (i > 0 && !Character.isLetterOrDigit(s.charAt(i - 1))) {
                i--;   // tinis belgisi alohida "söz"
                continue;
            }
            while (i > 0 && Character.isLetterOrDigit(s.charAt(i - 1)) || (i > 0 && s.charAt(i - 1) == 'ʼ')) i--;
        }
        return s.length() - i;
    }

    private boolean glideAllowed() {
        return glidePref && suggestOn && !symbols && !inPad() && !clipMode && !emojiMode && !menuMode && !emojiSearch
                && lang != null && !lang.t9 && lang.dict != null;
    }

    @Override
    public void onGlide(float[] xs, float[] ys, int n) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null || view == null || !glideAllowed() || !dict.isReady()) return;
        CharSequence before = ic.getTextBeforeCursor(1, 0);
        boolean needSpace = before != null && before.length() > 0
                && !Character.isWhitespace(before.charAt(0)) && "([{«\"„".indexOf(before.charAt(0)) < 0;
        String prev;
        if (needSpace) {
            learnWordBeforeCursor();
            prev = lang.lower(wordBeforeCursor());
        } else {
            prev = prevWord(0);
        }
        List<String> cands = dict.glide(xs, ys, n, view.letterCenters(), view.letterKeyWidth(), prev, SHOWN);
        if (cands.isEmpty()) return;
        glideCase = shift == KlaviaturaView.SHIFT_LOCK ? 2 : (shift == KlaviaturaView.SHIFT_ONCE ? 1 : 0);
        String w = glideCased(cands.get(0));
        ic.commitText((needSpace ? " " : "") + w + " ", 1);
        if (learnOn) {
            dict.learn(cands.get(0));
            if (!prev.isEmpty()) dict.learnPair(prev, cands.get(0));
        }
        Stats.add(this, Stats.GLIDE);
        Stats.add(this, Stats.WORDS);
        glideAlts = cands;
        glideWord = w;
        glideActive = true;
        autoSpace = true;
        if (shift == KlaviaturaView.SHIFT_ONCE) setShift(KlaviaturaView.SHIFT_OFF);
        refreshSuggestions();
    }

    private String glideCased(String raw) {
        if (glideCase == 2) return lang.upper(raw);
        if (glideCase == 1) return lang.capitalize(raw);
        return raw;
    }

    /** Çizilgan söz darhol keyin ⌫ bosilsa — butun söz öçiriladi. */
    private boolean deleteGlidedWord() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return false;
        String expect = glideWord + " ";
        CharSequence b = ic.getTextBeforeCursor(expect.length(), 0);
        if (b == null || !b.toString().equals(expect)) return false;
        ic.deleteSurroundingText(expect.length(), 0);
        return true;
    }

    // ---- Yangi alifboga öğiriş ----

    private void convertText() {
        finishComposing();
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        CharSequence sel = ic.getSelectedText(0);
        boolean selection = sel != null && sel.length() > 0;
        String ob, oa;
        if (selection) {
            ob = sel.toString();
            oa = "";
        } else {
            CharSequence b = ic.getTextBeforeCursor(5000, 0);
            CharSequence a = ic.getTextAfterCursor(5000, 0);
            ob = b == null ? "" : b.toString();
            oa = a == null ? "" : a.toString();
        }
        String nb = Translit.toNew(ob), na = Translit.toNew(oa);
        if (nb.equals(ob) && na.equals(oa)) {
            Toast.makeText(this, ob.isEmpty() && oa.isEmpty() ? "Öğiriladigan matn yöq"
                    : "Matn allaqaçon yangi alifboda", Toast.LENGTH_SHORT).show();
            return;
        }
        ic.beginBatchEdit();
        if (selection) {
            ic.commitText(nb, 1);
        } else {
            ic.deleteSurroundingText(ob.length(), oa.length());
            ic.commitText(nb, 1);
            if (!na.isEmpty()) ic.commitText(na, 0);
        }
        ic.endBatchEdit();
        undoOldBefore = ob;
        undoOldAfter = oa;
        undoNewBefore = nb;
        undoNewAfter = na;
        undoActive = true;
        Stats.add(this, Stats.CONVERT);
        refreshSuggestions();
    }

    private void undoConvert() {
        undoActive = false;
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        CharSequence b = ic.getTextBeforeCursor(undoNewBefore.length(), 0);
        CharSequence a = ic.getTextAfterCursor(undoNewAfter.length(), 0);
        if (b == null || !b.toString().equals(undoNewBefore)
                || (undoNewAfter.length() > 0 && (a == null || !a.toString().equals(undoNewAfter)))) {
            refreshSuggestions();
            return;
        }
        ic.beginBatchEdit();
        ic.deleteSurroundingText(undoNewBefore.length(), undoNewAfter.length());
        ic.commitText(undoOldBefore, 1);
        if (!undoOldAfter.isEmpty()) ic.commitText(undoOldAfter, 0);
        ic.endBatchEdit();
        refreshSuggestions();
    }

    // ---- Ovozli yoziş, bir qöl rejimi, bufer ----

    /** Ovozli yoziş: telefondagi ovozli kiritiş klaviaturasiga ötiş (Google, Samsung). */
    private void voiceInput() {
        finishComposing();
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            for (InputMethodInfo imi : imm.getEnabledInputMethodList()) {
                for (InputMethodSubtype st : imm.getEnabledInputMethodSubtypeList(imi, true)) {
                    if ("voice".equals(st.getMode())) {
                        try {
                            if (Build.VERSION.SDK_INT >= 28) {
                                switchInputMethod(imi.getId(), st);
                            } else {
                                android.os.IBinder token = getWindow().getWindow().getAttributes().token;
                                //noinspection deprecation
                                imm.setInputMethodAndSubtype(token, imi.getId(), st);
                            }
                            return;
                        } catch (RuntimeException ignored) {
                            // keyingisini sinaymiz
                        }
                    }
                }
            }
        }
        Toast.makeText(this, "Ovozli yoziş topilmadi. Telefon sozlamalarida "
                + "«Google ovozli yoziş»ni yoqing.", Toast.LENGTH_LONG).show();
    }

    private void setOneHand(int side) {
        Prefs.setOneHand(this, side);
        if (view != null) view.setOneHand(side);
    }

    private void togglePin(String text) {
        List<String> pins = Prefs.pinned(this);
        boolean pinned = pins.remove(text);
        if (!pinned) {
            pins.add(0, text);
            while (pins.size() > 10) pins.remove(pins.size() - 1);
        }
        Prefs.setPinned(this, pins);
        Toast.makeText(this, pinned ? "Mahkamlaş olib taşlandi" : "Mahkamlandi 📌", Toast.LENGTH_SHORT).show();
        applyLayer();
    }

    // ---- Emoji qidiruvi ----

    private void exitEmojiSearch(boolean toPanel) {
        emojiSearch = false;
        emojiQuery.setLength(0);
        emojiMode = toPanel;
        applyLayer();
        if (!toPanel) updateAutoCaps();
        refreshSuggestions();
    }

    private void showEmojiSearch() {
        List<String> res = EmojiWords.search(emojiQuery.toString(), 7);
        List<String> list = new ArrayList<>();
        list.add("🔍 " + (emojiQuery.length() == 0 ? "Söz yozing…" : emojiQuery.toString()));
        list.addAll(res);
        shownRaw = list;
        if (view != null) view.setSuggestions(list, false);
    }

    @Override
    public boolean onKeyLongPress(Key key) {
        switch (key.type) {
            case Key.CHAR: {
                if (key.alt == null || emojiSearch) return false;
                // Katta harf yoqilgan bölsa — bosib turilganda çiqadigan harf ham katta (Ç → C).
                String alt = key.alt;
                if (!symbols && !inPad() && shift != KlaviaturaView.SHIFT_OFF) alt = lang.upper(alt);
                if (!lang.isWordChar(alt.charAt(0))) learnWordBeforeCursor();
                commit(alt);
                if (shift == KlaviaturaView.SHIFT_ONCE) setShift(KlaviaturaView.SHIFT_OFF);
                return true;
            }
            case Key.CLIP:
                if (key.index < 0 || key.index >= clipItems.size()) return false;
                togglePin(clipItems.get(key.index));
                return true;
            case Key.T9:
                finishComposing();
                commit(key.text);
                return true;
            case Key.TO_SYMBOLS:
                // 123 ni bosib turiş — raqamli klaviatura
                finishComposing();
                pad = 1;
                padOff = false;
                symbols = false;
                applyLayer();
                refreshSuggestions();
                return true;
            case Key.SPACE:
            case Key.EMOJI_KEY:
            case Key.LANG: {
                finishComposing();
                InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) imm.showInputMethodPicker();
                return true;
            }
            case Key.SHIFT:
                setShift(KlaviaturaView.SHIFT_LOCK);
                return true;
            default:
                return false;
        }
    }

    // ---- Oddiy klaviatura ----

    private void typeChar(String text, boolean auto) {
        if (emojiSearch) {
            if (text.length() == 1 && Character.isLetter(text.charAt(0))) emojiQuery.append(lang.lower(text));
            refreshSuggestions();
            return;
        }
        // Taklifdan keyin qöyilgan böş joy: "söz ." → "söz. "
        if (auto && text.length() == 1 && ".,?!:;".indexOf(text.charAt(0)) >= 0) {
            InputConnection ic = getCurrentInputConnection();
            CharSequence b = ic == null ? null : ic.getTextBeforeCursor(1, 0);
            if (b != null && b.length() == 1 && b.charAt(0) == ' ') {
                ic.beginBatchEdit();
                ic.deleteSurroundingText(1, 0);
                ic.commitText(text + " ", 1);
                ic.endBatchEdit();
                return;
            }
        }
        boolean letter = text.length() == 1 && lang.isWordChar(text.charAt(0)) && !symbols && !inPad();
        if (!letter) learnWordBeforeCursor();
        String t = text;
        if (!symbols && !inPad() && shift != KlaviaturaView.SHIFT_OFF) t = lang.upper(t);
        commit(t);
        if (shift == KlaviaturaView.SHIFT_ONCE) setShift(KlaviaturaView.SHIFT_OFF);
    }

    private void tapShift() {
        if (t9Layout() && isComposing()) {
            // T9 da yozilayotgan sözning şakli: kiçik → Boş harf → HAMMASI KATTA
            if (!capFirst && !capAll) capFirst = true;
            else if (capFirst && !capAll) capAll = true;
            else capFirst = capAll = false;
            showComposing();
            showSuggestionsFromRaw(predictive() ? t9Cands : shownRaw);
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (shift == KlaviaturaView.SHIFT_OFF) {
            setShift(KlaviaturaView.SHIFT_ONCE);
        } else if (shift == KlaviaturaView.SHIFT_ONCE) {
            setShift(now - lastShiftTap < DOUBLE_TAP_MS
                    ? KlaviaturaView.SHIFT_LOCK : KlaviaturaView.SHIFT_OFF);
        } else {
            setShift(KlaviaturaView.SHIFT_OFF);
        }
        lastShiftTap = now;
    }

    /** Kursor oldidagi tugallanmagan söz. */
    private String wordBeforeCursor() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return "";
        CharSequence before = ic.getTextBeforeCursor(48, 0);
        if (before == null) return "";
        int i = before.length();
        while (i > 0 && lang.isWordChar(before.charAt(i - 1))) i--;
        String w = before.subSequence(i, before.length()).toString();
        // söz boşi va oxiridagi tutuq belgisi sözga kirmaydi
        while (!w.isEmpty() && !Character.isLetter(w.charAt(0))) w = w.substring(1);
        return w;
    }

    private void learnWordBeforeCursor() {
        if (symbols || t9Layout()) return;
        String w = wordBeforeCursor();
        if (w.isEmpty()) return;
        Stats.add(this, Stats.WORDS);
        if (!learnOn) return;
        String lw = lang.lower(w);
        if (w.length() >= 2) dict.learn(lw);
        String prev = prevWord(w.length());
        if (!prev.isEmpty()) dict.learnPair(prev, lw);
    }

    /**
     * Kursordan oldingi matnda (oxirgi {@code skip} belgini taşlab) "söz + böş joy" bilan
     * tugaydigan sözni qaytaradi (kiçik harfda); bölmasa — böş satr.
     */
    private String prevWord(int skip) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return "";
        CharSequence before = ic.getTextBeforeCursor(64 + skip, 0);
        if (before == null || before.length() <= skip) return "";
        CharSequence s = before.subSequence(0, before.length() - skip);
        int end = s.length();
        if (end < 2 || s.charAt(end - 1) != ' ' || !lang.isWordChar(s.charAt(end - 2))) return "";
        int i = end - 1;
        while (i > 0 && lang.isWordChar(s.charAt(i - 1))) i--;
        String w = s.subSequence(i, end - 1).toString();
        while (!w.isEmpty() && !Character.isLetter(w.charAt(0))) w = w.substring(1);
        return lang.lower(w);
    }

    /** Keyingi söz takliflari (söz va böş joydan keyin). */
    private void showPredictions() {
        String prev = prevWord(0);
        if (prev.isEmpty()) {
            setShown(new ArrayList<>(), "");
            return;
        }
        // Oxirgi sözlar qayta taklif qilinmaydi ("seni kutyapman seni…" kabi aylanib qolmasin).
        List<String> list = dict.next(prev, SHOWN + 4);
        InputConnection ic = getCurrentInputConnection();
        CharSequence b = ic == null ? null : ic.getTextBeforeCursor(64, 0);
        if (b != null) {
            String[] w = lang.lower(b.toString()).trim().split("\\s+");
            for (int i = Math.max(0, w.length - 4); i < w.length && list.size() > 1; i++) list.remove(w[i]);
        }
        setShown(new ArrayList<>(list.subList(0, Math.min(SHOWN, list.size()))), "");
    }

    private void refreshSuggestions() {
        if (view == null) return;
        view.setStripVisible(true);
        if (emojiSearch) {
            showEmojiSearch();
            return;
        }
        if (undoActive) {
            shownRaw = new ArrayList<>(java.util.Collections.singletonList("↶"));
            view.setSuggestions(java.util.Collections.singletonList("↶ Bekor qiliş (eski yoziş)"), false);
            return;
        }
        if (glideActive) {
            shownRaw = new ArrayList<>(glideAlts);
            List<String> d = new ArrayList<>();
            for (String w : glideAlts) d.add(glideCased(w));
            view.setSuggestions(d);
            return;
        }
        if (!suggestOn || symbols || clipMode || emojiMode || menuMode || !dict.isReady()) {
            setShown(new ArrayList<>(), "");
            return;
        }
        if (t9Layout()) {
            if (!isComposing()) showPredictions();
            return;
        }
        String typed = wordBeforeCursor();
        if (typed.isEmpty()) {
            showPredictions();
            return;
        }
        String prev = prevWord(typed.length());
        String lt = lang.lower(typed);
        List<String> list = new ArrayList<>(dict.suggest(lt, prev, Lang.UZ.equals(lang.id), SHOWN));
        String phrase = shortcuts.get(lt);
        if (phrase != null) {
            list.remove(phrase);
            list.add(0, phrase);
        }
        String em = emojiSuggestOn ? EmojiWords.forWord(lt) : null;
        if (em != null) {
            while (list.size() >= SHOWN) list.remove(list.size() - 1);
            list.add(em);
        }
        while (list.size() > SHOWN) list.remove(list.size() - 1);
        setShown(list, typed);
    }

    private void setShown(List<String> raw, String typed) {
        shownRaw = raw;
        List<String> display = new ArrayList<>(raw.size());
        for (String w : raw) display.add(lang.matchCase(typed, w));
        if (view != null) view.setSuggestions(display);
    }

    private static boolean isEmoji(String s) {
        return !s.isEmpty() && !Character.isLetterOrDigit(s.codePointAt(0)) && s.indexOf(' ') < 0;
    }

    private void pickSuggestion(int index) {
        if (index >= shownRaw.size()) return;
        String raw = shownRaw.get(index);
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (emojiSearch) {
            if (index == 0) {
                exitEmojiSearch(true);
            } else {
                commit(raw);
                Emoji.addRecent(this, raw);
                Stats.add(this, Stats.EMOJI);
                exitEmojiSearch(false);
            }
            return;
        }
        if (undoActive) {
            undoConvert();
            return;
        }
        if (glideActive) {
            String expect = glideWord + " ";
            CharSequence b = ic.getTextBeforeCursor(expect.length(), 0);
            if (b != null && b.toString().equals(expect)) {
                String w = glideCased(raw);
                ic.beginBatchEdit();
                ic.deleteSurroundingText(expect.length(), 0);
                ic.commitText(w + " ", 1);
                ic.endBatchEdit();
                if (learnOn) dict.learn(raw);
                glideWord = w;
                autoSpace = true;
            }
            glideActive = false;
            refreshSuggestions();
            return;
        }
        if (!(t9Layout() && isComposing()) && isEmoji(raw)) {
            // Söz qoladi, yoniga emoji qöşiladi: "rahmat 🙏 "
            learnWordBeforeCursor();
            String typedNow = wordBeforeCursor();
            ic.commitText((typedNow.isEmpty() ? "" : " ") + raw + " ", 1);
            Emoji.addRecent(this, raw);
            Stats.add(this, Stats.EMOJI);
            autoSpace = true;
            return;
        }
        if (!(t9Layout() && isComposing()) && raw.equals(shortcuts.get(lang.lower(wordBeforeCursor())))) {
            String typed = wordBeforeCursor();
            ic.beginBatchEdit();
            if (!typed.isEmpty()) ic.deleteSurroundingText(typed.length(), 0);
            ic.commitText(raw + " ", 1);
            ic.endBatchEdit();
            Stats.add(this, Stats.SHORTCUT);
            autoSpace = true;
            if (shift == KlaviaturaView.SHIFT_ONCE) setShift(KlaviaturaView.SHIFT_OFF);
            return;
        }
        if (t9Layout() && isComposing()) {
            String w = applyCase(raw);
            String prev = prevWord(mtWord.length() > 0 ? mtWord.length() : t9Raw.length());
            ic.commitText(w + " ", 1);
            if (learnOn) {
                dict.learn(raw);
                if (!prev.isEmpty()) dict.learnPair(prev, raw);
            }
            resetComposingState();
            refreshSuggestions();
            return;
        }
        String typed = wordBeforeCursor();
        String prev = prevWord(typed.length());
        ic.beginBatchEdit();
        if (!typed.isEmpty()) ic.deleteSurroundingText(typed.length(), 0);
        ic.commitText(lang.matchCase(typed, raw) + " ", 1);
        ic.endBatchEdit();
        autoSpace = true;
        Stats.add(this, Stats.PICKS);
        Stats.add(this, Stats.WORDS);
        String lt = lang.lower(typed);
        if (!lt.isEmpty() && !raw.startsWith(lt)) Stats.typo(this, lt, raw);
        if (learnOn) {
            dict.learn(raw);
            if (!prev.isEmpty()) dict.learnPair(prev, raw);
        }
        if (shift == KlaviaturaView.SHIFT_ONCE) setShift(KlaviaturaView.SHIFT_OFF);
    }

    // ---- T9 ----

    private boolean isComposing() {
        return t9Seq.length() > 0 || mtWord.length() > 0;
    }

    private void resetComposingState() {
        t9Seq.setLength(0);
        t9Cands = new ArrayList<>();
        t9Raw = "";
        mtWord.setLength(0);
        mtLastDigit = 0;
        capFirst = capAll = false;
    }

    /** Yozilayotgan sözni matnga qöyib, holatni tozalaş. */
    private void finishComposing() {
        if (!isComposing()) return;
        InputConnection ic = getCurrentInputConnection();
        String raw = mtWord.length() > 0 ? mtWord.toString() : t9Raw;
        if (ic != null) ic.commitText(applyCase(raw), 1);
        learnComposed(raw);
        resetComposingState();
    }

    private void learnComposed(String raw) {
        if (!learnOn || raw.length() < 2) return;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (!Character.isLetter(c) && c != 'ʼ') return;
        }
        // T9 da faqat luğatdan tanlangan yoki harfma-harf yozilgan sözlar eslab qolinadi.
        if (mtWord.length() > 0 || t9Cands.contains(raw)) dict.learn(raw);
    }

    private String applyCase(String raw) {
        if (capAll) return lang.upper(raw);
        if (capFirst) return lang.capitalize(raw);
        return raw;
    }

    private void captureCaps() {
        capFirst = shift != KlaviaturaView.SHIFT_OFF;
        capAll = shift == KlaviaturaView.SHIFT_LOCK;
        if (shift == KlaviaturaView.SHIFT_ONCE) setShift(KlaviaturaView.SHIFT_OFF);
    }

    private void t9Digit(char d) {
        if (predictive()) {
            if (d == '1' && (t9Seq.length() == 0 || dict.t9(t9Seq + "1", 1).isEmpty())) {
                finishComposing();
                punctTap();
                return;
            }
            punctActive = false;
            if (t9Seq.length() == 0) {
                captureCaps();
                t9Prev = prevWord(0);
            }
            t9Seq.append(d);
            refreshT9();
        } else {
            multitap(d);
        }
    }

    private void refreshT9() {
        String seq = t9Seq.toString();
        t9Cands = dict.isReady() ? dict.t9(seq, 8, t9Prev) : new ArrayList<>();
        if (!t9Cands.isEmpty()) {
            t9Raw = t9Cands.get(0);
        } else {
            // Luğatda yöq — har tugmaning birinçi harfi bilan
            StringBuilder b = new StringBuilder(t9Raw.length() > seq.length()
                    ? t9Raw.substring(0, seq.length()) : t9Raw);
            for (int i = b.length(); i < seq.length(); i++) b.append(firstLetter(seq.charAt(i)));
            t9Raw = b.toString();
        }
        showComposing();
        showSuggestionsFromRaw(t9Cands);
    }

    private void showSuggestionsFromRaw(List<String> raw) {
        if (!suggestOn) return;
        List<String> top = new ArrayList<>(raw.subList(0, Math.min(SHOWN, raw.size())));
        shownRaw = top;
        List<String> display = new ArrayList<>();
        for (String w : top) display.add(applyCase(w));
        if (view != null) view.setSuggestions(display);
    }

    private void showComposing() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        String raw = mtWord.length() > 0 ? mtWord.toString() : t9Raw;
        ic.setComposingText(applyCase(raw), 1);
    }

    private static char firstLetter(char digit) {
        String letters = digit == '1' ? "ʼ" : Layouts.T9_LETTERS[digit - '0'];
        return letters.charAt(0);
    }

    private String multitapLetters(char d) {
        return d == '1' ? "ʼ.,?!-" : Layouts.T9_LETTERS[d - '0'];
    }

    private void multitap(char d) {
        String letters = multitapLetters(d);
        long now = SystemClock.uptimeMillis();
        if (d == mtLastDigit && now - mtTime < MULTITAP_MS && mtWord.length() > 0) {
            mtIndex = (mtIndex + 1) % letters.length();
            mtWord.setCharAt(mtWord.length() - 1, letters.charAt(mtIndex));
        } else {
            if (mtWord.length() == 0) {
                captureCaps();
                t9Prev = prevWord(0);
            }
            mtIndex = 0;
            mtWord.append(letters.charAt(0));
        }
        mtLastDigit = d;
        mtTime = now;
        showComposing();
        if (suggestOn && dict.isReady()) {
            showSuggestionsFromRaw(dict.complete(mtWord.toString(), SHOWN));
        }
    }

    /** "1" tugmasi: tinis belgisi; tez-tez bosilsa — keyingi belgiga almaşadi. */
    private void punctTap() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        long now = SystemClock.uptimeMillis();
        if (punctActive && now - lastPunctTime < MULTITAP_MS) {
            ic.deleteSurroundingText(1, 0);
            punctIndex = (punctIndex + 1) % PUNCT.length();
        } else {
            punctIndex = 0;
        }
        ic.commitText(String.valueOf(PUNCT.charAt(punctIndex)), 1);
        lastPunctTime = now;
        punctActive = true;
    }

    // ---- Umumiy amallar ----

    private void closeMenu() {
        menuMode = false;
        applyLayer();
        refreshSuggestions();
    }

    private void menuAction(int index) {
        switch (index) {
            case Key.MENU_CLIP:
                clipMode = true;
                applyLayer();
                refreshSuggestions();
                break;
            case Key.MENU_CONVERT:
                convertText();
                break;
            case Key.MENU_EMOJI:
                emojiMode = true;
                emojiCat = Emoji.recent(this).isEmpty() ? 1 : 0;
                applyLayer();
                refreshSuggestions();
                break;
            case Key.MENU_ONEHAND:
                setOneHand(view != null && view.oneHand() == 0 ? 2 : 0);
                break;
            case Key.MENU_NUMBERS:
                pad = 1;
                padOff = false;
                symbols = false;
                applyLayer();
                refreshSuggestions();
                break;
            case Key.MENU_SHORTCUTS:
                openScreen(ShortcutsActivity.class);
                break;
            case Key.MENU_LAYOUT:
                openScreen(LayoutEditorActivity.class);
                break;
            case Key.MENU_SETTINGS:
                openSettings();
                break;
            default:
                break;
        }
    }

    private List<List<Key>> menuRows() {
        String[] names = {"Bufer", "Alifboga öğiriş", "Emoji", "Bir qöl",
                "Raqamlar", "Qisqartmalar", "Harf joylari", "Sozlamalar"};
        // Panel balandligi harflar qatlami bilan bir xil bölsin
        float tile = Prefs.numberRow(this) ? 1.9f : 1.5f;
        List<List<Key>> rows = new ArrayList<>();
        for (int r = 0; r < 2; r++) {
            List<Key> row = new ArrayList<>();
            for (int i = r * 4; i < r * 4 + 4; i++) {
                Key k = new Key(Key.MENU, names[i], null, 1f);
                k.index = i;
                k.rowScale = tile;
                row.add(k);
            }
            rows.add(row);
        }
        List<Key> bottom = new ArrayList<>();
        bottom.add(Key.special(Key.TO_LETTERS, "Klaviaturaga qaytiş", 4f));
        rows.add(bottom);
        return rows;
    }

    private void applyLayer() {
        if (view == null || lang == null) return;
        view.setMenuOpen(menuMode);
        if (menuMode) {
            view.setRows(menuRows(), true, lang);
        } else if (emojiMode) {
            view.setRows(emojiRows(), true, lang);
        } else if (clipMode) {
            view.setRows(clipRows(), true, lang);
        } else if (emojiSearch) {
            Lang l = lang.t9 ? langFor(Lang.UZ) : lang;
            view.setRows(l.letters, false, l);
        } else if (inPad()) {
            view.setRows(pad == 2 ? lang.phonePad : lang.numberPad, true, lang);
        } else {
            List<List<Key>> letters = webField && lang.lettersWeb != null ? lang.lettersWeb : lang.letters;
            view.setRows(symbols ? lang.symbols : letters, symbols, lang);
        }
        view.setShiftState(shift);
        view.setSpaceLabel(Prefs.enabledLangs(this).size() > 1 ? "◂  " + lang.label + "  ▸" : lang.label);
        view.setModeLabel(predictive() ? "T9" : "abc");
        view.setGlideEnabled(glideAllowed());
    }

    private Lang langFor(String id) {
        Lang l = langs.get(id);
        if (l == null) {
            l = Lang.create(this, id);
            langs.put(id, l);
        }
        return l;
    }

    private void setShift(int s) {
        shift = s;
        if (view != null) view.setShiftState(s);
    }

    private void updateAutoCaps() {
        if (symbols || shift == KlaviaturaView.SHIFT_LOCK || isComposing()) return;
        if (inPad()) return;
        EditorInfo ei = getCurrentInputEditorInfo();
        InputConnection ic = getCurrentInputConnection();
        if (ei == null || ic == null || ei.inputType == InputType.TYPE_NULL) return;
        int caps = ic.getCursorCapsMode(ei.inputType);
        setShift(caps != 0 ? KlaviaturaView.SHIFT_ONCE : KlaviaturaView.SHIFT_OFF);
    }

    private void commit(String text) {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) ic.commitText(text, 1);
    }

    private void deleteOne() {
        punctActive = false;
        if (emojiSearch) {
            if (emojiQuery.length() > 0) emojiQuery.setLength(emojiQuery.length() - 1);
            refreshSuggestions();
            return;
        }
        if (t9Layout() && isComposing()) {
            if (mtWord.length() > 0) {
                mtWord.setLength(mtWord.length() - 1);
                mtLastDigit = 0;
                if (mtWord.length() == 0) {
                    clearComposingText();
                } else {
                    showComposing();
                    if (suggestOn && dict.isReady()) {
                        showSuggestionsFromRaw(dict.complete(mtWord.toString(), SHOWN));
                    }
                }
            } else {
                t9Seq.setLength(t9Seq.length() - 1);
                if (t9Seq.length() == 0) clearComposingText();
                else refreshT9();
            }
            return;
        }
        sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
    }

    private void clearComposingText() {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            ic.setComposingText("", 1);
            ic.finishComposingText();
        }
        resetComposingState();
        updateAutoCaps();
        if (view != null) view.setSuggestions(new ArrayList<>());
        shownRaw = new ArrayList<>();
    }

    /** Böş joy; ikki marta bosilsa — nuqta qöyiladi. */
    private void handleSpace() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (t9Layout() && isComposing()) {
            String raw = mtWord.length() > 0 ? mtWord.toString() : t9Raw;
            String prev = prevWord(raw.length());
            ic.commitText(applyCase(raw) + " ", 1);
            learnComposed(raw);
            if (learnOn && !prev.isEmpty() && raw.length() >= 1) dict.learnPair(prev, raw);
            resetComposingState();
            lastSpaceTap = SystemClock.uptimeMillis();
            return;
        }
        learnWordBeforeCursor();
        long now = SystemClock.uptimeMillis();
        boolean done = false;
        if (!symbols && !inPad() && now - lastSpaceTap < 700) {
            CharSequence before = ic.getTextBeforeCursor(2, 0);
            if (before != null && before.length() == 2 && before.charAt(1) == ' '
                    && Character.isLetterOrDigit(before.charAt(0))) {
                ic.beginBatchEdit();
                ic.deleteSurroundingText(1, 0);
                ic.commitText(". ", 1);
                ic.endBatchEdit();
                done = true;
                lastSpaceTap = 0;
            }
        }
        if (!done) {
            ic.commitText(" ", 1);
            lastSpaceTap = now;
        }
    }

    private void handleEnter() {
        learnWordBeforeCursor();
        EditorInfo ei = getCurrentInputEditorInfo();
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        int action = ei == null ? EditorInfo.IME_ACTION_NONE : ei.imeOptions & EditorInfo.IME_MASK_ACTION;
        boolean noAction = ei == null || (ei.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0;
        if (!noAction && action != EditorInfo.IME_ACTION_NONE
                && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(action);
        } else {
            sendKeyChar('\n');
        }
    }

    private void saveDictionaries() {
        final Context app = getApplicationContext();
        IO.execute(() -> {
            List<Dictionary> list;
            synchronized (KlaviaturaService.class) {
                list = new ArrayList<>(DICTS.values());
            }
            for (Dictionary d : list) d.save(app);
        });
    }

    /** Enter tugmasidagi yozuv; null bölsa — ↵ ikonkasi. */
    private static String enterLabel(EditorInfo ei) {
        if (ei == null || (ei.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) return null;
        switch (ei.imeOptions & EditorInfo.IME_MASK_ACTION) {
            case EditorInfo.IME_ACTION_GO:
                return "Ötiş";
            case EditorInfo.IME_ACTION_SEARCH:
                return "Qidir";
            case EditorInfo.IME_ACTION_SEND:
                return "Yubor";
            case EditorInfo.IME_ACTION_NEXT:
                return "Keyingi";
            case EditorInfo.IME_ACTION_DONE:
                return "Tayyor";
            default:
                return null;
        }
    }
}
