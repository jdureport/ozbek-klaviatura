import UIKit

enum Shift { case off, once, lock }

protocol KeyboardViewDelegate: AnyObject {
    func keyDown(_ k: Key)
    func keyUp(_ k: Key)
    func keyTap(_ k: Key)
    func keyLongPress(_ k: Key) -> Bool
    func spaceSwipe(_ dir: Int)
    func moveCursor(_ steps: Int)
    func deleteSwipe(_ words: Int)
    func deleteSwipeEnd()
    func glided(_ path: [CGPoint])
}

/// Klaviatura körinişi: hamma tugma bitta maydonga çiziladi, bosişlar koordinata böyiça topiladi.
final class KeyboardView: UIView, UIInputViewAudioFeedback {

    var enableInputClicksWhenVisible: Bool { true }
    weak var delegate: KeyboardViewDelegate?

    var theme = Theme("auto", night: false) { didSet { setNeedsDisplay() } }
    private(set) var rows: Rows = []
    private(set) var lang = Lang("uz")
    private var plain = false          // belgilar va panellar: katta harf qöllanmaydi
    var shift: Shift = .off { didSet { if shift != oldValue { setNeedsDisplay() } } }
    var enterLabel: String? { didSet { setNeedsDisplay() } }
    var spaceLabel = "" { didSet { setNeedsDisplay() } }
    var modeLabel = "T9" { didSet { setNeedsDisplay() } }
    var menuOpen = false { didSet { setNeedsDisplay() } }
    var glideEnabled = false
    var previewOn = true
    var oneHand = 0 { didSet { if oneHand != oldValue { relayout() } } }
    /// Tugma yuzasiga qöyiladigan tizim tugmasi (🌐) uning örnini bilişi uçun.
    var onLayout: (() -> Void)?

    private(set) var suggestions: [String] = []
    private var edges = true           // çetlarda ▦ va ∨ turadimi

    private let moreKey = Key(.more), hideKey = Key(.hide)
    private let toolKeys = [Key(.toolClip), Key(.toolConvert), Key(.toolOneHand), Key(.toolSettings)]
    private let sideKeys = [Key(.oneHandSwap), Key(.oneHandExit)]
    private var suggestionKeys: [Key] = []

    static let strip: CGFloat = 44
    private let topPad: CGFloat = 4, bottomPad: CGFloat = 4, gapH: CGFloat = 5, gapV: CGFloat = 8
    private let radius: CGFloat = 10
    private var rowH: CGFloat = 52
    private var stretch: CGFloat = 1
    private var letterRows: CGFloat = 4.8

    // MARK: Bosiş holati

    private final class Press {
        var key: Key
        let start: CGPoint
        var lastX: CGFloat
        var done = false, cursor = false, moved = false, deleting = false, glide = false
        var delWords = 0
        var path: [CGPoint]
        var timer: Timer?
        init(_ k: Key, _ p: CGPoint) { key = k; start = p; lastX = p.x; path = [p] }
    }
    private var presses: [UITouch: Press] = [:]
    private var pressOrder: [UITouch] = []

    override init(frame: CGRect) {
        super.init(frame: frame)
        isMultipleTouchEnabled = true
        contentMode = .redraw
        isOpaque = false
        backgroundColor = .clear
    }

    required init?(coder: NSCoder) { fatalError() }

    // MARK: Holat

    func setRowHeight(_ h: CGFloat) {
        rowH = h
        relayout()
    }

    func setRows(_ r: Rows, plain: Bool, lang: Lang) {
        cancelAll()
        rows = r
        self.plain = plain
        self.lang = lang
        // Belgilar va panellar harflar qatlami bilan bir balandlikda — klaviatura sakramaydi.
        let sum = r.reduce(0) { $0 + factor($1) }
        if !plain { letterRows = sum }
        stretch = plain && sum > 0 ? letterRows / sum : 1
        relayout()
    }

    func setSuggestions(_ s: [String], edges: Bool = true) {
        suggestions = Array(s.prefix(8))
        self.edges = edges
        relayout()
    }

