import Foundation

/// Söz luğati: takliflar, T9 va söz çizib yoziş uçun. Android'dagi Dictionary.java bilan bir xil mantiq.
/// Asosiy luğat dict/<til>.txt (sözlar köp işlatiliş tartibida), foydalanuvçi yozgan sözlar
/// klaviaturaning öz papkasidagi user_<til>.txt da saqlanadi.
final class Lugat {

    typealias W = [UInt16]

    let name: String
    private let withT9: Bool
    private let lock = NSRecursiveLock()

    // Sözlar bitta uzun massivda (xotira tejaladi): i-söz = chars[off[i]..<off[i+1]], alifbo tartibida.
    private var chars: [UInt16] = []
    private var off: [Int] = [0]
    private var scores: [Int] = []
    private var t9Chars: [UInt8] = []
    private var t9Off: [Int] = [0]
    private var t9Word: [Int32] = []

    private var user: [String: Int] = [:]
    private var seedNext: [String: [String]] = [:]
    private var userNext: [String: [String: Int]] = [:]
    private var boost = 1000
    private var dirty = false
    private var loaded = false

    init(name: String, withT9: Bool) {
        self.name = name
        self.withT9 = withT9
    }

    private func sync<T>(_ body: () -> T) -> T {
        lock.lock()
        defer { lock.unlock() }
        return body()
    }

    var isReady: Bool { sync { loaded } }
    private var count: Int { scores.count }

    // MARK: Yuklaş

    /// Fon oqimida çaqiriladi.
    func load(bundle: Bundle, folder: URL?) {
        func text(_ file: String) -> String {
            guard let u = bundle.url(forResource: file, withExtension: "txt", subdirectory: "dict"),
                  let s = try? String(contentsOf: u, encoding: .utf8) else { return "" }
            return s
        }
        var seeds: [String: [String]] = [:]
        for line in text(name + "_next").split(whereSeparator: \.isNewline) {
            let p = line.split(separator: "\t")
            if p.count == 2 { seeds[String(p[0])] = p[1].split(separator: " ").map(String.init) }
        }
        var learned: [String: Int] = [:]
        var pairs: [String: [String: Int]] = [:]
        if let f = folder {
            if let s = try? String(contentsOf: f.appendingPathComponent("user_\(name).txt"), encoding: .utf8) {
                for line in s.split(separator: "\n") {
                    let p = line.split(separator: "\t")
                    if p.count == 2, let n = Int(p[1]) { learned[String(p[0])] = n }
                }
            }
            if let s = try? String(contentsOf: f.appendingPathComponent("juft_\(name).txt"), encoding: .utf8) {
                for line in s.split(separator: "\n") {
                    let p = line.split(separator: "\t")
                    if p.count == 3, let n = Int(p[2]) { pairs[String(p[0]), default: [:]][String(p[1])] = n }
                }
            }
        }
        install(raw: Array(text(name).utf16), learned: learned, seeds: seeds, pairs: pairs)
    }

