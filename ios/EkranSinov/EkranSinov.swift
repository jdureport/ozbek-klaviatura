import XCTest

/// iPhone simulyatorida haqiqiy klaviatura bilan yozib köradi va ekran rasmlarini oladi.
final class EkranSinov: XCTestCase {

    private let app = XCUIApplication()
    private let out = "/tmp/rasmlar"

    private func shot(_ n: String) {
        Thread.sleep(forTimeInterval: 0.8)
        try? FileManager.default.createDirectory(atPath: out, withIntermediateDirectories: true)
        try? XCUIScreen.main.screenshot().pngRepresentation.write(to: URL(fileURLWithPath: "\(out)/\(n).png"))
    }

    private func el(_ label: String) -> XCUIElement {
        app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", label)).firstMatch
    }

    private func tap(_ label: String, file: StaticString = #filePath, line: UInt = #line) {
        let e = el(label)
        XCTAssertTrue(e.waitForExistence(timeout: 5), "«\(label)» topilmadi", file: file, line: line)
        e.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
    }

    private func write(_ s: String) {
        for c in s { c == " " ? tap("Böş joy") : tap(String(c)) }
    }

    private var value: String { app.textViews["sinov"].value as? String ?? "" }

    private func start(dark: Bool) {
        continueAfterFailure = false
        XCUIDevice.shared.appearance = dark ? .dark : .light
        app.launch()
        shot(dark ? "tun-1-ilova" : "kun-1-ilova")
        app.textViews["sinov"].tap()
        if !el("Katta harf").waitForExistence(timeout: 15) {
            shot("xato-klaviatura")
            print(app.debugDescription)
            XCTFail("Klaviatura çiqmadi")
        }
    }

    func test1Kun() {
        start(dark: false)
        write("Şu")
        shot("kun-2-harflar")
        write(" yerda ğunça oçil")
        shot("kun-3-takliflar")
        XCTAssertEqual(value, "Şu yerda ğunça oçil")
        tap("oçilgan")
        XCTAssertTrue(value.hasPrefix("Şu yerda ğunça oçilgan "), value)
        tap("123")
        shot("kun-4-belgilar")
        tap("ABD")
        tap("Emojilar")
        shot("kun-5-emoji")
        tap("😀")
        XCTAssertTrue(value.hasSuffix("😀"), value)
        tap("Barça imkoniyatlar")
        shot("kun-6-menyu")
        tap("Mavzular")
        shot("kun-7-mavzular")
        tap("Klaviaturaga qaytiş")
        tap("Barça imkoniyatlar")
        tap("Tillar")
        shot("kun-8-tillar")
        tap("Klaviaturaga qaytiş")
        tap("Sozlamalar")
        shot("kun-9-sozlamalar")
        tap("Klaviaturaga qaytiş")
        tap("Bufer")
        shot("kun-10-bufer")
        tap("ABD")
    }

    func test2Tun() {
        start(dark: true)
        write("Rahmat")
        shot("tun-2-harflar")
        // Böş joy tugmasini suriş — keyingi til (T9)
        let sp = el("Böş joy")
        sp.coordinate(withNormalizedOffset: CGVector(dx: 0.2, dy: 0.5))
            .press(forDuration: 0.01, thenDragTo: sp.coordinate(withNormalizedOffset: CGVector(dx: 0.8, dy: 0.5)))
        XCTAssertTrue(el("7 pqrsş").waitForExistence(timeout: 5), "T9 çiqmadi")
        tap("Böş joy")
        for k in ["7 pqrsş", "2 abç", "5 jkl", "6 mnoö", "6 mnoö"] { tap(k) }
        shot("tun-3-t9")
        XCTAssertTrue(value.lowercased().hasSuffix("salom"), value)
        for (i, l) in ["kaa", "en", "ru", "uz"].enumerated() {
            let s = el("Böş joy")
            s.coordinate(withNormalizedOffset: CGVector(dx: 0.2, dy: 0.5))
                .press(forDuration: 0.01, thenDragTo: s.coordinate(withNormalizedOffset: CGVector(dx: 0.8, dy: 0.5)))
            shot("tun-\(4 + i)-\(l)")
        }
        tap("Bir qöl rejimi")
        shot("tun-8-birqol")
        tap("Töliq kenglik")
    }

    func test3Öğiriş() {
        start(dark: false)
        write("choy ichdim ")
        tap("Yangi alifboga öğiriş")
        shot("kun-11-ogirish")
        XCTAssertTrue(value.contains("çoy içdim"), value)
        tap("↶ Bekor qiliş (eski yoziş)")
        XCTAssertTrue(value.lowercased().contains("choy ichdim"), value)
    }
}
