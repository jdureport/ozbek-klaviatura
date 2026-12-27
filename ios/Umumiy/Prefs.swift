import Foundation

/// Klaviatura sozlamalari. Klaviaturaning özida saqlanadi — «Full Access» talab qilmaydi.
enum Prefs {
    private static let d = UserDefaults.standard

    private static func bool(_ k: String, _ def: Bool) -> Bool { d.object(forKey: k) as? Bool ?? def }

    static var disabledLangs: [String] {
        get { d.stringArray(forKey: "ochirilgan_tillar") ?? [] }
        set { d.set(newValue, forKey: "ochirilgan_tillar") }
    }
    static var enabledLangs: [String] {
        let l = Lang.all.filter { !disabledLangs.contains($0) }
        return l.isEmpty ? ["uz"] : l
    }
    static var currentLang: String {
        get { d.string(forKey: "joriy_til") ?? "uz" }
        set { d.set(newValue, forKey: "joriy_til") }
    }
    static var theme: String {
        get { d.string(forKey: "mavzu") ?? "auto" }
        set { d.set(newValue, forKey: "mavzu") }
    }
    static var numberRow: Bool { get { bool("raqamlar_qatori", true) } set { d.set(newValue, forKey: "raqamlar_qatori") } }
    static var wKey: Bool { get { bool("w_tugmasi", false) } set { d.set(newValue, forKey: "w_tugmasi") } }
    static var suggestions: Bool { get { bool("takliflar", true) } set { d.set(newValue, forKey: "takliflar") } }
    static var emojiSuggest: Bool { get { bool("emoji_taklif", true) } set { d.set(newValue, forKey: "emoji_taklif") } }
    static var glide: Bool { get { bool("chizib_yozish", true) } set { d.set(newValue, forKey: "chizib_yozish") } }
    static var keyPreview: Bool { get { bool("harf_korinishi", true) } set { d.set(newValue, forKey: "harf_korinishi") } }
    static var t9Predictive: Bool { get { bool("t9_lugat", true) } set { d.set(newValue, forKey: "t9_lugat") } }

    /// Balandlik: 0 — ixçam, 1 — oddiy, 2 — baland.
    static var height: Int { get { d.object(forKey: "balandlik") as? Int ?? 1 } set { d.set(newValue, forKey: "balandlik") } }
    static var heightScale: CGFloat { [0.88, 1, 1.12][max(0, min(2, height))] }

    /// Bir qöl rejimi: 0 — öçiq, 1 — çapda, 2 — öngda.
    static var oneHand: Int { get { d.integer(forKey: "bir_qol") } set { d.set(newValue, forKey: "bir_qol") } }

    static var recentEmoji: [String] {
        get { d.stringArray(forKey: "emoji_oxirgi") ?? [] }
        set { d.set(newValue, forKey: "emoji_oxirgi") }
    }
    static var pinned: [String] {
        get { d.stringArray(forKey: "mahkamlangan") ?? [] }
        set { d.set(newValue, forKey: "mahkamlangan") }
    }
}