    /// raw — har qatorda bitta söz, köp işlatiliş tartibida.
    func install(raw: [UInt16], learned: [String: Int] = [:], seeds: [String: [String]] = [:],
                 pairs: [String: [String: Int]] = [:]) {
        var starts: [Int] = [], ends: [Int] = []
        var s = 0
        for i in 0...raw.count {
            if i == raw.count || raw[i] == 10 {
                var a = s, b = i
                while a < b, raw[a] == 32 || raw[a] == 13 || raw[a] == 9 { a += 1 }
                while b > a, raw[b - 1] == 32 || raw[b - 1] == 13 || raw[b - 1] == 9 { b -= 1 }
                if b > a { starts.append(a); ends.append(b) }
                s = i + 1
            }
        }
        let n = starts.count
        var order = Array(0..<n)
        raw.withUnsafeBufferPointer { r in
            order.sort { x, y in
                var i = starts[x], j = starts[y]
                let ie = ends[x], je = ends[y]
                while i < ie, j < je {
                    if r[i] != r[j] { return r[i] < r[j] }
                    i += 1
                    j += 1
                }
                return ie - i < je - j
            }
        }
        var c: [UInt16] = []
        c.reserveCapacity(raw.count)
        var o = [0]
        o.reserveCapacity(n + 1)
        var sc: [Int] = []
        sc.reserveCapacity(n)
        for k in order {
            c.append(contentsOf: raw[starts[k]..<ends[k]])
            o.append(c.count)
            sc.append(n - k)
        }

        var tc: [UInt8] = [], to = [0], tw: [Int32] = []
        if withT9 {
            var codes: [UInt8] = [], cs: [Int] = [], ce: [Int] = [], who: [Int32] = []
            for i in 0..<n {
                let from = codes.count
                var ok = true
                for k in o[i]..<o[i + 1] {
                    guard let d = Self.t9Map[c[k]] else { ok = false; break }
                    codes.append(d)
                }
                if ok {
                    cs.append(from)
                    ce.append(codes.count)
                    who.append(Int32(i))
                } else {
                    codes.removeSubrange(from...)
                }
            }
            var idx = Array(0..<who.count)
            codes.withUnsafeBufferPointer { r in
                idx.sort { x, y in
                    var i = cs[x], j = cs[y]
                    while i < ce[x], j < ce[y] {
                        if r[i] != r[j] { return r[i] < r[j] }
                        i += 1
                        j += 1
                    }
                    return ce[x] - i < ce[y] - j
                }
            }
            tc.reserveCapacity(codes.count)
            for k in idx {
                tc.append(contentsOf: codes[cs[k]..<ce[k]])
                to.append(tc.count)
                tw.append(who[k])
            }
        }
        sync {
            chars = c
            off = o
            scores = sc
            t9Chars = tc
            t9Off = to
            t9Word = tw
            boost = max(1000, n / 8)
            user.merge(learned) { a, b in max(a, b) }
            seedNext = seeds
            userNext.merge(pairs) { a, _ in a }
            loaded = true
        }
    }

    // MARK: T9 kodi

    private static let t9Map: [UInt16: UInt8] = {
        var m: [UInt16: UInt8] = [:]
        for (d, letters) in Layouts.t9Letters.enumerated() where d > 0 {
            for u in letters.utf16 { m[u] = UInt8(d) }
        }
        return m
    }()

    /// "salom" → [7,2,5,6,6]; mos kelmasa — nil.
    static func t9Code(_ w: String) -> [UInt8]? {
        var out: [UInt8] = []
        for u in w.utf16 {
            guard let d = t9Map[u] else { return nil }
            out.append(d)
        }
        return out
    }

    // MARK: Yordamçilar

    private func word(_ i: Int) -> String { String(decoding: chars[off[i]..<off[i + 1]], as: UTF16.self) }

    private func lowerBound(_ key: W) -> Int {
        var lo = 0, hi = count
        while lo < hi {
            let mid = (lo + hi) / 2
            if less(mid, key) { lo = mid + 1 } else { hi = mid }
        }
        return lo
    }

    private func less(_ i: Int, _ key: W) -> Bool {
        var a = off[i], k = 0
        let e = off[i + 1]
        while a < e, k < key.count {
            if chars[a] != key[k] { return chars[a] < key[k] }
            a += 1
            k += 1
        }
        return a == e && k < key.count
    }

    private func hasPrefix(_ i: Int, _ key: W) -> Bool {
        let s = off[i]
        if off[i + 1] - s < key.count { return false }
        for k in 0..<key.count where chars[s + k] != key[k] { return false }
        return true
    }

    /// Asosiy luğatdagi örni; bölmasa — -1.
    private func index(_ w: String) -> Int {
        let key = Array(w.utf16)
        let i = lowerBound(key)
        return i < count && off[i + 1] - off[i] == key.count && hasPrefix(i, key) ? i : -1
    }

    func contains(_ w: String) -> Bool { sync { user[w] != nil || index(w) >= 0 } }

