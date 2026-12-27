import Foundation

/// Klaviatura tili: joylaşuv, luğat va harflarning katta-kiçikligi.
struct Lang {
    static let all = ["uz", "uz_t9", "kaa", "en", "ru"]

    let id: String
    /// Böş joy tugmasidagi nom.
    let label: String
    /// Belgilardan harflarga qaytiş tugmasi.
    let abc: String
    /// Luğat fayli (dict/...).
    let dict: String

    var t9: Bool { id == "uz_t9" }
    private var kaa: Bool { id == "kaa" }

    init(_ id: String) {
        switch id {
        case "uz_t9": (self.id, label, abc, dict) = (id, "Özbek T9", "T9", "uz")
        case "kaa": (self.id, label, abc, dict) = (id, "Qaraqalpaqsha", "ABD", "kaa")
        case "en": (self.id, label, abc, dict) = (id, "English", "ABC", "en")
        case "ru": (self.id, label, abc, dict) = (id, "Русский", "АБВ", "ru")
        default: (self.id, label, abc, dict) = ("uz", "Özbek", "ABD", "uz")
        }
    }

    static func settingsName(_ id: String) -> String {
        switch id {
        case "uz_t9": return "Özbekça T9"
        case "kaa": return "Qoraqalpoqça"
        case "en": return "Inglizça"
        case "ru": return "Rusça"
        default: return "Özbekça"
        }
    }

    func letters(web: Bool, globe: Bool) -> Rows {
        if t9 { return Layouts.uzT9(globe: globe) }
        var rows: [String]
        switch id {
        case "kaa": rows = Layouts.kaa
        case "en": rows = Layouts.en
        case "ru": rows = Layouts.ru
        default:
            rows = Prefs.wKey ? Layouts.withW(Layouts.uz) : Layouts.uz
            if web { rows = Layouts.web(rows) }
        }
        return Layouts.letters(id, rows, numberRow: Prefs.numberRow, web: web, globe: globe)
    }

    // Qoraqalpoq alifbosida: i ↔ I, ı ↔ Í.

    func upper(_ s: String) -> String {
        kaa ? s.map { $0 == "ı" ? "Í" : $0.uppercased() }.joined() : s.uppercased()
    }

    func lower(_ s: String) -> String {
        kaa ? s.map { $0 == "Í" ? "ı" : $0.lowercased() }.joined() : s.lowercased()
    }

    func capitalize(_ s: String) -> String { upper(String(s.prefix(1))) + s.dropFirst() }

    /// Yozilgan söz şakliga moslaş: "Sal" → "Salom", "SAL" → "SALOM".
    func matchCase(_ typed: String, _ word: String) -> String {
        if typed.isEmpty { return word }
        if typed.count > 1, typed == upper(typed), typed != lower(typed) { return upper(word) }
        let f = String(typed.prefix(1))
        return f != lower(f) ? capitalize(word) : word
    }

    func isWordChar(_ c: Character) -> Bool {
        if c == "ʼ" { return dict == "uz" }
        if c == "'" { return id == "en" }
        return c.isLetter
    }
}
