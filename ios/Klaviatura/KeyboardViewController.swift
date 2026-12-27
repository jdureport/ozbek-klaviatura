import UIKit

/// Klaviatura: tugma bosişlarini matnga aylantiradi (KlaviaturaService.java bilan bir xil mantiq).
final class KeyboardViewController: UIInputViewController, KeyboardViewDelegate {

    // MARK: Luğatlar

    private static var dicts: [String: Lugat] = [:]
    private static let io = DispatchQueue(label: "lugat", qos: .userInitiated)
    private static var folder: URL { FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0] }

    private func dictionary(_ name: String) -> Lugat {
        if let d = Self.dicts[name] { return d }
        // Xotira çeklangan: bir vaqtda faqat joriy til luğati turadi.
        for d in Self.dicts.values { Self.io.async { d.save(folder: Self.folder) } }
        let d = Lugat(name: name, withT9: name == "uz")
        Self.dicts = [name: d]
        Self.io.async { [weak self] in
            d.load(bundle: .main, folder: Self.folder)
            DispatchQueue.main.async { self?.refreshSuggestions() }
        }
        return d
    }

    private func saveDictionaries() {
        for d in Self.dicts.values { Self.io.async { d.save(folder: Self.folder) } }
    }

    // MARK: Holat

    private enum Panel { case none, menu, clip, emoji, langs, themes, settings }

    private let kb = KeyboardView()
    private let globeButton = UIButton(type: .custom)
    private var heightC: NSLayoutConstraint!

    private var lang = Lang("uz")
    private var dict: Lugat!
    private var panel = Panel.none
    private var symbols = false
    private var pad = false             // raqamli klaviatura
    private var webField = false
    private var fieldType: UIKeyboardType?
    private var suggestOn = true
    private var learnOn = true
    private var shift = Shift.off { didSet { kb.shift = shift } }
    private var lastShift = 0.0, lastSpace = 0.0
    private var autoSpace = false
    private var shown: [String] = []    // takliflar (kiçik harfda)
    private var repeatTimer: Timer?
    private var clearArmed = false      // "Örganganini tozalaş" ikkinçi bosişni kutmoqda
    private var lastEdit = 0.0          // özimiz matnni özgartirgan vaqt

    // T9
    private var seq: [UInt8] = []
    private var cands: [String] = []
    private var composed = ""           // matnga qöyilgan, hali tugallanmagan söz
    private var raw = ""
    private var capFirst = false, capAll = false
    private var t9Prev = ""
    private var tapDigit = 0, tapIndex = 0, tapTime = 0.0
    private var punctTime = 0.0, punctIndex = -1

    // Çizib yoziş
    private var glideAlts: [String] = []
    private var glideWord = ""
    private var glideCase = Shift.off

    // Yangi alifboga öğirişni bekor qiliş: (eski matn, yangi matn)
    private var undo: (old: String, new: String)?

    // Emoji
    private var emojiCat = 1
    private var emojiQuery: String?     // nil — qidiruv yöq

    // ⌫ ni surib öçiriş
    private var delCount = 0

    // Bufer (faqat xotirada)
    private static var clips: [String] = []
    private static var clipChange = -1
    private var clipItems: [String] = []

    private var proxy: UITextDocumentProxy { textDocumentProxy }
    private var before: String { (proxy.documentContextBeforeInput ?? "").precomposedStringWithCanonicalMapping }
    private var now: Double { ProcessInfo.processInfo.systemUptime }
    private var letters: Bool { panel == .none && !symbols && !pad }
    private var t9Layout: Bool { lang.t9 && letters && emojiQuery == nil }

    // MARK: Hayot sikli

    override func viewDidLoad() {
        super.viewDidLoad()
        kb.delegate = self
        kb.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(kb)
        NSLayoutConstraint.activate([
            kb.leftAnchor.constraint(equalTo: view.leftAnchor), kb.rightAnchor.constraint(equalTo: view.rightAnchor),
            kb.topAnchor.constraint(equalTo: view.topAnchor), kb.bottomAnchor.constraint(equalTo: view.bottomAnchor)])
        heightC = view.heightAnchor.constraint(equalToConstant: 300)
        heightC.priority = UILayoutPriority(999)
        heightC.isActive = true

        // 🌐 — tizim tugmasi: bosilsa keyingi klaviatura, bosib turilsa röyxat çiqadi.
        globeButton.addTarget(self, action: #selector(handleInputModeList(from:with:)), for: .allTouchEvents)
        globeButton.accessibilityLabel = "Boşqa klaviatura"
        kb.addSubview(globeButton)
        kb.onLayout = { [weak self] in
            guard let self = self else { return }
            let r = self.kb.rect(of: .globe)
            self.globeButton.isHidden = r == nil
            self.globeButton.frame = r ?? .zero
        }
        selectLang(Prefs.currentLang)
    }

    override func viewWillAppear(_ animated: Bool) {
        super.viewWillAppear(animated)
        startField()
    }

    override func viewDidAppear(_ animated: Bool) {
        super.viewDidAppear(animated)
        // Çetdagi tugmalar (q, a, p, l) tizim işoralarini kutib qolmasin
        view.window?.gestureRecognizers?.forEach { $0.delaysTouchesBegan = false }
    }

    override func viewWillDisappear(_ animated: Bool) {
        super.viewWillDisappear(animated)
        stopRepeat()
        finishComposing()
        saveDictionaries()
    }

    override func viewWillLayoutSubviews() {
        super.viewWillLayoutSubviews()
        updateHeight()
    }

    override func traitCollectionDidChange(_ previous: UITraitCollection?) {
        super.traitCollectionDidChange(previous)
        applyTheme()
    }

    private func startField() {
        resetComposing()
        panel = .none
        symbols = false
        emojiQuery = nil
        undo = nil
        glideAlts = []
        autoSpace = false
        shift = .off
        fieldType = nil
        readField()
        applyTheme()
        applyLayer()
        updateAutoCaps()
        refreshSuggestions()
    }

    private func readField() {
        let type = proxy.keyboardType ?? .default
        if type != fieldType {
            // Faqat boşqa turdagi maydonga ötilganda: foydalanuvçi qölda tanlagan qatlam saqlanadi.
            fieldType = type
            pad = [.numberPad, .decimalPad, .asciiCapableNumberPad, .numbersAndPunctuation, .phonePad].contains(type)
        }
        webField = [.emailAddress, .URL].contains(type)
        let secure = proxy.isSecureTextEntry ?? false
        suggestOn = Prefs.suggestions && !secure
        learnOn = suggestOn && !webField
        kb.previewOn = Prefs.keyPreview && !secure
        switch proxy.returnKeyType ?? .default {
        case .go: kb.enterLabel = "Ötiş"
        case .search, .google, .yahoo: kb.enterLabel = "Qidir"
        case .send: kb.enterLabel = "Yubor"
        case .next, .continue: kb.enterLabel = "Keyingi"
        case .done: kb.enterLabel = "Tayyor"
        case .join, .route: kb.enterLabel = "Ötiş"
        default: kb.enterLabel = nil
        }
    }

    private func applyTheme() {
        let night = proxy.keyboardAppearance == .dark || traitCollection.userInterfaceStyle == .dark
        kb.theme = Theme(Prefs.theme, night: night)
        view.backgroundColor = kb.theme.bg.last
    }

    private func updateHeight() {
        let screen = view.window?.windowScene?.screen.bounds ?? UIScreen.main.bounds
        let landscape = screen.width > screen.height
        kb.setRowHeight((landscape ? 37 : 52) * Prefs.heightScale)
        if heightC.constant != kb.totalHeight { heightC.constant = kb.totalHeight }
    }

    override func textDidChange(_ textInput: UITextInput?) {
        super.textDidChange(textInput)
        if !composed.isEmpty {
            // Foydalanuvçi kursorni boşqa joyga surdi — söz tugadi.
            if now - lastEdit > 0.3, !before.hasSuffix(composed) { resetComposing() } else { return }
        }
        let old = (pad, webField)
        readField()
        if old != (pad, webField) { applyLayer() }
        updateAutoCaps()
        refreshSuggestions()
    }

    // MARK: Til va qatlam

    private func selectLang(_ id: String) {
        lang = Lang(Prefs.enabledLangs.contains(id) ? id : Prefs.enabledLangs[0])
        Prefs.currentLang = lang.id
        dict = dictionary(lang.dict)
        applyLayer()
    }

    private func nextLang(_ dir: Int) {
        finishComposing()
        let all = Prefs.enabledLangs
        guard all.count > 1 else { return }
        let i = all.firstIndex(of: lang.id) ?? 0
        selectLang(all[(i + dir + all.count) % all.count])
        updateAutoCaps()
        refreshSuggestions()
    }

    private func applyLayer() {
        let globe = needsInputModeSwitchKey
        var plain = true
        var l = lang
        let rows: Rows
        switch panel {
        case .menu: rows = menuRows()
        case .clip: rows = clipRows()
        case .emoji: rows = emojiRows()
        case .langs, .themes, .settings: rows = optionRows()
        case .none:
            if emojiQuery != nil {
                if lang.t9 { l = Lang("uz") }
                rows = l.letters(web: false, globe: globe)
                plain = false
            } else if pad {
                rows = Layouts.numberPad(lang.t9 ? "T9" : lang.abc)
            } else if symbols {
                rows = Layouts.symbols(lang.abc, globe: globe)
            } else {
                rows = lang.letters(web: webField, globe: globe)
                plain = false
            }
        }
        kb.menuOpen = [.menu, .langs, .themes, .settings].contains(panel)
        kb.oneHand = Prefs.oneHand
        kb.setRows(rows, plain: plain, lang: l)
        kb.spaceLabel = Prefs.enabledLangs.count > 1 ? "◂  \(l.label)  ▸" : l.label
        kb.modeLabel = Prefs.t9Predictive ? "T9" : "abc"
        kb.glideEnabled = Prefs.glide && suggestOn && letters && !lang.t9 && emojiQuery == nil
        updateHeight()
    }

    private func open(_ p: Panel) {
        finishComposing()
        clearArmed = false
        panel = p
        if p == .emoji { emojiCat = Prefs.recentEmoji.isEmpty ? 1 : 0 }
        if p == .clip { captureClip() }
        applyLayer()
        updateAutoCaps()
        refreshSuggestions()
    }

    // MARK: Panellar

    private func menuRows() -> Rows {
        let names = ["Bufer", "Alifboga öğiriş", "Emoji", "Bir qöl", "Raqamlar", "Tillar", "Mavzular", "Sozlamalar"]
        let tiles = names.enumerated().map { i, n -> Key in
            let k = Key(.menu(Key.Menu(rawValue: i)!), n)
            k.rowScale = 1.9
            k.on = i == Key.Menu.oneHand.rawValue && Prefs.oneHand != 0
            return k
        }
        return [Array(tiles[0..<4]), Array(tiles[4..<8]), [Key(.toLetters, "Klaviaturaga qaytiş", width: 4)]]
    }

    private func optionRows() -> Rows {
        func opt(_ id: String, _ name: String, _ sub: String?, _ on: Bool) -> Key {
            let k = Key(.option(id), name, alt: sub)
            k.on = on
            return k
        }
        func onOff(_ id: String, _ name: String, _ on: Bool) -> Key { opt(id, name, on ? "Yoqilgan" : "Öçirilgan", on) }
        var keys: [Key]
        var cols = 3
        switch panel {
        case .langs:
            cols = 2
            keys = Lang.all.map { onOff("til:\($0)", Lang.settingsName($0), Prefs.enabledLangs.contains($0)) }
        case .themes:
            keys = Theme.presets.map { opt("mavzu:\($0.id)", $0.name, nil, Prefs.theme == $0.id) }
        default:
            keys = [onOff("raqam", "Raqamlar qatori", Prefs.numberRow),
                    onOff("w", "W tugmasi", Prefs.wKey),
                    opt("balandlik", "Balandlik", ["Ixçam", "Oddiy", "Baland"][max(0, min(2, Prefs.height))], false),
                    onOff("taklif", "Takliflar", Prefs.suggestions),
                    onOff("emoji", "Emoji taklifi", Prefs.emojiSuggest),
                    onOff("chizish", "Çizib yoziş", Prefs.glide),
                    onOff("korinish", "Harf körinişi", Prefs.keyPreview),
                    opt("tozalash", clearArmed ? "Yana bosing" : "Yangi sözlar", clearArmed ? "Hammasi öçadi" : "Örganganini tozalaş", false)]
        }
        var rows: Rows = stride(from: 0, to: keys.count, by: cols).map { Array(keys[$0..<min($0 + cols, keys.count)]) }
        rows.append([Key(.toLetters, "Klaviaturaga qaytiş", width: CGFloat(cols))])
        return rows
    }

    private func pickOption(_ id: String) {
        let p = id.split(separator: ":").map(String.init)
        if id != "tozalash" { clearArmed = false }
        switch p[0] {
        case "til":
            var off = Prefs.disabledLangs
            if let i = off.firstIndex(of: p[1]) { off.remove(at: i) }
            else if Prefs.enabledLangs.count > 1 { off.append(p[1]) }   // bittasi doim qoladi
            Prefs.disabledLangs = off
            if !Prefs.enabledLangs.contains(lang.id) { selectLang(Prefs.enabledLangs[0]) }
        case "mavzu":
            Prefs.theme = p[1]
            applyTheme()
        case "raqam": Prefs.numberRow.toggle()
        case "w": Prefs.wKey.toggle()
        case "balandlik": Prefs.height = (Prefs.height + 1) % 3
        case "taklif": Prefs.suggestions.toggle()
        case "emoji": Prefs.emojiSuggest.toggle()
        case "chizish": Prefs.glide.toggle()
        case "korinish": Prefs.keyPreview.toggle()
        case "tozalash":
            if clearArmed {
                for name in ["uz", "kaa", "en", "ru"] {
                    (Self.dicts[name] ?? Lugat(name: name, withT9: false)).clearLearned(folder: Self.folder)
                }
            }
            clearArmed.toggle()
        default: break
        }
        readField()
        applyLayer()
    }

    private func emojiRows() -> Rows {
        let list = Emoji.category(emojiCat)
        var rows: Rows = (0..<4).map { r in
            (0..<8).map { c in Key(.emoji, r * 8 + c < list.count ? list[r * 8 + c] : "", width: 1.25) }
        }
        var bottom = [Key(.toLetters, lang.abc), Key(.emojiSearch)]
        for (i, e) in Emoji.icons.enumerated() {
            let k = Key(.emojiCat, e)
            k.index = i
            k.on = i == emojiCat
            bottom.append(k)
        }
        rows.append(bottom + [Key(.delete)])
        return rows
    }

    /// Buferni oçganda joriy nusxani röyxatga qöşiş. «Full Access» bölmasa iOS ruxsat bermaydi.
    private func captureClip() {
        guard hasFullAccess else { return }
        let b = UIPasteboard.general
        guard b.changeCount != Self.clipChange else { return }
        Self.clipChange = b.changeCount
        guard b.hasStrings, let s = b.string, !s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return }
        Self.clips.removeAll { $0 == s }
        Self.clips.insert(s, at: 0)
        Self.clips = Array(Self.clips.prefix(20))
    }

    private func clipRows() -> Rows {
        let pins = Prefs.pinned
        clipItems = pins + Self.clips.filter { !pins.contains($0) }
        func note(_ s: String) -> [Key] {
            let k = Key(.clip, s, width: 2)
            k.index = -1
            return [k]
        }
        var rows: Rows
        if clipItems.isEmpty {
            rows = hasFullAccess
                ? [note("Bufer böş. Nusxalangan matnlar şu yerda çiqadi"), note(""), note("")]
                : [note("Bufer uçun ruxsat kerak:"), note("Sozlamalar → Klaviaturalar → Özbek"),
                   note("«Allow Full Access»ni yoqing")]
        } else {
            rows = (0..<3).map { r in
                (0..<2).map { c in
                    let i = r * 2 + c
                    let k = Key(.clip, i < clipItems.count ? clipItems[i] : "")
                    k.index = i < clipItems.count ? i : -1
                    k.on = i < pins.count
                    return k
                }
            }
        }
        rows.append([Key(.toLetters, lang.abc), Key(.clipClear, "Tozalaş")])
        return rows
    }

    // MARK: Tugmalar

    func keyDown(_ k: Key) {
        UIDevice.current.playInputClick()
        if k.kind == .delete {
            if !glideAlts.isEmpty, before.hasSuffix(glideWord + " ") {
                // Çizilgan söz darhol keyin ⌫ bosilsa — butun söz öçadi
                delete(glideWord.count + 1)
                glideAlts = []
                refreshSuggestions()
                return
            }
            deleteOne()
            stopRepeat()
            repeatTimer = Timer.scheduledTimer(withTimeInterval: 0.4, repeats: false) { [weak self] _ in
                self?.repeatTimer = Timer.scheduledTimer(withTimeInterval: 0.06, repeats: true) { [weak self] _ in self?.deleteOne() }
            }
        }
        if k.kind != .suggestion {
            glideAlts = []
            if undo != nil, k.kind != .toolConvert {
                undo = nil
                refreshSuggestions()
            }
        }
    }

    func keyUp(_ k: Key) { if k.kind == .delete { stopRepeat() } }

    private func stopRepeat() {
        repeatTimer?.invalidate()
        repeatTimer = nil
    }

    func keyTap(_ k: Key) {
        if k.kind != .t9 { punctIndex = -1 }
        let auto = autoSpace
        autoSpace = false
        if emojiQuery != nil {
            switch k.kind {
            case .toSymbols, .emojiKey, .enter:
                emojiQuery = nil
                open(.emoji)
                return
            case .space:
                if emojiQuery != "" { emojiQuery! += " " }
                refreshSuggestions()
                return
            default: break
            }
        }
        switch k.kind {
        case .char: type(k.text, auto)
        case .t9: digit(Int(k.text)!)
        case .shift: tapShift()
        case .space: space()
        case .enter:
            finishComposing()
            learnWord()
            insert("\n")
            updateAutoCaps()
            refreshSuggestions()
        case .toSymbols:
            finishComposing()
            symbols = true
            applyLayer()
            refreshSuggestions()
        case .toLetters:
            symbols = false
            if panel == .none { pad = false }
            open(.none)
        case .emojiKey: open(.emoji)
        case .emoji:
            if !k.text.isEmpty {
                insert(k.text)
                Emoji.addRecent(k.text)
            }
        case .emojiCat:
            emojiCat = k.index
            applyLayer()
        case .emojiSearch:
            emojiQuery = ""
            shift = .off
            open(.none)
        case .t9mode:
            finishComposing()
            Prefs.t9Predictive.toggle()
            applyLayer()
        case .suggestion: pick(k.index)
        case .more: open(panel == .none || panel == .emoji || panel == .clip ? .menu : .none)
        case .hide: dismissKeyboard()
        case .toolClip: open(.clip)
        case .toolConvert: convert()
        case .toolOneHand: setOneHand(Prefs.oneHand == 0 ? 2 : 0)
        case .toolSettings: open(.settings)
        case .oneHandSwap: setOneHand(Prefs.oneHand == 2 ? 1 : 2)
        case .oneHandExit: setOneHand(0)
        case .clip:
            if clipItems.indices.contains(k.index) {
                insert(clipItems[k.index])
                open(.none)
            }
        case .clipClear:
            Self.clips = []
            applyLayer()
        case .option(let id): pickOption(id)
        case .menu(let m):
            switch m {
            case .clip: open(.clip)
            case .convert:
                open(.none)
                convert()
            case .emoji: open(.emoji)
            case .oneHand:
                open(.none)
                setOneHand(Prefs.oneHand == 0 ? 2 : 0)
            case .numbers:
                pad = true
                symbols = false
                open(.none)
            case .langs: open(.langs)
            case .themes: open(.themes)
            case .settings: open(.settings)
            }
        case .delete, .globe: break
        }
    }

    func keyLongPress(_ k: Key) -> Bool {
        switch k.kind {
        case .char:
            guard let a = k.alt, emojiQuery == nil else { return false }
            let t = letters && shift != .off ? lang.upper(a) : a
            if !lang.isWordChar(t.first!) { learnWord() }
            insert(t)
            if shift == .once { shift = .off }
            refreshSuggestions()
            return true
        case .t9:
            finishComposing()
            insert(k.text)
            return true
        case .toSymbols:
            finishComposing()
            pad = true
            symbols = false
            applyLayer()
            return true
        case .shift:
            shift = .lock
            return true
        case .clip:
            guard clipItems.indices.contains(k.index) else { return false }
            let t = clipItems[k.index]
            var pins = Prefs.pinned
            if let i = pins.firstIndex(of: t) { pins.remove(at: i) } else { pins.insert(t, at: 0) }
            Prefs.pinned = Array(pins.prefix(10))
            applyLayer()
            return true
        default: return false
        }
    }

    func spaceSwipe(_ dir: Int) { if emojiQuery == nil { nextLang(dir) } }

    func moveCursor(_ steps: Int) {
        finishComposing()
        proxy.adjustTextPosition(byCharacterOffset: steps)
    }

    private func setOneHand(_ side: Int) {
        Prefs.oneHand = side
        kb.oneHand = side
    }

    // MARK: Matn

    private func insert(_ s: String) {
        lastEdit = now
        proxy.insertText(s)
    }

    private func delete(_ n: Int) {
        lastEdit = now
        for _ in 0..<n { proxy.deleteBackward() }
    }

    private func type(_ text: String, _ auto: Bool) {
        if emojiQuery != nil {
            if text.first?.isLetter == true { emojiQuery! += lang.lower(text) }
            refreshSuggestions()
            return
        }
        // Taklifdan keyin qöyilgan böş joy: "söz ." → "söz. "
        if auto, ".,?!:;".contains(text), before.hasSuffix(" ") {
            delete(1)
            insert(text + " ")
            updateAutoCaps()
            refreshSuggestions()
            return
        }
        if !(letters && lang.isWordChar(text.first!)) { learnWord() }
        insert(letters && shift != .off ? lang.upper(text) : text)
        if shift == .once { shift = .off }
        refreshSuggestions()
    }

    private func tapShift() {
        if t9Layout, !composed.isEmpty {
            // Yozilayotgan sözning şakli: kiçik → Boş harf → HAMMASI KATTA
            if !capFirst, !capAll { capFirst = true } else if capFirst, !capAll { capAll = true } else { (capFirst, capAll) = (false, false) }
            showComposed()
            showT9(shown)
            return
        }
        switch shift {
        case .off: shift = .once
        case .once: shift = now - lastShift < 0.4 ? .lock : .off
        case .lock: shift = .off
        }
        lastShift = now
    }

    private func space() {
        if t9Layout, !composed.isEmpty {
            let w = raw
            let prev = prevWord(composed.count)
            finishComposing()
            insert(" ")
            if learnOn, !prev.isEmpty { dict.learnPair(prev, w) }
            lastSpace = now
            updateAutoCaps()
            refreshSuggestions()
            return
        }
        learnWord()
        let b = Array(before.suffix(2))
        // Ikki marta bosilsa — nuqta
        if letters, now - lastSpace < 0.7, b.count == 2, b[1] == " ", b[0].isLetter || b[0].isNumber {
            delete(1)
            insert(". ")
            lastSpace = 0
        } else {
            insert(" ")
            lastSpace = now
        }
        updateAutoCaps()
        refreshSuggestions()
    }

    private func deleteOne() {
        punctIndex = -1
        if let q = emojiQuery {
            emojiQuery = String(q.dropLast())
            refreshSuggestions()
            return
        }
        if t9Layout, !composed.isEmpty {
            if seq.isEmpty {
                raw = String(raw.dropLast())
                tapDigit = 0
                showComposed()
                showT9(raw.isEmpty ? [] : dict.complete(raw, max: 3))
            } else {
                seq.removeLast()
                if seq.isEmpty { raw = "" ; showComposed() } else { refreshT9() }
            }
            if raw.isEmpty {
                resetComposing()
                updateAutoCaps()
                refreshSuggestions()
            }
            return
        }
        delete(1)
        updateAutoCaps()
        refreshSuggestions()
    }

    func deleteSwipe(_ words: Int) {
        if emojiQuery != nil { return }
        finishComposing()
        let s = Array(before)
        var i = s.count
        for _ in 0..<words {
            while i > 0, s[i - 1].isWhitespace { i -= 1 }
            func wordy(_ c: Character) -> Bool { c.isLetter || c.isNumber || c == "ʼ" || c == "'" }
            if i > 0, !wordy(s[i - 1]) {
                i -= 1      // tinis belgisi alohida "söz"
                continue
            }
            while i > 0, wordy(s[i - 1]) { i -= 1 }
        }
        delCount = s.count - i
        // iOS klaviaturaga matnni belgilaşga ruxsat bermaydi — öçadigan qism yuqorida körsatiladi.
        shown = []
        kb.setSuggestions(delCount == 0 ? [] : ["⌫  " + String(s[i...]).trimmingCharacters(in: .whitespacesAndNewlines)], edges: false)
    }

    func deleteSwipeEnd() {
        delete(delCount)
        delCount = 0
        updateAutoCaps()
        refreshSuggestions()
    }

    private func updateAutoCaps() {
        guard letters, emojiQuery == nil, shift != .lock, composed.isEmpty else { return }
        let b = before
        let on: Bool
        switch proxy.autocapitalizationType ?? .sentences {
        case .none: on = false
        case .allCharacters: on = true
        case .words: on = b.isEmpty || b.last!.isWhitespace
        default:
            let t = b.trimmingCharacters(in: CharacterSet(charactersIn: " \u{00A0}"))
            on = t.isEmpty || t.last!.isNewline || (b.last!.isWhitespace && ".?!…".contains(t.last!))
        }
        shift = on && !webField ? .once : .off
    }

    // MARK: Sözlar

    /// Kursor oldidagi tugallanmagan söz.
    private func wordBeforeCursor() -> String {
        let w = before.reversed().prefix { lang.isWordChar($0) }.reversed()
        return String(w.drop { !$0.isLetter })
    }

    /// Oxirgi `skip` belgidan oldingi "söz + böş joy" dagi söz (kiçik harfda).
    private func prevWord(_ skip: Int) -> String {
        let s = before.dropLast(skip)
        guard s.last == " " else { return "" }
        let w = s.dropLast().reversed().prefix { lang.isWordChar($0) }.reversed()
        return lang.lower(String(w.drop { !$0.isLetter }))
    }

    private func learnWord() {
        guard learnOn, !symbols, !t9Layout else { return }
        let w = wordBeforeCursor()
        if w.isEmpty { return }
        let lw = lang.lower(w)
        dict.learn(lw)
        let prev = prevWord(w.count)
        if !prev.isEmpty { dict.learnPair(prev, lw) }
    }

    // MARK: Takliflar

    private func refreshSuggestions() {
        if let q = emojiQuery {
            shown = EmojiWords.search(q, max: 7)
            kb.setSuggestions(["🔍 " + (q.isEmpty ? "Söz yozing…" : q)] + shown, edges: false)
            return
        }
        if undo != nil {
            kb.setSuggestions(["↶ Bekor qiliş (eski yoziş)"], edges: false)
            return
        }
        if !glideAlts.isEmpty {
            shown = glideAlts
            kb.setSuggestions(glideAlts.map { cased($0, glideCase) })
            return
        }
        guard suggestOn, letters, dict.isReady else {
            show([], "")
            return
        }
        if t9Layout, !composed.isEmpty { return }
        let typed = wordBeforeCursor()
        if typed.isEmpty || t9Layout {
            showNext()
            return
        }
        let lt = lang.lower(typed)
        var list = dict.suggest(lt, prev: prevWord(typed.count), digraphs: lang.id == "uz", max: 3)
        if Prefs.emojiSuggest, let e = EmojiWords.forWord(lt) { list = list.prefix(2) + [e] }
        show(list, typed)
    }

    private func showNext() {
        let prev = prevWord(0)
        if prev.isEmpty {
            show([], "")
            return
        }
        // Oxirgi sözlar qayta taklif qilinmaydi ("seni kutyapman seni…" aylanib qolmasin).
        let recent = lang.lower(before).split(whereSeparator: \.isWhitespace).suffix(4).map(String.init)
        let list = dict.next(prev, max: 7)
        let fresh = list.filter { !recent.contains($0) }
        show(Array((fresh.isEmpty ? list : fresh).prefix(3)), "")
    }

    private func show(_ list: [String], _ typed: String) {
        shown = list
        kb.setSuggestions(list.map { lang.matchCase(typed, $0) })
    }

    private func isEmoji(_ s: String) -> Bool { s.first.map { !$0.isLetter && !$0.isNumber } ?? false }

    private func pick(_ i: Int) {
        if emojiQuery != nil {
            let e = i > 0 && i <= shown.count ? shown[i - 1] : nil
            emojiQuery = nil
            if let e = e {
                insert(e)
                Emoji.addRecent(e)
                open(.none)
            } else {
                open(.emoji)
            }
            return
        }
        if undo != nil {
            undoConvert()
            return
        }
        guard shown.indices.contains(i) else { return }
        let w = shown[i]
        if !glideAlts.isEmpty {
            if before.hasSuffix(glideWord + " ") {
                delete(glideWord.count + 1)
                insert(cased(w, glideCase) + " ")
                if learnOn { dict.learn(w) }
                autoSpace = true
            }
            glideAlts = []
            refreshSuggestions()
            return
        }
        if !composed.isEmpty {
            raw = w
            showComposed()
            let prev = prevWord(composed.count)
            resetComposing()
            insert(" ")
            learnPicked(prev, w)
        } else if isEmoji(w) {
            // Söz qoladi, yoniga emoji qöşiladi: "rahmat 🙏 "
            learnWord()
            insert((wordBeforeCursor().isEmpty ? "" : " ") + w + " ")
            Emoji.addRecent(w)
        } else {
            let typed = wordBeforeCursor()
            let prev = prevWord(typed.count)
            delete(typed.count)
            insert(lang.matchCase(typed, typed.isEmpty && shift != .off ? cased(w, shift) : w) + " ")
            learnPicked(prev, w)
        }
        autoSpace = true
        if shift == .once { shift = .off }
        refreshSuggestions()
    }

    private func learnPicked(_ prev: String, _ w: String) {
        guard learnOn else { return }
        dict.learn(w)
        if !prev.isEmpty { dict.learnPair(prev, w) }
    }

    private func cased(_ w: String, _ s: Shift) -> String {
        s == .lock ? lang.upper(w) : s == .once ? lang.capitalize(w) : w
    }

    // MARK: Çizib yoziş

    func glided(_ path: [CGPoint]) {
        guard dict.isReady else { return }
        let last = before.last
        let needSpace = last.map { !$0.isWhitespace && !"([{«\"„".contains($0) } ?? false
        if needSpace { learnWord() }
        let prev = needSpace ? lang.lower(wordBeforeCursor()) : prevWord(0)
        let list = dict.glide(path, centers: kb.letterCenters, keyW: kb.letterKeyWidth, prev: prev, max: 3)
        guard let first = list.first else { return }
        glideCase = shift
        glideWord = cased(first, glideCase)
        insert((needSpace ? " " : "") + glideWord + " ")
        learnPicked(prev, first)
        glideAlts = list
        autoSpace = true
        if shift == .once { shift = .off }
        refreshSuggestions()
    }

    // MARK: Yangi alifboga öğiriş

    private func convert() {
        finishComposing()
        let sel = proxy.selectedText ?? ""
        let old = sel.isEmpty ? proxy.documentContextBeforeInput ?? "" : sel
        let new = Translit.toNew(old)
        if old.isEmpty || new == old {
            kb.setSuggestions([old.isEmpty ? "Avval matn yozing yoki belgilang" : "Matn allaqaçon yangi alifboda"], edges: false)
            shown = []
            DispatchQueue.main.asyncAfter(deadline: .now() + 1.6) { [weak self] in self?.refreshSuggestions() }
            return
        }
        if sel.isEmpty { delete(old.count) }
        insert(new)
        undo = (old, new)
        refreshSuggestions()
    }

    private func undoConvert() {
        if let u = undo, (proxy.documentContextBeforeInput ?? "").hasSuffix(u.new) {
            delete(u.new.count)
            insert(u.old)
        }
        undo = nil
        refreshSuggestions()
    }

    // MARK: T9

    private func resetComposing() {
        seq = []
        cands = []
        raw = ""
        composed = ""
        tapDigit = 0
        capFirst = false
        capAll = false
    }

    private func finishComposing() {
        if composed.isEmpty { return }
        if learnOn, raw.count > 1, raw.allSatisfy({ $0.isLetter || $0 == "ʼ" }), seq.isEmpty || cands.contains(raw) {
            dict.learn(raw)
        }
        resetComposing()
    }

    /// Matndagi tugallanmagan sözni `raw` ga almaştiriş (faqat özgargan qismi).
    private func showComposed() {
        let new = capAll ? lang.upper(raw) : capFirst ? lang.capitalize(raw) : raw
        let same = zip(composed, new).prefix { $0 == $1 }.count
        delete(composed.count - same)
        if new.count > same { insert(String(new.dropFirst(same))) }
        composed = new
    }

    private func showT9(_ list: [String]) {
        guard suggestOn else { return }
        shown = Array(list.prefix(3))
        kb.setSuggestions(shown.map { capAll ? lang.upper($0) : capFirst ? lang.capitalize($0) : $0 })
    }

    private func startWord() {
        capFirst = shift != .off
        capAll = shift == .lock
        if shift == .once { shift = .off }
        t9Prev = prevWord(0)
    }

    private func digit(_ d: Int) {
        guard Prefs.t9Predictive, dict.isReady else {
            multitap(d)
            return
        }
        if d == 1, seq.isEmpty || dict.t9(seq + [1], max: 1).isEmpty {
            finishComposing()
            punctuation()
            return
        }
        punctIndex = -1
        if seq.isEmpty {
            finishComposing()
            startWord()
        }
        seq.append(UInt8(d))
        refreshT9()
    }

    private func refreshT9() {
        cands = dict.t9(seq, max: 8, prev: t9Prev)
        if let f = cands.first {
            raw = f
        } else {
            // Luğatda yöq — har tugmaning birinçi harfi bilan
            raw = String(raw.prefix(seq.count))
            for d in seq.dropFirst(raw.count) { raw.append(Layouts.t9Letters[Int(d)].first!) }
        }
        showComposed()
        showT9(cands)
    }

    private func multitap(_ d: Int) {
        let l = Array(d == 1 ? "ʼ.,?!-" : Layouts.t9Letters[d])
        if d == tapDigit, now - tapTime < 0.9, !raw.isEmpty {
            tapIndex = (tapIndex + 1) % l.count
            raw = raw.dropLast() + String(l[tapIndex])
        } else {
            if raw.isEmpty { startWord() }
            tapIndex = 0
            raw.append(l[0])
        }
        tapDigit = d
        tapTime = now
        showComposed()
        showT9(dict.isReady ? dict.complete(raw, max: 3) : [])
    }

    /// "1" tugmasi: tinis belgisi; tez-tez bosilsa — keyingisiga almaşadi.
    private func punctuation() {
        let p = Array(".,?!-:;")
        if punctIndex >= 0, now - punctTime < 0.9 {
            delete(1)
            punctIndex = (punctIndex + 1) % p.count
        } else {
            punctIndex = 0
        }
        insert(String(p[punctIndex]))
        punctTime = now
        updateAutoCaps()
        refreshSuggestions()
    }
}
