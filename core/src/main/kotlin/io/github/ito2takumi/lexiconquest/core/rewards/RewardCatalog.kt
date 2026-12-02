package io.github.ito2takumi.lexiconquest.core.rewards

/** Ranks, unlocks, themes and avatars (SPEC 6.5). */
object RewardCatalog {
    data class Rank(val minXp: Int, val name: String)

    val RANKS = listOf(
        Rank(0, "Novice"), Rank(100, "Apprentice"), Rank(300, "Scholar"), Rank(700, "Etymologist"),
        Rank(1500, "Philologist"), Rank(3000, "Lexicographer"), Rank(6000, "Polymath"),
    )

    fun rankOf(xp: Int): Rank = RANKS.last { xp >= it.minXp }

    /** Next rank (null if already the highest) */
    fun nextRank(xp: Int): Rank? = RANKS.firstOrNull { it.minXp > xp }

    enum class Kind { THEME, AVATAR, FREEZE }

    /** Unlock condition: by XP or by best streak */
    enum class Condition { XP, BEST_STREAK }

    data class Reward(val kind: Kind, val value: String, val title: String, val condition: Condition, val threshold: Int) {
        fun unlocked(xp: Int, best: Int): Boolean = when (condition) {
            Condition.XP -> xp >= threshold
            Condition.BEST_STREAK -> best >= threshold
        }
    }

    val REWARDS = listOf(
        Reward(Kind.AVATAR, "whale", "Whale", Condition.XP, 0),
        Reward(Kind.THEME, "ocean", "Ocean theme", Condition.XP, 50),
        Reward(Kind.AVATAR, "dolphin", "Dolphin", Condition.XP, 150),
        Reward(Kind.THEME, "violet", "Violet theme", Condition.XP, 300),
        Reward(Kind.AVATAR, "owl", "Owl", Condition.XP, 600),
        Reward(Kind.THEME, "sunset", "Sunset theme", Condition.XP, 1000),
        Reward(Kind.AVATAR, "fox", "Fox", Condition.XP, 1500),
        Reward(Kind.THEME, "rose", "Rose theme", Condition.XP, 2500),
        Reward(Kind.AVATAR, "dragon", "Dragon", Condition.XP, 4000),
        Reward(Kind.THEME, "gold", "Gold theme", Condition.XP, 6000),
        Reward(Kind.THEME, "teal", "Teal theme", Condition.BEST_STREAK, 3),
        Reward(Kind.FREEZE, "st7", "Streak freeze", Condition.BEST_STREAK, 7),
        Reward(Kind.AVATAR, "eagle", "Eagle", Condition.BEST_STREAK, 14),
        Reward(Kind.THEME, "midnight", "Midnight theme", Condition.BEST_STREAK, 21),
        Reward(Kind.FREEZE, "st30", "Streak freeze", Condition.BEST_STREAK, 30),
        Reward(Kind.AVATAR, "butterfly", "Butterfly", Condition.BEST_STREAK, 60),
        Reward(Kind.FREEZE, "st100", "Streak freeze", Condition.BEST_STREAK, 100),
    )

    /** Theme colors (main, dark) as ARGB */
    val THEMES: Map<String, Pair<Long, Long>> = linkedMapOf(
        "meadow" to (0xFF58CC02 to 0xFF58A700),
        "ocean" to (0xFF1CB0F6 to 0xFF1899D6),
        "violet" to (0xFFCE82FF to 0xFFA568CC),
        "sunset" to (0xFFFF9600 to 0xFFCC7A00),
        "rose" to (0xFFFF4B8B to 0xFFCC3C6F),
        "gold" to (0xFFE5B800 to 0xFFB38F00),
        "teal" to (0xFF00C2A8 to 0xFF009C88),
        "midnight" to (0xFF6C7BFF to 0xFF4F5CCC),
    )

    val AVATARS = listOf("whale", "dolphin", "owl", "fox", "dragon", "eagle", "butterfly")

    /** meadow is always available; the rest are unlocked by REWARDS */
    fun unlockedThemes(xp: Int, best: Int): Set<String> =
        setOf("meadow") + REWARDS.filter { it.kind == Kind.THEME && it.unlocked(xp, best) }.map { it.value }

    fun unlockedAvatars(xp: Int, best: Int): Set<String> =
        REWARDS.filter { it.kind == Kind.AVATAR && it.unlocked(xp, best) }.map { it.value }.toSet()
}
