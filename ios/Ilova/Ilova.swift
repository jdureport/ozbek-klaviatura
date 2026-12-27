import SwiftUI

@main
struct Ilova: App {
    var body: some Scene {
        WindowGroup { BoshSahifa() }
    }
}

/// Qator uzilişi: "va", "ham" keyingi söz bilan, "uçun", "bilan" oldingi söz bilan, raqam sanoq sözi bilan qoladi.
func nb(_ s: String) -> String {
    var t = s
    for (p, r) in [("(?<=[\\s«(])(va|hamda|yoki|ham|esa) ", "$1\u{00A0}"),
                   (" (uçun|bilan|böyiça|içida|sifatida)(?![\\p{L}])", "\u{00A0}$1"),
                   ("(\\d) ", "$1\u{00A0}"), (" —", "\u{00A0}—")] {
        t = t.replacingOccurrences(of: p, with: r, options: .regularExpression)
    }
    return t
}

struct BoshSahifa: View {
    @Environment(\.colorScheme) private var scheme
    @Environment(\.scenePhase) private var phase
    @State private var matn = ""
    @State private var yoqilgan = BoshSahifa.tekşir()
    @State private var litsenziya = false
    @FocusState private var fokus: Bool

    private var th: Theme { Theme("auto", night: scheme == .dark) }

    /// Klaviatura telefon sozlamalarida yoqilganmi.
    private static func tekşir() -> Bool {
        let list = UserDefaults.standard.object(forKey: "AppleKeyboards") as? [String] ?? []
        return list.contains { $0.hasPrefix("uz.volontyor.klaviatura") }
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                VStack(alignment: .leading, spacing: 4) {
                    Text("Özbek klaviatura").font(onest(30, 700)).accessibilityAddTraits(.isHeader)
                    Text(nb("Yangi alifbo harflari öz tugmalarida")).font(onest(16, 400)).foregroundColor(Color(th.hint))
                }
                .padding(.vertical, 8)

                karta(yoqilgan ? "Klaviatura yoqilgan" : "Klaviaturani yoqiş") {
                    if yoqilgan {
                        qadam("✓", "Yozayotganda 🌐 tugmasini bosib turing va röyxatdan «Özbek»ni tanlang.")
                    } else {
                        qadam("1", "Pastdagi tugma telefon sozlamalarini oçadi.")
                        qadam("2", "Keyboards bölimiga kirib, «Özbek»ni yoqing.")
                        qadam("3", "Yozayotganda 🌐 tugmasini bosib turing va «Özbek»ni tanlang.")
                    }
                    Button {
                        if let u = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(u) }
                    } label: {
                        Text("Sozlamalarni oçiş").font(onest(17, 700)).foregroundColor(.white)
                            .frame(maxWidth: .infinity, minHeight: 50)
                            .background(LinearGradient(colors: th.accent.map { Color($0) }, startPoint: .topLeading, endPoint: .bottomTrailing))
                            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    }
                    .padding(.top, 4)
                }

                karta("Sinab köring") {
                    ZStack(alignment: .topLeading) {
                        if matn.isEmpty {
                            Text("Şu yerga yozing").font(onest(17, 400)).foregroundColor(Color(th.hint))
                                .padding(.top, 8).padding(.leading, 5).allowsHitTesting(false)
                        }
                        maydon
                    }
                    .padding(8)
                    .background(Color(th.pill))
                    .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                }

                karta("Imkoniyatlar") {
                    band("Çizib yoziş", "Barmoqni kötarmay, harflar ustidan suring.")
                    band("Alifboga öğiriş", "Ö tugmasi kirill va eski lotindagi matnni yangi alifboga ötkazadi.")
                    band("5 xil klaviatura", "Özbekça, özbekça T9, qoraqalpoqça, inglizça va rusça. Almaştiriş uçun böş joy tugmasini suring.")
                    band("Kursor", "Böş joy tugmasini bosib turib suring.")
                    band("Sozlamalar", "Klaviaturadagi ▦ tugmasida: mavzular, tillar, balandlik va boşqalar.")
                }

                karta("Maxfiylik") {
                    Text(nb("Klaviatura internetga ulanmaydi. Yozganlaringiz telefoningizdan taşqariga çiqmaydi."))
                    Text(nb("«Allow Full Access» faqat nusxalangan matnlar (bufer) uçun kerak. Uni yoqmasangiz ham, qolgan hamma narsa işlaydi."))
                    Button("Luğatlar va litsenziyalar") { litsenziya = true }
                        .font(onest(15, 700)).foregroundColor(Color(th.accentText)).frame(minHeight: 44)
                }
            }
            .font(onest(15, 400))
            .foregroundColor(Color(th.text))
            .padding(16)
        }
        .background(LinearGradient(colors: th.bg.map { Color($0) }, startPoint: .top, endPoint: .bottom).ignoresSafeArea())
        .overlay(alignment: .top) {
            // Matn soat va batareya ostidan ötganda aralaşib ketmasin
            Color.clear.frame(height: 0).background(Color(th.bg[0]).opacity(0.94), ignoresSafeAreaEdges: .top)
        }
        .onChange(of: phase) { _ in yoqilgan = Self.tekşir() }
        .sheet(isPresented: $litsenziya) { Litsenziya(th: th) }
    }

    @ViewBuilder private var maydon: some View {
        let t = TextEditor(text: $matn).font(onest(17, 400)).frame(height: 96).focused($fokus)
            .accessibilityIdentifier("sinov")
        if #available(iOS 16, *) { t.scrollContentBackground(.hidden) } else { t }
    }

    private func onest(_ s: CGFloat, _ w: Int) -> Font { Font(Fonts.onest(s, w)) }

    private func karta<C: View>(_ sarlavha: String, @ViewBuilder _ ichi: () -> C) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(sarlavha).font(onest(18, 700)).accessibilityAddTraits(.isHeader)
            ichi()
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(16)
        .background(Color(th.key[0]).opacity(th.light ? 0.75 : 0.45))
        .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).stroke(Color(th.stroke)))
    }

    private func qadam(_ n: String, _ s: String) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 10) {
            Text(n).font(onest(15, 700)).foregroundColor(Color(th.accentText)).frame(width: 16)
            Text(nb(s))
        }
    }

    private func band(_ a: String, _ b: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(nb(a)).font(onest(15, 700))
            Text(nb(b)).foregroundColor(Color(th.hint))
        }
    }
}

struct Litsenziya: View {
    let th: Theme
    @Environment(\.dismiss) private var yop
    private let matn = Bundle.main.url(forResource: "LICENSES", withExtension: "txt")
        .flatMap { try? String(contentsOf: $0, encoding: .utf8) } ?? ""

    var body: some View {
        NavigationView {
            ScrollView { Text(matn).font(.system(size: 13)).padding(16) }
                .navigationTitle("Litsenziyalar")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar { Button("Yopiş") { yop() } }
        }
    }
}