    /// Eng yaxşi `max` ta söz (balli kamayiş tartibida).
    private struct Top {
        let max: Int
        var words: [String] = []
        var scores: [Int] = []
        init(_ m: Int) { max = m }

        func accepts(_ s: Int) -> Bool { words.count < max || s > scores[scores.count - 1] }

        mutating func insert(_ w: String, _ s: Int) {
            if let p = words.firstIndex(of: w) {
                if scores[p] >= s { return }
                words.remove(at: p)
                scores.remove(at: p)
            }
            var at = 0
            while at < scores.count, scores[at] >= s { at += 1 }
            if at >= max { return }
            words.insert(w, at: at)
            scores.insert(s, at: at)
            if words.count > max {
                words.removeLast()
                scores.removeLast()
            }
        }
    }

    /// Foydalanuvçi va oldingi söz ballari — asosiy luğatdagi indeks böyiça (tez qidirish uçun).
    private func extras(_ ctx: [String: Int]) -> [Int: Int] {
        var m: [Int: Int] = [:]
        for (w, n) in user {
            let i = index(w)
            if i >= 0 { m[i, default: 0] += n * boost }
        }
        for (w, s) in ctx {
            let i = index(w)
            if i >= 0 { m[i, default: 0] += s }
        }
        return m
    }

    // MARK: Takliflar

    func complete(_ prefix: String, max: Int) -> [String] {
        sync { completeScored(prefix, max, extras([:]), [:]) }
    }

    private func completeScored(_ prefix: String, _ max: Int, _ ex: [Int: Int], _ ctx: [String: Int]) -> [String] {
        if prefix.isEmpty { return [] }
        var top = Top(max)
        let key = Array(prefix.utf16)
        var i = lowerBound(key)
        while i < count, hasPrefix(i, key) {
            let s = scores[i] + (ex[i] ?? 0)
            if top.accepts(s) { top.insert(word(i), s) }
            i += 1
        }
        for (w, n) in user where w.hasPrefix(prefix) && index(w) < 0 {
            top.insert(w, n * boost + (ctx[w] ?? 0))
        }
        return top.words
    }

    /// Yozilayotgan söz uçun takliflar: boşlanişni tugatiş + xatoni tuzatiş + oldingi söz.
    /// digraphs — özbekça "sh" → "ş", "ch" → "ç" (eski yoziş).
    func suggest(_ typed: String, prev: String, digraphs: Bool, max: Int) -> [String] {
        sync {
            if typed.isEmpty { return [] }
            let ctx = contextScores(prev)
            let ex = extras(ctx)
            var out: [String] = []
            var conv: String? = digraphs ? Self.uzDigraphs(typed) : nil
            if conv == typed { conv = nil }
            if let c = conv, contains(c) { out.append(c) }

            let comp = completeScored(typed, max, ex, ctx)
            if let c = conv {
                for w in completeScored(c, max, ex, ctx) where !out.contains(w) && out.count < max { out.append(w) }
            }
            let known = contains(typed)
            var fix = typed.utf16.count >= 3 && !known ? corrections(typed, max + 2, ex, ctx) : []
            fix.removeAll { comp.contains($0) || out.contains($0) }

            var ci = 0, fi = 0
            let fixFirst = !fix.isEmpty && (comp.isEmpty
                || (!known && freq(fix[0], ctx) > freq(comp[0], ctx) * 4))
            var turnFix = fixFirst
            while out.count < max, ci < comp.count || fi < fix.count {
                let w: String
                if turnFix, fi < fix.count { w = fix[fi]; fi += 1 }
                else if ci < comp.count { w = comp[ci]; ci += 1 }
                else { w = fix[fi]; fi += 1 }
                if !out.contains(w) { out.append(w) }
                if !known { turnFix.toggle() }
            }
            return out
        }
    }

    private func freq(_ w: String, _ ctx: [String: Int]) -> Int {
        let i = index(w)
        return (i >= 0 ? scores[i] : 0) + (user[w] ?? 0) * boost + (ctx[w] ?? 0)
    }

