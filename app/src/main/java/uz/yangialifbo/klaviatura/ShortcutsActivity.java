package uz.yangialifbo.klaviatura;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.LinkedHashMap;
import java.util.Map;

/** Qisqartmalar: "asa" yozilsa, takliflarda "Assalomu alaykum!" çiqadi. */
public class ShortcutsActivity extends Activity {

    private Ui ui;
    private LinearLayout list;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ui = new Ui(this);
        LinearLayout col = ui.screen();
        col.addView(ui.title("Qisqartmalar", this::finish));
        TextView hint = ui.text("Qisqartmani yozsangiz, takliflar qatorida töliq matn çiqadi — "
                + "bosing va u matnga qöyiladi.", 15, ui.muted, false);
        hint.setPadding(ui.px(4), 0, ui.px(4), ui.px(14));
        col.addView(hint);
        list = ui.card();
        col.addView(list);
        col.addView(ui.primary("Qisqartma qöşiş", v -> edit(null, null)), ui.matchWrap(16));
        load();
    }

    private void load() {
        list.removeAllViews();
        Map<String, String> m = Prefs.shortcuts(this);
        if (m.isEmpty()) {
            TextView t = ui.text("Hozirça qisqartma yöq", 15, ui.muted, false);
            t.setPadding(ui.px(18), ui.px(16), ui.px(18), ui.px(16));
            list.addView(t);
            return;
        }
        boolean first = true;
        for (Map.Entry<String, String> e : m.entrySet()) {
            if (!first) list.addView(ui.divider());
            first = false;
            String k = e.getKey(), v = e.getValue();
            list.addView(ui.row(k, v, ui.chevron(), x -> edit(k, v)));
        }
    }

    private void edit(String oldKey, String oldValue) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.px(20), ui.px(8), ui.px(20), 0);
        EditText key = new EditText(this);
        key.setHint("Qisqartma, masalan: asa");
        key.setSingleLine(true);
        key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        if (oldKey != null) key.setText(oldKey);
        EditText value = new EditText(this);
        value.setHint("Töliq matn, masalan: Assalomu alaykum!");
        if (oldValue != null) value.setText(oldValue);
        box.addView(key);
        box.addView(value);
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(oldKey == null ? "Yangi qisqartma" : "Qisqartmani tahrirlaş")
                .setView(box)
                .setPositiveButton("Saqlaş", (d, w) -> {
                    String k = key.getText().toString().trim().toLowerCase(java.util.Locale.ROOT).replace(" ", "");
                    String v = value.getText().toString().trim();
                    if (k.isEmpty() || v.isEmpty()) {
                        Toast.makeText(this, "Ikkala maydonni ham töldiring", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    LinkedHashMap<String, String> m = Prefs.shortcuts(this);
                    if (oldKey != null) m.remove(oldKey);
                    m.put(k, v);
                    Prefs.setShortcuts(this, m);
                    load();
                })
                .setNegativeButton("Bekor qiliş", null);
        if (oldKey != null) {
            b.setNeutralButton("Öçiriş", (d, w) -> {
                LinkedHashMap<String, String> m = Prefs.shortcuts(this);
                m.remove(oldKey);
                Prefs.setShortcuts(this, m);
                load();
            });
        }
        b.show();
    }
}
