import Foundation

/// Kirill va 1995-yilgi lotin yozuvini 2026-yilgi yangi alifboga öğiriş (Translit.java bilan bir xil).
/// "Тошкент шаҳри" → "Toşkent şahri", "O'zbekiston" → "Özbekiston", "ma'lum" → "maʼlum".
enum Translit {

    private static let apos = Set<Character>("'’‘`ʻʼ´")
    private static let cyrVowels = Set<Character>("аеёиоуэюяў")
    private static let simple: [Character: String] = ["а": "a", "б": "b", "в": "v", "г": "g", "д": "d", "ё": "yo", "ж": "j", "з": "z", "и": "i", "й": "y", "к": "k", "л": "l", "м": "m", "н": "n", "о": "o", "п": "p", "р": "r", "с": "s", "т": "t", "у": "u", "ф": "f", "х": "x", "ч": "ç", "ш": "ş", "щ": "şç", "ъ": "ʼ", "ы": "i", "ь": "", "э": "e", "ю": "yu", "я": "ya", "ў": "ö", "қ": "q", "ғ": "ğ", "ҳ": "h"]

    static func toNew(_ src: String) -> String {
        let s = Array(src.precomposedStringWithCanonicalMapping)
        var b = ""
        var i = 0
        while i < s.count {
            let ch = s[i]
            let next: Character? = i + 1 < s.count ? s[i + 1] : nil
            let prev: Character? = i > 0 ? s[i - 1] : nil
            let lo = Character(ch.lowercased().first.map(String.init) ?? String(ch))
            if let lat = cyrillic(lo, prev) {
                b += cased(lat, ch.isUppercase, next, prev)
            } else if lo == "o" || lo == "g", let n = next, apos.contains(n) {
                let r = lo == "o" ? "ö" : "ğ"
                b += ch.isUppercase ? r.uppercased() : r
                i += 1
            } else if lo == "s" || lo == "c", next == "h" || next == "H" {
                let r = lo == "s" ? "ş" : "ç"
                b += ch.isUppercase ? r.uppercased() : r
                i += 1
            } else if apos.contains(ch), prev?.isLetter == true, next?.isLetter == true {
                b += "ʼ"
            } else {
                b.append(ch)
            }
            i += 1
        }
        return b
    }

    private static func isVowel(_ c: Character?) -> Bool {
        guard let c = c else { return false }
        return cyrVowels.contains(Character(c.lowercased()))
    }

    private static func cyrillic(_ c: Character, _ prev: Character?) -> String? {
        switch c {
        case "е":
            // söz boşida, unli va ъ/ь dan keyin — "ye"
            guard let p = prev, p.isLetter else { return "ye" }
            return isVowel(p) || "ъьЪЬ".contains(p) ? "ye" : "e"
        case "ц": return isVowel(prev) ? "ts" : "s"
        default: return simple[c]
        }
    }

    private static func cased(_ lat: String, _ upper: Bool, _ next: Character?, _ prev: Character?) -> String {
        if !upper || lat.isEmpty { return lat }
        if lat.count == 1 { return lat.uppercased() }
        let nextLetter = next?.isLetter == true
        let allCaps = (nextLetter && next!.isUppercase)
            || (!nextLetter && prev?.isLetter == true && prev!.isUppercase)
        return allCaps ? lat.uppercased() : lat.prefix(1).uppercased() + lat.dropFirst()
    }
}
