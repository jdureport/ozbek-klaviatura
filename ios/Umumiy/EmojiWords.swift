import Foundation

/// Sözga mos emojilar: takliflar qatori va emoji qidiruvi uçun (EmojiWords.java bilan bir xil röyxat).
enum EmojiWords {

    /// (kalit sözlar, emojilar) — birinçi emoji asosiysi.
    private static let list: [(String, String)] = [
        ("salom,assalomu,assalom,xayr,hayr", "👋 🙂"),
        ("rahmat,raxmat,minnatdorman,tavakkal,duo,iltimos", "🙏 🤲"),
        ("tabrik,tabriklayman,tabriklaymiz,bayram,bayramingiz,muborak,ura,qutlayman", "🎉 🥳 🎊"),
        ("tuğilgan,tort,şam", "🎂 🎁 🎉"),
        ("sovğa,hadya,sovğalar", "🎁"),
        ("sevaman,sevgi,muhabbat,yurak,yurakdan,jonim,azizim", "❤️ 😍 💕 🥰"),
        ("kulgi,kuldim,kulyapman,xaxa,haha,xa-xa,qiziq", "😂 🤣 😄"),
        ("yiğlayapman,yiğladim,yiği,qayğu,afsus,attang", "😢 😭"),
        ("xafa,xafaman,ğamgin", "😔 😞"),
        ("xursand,xursandman,baxt,baxtli,quvonç,şod", "😊 😁 🥰"),
        ("ok,mayli,xöp,xop,boladi,böladi,kelişdik", "👌 👍"),
        ("ha,yaxşi,zör,aʼlo,ajoyib,super,barakalla,ofarin,qoyil", "👍 🔥 👏 🤩"),
        ("yöq,emas,yomon", "👎 🙅"),
        ("olov,issiq,jazirama", "🔥"),
        ("sovuq,muz,qor,qiş", "🥶 ❄️ ⛄"),
        ("quyoş,kun", "☀️ 🌞"),
        ("oy,tun,keça,hayit,ramazon", "🌙 ✨"),
        ("yulduz", "⭐ 🌟"),
        ("yomğir,yomğirli", "🌧️ ☔"),
        ("gul,gullar,bahor", "🌸 🌷 💐"),
        ("atirgul", "🌹"),
        ("daraxt,örmon,tabiat", "🌳 🌲"),
        ("toğ,toğlar", "⛰️ 🏔️"),
        ("dengiz,suv,daryo,köl", "🌊 💧"),
        ("çoy", "🍵 🫖"),
        ("qahva,kofe", "☕"),
        ("non,nonuşta", "🍞 🫓"),
        ("oş,palov,ovqat,taom,tuşlik,keçki", "🍛 🍲 🍽️"),
        ("olma", "🍎"),
        ("uzum", "🍇"),
        ("tarvuz", "🍉"),
        ("qovun", "🍈"),
        ("pizza", "🍕"),
        ("pul,maoş,dollar,söm", "💰 💵"),
        ("iş,işxona,ofis", "💼 💻"),
        ("maktab,dars,öqituvçi", "🏫 📚 ✏️"),
        ("kitob,öqiş,öqiyapman", "📚 📖"),
        ("telefon,qönğiroq", "📱 📞"),
        ("kompyuter,noutbuk", "💻"),
        ("maşina,avto,taksi", "🚗 🚕"),
        ("avtobus", "🚌"),
        ("poyezd,metro", "🚆 🚇"),
        ("samolyot,sayohat,safar,parvoz", "✈️ 🧳"),
        ("uy,uyda,uyga,xonadon", "🏠 🏡"),
        ("masjid,namoz,juma", "🕌 🤲"),
        ("oila,oilaviy", "👨‍👩‍👧‍👦 ❤️"),
        ("ona,onajon,oyi", "👩 ❤️"),
        ("ota,dada,otajon", "👨"),
        ("bola,çaqaloq,farzand,qizim,öğlim", "👶 🍼"),
        ("muşuk", "🐱"),
        ("kuçuk", "🐶"),
        ("ot", "🐴"),
        ("qöy", "🐑"),
        ("futbol,gol,töp", "⚽"),
        ("sport,maşğulot,çempion,ğalaba,yutuq,ğolib", "🏆 🥇 💪"),
        ("musiqa,qöşiq,qöşiqlar", "🎵 🎶 🎤"),
        ("kino,film", "🎬 🍿"),
        ("rasm,surat,foto", "📷 🖼️"),
        ("vaqt,soat,keçikdim,şoşiling", "⏰ ⌛"),
        ("uxlayman,uyqu,uxladim,xayrli", "😴 🌙"),
        ("çarçadim,çarçaş,toliqdim", "😩 😮‍💨"),
        ("kasal,kasalman,şamollab", "🤒 🤧"),
        ("dori,dorixona", "💊"),
        ("kuçli,kuç,kuçlimiz", "💪"),
        ("omad,omadli,yutuq", "🍀 ✨"),
        ("dunyo,yer", "🌍"),
        ("özbekiston,vatan,bayroq,özbek", "🇺🇿"),
        ("toşkent,samarqand,buxoro,xiva", "🇺🇿 🕌"),
        ("tinçlik", "🕊️"),
        ("xat,poçta,email", "✉️ 📧"),
        ("xabar,gaplaşamiz,yozing,çat", "💬"),
        ("öylayapman,nima,qanday,nega,hmm", "🤔"),
        ("voy,hayron,vau", "😮 😲"),
        ("jahl,jahlim,asabiy", "😠 😡"),
        ("öpiş,öpaman", "😘"),
        ("uyalaman,uyat", "🙈 😳"),
        ("volontyor,volontyorlar,yordam,mehr", "🤝 ❤️"),
        ("taʼlim,bilim,universitet,talaba", "🎓 📚"),
        ("töy,kelin,kuyov,nikoh", "💍 🎊"),
        ("yangi,yil,arça", "🎄 ✨"),
        ("diqqat,muhim,ogoh", "❗ ⚠️"),
        ("tayyor,bajarildi,töğri", "✅"),
        ("xato,nötöğri", "❌"),
        ("hello,hi,bye", "👋"),
        ("thanks,thank,please", "🙏"),
        ("love,heart", "❤️ 😍"),
        ("happy,smile", "😊 😁"),
        ("lol,laugh,funny", "😂 🤣"),
        ("sad,cry", "😢 😭"),
        ("cool", "😎"),
        ("wow", "😮"),
        ("yes,good,great,nice", "👍 🔥"),
        ("no,bad", "👎"),
        ("party,congrats,congratulations", "🎉 🥳"),
        ("birthday,cake", "🎂 🎁"),
        ("gift", "🎁"),
        ("fire,hot", "🔥"),
        ("sun", "☀️"),
        ("moon,night", "🌙"),
        ("star", "⭐"),
        ("cat", "🐱"),
        ("dog", "🐶"),
        ("car", "🚗"),
        ("home,house", "🏠"),
        ("money", "💰"),
        ("music,song", "🎵"),
        ("phone", "📱"),
        ("book", "📚"),
        ("coffee", "☕"),
        ("tea", "🍵"),
        ("football,soccer", "⚽"),
        ("sleep", "😴"),
        ("kiss", "😘"),
        ("angry", "😠"),
        ("think", "🤔"),
        ("clap", "👏"),
        ("strong", "💪"),
        ("ok,okay", "👌"),
        ("привет,пока,здравствуйте", "👋"),
        ("спасибо,пожалуйста", "🙏"),
        ("люблю,любовь,сердце", "❤️ 😍"),
        ("хорошо,отлично,класс", "👍 🔥"),
        ("ура,поздравляю,праздник", "🎉 🥳"),
        ("смешно,хаха,ахаха", "😂 🤣"),
        ("грустно", "😢"),
    ]

    private static let pairs: [(String, [String])] = list.flatMap { keys, emojis in
        keys.split(separator: ",").map { (String($0), emojis.split(separator: " ").map(String.init)) }
    }
    private static let map = Swift.Dictionary(pairs, uniquingKeysWith: { _, b in b })

    /// Töliq yozilgan söz uçun bitta emoji.
    static func forWord(_ lower: String) -> String? {
        lower.count < 2 ? nil : map[lower]?.first
    }

    /// Qidiruv: aynan şu söz, keyin şunday boşlanadigani, 3+ harfda — içida bori.
    static func search(_ query: String, max: Int) -> [String] {
        let q = query.trimmingCharacters(in: .whitespaces).lowercased()
        if q.isEmpty { return [] }
        var out: [String] = []
        for pass in 0..<3 {
            for (k, ems) in pairs {
                let hit = pass == 0 ? k == q : pass == 1 ? k.hasPrefix(q) : q.count >= 3 && k.contains(q)
                if !hit { continue }
                for e in ems where !out.contains(e) {
                    out.append(e)
                    if out.count >= max { return out }
                }
            }
        }
        return out
    }
}