    static func uzDigraphs(_ s: String) -> String {
        s.replacingOccurrences(of: "sh", with: "ş").replacingOccurrences(of: "ch", with: "ç")
    }

    private func contextScores(_ prev: String) -> [String: Int] {
        if prev.isEmpty { return [:] }
        var m: [String: Int] = [:]
        let big = boost * 60
        if let s = seedNext[prev] {
            for (i, w) in s.enumerated() { m[w] = big - i * (big / 40) }
        }
        if let u = userNext[prev] {
            for (w, n) in u { m[w, default: 0] += big + n * boost * 10 }
        }
        return m
    }

    // MARK: Xatoni tuzatiş (Damerau–Levenştayn, narxlar 2 barobar)

    private func corrections(_ typed: String, _ max: Int, _ ex: [Int: Int], _ ctx: [String: Int]) -> [String] {
        let a = Array(typed.utf16)
        let n = a.count
        if n > 40 { return [] }
        let maxS = n <= 4 ? 2 : (n <= 6 ? 3 : (n <= 9 ? 4 : 5))
        var top = Top(max)
        var dist = Distance(typed: a, maxS: maxS)
        chars.withUnsafeBufferPointer { c in
            for k in 0..<count {
                let s = off[k], len = off[k + 1] - s
                guard let cost = dist.cost(c.baseAddress! + s, len) else { continue }
                let score = (12 - cost) * 40_000_000 + min(scores[k] + (ex[k] ?? 0), 39_999_999)
                if top.accepts(score) { top.insert(word(k), score) }
            }
        }
        for (w, u) in user where index(w) < 0 {
            let cw = Array(w.utf16)
            let cost = cw.withUnsafeBufferPointer { dist.cost($0.baseAddress!, cw.count) }
            if let cost = cost {
                top.insert(w, (12 - cost) * 40_000_000 + min(u * boost + (ctx[w] ?? 0), 39_999_999))
            }
        }
        return top.words
    }

    private struct Distance {
        let a: [UInt16]
        let maxS: Int
        var pp: [Int], p: [Int], c: [Int]

        init(typed: [UInt16], maxS: Int) {
            a = typed
            self.maxS = maxS
            pp = [Int](repeating: 0, count: typed.count + 2)
            p = pp
            c = pp
        }

        /// Luğat sözi yozilganga yetarliça yaqin bölsa — narxi, bölmasa — nil.
        mutating func cost(_ w: UnsafePointer<UInt16>, _ wlen: Int) -> Int? {
            let n = a.count
            if wlen < n - 2 || wlen == 0 { return nil }
            let w0 = w[0]
            if w0 != a[0] && !Lugat.similar(w0, a[0]) && !(n > 1 && w0 == a[1]) { return nil }
            let len = min(wlen, n + maxS / 2 + 1)
            for j in 0...n { p[j] = j * 2 }
            var prefMin = Int.max, cut = false
            var wPrev: UInt16 = 0
            for i in 1...len {
                let wc = w[i - 1]
                c[0] = i * 2
                var rowMin = c[0]
                for j in 1...n {
                    let ac = a[j - 1]
                    var v = p[j - 1] + (wc == ac ? 0 : (Lugat.similar(wc, ac) ? 1 : 2))
                    v = min(v, p[j] + 2, c[j - 1] + 2)
                    if i > 1, j > 1, wc == a[j - 2], wPrev == ac, wc != ac { v = min(v, pp[j - 2] + 2) }
                    // eski yoziş: "sh" → ş, "ch" → ç
                    if j > 1, ac == 0x68, (wc == 0x15F && a[j - 2] == 0x73) || (wc == 0xE7 && a[j - 2] == 0x63) {
                        v = min(v, p[j - 2] + 1)
                    }
                    c[j] = v
                    rowMin = min(rowMin, v)
                }
                if i >= n - 1 { prefMin = min(prefMin, c[n]) }
                swap(&pp, &p)
                swap(&p, &c)
                wPrev = wc
                if rowMin > maxS { cut = true; break }
            }
            let full = cut || wlen > len ? maxS + 1 : p[n]
            if full <= maxS { return full }
            if wlen > n, prefMin <= maxS - 1 { return prefMin + 2 }
            return nil
        }
    }