    var totalHeight: CGFloat { Self.strip + topPad + rowH * letterRows + bottomPad }

    private func factor(_ row: [Key]) -> CGFloat {
        guard let k = row.first else { return 1 }
        return k.small ? 0.8 : k.rowScale
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        relayout()
    }

    private func relayout() {
        let w = bounds.width
        guard w > 0 else { return }
        let s = Self.strip, left = edges ? s * 1.05 : 0
        moreKey.rect = CGRect(x: 0, y: 0, width: left, height: s)
        hideKey.rect = CGRect(x: w - left, y: 0, width: left, height: s)
        let slots = !edges && suggestions.count == 1 ? 1 : max(3, suggestions.count), slot = (w - 2 * left) / CGFloat(slots)
        suggestionKeys = suggestions.enumerated().map { i, t in
            let k = suggestionKeys.indices.contains(i) && suggestionKeys[i].text == t ? suggestionKeys[i] : Key(.suggestion, t)
            k.index = i
            k.rect = CGRect(x: left + CGFloat(i) * slot, y: 0, width: slot, height: s)
            return k
        }
        let tool = (w - 2 * left) / CGFloat(toolKeys.count)
        for (i, k) in toolKeys.enumerated() {
            k.rect = CGRect(x: left + CGFloat(i) * tool, y: 0, width: tool, height: s)
        }
        // Bir qöl rejimi: klaviatura 80% kenglikda, yon tomonda ikki tugma
        let kw = oneHand == 0 ? w : w * 0.8
        let kx = oneHand == 2 ? w - kw : 0
        let top = s + topPad
        if oneHand != 0 {
            let sx = oneHand == 2 ? 0 : kw, h = rowH * letterRows / 2
            sideKeys[0].rect = CGRect(x: sx, y: top, width: w - kw, height: h)
            sideKeys[1].rect = CGRect(x: sx, y: top + h, width: w - kw, height: h)
        }
        let pad: CGFloat = 3
        let units = rows.map { $0.reduce(0) { $0 + $1.width } }
        let unit = (kw - 2 * pad) / max(1, units.max() ?? 1)
        var y = top
        for (i, row) in rows.enumerated() {
            let h = rowH * factor(row) * stretch
            var x = kx + pad + ((units.max() ?? 0) - units[i]) * unit / 2
            for k in row {
                k.rect = CGRect(x: x, y: y, width: k.width * unit, height: h)
                x += k.width * unit
            }
            y += h
        }
        onLayout?()
        setNeedsDisplay()
    }

    func rect(of kind: Key.Kind) -> CGRect? { rows.joined().first { $0.kind == kind }?.rect }

    /// Harf tugmalari markazlari (söz çiziş uçun).
    var letterCenters: [UInt16: CGPoint] {
        var m: [UInt16: CGPoint] = [:]
        for k in rows.joined() where k.kind == .char && !k.small {
            if let c = k.text.first, c.isLetter || c == "ʼ", k.text.utf16.count == 1 {
                m[k.text.utf16.first!] = CGPoint(x: k.rect.midX, y: k.rect.midY)
            }
        }
        return m
    }

    var letterKeyWidth: CGFloat { rows.joined().first { $0.kind == .char && !$0.small }?.rect.width ?? 0 }

    func key(at p: CGPoint) -> Key? {
        if p.y < Self.strip {
            if edges, p.x < moreKey.rect.maxX { return moreKey }
            if edges, p.x >= hideKey.rect.minX { return hideKey }
            return (suggestions.isEmpty ? toolKeys : suggestionKeys).first { p.x >= $0.rect.minX && p.x < $0.rect.maxX }
        }
        if oneHand != 0, p.x >= sideKeys[0].rect.minX, p.x < sideKeys[0].rect.maxX {
            return p.y < sideKeys[1].rect.minY ? sideKeys[0] : sideKeys[1]
        }
        guard let row = rows.first(where: { !$0.isEmpty && p.y < $0[0].rect.maxY }) ?? rows.last else { return nil }
        func dist(_ k: Key) -> CGFloat { p.x < k.rect.minX ? k.rect.minX - p.x : max(0, p.x - k.rect.maxX) }
        return row.min { dist($0) < dist($1) }
    }

