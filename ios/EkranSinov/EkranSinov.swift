import XCTest

/// iPhone simulyatorida haqiqiy klaviatura bilan yozib köradi va ekran rasmlarini oladi.
/// Klaviatura alohida jarayonda işlagani uçun tugmalar joyi öşa KeyboardView kodi bilan hisoblanadi.
final class EkranSinov: XCTestCase {

    private let app = XCUIApplication()
    private let out = "/tmp/rasmlar"
    private let model = KeyboardView(frame: .zero)
    private var width: CGFloat = 0, bottom: CGFloat = 0
    private var top: CGFloat { bottom - model.totalHeight }   // T9 qatlami pastroq
    private var rows: Rows = []

    private func shot(_ n: String) {
        Thread.sleep(forTimeInterval: 0.7)
        try? FileManager.default.createDirectory(atPath: out, withIntermediateDirectories: true)
        try? XCUIScreen.main.screenshot().pngRepresentation.write(to: URL(fileURLWithPath: "\(out)/\(n).png"))
    }

    // MARK: Klaviatura modeli

    private func point(_ x: CGFloat, _ y: CGFloat) -> XCUICoordinate {
        app.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: x, dy: top + y))
    }

    private func layer(_ r: Rows, plain: Bool = false) {
        rows = r
        model.setRows(r, plain: plain, lang: Lang("uz"))
        model.layoutIfNeeded()
    }

    private func letters(_ id: String = "uz") { layer(Lang(id).letters(web: false, globe: false)) }

    private func center(_ kind: Key.Kind, _ text: String? = nil) -> XCUICoordinate {
        guard let k = rows.joined().first(where: { $0.kind == kind && (text == nil || $0.text == text) }) else {
            XCTFail("\(kind) \(text ?? "") joylaşuvda yöq")
            return point(0, 0)
        }
        return point(k.rect.midX, k.rect.midY)
    }

    private func tap(_ kind: Key.Kind, _ text: String? = nil) { center(kind, text).tap() }

    private func write(_ s: String) {
        for c in s.lowercased() { c == " " ? tap(.space) : tap(.char, String(c)) }
    }

    /// Yuqori qator: −1 — ▦, 4 — ∨; orasida n ta katakdan i-si.
    private func strip(_ i: Int, of n: Int) {
        let e = KeyboardView.strip * 1.05, slot = (width - 2 * e) / CGFloat(n)
        point(i < 0 ? e / 2 : e + (CGFloat(i) + 0.5) * slot, KeyboardView.strip / 2).tap()
    }

    /// Paneldagi katak; oxirgi qatordagi "qaytiş" tugmasi — back().
    private func tile(_ i: Int) {
        let kb = model.totalHeight - KeyboardView.strip - 8, h = kb / 4.8 * 1.9
        point(width * (CGFloat(i % 4) + 0.5) / 4, KeyboardView.strip + 4 + h * (CGFloat(i / 4) + 0.5)).tap()
    }

    private func back() { point(width * 0.12, model.totalHeight - 26).tap() }

    private var value: String { app.textViews["sinov"].value as? String ?? "" }

    private func check(_ ok: Bool, _ name: String, line: UInt = #line) {
        if !ok { shot("xato-\(name)") }
        XCTAssertTrue(ok, "\(name): «\(value)»", line: line)
    }

    /// Enter tugmasining kök rangi böyiça klaviatura örnini topiş.
    private func findKeyboard() -> Bool {
        let img = XCUIScreen.main.screenshot().image
        guard let cg = img.cgImage else { return false }
        let w = cg.width, h = cg.height
        var px = [UInt8](repeating: 0, count: w * h * 4)
        let ctx = CGContext(data: &px, width: w, height: h, bitsPerComponent: 8, bytesPerRow: w * 4,
                            space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)
        ctx?.draw(cg, in: CGRect(x: 0, y: 0, width: w, height: h))
        width = app.frame.width
        let scale = CGFloat(w) / width, x = Int(CGFloat(w) - 12 * scale)
        for y in stride(from: h - 1, to: h / 2, by: -1) {
            let i = (y * w + x) * 4
            if px[i] < 90, px[i + 1] < 140, px[i + 2] > 190 {
                model.frame = CGRect(x: 0, y: 0, width: width, height: 302)
                model.setRowHeight(52)
                letters()
                bottom = CGFloat(y) / scale + 8
                print("klaviatura", top, model.totalHeight)
                return true
            }
        }
        return false
    }

    private func start(_ name: String) {
        continueAfterFailure = true
        // Ilova yangi örnatilgandan keyin tizim baʼzan birinçi safar öz klaviaturasini çiqaradi.
        for n in 1...3 {
            app.launch()
            shot("\(name)-1-ilova")
            app.textViews["sinov"].tap()
            for _ in 0..<6 {
                Thread.sleep(forTimeInterval: 1.5)
                if findKeyboard() {
                    print("klaviatura uriniş", n)
                    return
                }
            }
            shot("xato-urinish-\(n)")
        }
        shot("xato-klaviatura")
        continueAfterFailure = false
        XCTFail("Klaviatura çiqmadi")
    }

    // MARK: Sinovlar

    func test1Kun() {
        start("kun")
        write("şu")
        shot("kun-2-harflar")
        write(" yerda ğunça oçil")
        shot("kun-3-takliflar")
        check(value == "Şu yerda ğunça oçil", "yozish")
        strip(0, of: 3)
        check(value.hasPrefix("Şu yerda ğunça oçil") && value.hasSuffix(" "), "taklif")
        shot("kun-4-keyingi")
        tap(.char, ".")
        check(value.hasSuffix(". "), "nuqta")
        write("men")
        check(value.hasSuffix(". Men"), "katta harf")
        tap(.delete)
        check(value.hasSuffix(". Me"), "ochirish")
        tap(.toSymbols)
        layer(Layouts.symbols("ABD", globe: false), plain: true)
        shot("kun-5-belgilar")
        tap(.char, "!")
        check(value.hasSuffix("Me!"), "belgi")
        tap(.toLetters)
        letters()
        tap(.emojiKey)
        Thread.sleep(forTimeInterval: 2)
        shot("kun-6-emoji")
        point(width / 16, KeyboardView.strip + 30).tap()
        check(value.hasSuffix("😀"), "emoji")
        back2()
        for (i, n) in [(6, "mavzular"), (5, "tillar"), (7, "sozlamalar"), (0, "bufer")] {
            strip(-1, of: 3)
            if i == 6 { shot("kun-7-menyu") }
            tile(i)
            shot("kun-8-\(n)")
            back()
        }
        write("a")
        check(value.hasSuffix("a"), "paneldan keyin")
    }

    /// Emoji panelidan qaytiş (çap pastdagi "ABD").
    private func back2() { point(width * 0.05, model.totalHeight - 24).tap() }

    func test2Tun() {
        start("tun")
        write("rahmat")
        shot("tun-2-harflar")
        write(" ")
        next("uz")
        layer(Layouts.uzT9(globe: false))
        for d in ["7", "2", "5", "6", "6"] { tap(.t9, d) }
        shot("tun-3-t9")
        check(value.lowercased().hasSuffix("salom"), "t9")
        tap(.space)
        next("uz_t9")
        for (l, n) in [("kaa", 4), ("en", 5), ("ru", 6)] {
            letters(l)
            write(l == "ru" ? "привет" : "sa")
            shot("tun-\(n)-\(l)")
            check(value.lowercased().hasSuffix(l == "ru" ? "привет" : "sa"), l)
            next(l)
        }
        letters()
        // Takliflar turganda asboblar körinmaydi — böş joydan keyin ▦ orqali "Bir qöl"
        strip(-1, of: 3)
        tile(3)
        shot("tun-7-birqol")
        strip(-1, of: 3)
        tile(3)
        write("a")
        check(value.hasSuffix("a"), "bir qoldan keyin")
    }

    private func next(_ from: String) {
        if from == "uz_t9" { layer(Layouts.uzT9(globe: false)) } else { letters(from) }
        let k = rows.joined().first { $0.kind == .space }!.rect
        point(k.midX - 30, k.midY).press(forDuration: 0.02, thenDragTo: point(k.midX + 30, k.midY))
        Thread.sleep(forTimeInterval: 0.8)
    }

    func test3Öğiriş() {
        start("ogirish")
        letters("en")       // inglizçada c va h bor
        next("uz"); next("uz_t9"); next("kaa")
        letters("en")
        write("choy ichdim ")
        strip(-1, of: 3)
        tile(1)
        shot("kun-9-ogirish")
        check(value.contains("oy içdim"), "ogirish")
        point(width / 2, 20).tap()
        check(value.lowercased().contains("choy ichdim"), "bekor")
        next("en"); next("ru")
        // Çizib yoziş: o dan t gaça
        letters()
        center(.char, "o").press(forDuration: 0.02, thenDragTo: center(.char, "t"), withVelocity: .slow, thenHoldForDuration: 0)
        shot("kun-10-chizish")
        check(value.lowercased().hasSuffix("ot "), "chizish")
    }
}