    /// Köp adaştiriladigan harflar.
    private static let similarPairs: Set<UInt32> = {
        var s = Set<UInt32>()
        for p in ["oö", "gğ", "sş", "cç", "iı", "uú", "aá", "nń", "её", "ьъ", "xh", "qk"] {
            let u = Array(p.utf16).map(UInt32.init)
            s.insert(u[0] << 16 | u[1])
            s.insert(u[1] << 16 | u[0])
        }
        return s
    }()

    @inline(__always)
    static func similar(_ x: UInt16, _ y: UInt16) -> Bool {
        x != y && similarPairs.contains(UInt32(x) << 16 | UInt32(y))
    }

    // MARK: T9

    func t9(_ seq: [UInt8], max: Int, prev: String = "") -> [String] {
        sync {
            if seq.isEmpty { return [] }
            let ctx = contextScores(prev), ex = extras(ctx)
            let big = Int(Int32.max)
            var top = Top(max)
            var lo = 0, hi = t9Word.count
            while lo < hi {
                let mid = (lo + hi) / 2
                if t9Chars[t9Off[mid]..<t9Off[mid + 1]].lexicographicallyPrecedes(seq) { lo = mid + 1 } else { hi = mid }
            }
            while lo < t9Word.count, t9Chars[t9Off[lo]..<t9Off[lo + 1]].starts(with: seq) {
                let wi = Int(t9Word[lo])
                var s = scores[wi] + (ex[wi] ?? 0)
                if t9Off[lo + 1] - t9Off[lo] == seq.count { s += big }
                if top.accepts(s) { top.insert(word(wi), s) }
                lo += 1
            }
            for (w, n) in user where index(w) < 0 {
                if let code = Self.t9Code(w), code.starts(with: seq) {
                    top.insert(w, n * boost + (ctx[w] ?? 0) + (code.count == seq.count ? big : 0))
                }
            }
            return top.words
        }
    }

    // MARK: Keyingi söz

    func next(_ prev: String, max: Int) -> [String] {
        sync {
            var top = Top(max)
            for (w, n) in userNext[prev] ?? [:] { top.insert(w, 1000 + n * 100) }
            let s = seedNext[prev]
            for (i, w) in (s ?? []).enumerated() { top.insert(w, 500 - i) }
            var out = top.words
            // "Assalomu alaykum" kabi turğun iboralarga heç narsa qöşilmaydi.
            let fixed = prev == "assalomu" || prev == "vaalaykum"
            if out.count < max, !(fixed && s != nil) {
                for w in fallback(prev) where out.count < max && w != prev && !out.contains(w) { out.append(w) }
            }
            return out
        }
    }

    /// Özbekça qöşimçalar va ulardan keyin tez-tez keladigan sözlar (uzun qöşimçalar oldinda).
    private static let uzEndings: [(String, [String])] = [
        ("moqçiman", ["lekin", "agar", "va"]),
        ("moqçi", ["bölsangiz", "edim", "bölgan"]),
        ("yapman", ["hozir", "lekin", "va"]),
        ("yapti", ["hozir", "lekin", "va"]),
        ("yapsiz", ["hozir", "bugun", "ham"]),
        ("ganda", ["ham", "men", "u"]),
        ("gandan", ["keyin", "söng", "ham"]),
        ("kandan", ["keyin", "söng", "ham"]),
        ("qandan", ["keyin", "söng", "ham"]),
        ("larni", ["ham", "olib", "körib"]),
        ("ning", ["özi", "ham", "hammasi"]),
        ("aman", ["keyin", "hozir", "va"]),
        ("yman", ["keyin", "hozir", "va"]),
        ("amiz", ["keyin", "birga", "va"]),
        ("dim", ["lekin", "endi", "va"]),
        ("dik", ["lekin", "endi", "va"]),
        ("dingiz", ["rahmat", "lekin", "endi"]),
        ("adi", ["lekin", "keyin", "va"]),
        ("ydi", ["lekin", "keyin", "va"]),
        ("gan", ["edi", "ekan", "bölsa"]),
        ("kan", ["edi", "ekan", "bölsa"]),
        ("qan", ["edi", "ekan", "bölsa"]),
        ("dan", ["keyin", "ham", "boşlab"]),
        ("iş", ["kerak", "uçun", "mumkin"]),
        ("ib", ["bering", "keldim", "ketdi"]),
        ("ni", ["ham", "olib", "körib"]),
        ("ga", ["ham", "keldim", "boraman"]),
        ("da", ["ham", "bor", "edi"]),
        ("sa", ["ham", "kerak", "yaxşi"]),
    ]