    // MARK: Çiziş

    override func draw(_ rect: CGRect) {
        guard let c = UIGraphicsGetCurrentContext() else { return }
        drawBackground(c)
        if theme.glass, let g = CGGradient(colorsSpace: nil, colors: [theme.glow.cgColor, theme.glow.withAlphaComponent(0).cgColor] as CFArray, locations: nil) {
            // Öng yuqori burçakdagi yumşoq yoğdu
            c.saveGState()
            c.translateBy(x: bounds.width, y: 0)
            c.scaleBy(x: bounds.width * 0.67, y: bounds.height * 0.7)
            c.drawRadialGradient(g, startCenter: .zero, startRadius: 0, endCenter: .zero, endRadius: 1, options: [])
            c.restoreGState()
        }
        fadeBottom(c)
        drawStrip(c)
        for k in rows.joined() { drawKey(c, k) }
        if oneHand != 0 {
            for (i, k) in sideKeys.enumerated() {
                if isPressed(k) { rounded(k.rect.insetBy(dx: gapH, dy: gapV), radius, theme.pressed) }
                icon(i == 1 ? .expand : oneHand == 2 ? .left : .right, k.rect, theme.hint)
            }
        }
        drawPreview(c)
        for p in presses.values where p.glide && p.path.count > 1 {
            let b = UIBezierPath()
            let pts = p.path.suffix(60)
            b.move(to: pts.first!)
            pts.dropFirst().forEach { b.addLine(to: $0) }
            b.lineWidth = 5
            b.lineCapStyle = .round
            b.lineJoinStyle = .round
            theme.accentFlat.withAlphaComponent(0.7).setStroke()
            b.stroke()
        }
    }

    private func drawBackground(_ c: CGContext) {
        // iOS 26 dan boşlab tizim klaviaturasining yuqori burçaklari yumaloq
        var r: CGFloat = 0
        if #available(iOS 26, *) { r = 26 }
        let p = UIBezierPath(roundedRect: bounds, byRoundingCorners: [.topLeft, .topRight], cornerRadii: CGSize(width: r, height: r))
        p.addClip()
        fill(c, p, bounds, theme.bg)
    }

    /// Fon pastga qarab tizimning özi çizadigan 🌐 qatoriga silliq ötadi.
    private func fadeBottom(_ c: CGContext) {
        guard let g = CGGradient(colorsSpace: nil, colors: [UIColor.clear.cgColor, UIColor.black.cgColor] as CFArray, locations: nil) else { return }
        c.saveGState()
        c.setBlendMode(.destinationOut)
        c.drawLinearGradient(g, start: CGPoint(x: 0, y: bounds.height - 70), end: CGPoint(x: 0, y: bounds.height), options: [])
        c.restoreGState()
    }

    private func fill(_ c: CGContext, _ path: UIBezierPath, _ r: CGRect, _ colors: [UIColor], diagonal: Bool = false) {
        if colors.count == 1 {
            colors[0].setFill()
            path.fill()
            return
        }
        guard let g = CGGradient(colorsSpace: nil, colors: colors.map(\.cgColor) as CFArray, locations: nil) else { return }
        c.saveGState()
        path.addClip()
        c.drawLinearGradient(g, start: r.origin, end: CGPoint(x: diagonal ? r.maxX : r.minX, y: r.maxY), options: [])
        c.restoreGState()
    }

    /// UIBezierPath(roundedRect:) tor tugmalarda burçakni buzadi, CGPath — yöq.
    private func rr(_ r: CGRect, _ rad: CGFloat) -> UIBezierPath {
        let a = max(0, min(rad, r.width / 2, r.height / 2))
        return UIBezierPath(cgPath: CGPath(roundedRect: r, cornerWidth: a, cornerHeight: a, transform: nil))
    }

    private func rounded(_ r: CGRect, _ rad: CGFloat, _ color: UIColor) {
        color.setFill()
        rr(r, rad).fill()
    }

    private func isPressed(_ k: Key) -> Bool { presses.values.contains { $0.key === k && !$0.glide } }

