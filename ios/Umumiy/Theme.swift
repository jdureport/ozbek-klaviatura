import UIKit

extension UIColor {
    /// 0xRRGGBB
    convenience init(_ rgb: UInt32, _ a: CGFloat = 1) {
        self.init(red: CGFloat(rgb >> 16 & 255) / 255, green: CGFloat(rgb >> 8 & 255) / 255,
                  blue: CGFloat(rgb & 255) / 255, alpha: a)
    }
}

/// Klaviatura ranglari (Theme.java bilan bir xil).
struct Theme {
    static let presets: [(id: String, name: String)] = [
        ("auto", "Avtomatik"), ("yorug", "Yoruğ"), ("qorongi", "Qoronği"), ("firuza", "Firuza"), ("tun", "Tun"),
        ("anor", "Anor"), ("osmon", "Osmon"), ("lola", "Lola"), ("qum", "Qum")]

    private static let colors: [String: (UInt32, UInt32, UInt32, UInt32)] = [
        "yorug": (0xDFE8FD, 0xFFFFFF, 0x0E1A4A, 0x1F5CF0),
        "qorongi": (0x0C1230, 0x34427C, 0xEEF2FF, 0x1F5CF0),
        "firuza": (0xEDEFF2, 0xFFFFFF, 0x1A1C20, 0x0E7C86),
        "firuza_tun": (0x141518, 0x2B2D31, 0xECEDEF, 0x23A3AE),
        "tun": (0x000000, 0x1C1C1E, 0xFFFFFF, 0x23A3AE),
        "anor": (0xF6E9EA, 0xFFFFFF, 0x2A1215, 0xB3263E),
        "osmon": (0xE3ECF7, 0xFFFFFF, 0x13233A, 0x1F6FEB),
        "lola": (0xF8E8F0, 0xFFFFFF, 0x2E1424, 0xD63384),
        "qum": (0xEFE6D8, 0xFFFBF4, 0x2B2117, 0xB7791F)]

    let glass: Bool, light: Bool
    let bg: [UIColor], key: [UIColor], special: [UIColor], accent: [UIColor]
    let glow: UIColor, stroke: UIColor, specialStroke: UIColor, shadow: UIColor
    let text, hint, icon, accentText, layerKey, pill, pressed, onAccent, accentFlat: UIColor

    init(_ id: String, night: Bool) {
        var id = id
        if id == "auto" || (Self.colors[id] == nil) { id = night ? "qorongi" : "yorug" }
        if id == "firuza", night { id = "firuza_tun" }
        let v = Self.colors[id]!
        glass = id == "yorug" || id == "qorongi"
        light = Self.lum(v.0) > 0.4
        let l = light
        text = UIColor(v.2)
        accentFlat = UIColor(v.3)
        onAccent = Self.lum(v.3) > 0.55 ? UIColor(0x111214) : .white
        pressed = UIColor(v.2, 0.13)
        if glass {
            bg = l ? [UIColor(0xEDF2FF), UIColor(0xD3DFFC)] : [UIColor(0x121A40), UIColor(0x080C22)]
            glow = l ? UIColor(0xA8C3FF, 0.75) : UIColor(0x1C2A68, 0.75)
            key = l ? [.white, UIColor(0xF5F8FF)] : [UIColor(0x37457F), UIColor(0x2D3A70)]
            special = l ? [UIColor(0xF3F7FF), UIColor(0xD9E4FD)] : [UIColor(0x232E61), UIColor(0x1D2752)]
            stroke = l ? .white : UIColor(0xA0B6FA, 0.2)
            specialStroke = l ? UIColor(0xFFFFFF, 0.9) : UIColor(0xA0B6FA, 0.14)
            accent = [UIColor(0x2A72F0), UIColor(0x1F5CF0), UIColor(0x3A3BE0)]
            accentText = l ? UIColor(0x1D4ED8) : UIColor(0xA8C4FF)
            layerKey = l ? UIColor(0xCFDCFF) : UIColor(0x2B3F8F)
            icon = l ? UIColor(0x33406D) : UIColor(0xC6D0F2)
            shadow = l ? UIColor(0x3A5CBE, 0.26) : UIColor(0, 0.45)
            hint = l ? UIColor(0x4A5783) : UIColor(0xA9B5E0)
        } else {
            let sp = Self.mix(v.0, v.2, l ? 0.09 : 0.08)
            bg = [UIColor(v.0)]
            glow = .clear
            stroke = .clear
            specialStroke = .clear
            key = [UIColor(v.1)]
            special = [UIColor(sp)]
            accent = [UIColor(v.3)]
            accentText = UIColor(v.3)
            layerKey = UIColor(Self.mix(sp, v.3, 0.16))
            shadow = .clear
            hint = UIColor(Self.mix(v.2, v.1, 0.4))
            icon = hint
        }
        pill = accentText.withAlphaComponent(l ? 0.11 : 0.17)
    }

    private static func rgb(_ c: UInt32) -> [Double] {
        [Double(c >> 16 & 255), Double(c >> 8 & 255), Double(c & 255)]
    }

    private static func lum(_ c: UInt32) -> Double {
        let v = rgb(c)
        let sum: Double = 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2]
        return sum / 255
    }

    private static func mix(_ a: UInt32, _ b: UInt32, _ t: Double) -> UInt32 {
        var out: UInt32 = 0
        for (x, y) in zip(rgb(a), rgb(b)) {
            let v: Double = x * (1 - t) + y * t
            out = out << 8 | UInt32(v.rounded())
        }
        return out
    }
}

/// Onest şrifti (OFL): bitta özgaruvçan fayldan kerakli qalinliklar.
enum Fonts {
    private static let base: CTFontDescriptor? = {
        guard let u = Bundle.main.url(forResource: "onest", withExtension: "ttf"),
              let a = CTFontManagerCreateFontDescriptorsFromURL(u as CFURL) as? [CTFontDescriptor] else { return nil }
        return a.first
    }()
    private static var cache: [String: UIFont] = [:]

    static func onest(_ size: CGFloat, _ weight: Int = 500) -> UIFont {
        let k = "\(weight)-\(size)"
        if let f = cache[k] { return f }
        let f: UIFont
        if let b = base {
            let axis = 0x7767_6874   // 'wght'
            let attrs = [kCTFontVariationAttribute: [axis: weight]] as CFDictionary
            f = CTFontCreateWithFontDescriptor(CTFontDescriptorCreateCopyWithAttributes(b, attrs), size, nil) as UIFont
        } else {
            f = .systemFont(ofSize: size, weight: weight >= 700 ? .bold : .medium)
        }
        cache[k] = f
        return f
    }
}
