import XCTest

final class LugatSinov: XCTestCase {

    private static func load(_ n: String) -> Lugat {
        let l = Lugat(name: n, withT9: n == "uz")
        l.load(bundle: Bundle(for: LugatSinov.self), folder: nil)
        return l
    }
    private static let uz = load("uz")

    func testLuğatlarYuklanadi() {
        for (n, w) in [("uz", "salom"), ("kaa", "hám"), ("en", "you"), ("ru", "что")] {
            let l = n == "uz" ? Self.uz : Self.load(n)
            XCTAssertTrue(l.isReady)
            XCTAssertTrue(l.contains(w), "\(n): \(w)")
        }
        XCTAssertFalse(Self.uz.contains("qwzx"))
    }

    func testTakliflar() {
        XCTAssertTrue(Self.uz.suggest("salo", prev: "", digraphs: true, max: 3).contains("salom"))
        XCTAssertTrue(Self.uz.suggest("maktb", prev: "", digraphs: true, max: 3).contains("maktab"))
        XCTAssertTrue(Self.uz.suggest("boladi", prev: "", digraphs: true, max: 3).contains("böladi"))
        XCTAssertEqual(Self.uz.suggest("shahar", prev: "", digraphs: true, max: 3).first, "şahar")
        XCTAssertEqual(Self.uz.suggest("al", prev: "assalomu", digraphs: true, max: 3).first, "alaykum")
    }

    func testKeyingiSöz() {
        XCTAssertEqual(Self.uz.next("assalomu", max: 3), ["alaykum"])
        XCTAssertFalse(Self.uz.next("seni", max: 3).isEmpty)
        XCTAssertFalse(Self.uz.next("qandaydirnomalumsöz", max: 3).isEmpty)
    }

    func testT9() {
        XCTAssertEqual(Lugat.t9Code("salom"), [7, 2, 5, 6, 6])
        XCTAssertTrue(Self.uz.t9([7, 2, 5, 6, 6], max: 3).contains("salom"))
    }

    func testÖrganiş() {
        let l = Lugat(name: "uz", withT9: true)
        l.install(raw: Array("salom\nsana\n".utf16))
        l.learn("sanjarbek")
        for _ in 0..<5 { l.learn("sanjarbek") }
        XCTAssertEqual(l.complete("san", max: 2).first, "sanjarbek")
        l.learnPair("salom", "sanjarbek")
        XCTAssertEqual(l.next("salom", max: 1), ["sanjarbek"])
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        l.save(folder: dir)
        let k = Lugat(name: "uz", withT9: true)
        k.load(bundle: Bundle(for: LugatSinov.self), folder: dir)
        XCTAssertEqual(k.next("salom", max: 1), ["sanjarbek"])
        k.clearLearned(folder: dir)
        XCTAssertFalse(k.contains("sanjarbek"))
    }

    func testÇizibYoziş() {
        var centers: [UInt16: CGPoint] = [:]
        for (r, row) in Layouts.uz.enumerated() {
            let w = 374.0 / Double(r == 0 ? 10 : 11), x0 = r == 2 ? 1.5 * w : 0
            for (i, u) in row.utf16.enumerated() { centers[u] = CGPoint(x: x0 + (Double(i) + 0.5) * w, y: Double(r) * 52 + 26) }
        }
        for w in ["salom", "rahmat", "maktab", "yaxşi"] {
            let keys = w.utf16.map { centers[$0]! }
            var path: [CGPoint] = []
            for (a, b) in zip(keys, keys.dropFirst()) {
                for t in 0..<8 { path.append(CGPoint(x: a.x + (b.x - a.x) * CGFloat(t) / 8 + 3, y: a.y + (b.y - a.y) * CGFloat(t) / 8 - 3)) }
            }
            path.append(keys.last!)
            let r = Self.uz.glide(path, centers: centers, keyW: 34, prev: "", max: 3)
            XCTAssertTrue(r.contains(w), "\(w): \(r)")
        }
    }

    func testÖğiriş() {
        XCTAssertEqual(Translit.toNew("Тошкент шаҳри, ўқиш, маълум, ЁЛҒОН Елена"), "Toşkent şahri, öqiş, maʼlum, YOLĞON Yelena")
        XCTAssertEqual(Translit.toNew("O'zbekiston choy G‘alaba ma'lum SHAHAR"), "Özbekiston çoy Ğalaba maʼlum ŞAHAR")
    }

    func testHarflar() {
        let k = Lang("kaa")
        XCTAssertEqual(k.upper("ıi"), "ÍI")
        XCTAssertEqual(k.lower("ÍI"), "ıi")
        XCTAssertEqual(Lang("uz").matchCase("Sal", "salom"), "Salom")
        XCTAssertEqual(Lang("uz").matchCase("SAL", "salom"), "SALOM")
    }

    func testTezlik() {
        measure {
            for w in ["maktb", "kitpbx", "ozbekstn", "s", "qilyapmn"] { _ = Self.uz.suggest(w, prev: "men", digraphs: true, max: 3) }
        }
    }
}