    private func text(_ s: String, _ r: CGRect, _ size: CGFloat, _ color: UIColor, weight: Int = 500, minScale: CGFloat = 0.6) {
        var size = size
        var a: [NSAttributedString.Key: Any] = [.font: Fonts.onest(size, weight), .foregroundColor: color]
        var z = (s as NSString).size(withAttributes: a)
        let floor = size * minScale
        while z.width > r.width - 6, size > floor {
            size -= 1
            a[.font] = Fonts.onest(size, weight)
            z = (s as NSString).size(withAttributes: a)
        }
        if z.width > r.width - 4 {
            let p = NSMutableParagraphStyle()
            p.lineBreakMode = .byTruncatingTail
            p.alignment = .center
            a[.paragraphStyle] = p
            (s as NSString).draw(in: CGRect(x: r.minX + 2, y: r.midY - z.height / 2, width: r.width - 4, height: z.height), withAttributes: a)
        } else {
            (s as NSString).draw(at: CGPoint(x: r.midX - z.width / 2, y: r.midY - z.height / 2), withAttributes: a)
        }
    }

    private func drawStrip(_ c: CGContext) {
        if edges {
            circle(moreKey, .grid, on: menuOpen)
            circle(hideKey, .hide, on: false)
        }
        if suggestions.isEmpty {
            circle(toolKeys[0], .clip, on: false)
            circle(toolKeys[1], nil, on: false)
            circle(toolKeys[2], .hand, on: oneHand != 0)
            circle(toolKeys[3], .sliders, on: false)
            return
        }
        for (i, k) in suggestionKeys.enumerated() {
            // Birinçi taklif (yoki bosilgani) — yumşoq rangli katakda
            let best = i == 0 && suggestions.count <= 3
            if best || isPressed(k) { rounded(k.rect.insetBy(dx: 2, dy: 4.5), radius, theme.pill) }
            text(k.text, k.rect.insetBy(dx: 4, dy: 0), 17, best ? theme.accentText : theme.text, weight: i == 0 ? 700 : 500)
        }
    }

    private func circle(_ k: Key, _ i: Icon?, on: Bool) {
        let edge = k === moreKey || k === hideKey
        if on || edge || isPressed(k) {
            let r = Self.strip * 0.41
            let d = CGRect(x: k.rect.midX - r, y: k.rect.midY - r, width: 2 * r, height: 2 * r)
            rounded(d, r, on ? theme.accentFlat : k === moreKey ? theme.layerKey : k === hideKey ? theme.key[0] : theme.pill)
            if edge, isPressed(k) { rounded(d, r, theme.pill) }
        }
        let color = on ? theme.onAccent : k === moreKey ? theme.accentText : theme.icon
        if let i = i { icon(i, k.rect, color, 22) } else { text("Ö", k.rect, 18.5, color, weight: 700) }
    }

