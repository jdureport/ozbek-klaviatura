package uz.yangialifbo.klaviatura;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Örganilgan sözlar, söz juftliklari, qisqartmalar va mahkamlangan bufer yozuvlarining
 * zaxira nusxasi — oddiy matn fayli. Fayl faqat foydalanuvçi tanlagan joyga yoziladi.
 */
final class Backup {

    private Backup() {}

    private static final String HEADER = "# Özbek klaviatura zaxirasi v1";
    private static final String SECTION = "=== ";

    static String build(Context c) throws IOException {
        StringBuilder b = new StringBuilder(HEADER).append('\n');
        File[] files = c.getFilesDir().listFiles();
        if (files != null) {
            for (File f : files) {
                if (!validName(f.getName())) continue;
                b.append(SECTION).append(f.getName()).append('\n');
                String text = read(new FileInputStream(f));
                b.append(text);
                if (!text.isEmpty() && !text.endsWith("\n")) b.append('\n');
            }
        }
        b.append(SECTION).append("qisqartmalar\n").append(Prefs.shortcutsRaw(c));
        if (b.charAt(b.length() - 1) != '\n') b.append('\n');
        b.append(SECTION).append("mahkamlangan\n");
        for (String p : Prefs.pinned(c)) {
            b.append(p.replace("\\", "\\\\").replace("\n", "\\n")).append('\n');
        }
        return b.toString();
    }

    /** @return tiklangan bölimlar soni; fayl bizniki bölmasa — -1. */
    static int restore(Context c, String text) throws IOException {
        if (!text.startsWith(HEADER)) return -1;
        String[] lines = text.split("\n", -1);
        String section = null;
        StringBuilder body = new StringBuilder();
        int count = 0;
        for (int i = 1; i <= lines.length; i++) {
            String line = i < lines.length ? lines[i] : null;
            if (line == null || line.startsWith(SECTION)) {
                if (section != null && apply(c, section, body.toString())) count++;
                if (line == null) break;
                section = line.substring(SECTION.length()).trim();
                body.setLength(0);
            } else if (section != null) {
                body.append(line).append('\n');
            }
        }
        return count;
    }

    private static boolean apply(Context c, String section, String body) throws IOException {
        if ("qisqartmalar".equals(section)) {
            Prefs.setShortcutsRaw(c, body.trim().isEmpty() ? "" : body.trim() + "\n");
            return true;
        }
        if ("mahkamlangan".equals(section)) {
            List<String> pins = new ArrayList<>();
            for (String l : body.split("\n")) {
                if (l.isEmpty()) continue;
                pins.add(l.replace("\\n", "\n").replace("\\\\", "\\"));
            }
            Prefs.setPinned(c, pins);
            return true;
        }
        if (!validName(section)) return false;
        try (OutputStream out = new FileOutputStream(new File(c.getFilesDir(), section))) {
            out.write(body.getBytes(StandardCharsets.UTF_8));
        }
        return true;
    }

    /** Faqat bizning fayllar: user_uz.txt, juft_en.txt va h.k. */
    private static boolean validName(String n) {
        return n.matches("(user|juft)_[a-z_]{2,8}\\.txt");
    }

    static String read(InputStream in) throws IOException {
        try (InputStream is = in) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        }
    }
}
