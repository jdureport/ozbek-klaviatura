package uz.yangialifbo.klaviatura;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Ilova ekranlari uçun kiçik dizayn tizimi: kartoçkalar, qatorlar, switchlar, segmentlar. */
final class Ui {

    final Activity a;
    final float d;
    final boolean night;
    /** Ikonka va asosiy tugma gradientlari. */
    static final int[] ICON = {0xFF4B9BFF, 0xFF1F5CF0, 0xFF3A32D8};
    private static final int[] PRIMARY = {0xFF2A72F0, 0xFF1F5CF0, 0xFF3A3BE0};
    /** bg — panel ostidagi rang; card — kartoçkaning örtaça rangi; field — matn maydoni foni. */
    final int bg, card, text, muted, accent, onAccent, divider, tonal, field;

    Ui(Activity activity) {
        a = activity;
        d = activity.getResources().getDisplayMetrics().density;
        night = (activity.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        bg = night ? 0xFF080C22 : 0xFFD3DFFC;
        card = night ? 0xFF1C2654 : 0xFFF6F9FF;
        text = night ? 0xFFEEF2FF : 0xFF0E1A4A;
        muted = night ? 0xFFA9B5E0 : 0xFF4A5783;
        accent = night ? 0xFFA8C4FF : 0xFF1D4ED8;
        onAccent = 0xFFFFFFFF;
        divider = night ? 0x298CA4F0 : 0x29627ECD;
        tonal = night ? 0x2B628CFF : 0x1F2F6BFF;
        field = night ? 0x33101840 : 0x142F6BFF;
    }

    int px(float dp) {
        return Math.round(dp * d);
    }

    // ---- Ekran ----

    /** Butun ekran: fon, tizim panellari uçun çetdan joy, aylantiriladigan ustun. */
    LinearLayout screen() {
        ScrollView scroll = new ScrollView(a);
        scroll.setBackground(new Backdrop());
        scroll.setClipToPadding(false);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(px(18), px(12), px(18), px(32));
        scroll.addView(col);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets i = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                top = i.top;
                bottom = i.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            // Android 15+ da ekran tizim panellari ostigaça çiziladi — faqat şunda joy qoldiramiz.
            if (Build.VERSION.SDK_INT >= 35) v.setPadding(0, top, 0, bottom);
            return insets;
        });
        a.setContentView(scroll);
        // Tizim panellari ranglari — setContentView dan keyin (DecorView yaratilgandan söng).
        Window w = a.getWindow();
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(bg);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(night ? 0 : light, light);
            }
        } else if (!night) {
            w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }
        return col;
    }

    /** Ekran foni: havorang gradient va öng yuqoridagi doira. */
    private final class Backdrop extends android.graphics.drawable.Drawable {
        private final android.graphics.Paint paint =
                new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private android.graphics.Shader ground, orb;

        @Override
        protected void onBoundsChange(android.graphics.Rect b) {
            android.graphics.Shader.TileMode clamp = android.graphics.Shader.TileMode.CLAMP;
            ground = new android.graphics.LinearGradient(b.width() * 0.3f, 0, b.width() * 0.7f, b.height(),
                    night ? new int[]{0xFF121A40, 0xFF0C1230, 0xFF080C22}
                            : new int[]{0xFFEDF2FF, 0xFFDFE8FD, 0xFFD3DFFC},
                    new float[]{0, 0.55f, 1}, clamp);
            orb = new android.graphics.LinearGradient(0, 0, 0, px(230),
                    night ? 0xFF25367F : 0xFFA9C4FF, night ? 0xFF141D4C : 0xFFDBE6FF, clamp);
        }

        @Override
        public void draw(android.graphics.Canvas canvas) {
            paint.setShader(ground);
            canvas.drawRect(getBounds(), paint);
            paint.setShader(orb);
            canvas.drawCircle(getBounds().width() - px(60), px(40), px(190), paint);
        }

        @Override
        public void setAlpha(int alpha) {}

        @Override
        public void setColorFilter(android.graphics.ColorFilter f) {}

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.OPAQUE;
        }
    }

    // ---- Matn ----

    TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(bold ? Fonts.bold(a) : Fonts.regular(a));
        t.setLineSpacing(px(2), 1f);
        return t;
    }

    View title(String s, Runnable back) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, px(8), 0, px(18));
        if (back != null) {
            TextView arrow = text("←", 24, text, false);
            arrow.setGravity(Gravity.CENTER);
            arrow.setBackground(ripple(0x00000000, px(22)));
            arrow.setOnClickListener(v -> back.run());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(44), px(44));
            lp.rightMargin = px(6);
            row.addView(arrow, lp);
        }
        TextView t = text(s, 28, text, true);
        row.addView(t);
        return row;
    }

    TextView section(String s) {
        TextView t = text(s, 16, text, true);
        t.setPadding(px(6), px(22), 0, px(8));
        return t;
    }

    // ---- Kartoçka va qatorlar ----

    LinearLayout card() {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable();
        g.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
        g.setColors(night ? new int[]{0x6B3E4E92, 0x5C263168} : new int[]{0xD9FFFFFF, 0x99F0F5FF});
        g.setStroke(Math.max(1, px(1)), night ? 0x3D8CA4F0 : 0xE6FFFFFF);
        g.setCornerRadius(px(22));
        c.setBackground(g);
        c.setClipToOutline(true);
        c.setPadding(0, px(4), 0, px(4));
        return c;
    }

    View divider() {
        View v = new View(a);
        v.setBackgroundColor(divider);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, px(1)));
        lp.leftMargin = px(18);
        lp.rightMargin = px(18);
        v.setLayoutParams(lp);
        return v;
    }

    /** Sarlavha, izoh va öng tomondagi element bilan qator. */
    LinearLayout row(String title, String subtitle, View right, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(px(60));
        row.setPadding(px(18), px(12), px(14), px(12));
        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(title, 16, text, false));
        if (subtitle != null) {
            TextView s = text(subtitle, 13.5f, muted, false);
            s.setPadding(0, px(2), 0, 0);
            texts.addView(s);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (right != null) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = px(12);
            row.addView(right, lp);
        }
        if (click != null) {
            row.setBackground(ripple(0x00000000, 0));
            row.setOnClickListener(click);
        }
        return row;
    }

    TextView chevron() {
        return text("›", 24, muted, false);
    }

    TextView value(String s) {
        return text(s, 15, muted, false);
    }

    Switch toggle(boolean checked, Consumer<Boolean> onChange) {
        Switch s = new Switch(a);
        s.setChecked(checked);
        int[][] states = {{android.R.attr.state_checked}, {}};
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(0xFFFFFFFF);
        dot.setSize(px(22), px(22));
        s.setThumbDrawable(new android.graphics.drawable.InsetDrawable(dot, px(3)));
        android.graphics.drawable.StateListDrawable track = new android.graphics.drawable.StateListDrawable();
        GradientDrawable on = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, PRIMARY);
        GradientDrawable off = new GradientDrawable();
        off.setColor(night ? 0x806E82BE : 0x996E82BE);
        for (GradientDrawable g : new GradientDrawable[]{on, off}) {
            g.setCornerRadius(px(14));
            g.setSize(px(50), px(28));
        }
        track.addState(states[0], on);
        track.addState(states[1], off);
        s.setTrackDrawable(track);
        s.setSwitchMinWidth(px(50));
        s.setOnCheckedChangeListener((b, v) -> onChange.accept(v));
        return s;
    }

    /** Switch'li qator: butun qatorni bosganda ham özgaradi. */
    LinearLayout switchRow(String title, String subtitle, boolean checked, Consumer<Boolean> onChange) {
        Switch s = toggle(checked, onChange);
        return row(title, subtitle, s, v -> s.toggle());
    }

    /** Segmentli tanlov (masalan: Ixçam | Oddiy | Baland). */
    LinearLayout segmented(String[] labels, int selected, IntConsumer onPick) {
        LinearLayout box = new LinearLayout(a);
        GradientDrawable g = new GradientDrawable();
        g.setColor(tonal);
        g.setCornerRadius(px(15));
        box.setBackground(g);
        box.setPadding(px(4), px(4), px(4), px(4));
        TextView[] items = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView t = text(labels[i], 14.5f, text, true);
            t.setGravity(Gravity.CENTER);
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setPadding(px(6), px(9), px(6), px(9));
            items[i] = t;
            t.setOnClickListener(v -> {
                styleSegments(items, idx);
                onPick.accept(idx);
            });
            box.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        styleSegments(items, selected);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(px(18), px(2), px(18), px(12));
        box.setLayoutParams(lp);
        return box;
    }

    private void styleSegments(TextView[] items, int selected) {
        for (int i = 0; i < items.length; i++) {
            boolean on = i == selected;
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(px(12));
            if (on) {
                g.setOrientation(GradientDrawable.Orientation.TL_BR);
                g.setColors(PRIMARY);
            }
            items[i].setBackground(g);
            items[i].setTextColor(on ? onAccent : muted);
        }
    }

    /** Asosiy (töldirilgan) tugma. */
    TextView primary(String label, View.OnClickListener click) {
        TextView b = text(label, 16, onAccent, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(px(22), px(14), px(22), px(14));
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, PRIMARY);
        g.setCornerRadius(px(17));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), g, null));
        b.setOnClickListener(click);
        return b;
    }

    /** Ikkilamçi (yumşoq rangli) tugma. */
    TextView tonalButton(String label, View.OnClickListener click) {
        TextView b = text(label, 15, accent, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(px(18), px(12), px(18), px(12));
        b.setBackground(ripple(tonal, px(15)));
        b.setOnClickListener(click);
        return b;
    }

    /** Rang doiraçasi. */
    View swatch(int color, int sizeDp) {
        View v = new View(a);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        g.setStroke(px(1), night ? 0x668CA4F0 : 0x66627ECD);
        v.setBackground(g);
        v.setLayoutParams(new LinearLayout.LayoutParams(px(sizeDp), px(sizeDp)));
        return v;
    }

    RippleDrawable ripple(int color, float radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(radius);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(0xFFFFFFFF);
        mask.setCornerRadius(radius);
        return new RippleDrawable(ColorStateList.valueOf(night ? 0x33FFFFFF : 0x1F000000), shape, mask);
    }

    LinearLayout.LayoutParams matchWrap(int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = px(topDp);
        return lp;
    }
}