    private func drawKey(_ c: CGContext, _ k: Key) {
        let r = k.rect.insetBy(dx: gapH / 2, dy: gapV / 2)
        let pressed = isPressed(k)
        switch k.kind {
        case .emoji, .emojiCat:
            if pressed || k.on { rounded(r, min(r.width, r.height) / 2, k.on ? theme.layerKey : theme.pressed) }
            text(k.text, k.rect, k.kind == .emoji ? 29 : 20, theme.text)
            return
        case .menu(let m):
            drawTile(c, k, r, pressed, m)
            return
        case .option:
            fill(c, rr(r, radius), r, k.on ? theme.accent : theme.key, diagonal: true)
            if pressed { rounded(r, radius, theme.pressed) }
            let fg = k.on ? theme.onAccent : theme.text
            if let sub = k.alt {
                text(k.text, CGRect(x: r.minX + 4, y: r.minY, width: r.width - 8, height: r.height * 0.62), 14, fg)
                text(sub, CGRect(x: r.minX + 4, y: r.minY + r.height * 0.46, width: r.width - 8, height: r.height * 0.5),
                     12, k.on ? fg.withAlphaComponent(0.85) : theme.hint, weight: 400)
            } else {
                text(k.text, r.insetBy(dx: 4, dy: 0), 14, fg)
            }
            return
        default: break
        }

        let accent = k.kind == .enter || (k.kind == .shift && shift == .lock)
        let layer = k.kind == .toSymbols || k.kind == .toLetters
        let special = ![.char, .space, .t9, .clip].contains(k.kind)
        let path = rr(r, radius)
        if theme.glass { rounded(r.offsetBy(dx: 0, dy: 1.5), radius, theme.shadow) }
        if layer {
            theme.layerKey.setFill()
            path.fill()
        } else {
            fill(c, path, r, accent ? theme.accent : special ? theme.special : theme.key, diagonal: accent)
        }
        if theme.glass, !accent {
            let s = rr(r.insetBy(dx: 0.5, dy: 0.5), radius - 0.5)
            s.lineWidth = 1
            (special ? theme.specialStroke : theme.stroke).setStroke()
            s.stroke()
        }
        if pressed { rounded(r, radius, accent ? UIColor(white: 0, alpha: 0.2) : theme.pressed) }

        let fg = accent ? theme.onAccent : layer ? theme.accentText : theme.text
        switch k.kind {
        case .char:
            let hint = plain ? k.alt : nil
            text(label(k), r.offsetBy(dx: 0, dy: hint == nil ? 0 : 3), k.small ? 19 : 22.5, fg)
            if let h = hint {
                text(h, CGRect(x: r.maxX - 14, y: r.minY + 1, width: 13, height: 13), 10, theme.hint, weight: 400)
            }
        case .shift:
            icon(.shift, r, shift == .once ? theme.accentText : fg, filled: shift != .off)
            if shift == .lock { icon(.lockBar, r, fg) }
        case .delete: icon(.delete, r, fg)
        case .enter:
            if let l = enterLabel { text(l, r, 14, fg) } else { icon(.enter, r, fg) }
        case .space:
            text(plain || k.text == "0" ? k.text : spaceLabel, r, 14, theme.hint)
        case .globe: icon(.globe, r, fg)
        case .emojiKey: icon(.smile, r, fg)
        case .t9mode: text(modeLabel, r, 15, fg)
        case .t9:
            text(k.text, CGRect(x: r.minX, y: r.minY, width: r.width, height: r.height * 0.62), 23, fg)
            let l = k.alt ?? ""
            text(shift != .off ? lang.upper(l) : l,
                 CGRect(x: r.minX, y: r.minY + r.height * 0.5, width: r.width, height: r.height * 0.46), 13.5, theme.hint)
        case .clip:
            let s = (k.on ? "📌 " : "") + k.text.replacingOccurrences(of: "\n", with: " ")
            text(s, r.insetBy(dx: 6, dy: 0), 14, k.index < 0 ? theme.hint : fg, minScale: 0.85)
        case .emojiSearch: icon(.search, r, fg)
        default: text(k.text, r, 15, fg)
        }
    }

    private func label(_ k: Key) -> String { !plain && shift != .off ? lang.upper(k.text) : k.text }

    /// ▦ panelidagi katak: ikonka va ostida nomi.
    private func drawTile(_ c: CGContext, _ k: Key, _ r: CGRect, _ pressed: Bool, _ m: Key.Menu) {
        fill(c, rr(r, 14), r, theme.key)
        if pressed || k.on { rounded(r, 14, k.on ? theme.pill : theme.pressed) }
        let top = CGRect(x: r.minX, y: r.minY + r.height * 0.12, width: r.width, height: r.height * 0.5)
        switch m {
        case .convert: text("Ö", top, 20, theme.accentText, weight: 700)
        case .numbers: text("123", top, 18, theme.accentText, weight: 700)
        case .clip: icon(.clip, top, theme.accentText, 24)
        case .emoji: icon(.smile, top, theme.accentText, 24)
        case .oneHand: icon(.hand, top, theme.accentText, 24)
        case .langs: icon(.globe, top, theme.accentText, 24)
        case .themes: icon(.drop, top, theme.accentText, 24)
        case .settings: icon(.sliders, top, theme.accentText, 24)
        }
        text(k.text, CGRect(x: r.minX, y: r.minY + r.height * 0.58, width: r.width, height: r.height * 0.34), 13, theme.text)
    }

