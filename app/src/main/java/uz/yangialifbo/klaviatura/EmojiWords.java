package uz.yangialifbo.klaviatura;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/** Sözga mos emojilar: takliflar qatori va emoji qidiruvi uçun. */
final class EmojiWords {

    private EmojiWords() {}

    /** kalit söz → emojilar (böş joy bilan ajratilgan), birinçisi — asosiysi. */
    private static final Map<String, String> MAP = new LinkedHashMap<>();

    private static void put(String keys, String emojis) {
        for (String k : keys.split(",")) MAP.put(k.trim(), emojis);
    }

    static {
        // Özbekça
        put("salom,assalomu,assalom,xayr,hayr", "👋 🙂");
        put("rahmat,raxmat,minnatdorman,tavakkal,duo,iltimos", "🙏 🤲");
        put("tabrik,tabriklayman,tabriklaymiz,bayram,bayramingiz,muborak,ura,qutlayman", "🎉 🥳 🎊");
        put("tuğilgan,tort,şam", "🎂 🎁 🎉");
        put("sovğa,hadya,sovğalar", "🎁");
        put("sevaman,sevgi,muhabbat,yurak,yurakdan,jonim,azizim", "❤️ 😍 💕 🥰");
        put("kulgi,kuldim,kulyapman,xaxa,haha,xa-xa,qiziq", "😂 🤣 😄");
        put("yiğlayapman,yiğladim,yiği,qayğu,afsus,attang", "😢 😭");
        put("xafa,xafaman,ğamgin", "😔 😞");
        put("xursand,xursandman,baxt,baxtli,quvonç,şod", "😊 😁 🥰");
        put("ok,mayli,xöp,xop,boladi,böladi,kelişdik", "👌 👍");
        put("ha,yaxşi,zör,aʼlo,ajoyib,super,barakalla,ofarin,qoyil", "👍 🔥 👏 🤩");
        put("yöq,emas,yomon", "👎 🙅");
        put("olov,issiq,jazirama", "🔥");
        put("sovuq,muz,qor,qiş", "🥶 ❄️ ⛄");
        put("quyoş,kun", "☀️ 🌞");
        put("oy,tun,keça,hayit,ramazon", "🌙 ✨");
        put("yulduz", "⭐ 🌟");
        put("yomğir,yomğirli", "🌧️ ☔");
        put("gul,gullar,bahor", "🌸 🌷 💐");
        put("atirgul", "🌹");
        put("daraxt,örmon,tabiat", "🌳 🌲");
        put("toğ,toğlar", "⛰️ 🏔️");
        put("dengiz,suv,daryo,köl", "🌊 💧");
        put("çoy", "🍵 🫖");
        put("qahva,kofe", "☕");
        put("non,nonuşta", "🍞 🫓");
        put("oş,palov,ovqat,taom,tuşlik,keçki", "🍛 🍲 🍽️");
        put("olma", "🍎");
        put("uzum", "🍇");
        put("tarvuz", "🍉");
        put("qovun", "🍈");
        put("pizza", "🍕");
        put("pul,maoş,dollar,söm", "💰 💵");
        put("iş,işxona,ofis", "💼 💻");
        put("maktab,dars,öqituvçi", "🏫 📚 ✏️");
        put("kitob,öqiş,öqiyapman", "📚 📖");
        put("telefon,qönğiroq", "📱 📞");
        put("kompyuter,noutbuk", "💻");
        put("maşina,avto,taksi", "🚗 🚕");
        put("avtobus", "🚌");
        put("poyezd,metro", "🚆 🚇");
        put("samolyot,sayohat,safar,parvoz", "✈️ 🧳");
        put("uy,uyda,uyga,xonadon", "🏠 🏡");
        put("masjid,namoz,juma", "🕌 🤲");
        put("oila,oilaviy", "👨‍👩‍👧‍👦 ❤️");
        put("ona,onajon,oyi", "👩 ❤️");
        put("ota,dada,otajon", "👨");
        put("bola,çaqaloq,farzand,qizim,öğlim", "👶 🍼");
        put("muşuk", "🐱");
        put("kuçuk", "🐶");
        put("ot", "🐴");
        put("qöy", "🐑");
        put("futbol,gol,töp", "⚽");
        put("sport,maşğulot,çempion,ğalaba,yutuq,ğolib", "🏆 🥇 💪");
        put("musiqa,qöşiq,qöşiqlar", "🎵 🎶 🎤");
        put("kino,film", "🎬 🍿");
        put("rasm,surat,foto", "📷 🖼️");
        put("vaqt,soat,keçikdim,şoşiling", "⏰ ⌛");
        put("uxlayman,uyqu,uxladim,xayrli", "😴 🌙");
        put("çarçadim,çarçaş,toliqdim", "😩 😮‍💨");
        put("kasal,kasalman,şamollab", "🤒 🤧");
        put("dori,dorixona", "💊");
        put("kuçli,kuç,kuçlimiz", "💪");
        put("omad,omadli,yutuq", "🍀 ✨");
        put("dunyo,yer", "🌍");
        put("özbekiston,vatan,bayroq,özbek", "🇺🇿");
        put("toşkent,samarqand,buxoro,xiva", "🇺🇿 🕌");
        put("tinçlik", "🕊️");
        put("xat,poçta,email", "✉️ 📧");
        put("xabar,gaplaşamiz,yozing,çat", "💬");
        put("öylayapman,nima,qanday,nega,hmm", "🤔");
        put("voy,hayron,vau", "😮 😲");
        put("jahl,jahlim,asabiy", "😠 😡");
        put("öpiş,öpaman", "😘");
        put("uyalaman,uyat", "🙈 😳");
        put("volontyor,volontyorlar,yordam,mehr", "🤝 ❤️");
        put("taʼlim,bilim,universitet,talaba", "🎓 📚");
        put("töy,kelin,kuyov,nikoh", "💍 🎊");
        put("yangi,yil,arça", "🎄 ✨");
        put("diqqat,muhim,ogoh", "❗ ⚠️");
        put("tayyor,bajarildi,töğri", "✅");
        put("xato,nötöğri", "❌");
        // Inglizça
        put("hello,hi,bye", "👋");
        put("thanks,thank,please", "🙏");
        put("love,heart", "❤️ 😍");
        put("happy,smile", "😊 😁");
        put("lol,laugh,funny", "😂 🤣");
        put("sad,cry", "😢 😭");
        put("cool", "😎");
        put("wow", "😮");
        put("yes,good,great,nice", "👍 🔥");
        put("no,bad", "👎");
        put("party,congrats,congratulations", "🎉 🥳");
        put("birthday,cake", "🎂 🎁");
        put("gift", "🎁");
        put("fire,hot", "🔥");
        put("sun", "☀️");
        put("moon,night", "🌙");
        put("star", "⭐");
        put("cat", "🐱");
        put("dog", "🐶");
        put("car", "🚗");
        put("home,house", "🏠");
        put("money", "💰");
        put("music,song", "🎵");
        put("phone", "📱");
        put("book", "📚");
        put("coffee", "☕");
        put("tea", "🍵");
        put("football,soccer", "⚽");
        put("sleep", "😴");
        put("kiss", "😘");
        put("angry", "😠");
        put("think", "🤔");
        put("clap", "👏");
        put("strong", "💪");
        put("ok,okay", "👌");
        // Rusça
        put("привет,пока,здравствуйте", "👋");
        put("спасибо,пожалуйста", "🙏");
        put("люблю,любовь,сердце", "❤️ 😍");
        put("хорошо,отлично,класс", "👍 🔥");
        put("ура,поздравляю,праздник", "🎉 🥳");
        put("смешно,хаха,ахаха", "😂 🤣");
        put("грустно", "😢");
    }

    /** Töliq yozilgan söz uçun bitta emoji; mos bölmasa — null. */
    static String forWord(String lower) {
        if (lower.length() < 2) return null;
        String e = MAP.get(lower);
        if (e == null) return null;
        int sp = e.indexOf(' ');
        return sp < 0 ? e : e.substring(0, sp);
    }

    /** Qidiruv: kalit söz şu harflar bilan boşlansa (3+ harfda — içida bölsa ham). */
    static List<String> search(String query, int max) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        String q = query.trim().toLowerCase(java.util.Locale.ROOT);
        if (q.isEmpty()) return new ArrayList<>();
        for (int pass = 0; pass < 3 && out.size() < max; pass++) {
            for (Map.Entry<String, String> e : MAP.entrySet()) {
                String k = e.getKey();
                boolean hit = pass == 0 ? k.equals(q)
                        : pass == 1 ? k.startsWith(q)
                        : q.length() >= 3 && k.contains(q);
                if (!hit) continue;
                for (String em : e.getValue().split(" ")) {
                    out.add(em);
                    if (out.size() >= max) break;
                }
                if (out.size() >= max) break;
            }
        }
        return new ArrayList<>(out);
    }
}
