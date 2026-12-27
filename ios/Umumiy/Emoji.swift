import Foundation

/// Emoji bölimlari va oxirgi işlatilgan emojilar.
enum Emoji {
    static let perPage = 32
    /// Bölim belgisi (pastki qatorda); 0-bölim — oxirgilar.
    static let icons = ["🕘", "😀", "👍", "❤️", "🐱", "🍎", "⚽"]

    private static let categories = [
        "",
        "😀 😃 😄 😁 😆 😅 🤣 😂 🙂 😉 😊 😇 🥰 😍 🤩 😘 😋 😜 🤔 🤗 🤭 😐 😏 😒 🙄 😬 😌 😔 😴 😎 🥳 😢",
        "👍 👎 👌 ✌️ 🤞 🤟 🤘 👏 🙌 👐 🤲 🙏 🤝 💪 👋 🤚 ✋ 🖐️ 👆 👇 👈 👉 ☝️ ✍️ 💅 🤳 👀 🧠 👶 👦 👧 🧕",
        "❤️ 🧡 💛 💚 💙 💜 🖤 🤍 🤎 💔 ❣️ 💕 💞 💓 💗 💖 💘 💝 ✨ ⭐ 🌟 💫 🔥 💯 ✅ ❌ ❗ ❓ ⚡ 🎉 🎊 💥",
        "🐶 🐱 🐭 🐹 🐰 🦊 🐻 🐼 🐨 🐯 🦁 🐮 🐑 🐴 🐫 🐔 🐧 🐦 🦄 🐝 🦋 🐢 🐬 🌸 🌹 🌻 🌷 🌳 🍀 🍁 ☀️ 🌙",
        "🍎 🍐 🍊 🍋 🍌 🍉 🍇 🍓 🍒 🍑 🍈 🍍 🥝 🍅 🥕 🌽 🥒 🧅 🧄 🥔 🍞 🫓 🧀 🥚 🍳 🍗 🍖 🍕 🍔 🍰 🍵 🫖",
        "⚽ 🏀 🏐 🎾 🏆 🥇 🎮 🎵 🎤 🎧 📚 ✏️ 📌 💡 📱 💻 ⌚ 📷 🎁 🚗 🚌 ✈️ 🚀 🏠 🏫 🕌 ⏰ 📅 💰 🇺🇿 🌍 🎓",
    ]

    static func category(_ i: Int) -> [String] {
        i == 0 ? Prefs.recentEmoji : categories[i].split(separator: " ").map(String.init)
    }

    static func addRecent(_ e: String) {
        Prefs.recentEmoji = Array(([e] + Prefs.recentEmoji.filter { $0 != e }).prefix(perPage))
    }
}