    /// Bosilgan harfni tugma ustida kattalaştirib körsatiş.
    private func drawPreview(_ c: CGContext) {
        guard previewOn, let k = pressOrder.reversed().compactMap({ presses[$0] })
            .first(where: { !$0.done && $0.key.kind == .char })?.key else { return }
        let h = (k.rect.height - gapV) * 1.35, w = max((k.rect.width - gapH) * 1.3, 48)
        let bottom = k.rect.minY + gapV / 2 + (k.rect.height - gapV) * 0.3
        let b = CGRect(x: max(0, min(bounds.width - w, k.rect.midX - w / 2)), y: max(0, bottom - h), width: w, height: h)
        rounded(b.offsetBy(dx: 0, dy: 2), 15, UIColor(white: 0, alpha: 0.18))
        fill(c, rr(b, 15), b, theme.accent, diagonal: true)
        text(label(k), b, 31, theme.onAccent)
    }

    // MARK: Ikonkalar (24×24 katakda)

    private enum Icon { case shift, lockBar, delete, enter, globe, clip, smile, sliders, grid, hand, left, right, expand, hide, search, drop }

    private func icon(_ i: Icon, _ r: CGRect, _ color: UIColor, _ size: CGFloat = 21, filled: Bool = false) {
        let b = UIBezierPath()
        func line(_ p: CGFloat..., close: Bool = false) {
            b.move(to: CGPoint(x: p[0], y: p[1]))
            for k in stride(from: 2, to: p.count, by: 2) { b.addLine(to: CGPoint(x: p[k], y: p[k + 1])) }
            if close { b.close() }
        }
        func circle(_ x: CGFloat, _ y: CGFloat, _ r: CGFloat) {
            b.append(UIBezierPath(ovalIn: CGRect(x: x - r, y: y - r, width: 2 * r, height: 2 * r)))
        }
        func box(_ x: CGFloat, _ y: CGFloat, _ x2: CGFloat, _ y2: CGFloat, _ r: CGFloat) {
            b.append(rr(CGRect(x: x, y: y, width: x2 - x, height: y2 - y), r))
        }
        switch i {
        case .shift: line(12, 3.5, 20.5, 12.5, 15.5, 12.5, 15.5, 19, 8.5, 19, 8.5, 12.5, 3.5, 12.5, close: true)
        case .lockBar: line(8.5, 22, 15.5, 22)
        case .delete:
            line(8, 5, 21, 5, 21, 19, 8, 19, 2, 12, close: true)
            line(11.5, 9, 17.5, 15)
            line(17.5, 9, 11.5, 15)
        case .enter:
            line(19, 5.5, 19, 13, 5, 13)
            line(9.5, 8.5, 5, 13, 9.5, 17.5)
        case .globe:
            circle(12, 12, 9)
            b.append(UIBezierPath(ovalIn: CGRect(x: 8, y: 3, width: 8, height: 18)))
            line(3, 12, 21, 12)
        case .clip:
            box(5, 4.5, 19, 21.5, 2)
            box(9, 2.5, 15, 6.5, 1.2)
            line(8.5, 11, 15.5, 11)
            line(8.5, 15, 13.5, 15)
        case .smile:
            circle(12, 12, 9)
            circle(9, 10, 0.6)
            circle(15, 10, 0.6)
            b.move(to: CGPoint(x: 8, y: 14))
            b.addQuadCurve(to: CGPoint(x: 16, y: 14), controlPoint: CGPoint(x: 12, y: 18))
        case .sliders:
            line(4, 7, 13, 7)
            line(18, 7, 20, 7)
            circle(15.5, 7, 2.5)
            line(4, 17, 6, 17)
            line(11, 17, 20, 17)
            circle(8.5, 17, 2.5)
        case .grid:
            for x in [4, 13] as [CGFloat] { for y in [4, 13] as [CGFloat] { box(x, y, x + 7, y + 7, 2) } }
        case .hand:
            box(6, 2.5, 18, 21.5, 2.5)
            box(8.5, 12, 15.5, 18.5, 1)
        case .left: line(14.5, 6, 8.5, 12, 14.5, 18)
        case .right: line(9.5, 6, 15.5, 12, 9.5, 18)
        case .expand:
            line(4, 9, 4, 4, 9, 4)
            line(15, 20, 20, 20, 20, 15)
            line(4, 4, 10, 10)
            line(20, 20, 14, 14)
        case .hide: line(6, 9.5, 12, 15.5, 18, 9.5)
        case .search:
            circle(10.5, 10.5, 6.5)
            line(15.3, 15.3, 20.5, 20.5)
        case .drop:
            b.move(to: CGPoint(x: 12, y: 3))
            b.addCurve(to: CGPoint(x: 12, y: 21), controlPoint1: CGPoint(x: 21, y: 12.5), controlPoint2: CGPoint(x: 19, y: 21))
            b.addCurve(to: CGPoint(x: 12, y: 3), controlPoint1: CGPoint(x: 5, y: 21), controlPoint2: CGPoint(x: 3, y: 12.5))
        }
        let s = size / 24
        b.apply(CGAffineTransform(translationX: r.midX - size / 2, y: r.midY - size / 2).scaledBy(x: s, y: s))
        b.lineWidth = 1.7
        b.lineCapStyle = .round
        b.lineJoinStyle = .round
        color.setStroke()
        if filled {
            color.setFill()
            b.fill()
        }
        b.stroke()
    }

