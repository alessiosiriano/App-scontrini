package io.github.alessiosiriano.scontrini.ui.category

import androidx.annotation.StringRes
import io.github.alessiosiriano.scontrini.R

/** The emoji offered for a category, by kind. Any other one can be typed with the phone's keyboard. */
internal enum class EmojiGroup(
    @param:StringRes val title: Int,
    emoji: String,
) {
    FOOD(
        R.string.emoji_food,
        "🍎 🍐 🍊 🍋 🍌 🍉 🍇 🍓 🫐 🍒 🍑 🥝 🍍 🥥 🍅 🍆 🥑 🥕 🌽 🌶️ 🥒 🥬 🥦 🧄 🧅 🥔 🍄 🫘 🥜 🌰 " +
            "🥩 🍗 🍖 🥓 🌭 🍔 🐟 🍤 🦐 🦑 🐙 🦞 🧀 🥚 🥛 🧈 🍞 🥖 🥐 🥨 🍝 🍚 🍕 🥪 🥗 🍲 🥫 🫒 🧂 🍯",
    ),
    SWEETS(R.string.emoji_sweets, "🍪 🍫 🍬 🍭 🍩 🧁 🍰 🎂 🥧 🍦 🍨 🍿 🥞 🧇 🥣"),
    DRINKS(R.string.emoji_drinks, "💧 🧃 🥤 ☕ 🍵 🫖 🧉 🍺 🍻 🍷 🥂 🍾 🍸 🍹 🥃 🧊 ❄️"),
    HOME(
        R.string.emoji_home,
        "🏠 🧽 🧹 🧺 🧻 🪣 🗑️ 💡 🔋 🕯️ 🪴 🌷 🛋️ 🛏️ 🍽️ 🔪 🍳 🔧 🔨 🔑 📦 🧵",
    ),
    CARE(R.string.emoji_care, "🧴 🧼 🪥 🪒 💄 💅 💇 🛁 🚿 💊 🩹 🩺 👶 🍼 🧸 👓"),
    ANIMALS(R.string.emoji_animals, "🐶 🐱 🐾 🦴 🐰 🐹 🐦 🐠 🐢"),
    OTHER(
        R.string.emoji_other,
        "🛒 🛍️ 🎁 👕 👖 👗 👟 🧥 🎒 📚 📰 ✏️ 🖨️ 💻 📱 🎧 🎮 ⚽ 🚲 🚗 ⛽ 🚌 ✈️ 🏖️ 🎄 🎉 🎬 🎵 🧾 💶 🏷️ ⭐ ❤️ ♻️",
    ),
    ;

    val emoji: List<String> = emoji.split(" ").filter { it.isNotEmpty() }
}
