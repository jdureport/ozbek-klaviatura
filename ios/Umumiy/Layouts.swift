import CoreGraphics

/// Klaviaturadagi bitta tugma.
final class Key {
    enum Kind: Equatable {
        case char, shift, delete, toSymbols, toLetters, space, enter, globe, emojiKey
        case t9, t9mode, suggestion
        case more, hide, toolClip, toolConvert, toolOneHand, toolSettings
        case oneHandSwap, oneHandExit
        case clip, clipClear, emoji, emojiCat, emojiSearch
        case menu(Menu), option(String)
    }
    enum Menu: Int { case clip, convert, emoji, oneHand, numbers, langs, themes, settings }

    let kind: Kind
    /// Tugmada körinadigan va yoziladigan matn.
    let text: String
    /// Bosib turilganda yoziladigan belgi (T9 da — harflar).
    let alt: String?
    /// Nisbiy kenglik (1 = oddiy harf tugmasi).
    let width: CGFloat
    var rect = CGRect.zero
    var index = 0
    /// Raqamlar qatori tugmasi (pastroq qator).
    var small = false
    /// Tanlangan / yoqilgan katak.
    var on = false
    var rowScale: CGFloat = 1

    init(_ kind: Kind, _ text: String = "", alt: String? = nil, width: CGFloat = 1) {
        self.kind = kind
        self.text = text
        self.alt = alt
        self.width = width
    }
}

typealias Rows = [[Key]]

/// Barça tillar uçun tugmalar joylaşuvi (Layouts.java bilan bir xil).
enum Layouts {

    /// Özbekça (2026-yilgi lotin alifbosi): 28 harf + ʼ.
    static let uz = ["qertyuioöp", "asşdfgğhjkl", "zxçvbnmʼ"]
    /// Qoraqalpoqça (2016-yilgi lotin alifbosi): 32 harf; sh, ch — ikki harf bilan.
    static let kaa = ["qwertyuúiıop", "aásdfgǵhjkl", "zxcvbnńmó"]
    static let en = ["qwertyuiop", "asdfghjkl", "zxcvbnm'"]
    static let ru = ["йцукенгшщзх", "фывапролджэ", "ячсмитьбю"]

    /// T9 dagi raqam → harflar.
    static let t9Letters = ["", "ʼ", "abç", "def", "ghiğ", "jkl", "mnoö", "pqrsş", "tuv", "xyz"]

    private static func letterAlt(_ lang: String, _ c: Character) -> String? {
        switch (lang, c) {
        case ("uz", "ç"): return "c"
        case ("uz", "v"): return "w"
        case ("ru", "ь"): return "ъ"
        case ("ru", "е"): return "ё"
        default: return nil
        }
    }

    /// w tugmasini v dan keyin qöşiş.
    static func withW(_ rows: [String]) -> [String] {
        rows.contains { $0.contains("w") } ? rows : rows.map { $0.replacingOccurrences(of: "v", with: "vw") }
    }

    /// E-mail va sayt manzillari: ʼ kerak emas, örniga w.
    static func web(_ rows: [String]) -> [String] {
        let hasW = rows.contains { $0.contains("w") }
        return rows.map { $0.replacingOccurrences(of: "ʼ", with: hasW ? "" : "w") }
    }

    static func letters(_ lang: String, _ rows: [String], numberRow: Bool, web: Bool, globe: Bool) -> Rows {
        let w: CGFloat = lang == "en" ? 1.1 : 1
        let total = CGFloat(max(rows[0].count, rows[1].count)) * w
        var out: Rows = []
        if numberRow {
            out.append("1234567890".map {
                let k = Key(.char, String($0), width: total / 10)
                k.small = true
                return k
            })
        }
        // 1-harf qatori töliq kenglikni egallaydi — raqamlar qatori bilan ustma-ust tekis.
        let digits = Array("1234567890")
        out.append(rows[0].enumerated().map { i, c in
            let digit = !numberRow && i < 10 ? String(digits[i]) : nil
            return Key(.char, String(c), alt: letterAlt(lang, c) ?? digit, width: total / CGFloat(rows[0].count))
        })
        out.append(rows[1].map { Key(.char, String($0), alt: letterAlt(lang, $0), width: w) })
        let n = CGFloat(rows[2].count)
        var side = (total - n) / 2, lw: CGFloat = 1
        if side < 1 {
            side = 1
            lw = (total - 2) / n
        }
        out.append([Key(.shift, width: side)]
            + rows[2].map { Key(.char, String($0), alt: letterAlt(lang, $0), width: lw) }
            + [Key(.delete, width: side)])
        out.append(bottom(Key(.toSymbols, "123", width: 1.5), total, comma: web ? Key(.char, "@", alt: ",") : nil, globe: globe))
        return out
    }

    /// Pastki qator: 123  (🌐)  😊  ,  [ til ]  .  ?  ↵
    private static func bottom(_ layer: Key, _ total: CGFloat, comma: Key? = nil, globe: Bool) -> [Key] {
        var r = [layer]
        if globe { r.append(Key(.globe)) }
        r += [Key(.emojiKey), comma ?? Key(.char, ",", alt: "-"),
              Key(.space, " ", width: total - (globe ? 8 : 7)),
              Key(.char, ".", alt: "…"), Key(.char, "?", alt: "!"), Key(.enter, width: 1.5)]
        return r
    }

    static func symbols(_ abc: String, globe: Bool) -> Rows {
        func row(_ s: String, _ alts: String, _ w: CGFloat) -> [Key] {
            let a = Array(alts)
            return s.enumerated().map { i, c in Key(.char, String(c), alt: i < a.count ? String(a[i]) : nil, width: w) }
        }
        return [row("1234567890", "", 1.1),
                row("@#$%&-+()/", "~№€^|_=[]\\", 1.1),
                row("*\"':;!?«»", "`{}<>¡¿“”", 1) + [Key(.delete, width: 2)],
                bottom(Key(.toLetters, abc, width: 1.5), 11, globe: globe)]
    }

    static func numberPad(_ abc: String) -> Rows {
        func d(_ s: String) -> Key { Key(.char, s, width: 1.3) }
        return [[Key(.char, "+", alt: "±"), d("1"), d("2"), d("3"), Key(.delete, width: 1.2)],
                [Key(.char, "-", alt: "−"), d("4"), d("5"), d("6"), Key(.space, "␣", width: 1.2)],
                [Key(.char, "/", alt: ":"), d("7"), d("8"), d("9"), Key(.enter, width: 1.2)],
                [Key(.toLetters, abc), d(","), d("0"), d("."), Key(.char, "*", alt: "#", width: 1.2)]]
    }

    /// Özbekça T9: 12 tugma.
    static func uzT9(globe: Bool) -> Rows {
        func t(_ d: String, _ l: String) -> Key { Key(.t9, d, alt: l) }
        return [[t("1", "ʼ.,?!-"), t("2", "abç"), t("3", "def"), Key(.delete)],
                [t("4", "ghiğ"), t("5", "jkl"), t("6", "mnoö"), Key(.shift)],
                [t("7", "pqrsş"), t("8", "tuv"), t("9", "xyz"), Key(.enter)],
                globe
                    ? [Key(.toSymbols, "123", width: 0.7), Key(.globe, width: 0.6), Key(.emojiKey, width: 0.7),
                       Key(.space, "0"), Key(.t9mode, "T9")]
                    : [Key(.toSymbols, "123"), Key(.emojiKey), Key(.space, "0"), Key(.t9mode, "T9")]]
    }
}