    // MARK: Bosişlar

    override func touchesBegan(_ touches: Set<UITouch>, with event: UIEvent?) {
        for t in touches {
            let pt = t.location(in: self)
            guard let k = key(at: pt) else { continue }
            // Tez yozişda: oldingi barmoq hali turgan bölsa, uning harfini darhol yozamiz.
            for o in pressOrder {
                if let p = presses[o], !p.done, [.char, .space, .shift, .t9].contains(p.key.kind) {
                    p.timer?.invalidate()
                    p.done = true
                    delegate?.keyTap(p.key)
                }
            }
            let p = Press(k, pt)
            presses[t] = p
            pressOrder.append(t)
            delegate?.keyDown(k)
            startTimer(p)
        }
        setNeedsDisplay()
    }

    private func startTimer(_ p: Press) {
        p.timer?.invalidate()
        p.timer = Timer.scheduledTimer(withTimeInterval: 0.4, repeats: false) { [weak self, weak p] _ in
            guard let self = self, let p = p, !p.done else { return }
            if p.key.kind == .space {
                p.cursor = true     // bosib turib suriş — kursor yuradi
                p.done = true
                p.lastX = p.start.x
            } else if self.delegate?.keyLongPress(p.key) == true {
                p.done = true
            }
            self.setNeedsDisplay()
        }
    }

    override func touchesMoved(_ touches: Set<UITouch>, with event: UIEvent?) {
        for t in touches {
            guard let p = presses[t] else { continue }
            let pt = t.location(in: self)
            switch p.key.kind {
            case .space: moveSpace(p, pt.x)
            case .delete: moveDelete(p, pt.x)
            case .char: moveChar(p, pt, (event?.coalescedTouches(for: t) ?? [t]).map { $0.location(in: self) })
            default: break
            }
        }
    }

    private func moveChar(_ p: Press, _ pt: CGPoint, _ pts: [CGPoint]) {
        if p.glide {
            p.path += pts
            setNeedsDisplay()
            return
        }
        if p.done { return }
        p.path += pts
        if glideEnabled, presses.count == 1, !p.key.small,
           hypot(pt.x - p.start.x, pt.y - p.start.y) > max(1, letterKeyWidth) * 0.9 {
            p.timer?.invalidate()
            p.glide = true
            p.done = true
            setNeedsDisplay()
            return
        }
        if let k = key(at: pt), k !== p.key, k.kind == .char {
            p.key = k
            startTimer(p)
            setNeedsDisplay()
        }
    }