    private func fallback(_ prev: String) -> [String] {
        switch name {
        case "uz":
            for (e, list) in Self.uzEndings where prev.count >= e.count + 2 && prev.hasSuffix(e) { return list }
            return ["ham", "va", "bilan", "uçun"]
        case "kaa": return ["hám", "menen", "ushın", "da"]
        case "en": return ["and", "is", "to", "the"]
        case "ru": return ["и", "в", "не", "на"]
        default: return []
        }
    }

    // MARK: Örganiş

    func learn(_ w: String) {
        if w.count < 2 || w.count > 40 { return }
        sync {
            user[w] = min((user[w] ?? 0) + 1, 50)
            dirty = true
        }
    }

    func learnPair(_ prev: String, _ w: String) {
        if prev.isEmpty || w.isEmpty || prev.count > 40 || w.count > 40 { return }
        sync {
            var m = userNext[prev] ?? [:]
            if m.isEmpty, userNext.count > 20000 { return }
            m[w] = min((m[w] ?? 0) + 1, 50)
            if m.count > 12, let least = m.filter({ $0.key != w }).min(by: { $0.value < $1.value }) {
                m[least.key] = nil
            }
            userNext[prev] = m
            dirty = true
        }
    }

    func clearLearned(folder: URL) {
        sync {
            user = [:]
            userNext = [:]
            dirty = false
        }
        try? FileManager.default.removeItem(at: folder.appendingPathComponent("user_\(name).txt"))
        try? FileManager.default.removeItem(at: folder.appendingPathComponent("juft_\(name).txt"))
    }

    /// Fon oqimida çaqiriladi.
    func save(folder: URL) {
        let data: (String, String)? = sync {
            if !dirty { return nil }
            dirty = false
            let u = user.map { "\($0.key)\t\($0.value)\n" }.joined()
            let p = userNext.map { k, v in v.map { "\(k)\t\($0.key)\t\($0.value)\n" }.joined() }.joined()
            return (u, p)
        }
        guard let d = data else { return }
        do {
            try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
            try d.0.write(to: folder.appendingPathComponent("user_\(name).txt"), atomically: true, encoding: .utf8)
            try d.1.write(to: folder.appendingPathComponent("juft_\(name).txt"), atomically: true, encoding: .utf8)
        } catch {
            sync { dirty = true }   // keyingi safar yana urinamiz
        }
    }

    // MARK: Söz çizib yoziş (SHARK² usuli, soddalaştirilgan)

    private static let gn = 40

    func glide(_ path: [CGPoint], centers: [UInt16: CGPoint], keyW: CGFloat, prev: String, max: Int) -> [String] {
        sync {
            guard path.count >= 2, !centers.isEmpty, keyW > 0 else { return [] }
            let userLen = Self.length(path)
            if userLen < keyW * 0.8 { return [] }
            let upath = Self.resample(path, Self.gn)
            let ctx = contextScores(prev), ex = extras(ctx)
            func near(_ p: CGPoint) -> Set<UInt16> {
                Set(centers.filter { hypot($0.value.x - p.x, ($0.value.y - p.y) * 0.8) <= keyW * 1.25 }.keys)
            }
            let starts = near(path[0]), ends = near(path[path.count - 1])
            if starts.isEmpty || ends.isEmpty { return [] }
            let maxLog = log(1 + Double(count) + Double(boost) * 50)
            var best: [(String, Double)] = []

            func consider(_ w: ArraySlice<UInt16>, _ f: Int, _ text: () -> String) {
                guard let cost = Self.glideCost(w, f, ends, centers, keyW, upath, userLen, maxLog) else { return }
                if best.count == max, cost >= best[max - 1].1 { return }
                let at = best.firstIndex { $0.1 > cost } ?? best.count
                best.insert((text(), cost), at: at)
                if best.count > max { best.removeLast() }
            }
            for f in starts {
                var i = lowerBound([f])
                while i < count, chars[off[i]] == f {
                    consider(chars[off[i]..<off[i + 1]], scores[i] + (ex[i] ?? 0)) { word(i) }
                    i += 1
                }
            }
            for (w, n) in user where index(w) < 0 {
                let u = Array(w.utf16)
                if let f = u.first, starts.contains(f) { consider(u[...], n * boost + (ctx[w] ?? 0)) { w } }
            }
            return best.map { $0.0 }
        }
    }

    private static func glideCost(_ w: ArraySlice<UInt16>, _ freq: Int, _ ends: Set<UInt16>,
                                  _ centers: [UInt16: CGPoint], _ keyW: CGFloat, _ user: [CGPoint],
                                  _ userLen: CGFloat, _ maxLog: Double) -> Double? {
        guard w.count >= 2, w.count <= 30, ends.contains(w.last!) else { return nil }
        var ideal: [CGPoint] = []
        var last: UInt16 = 0
        for u in w where u != last {
            guard let c = centers[u] else { return nil }
            ideal.append(c)
            last = u
        }
        if ideal.count < 2 { return nil }
        let ratio = userLen / Swift.max(1, length(ideal))
        if ratio < 0.55 || ratio > 1.9 { return nil }
        // Har harf barmoq yöli yaqinidan ötgan bölişi kerak
        let tol = keyW * 0.95
        for k in ideal.dropFirst().dropLast() where !user.contains(where: { hypot($0.x - k.x, $0.y - k.y) <= tol }) {
            return nil
        }
        let ip = resample(ideal, gn)
        var sum: CGFloat = 0
        for k in 0..<gn { sum += hypot(ip[k].x - user[k].x, ip[k].y - user[k].y) }
        let shape = Double(sum / CGFloat(gn) / keyW)
        return shape + 0.45 * (1 - log(1 + Double(freq)) / maxLog)
    }

    private static func length(_ p: [CGPoint]) -> CGFloat {
        var s: CGFloat = 0
        for i in 1..<p.count { s += hypot(p[i].x - p[i - 1].x, p[i].y - p[i - 1].y) }
        return s
    }

    /// Yölni teng oraliqli `n` nuqtaga keltiriş.
    static func resample(_ p: [CGPoint], _ n: Int) -> [CGPoint] {
        let total = length(p)
        if total <= 0 { return Array(repeating: p[0], count: n) }
        let step = total / CGFloat(n - 1)
        var out: [CGPoint] = []
        out.reserveCapacity(n)
        var seg = 1
        var start: CGFloat = 0
        for k in 0..<n {
            let target = CGFloat(k) * step
            var sl = hypot(p[seg].x - p[seg - 1].x, p[seg].y - p[seg - 1].y)
            while seg < p.count - 1, start + sl < target {
                start += sl
                seg += 1
                sl = hypot(p[seg].x - p[seg - 1].x, p[seg].y - p[seg - 1].y)
            }
            let t = sl > 0 ? Swift.min(1, Swift.max(0, (target - start) / sl)) : 0
            out.append(CGPoint(x: p[seg - 1].x + (p[seg].x - p[seg - 1].x) * t,
                               y: p[seg - 1].y + (p[seg].y - p[seg - 1].y) * t))
        }
        return out
    }
}