    /// Böş joy: tez suriş — til almaşadi; bosib turib suriş — kursor yuradi.
    private func moveSpace(_ p: Press, _ x: CGFloat) {
        if p.cursor {
            let steps = Int((x - p.lastX) / 9)
            if steps != 0 {
                p.lastX += CGFloat(steps) * 9
                p.moved = true
                delegate?.moveCursor(steps)
            }
        } else if !p.done, abs(x - p.start.x) > 28 {
            p.timer?.invalidate()
            p.done = true
            delegate?.spaceSwipe(x > p.start.x ? 1 : -1)
        }
    }

    /// ⌫ ni çapga suriş: har 26 nuqtada bitta söz.
    private func moveDelete(_ p: Press, _ x: CGFloat) {
        let dx = p.start.x - x
        if !p.deleting {
            if dx < 28 { return }
            p.deleting = true
            p.done = true
            p.timer?.invalidate()
            delegate?.keyUp(p.key)
        }
        let words = max(0, Int(((dx - 28) / 26).rounded(.down)) + 1)
        if words != p.delWords {
            p.delWords = words
            delegate?.deleteSwipe(words)
        }
    }

    override func touchesEnded(_ touches: Set<UITouch>, with event: UIEvent?) {
        for t in touches {
            guard let p = presses.removeValue(forKey: t) else { continue }
            pressOrder.removeAll { $0 === t }
            p.timer?.invalidate()
            if p.glide {
                p.path.append(t.location(in: self))
                delegate?.glided(p.path)
            } else if p.deleting {
                delegate?.deleteSwipeEnd()
            } else if !p.done {
                delegate?.keyTap(p.key)
            }
            delegate?.keyUp(p.key)
        }
        setNeedsDisplay()
    }

    override func touchesCancelled(_ touches: Set<UITouch>, with event: UIEvent?) { cancelAll() }

    private func cancelAll() {
        for p in presses.values {
            p.timer?.invalidate()
            delegate?.keyUp(p.key)
        }
        presses = [:]
        pressOrder = []
        setNeedsDisplay()
    }

    // MARK: VoiceOver va avtomatik sinov uçun har tugma alohida element

    override var accessibilityElements: [Any]? {
        get {
            var keys = edges ? [moreKey, hideKey] : []
            keys += suggestions.isEmpty ? toolKeys : suggestionKeys
            keys += rows.joined()
            if oneHand != 0 { keys += sideKeys }
            return keys.compactMap { k in
                guard let l = spoken(k) else { return nil }
                let e = KeyElement(accessibilityContainer: self)
                e.accessibilityLabel = l
                e.accessibilityTraits = [.keyboardKey]
                e.accessibilityFrameInContainerSpace = k.rect
                e.action = { [weak self] in
                    self?.delegate?.keyDown(k)
                    self?.delegate?.keyTap(k)
                    self?.delegate?.keyUp(k)
                }
                return e
            }
        }
        set {}
    }

    private final class KeyElement: UIAccessibilityElement {
        var action: (() -> Void)?
        override func accessibilityActivate() -> Bool {
            action?()
            return action != nil
        }
    }

    private func spoken(_ k: Key) -> String? {
        switch k.kind {
        case .shift: return "Katta harf"
        case .delete: return "Öçiriş"
        case .enter: return enterLabel ?? "Yangi qator"
        case .space: return "Böş joy"
        case .globe: return "Boşqa klaviatura"
        case .emojiKey: return "Emojilar"
        case .more: return "Barça imkoniyatlar"
        case .hide: return "Klaviaturani yopiş"
        case .toolClip: return "Bufer"
        case .toolConvert: return "Yangi alifboga öğiriş"
        case .toolOneHand: return "Bir qöl rejimi"
        case .toolSettings: return "Sozlamalar"
        case .oneHandSwap: return "Boşqa tomonga ötkaziş"
        case .oneHandExit: return "Töliq kenglik"
        case .emojiSearch: return "Emoji qidiriş"
        case .t9: return "\(k.text) \(k.alt ?? "")"
        case .char: return label(k)
        default: return k.text.isEmpty ? nil : k.text
        }
    }
}
