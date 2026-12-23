package com.noirgame.ui

import android.content.Context
import com.noirgame.engine.model.Role
import com.noirgame.engine.model.Seat

enum class BotSpeed(val label: String, val delayMs: Long) {
    FAST("Fast", 350),
    NORMAL("Normal", 800),
    SLOW("Slow", 1400),
}

data class NoirSettings(
    val sound: Boolean = true,
    val haptics: Boolean = true,
    val botSpeed: BotSpeed = BotSpeed.NORMAL,
    /** Black Box rulebook: 14. Classic rules: 16. Applies to new games. */
    val killsToWin: Int = 14,
)

/** Settings in SharedPreferences: no extra libraries needed. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("noir_settings", Context.MODE_PRIVATE)

    fun load() = NoirSettings(
        sound = prefs.getBoolean("sound", true),
        haptics = prefs.getBoolean("haptics", true),
        botSpeed = runCatching { BotSpeed.valueOf(prefs.getString("botSpeed", null) ?: "NORMAL") }.getOrDefault(BotSpeed.NORMAL),
        killsToWin = prefs.getInt("killsToWin", 14),
    )

    fun save(s: NoirSettings) {
        prefs.edit()
            .putBoolean("sound", s.sound)
            .putBoolean("haptics", s.haptics)
            .putString("botSpeed", s.botSpeed.name)
            .putInt("killsToWin", s.killsToWin)
            .apply()
    }
}

/** Everything needed to rebuild an unfinished game: who's playing, the seed and the moves so far. */
data class SavedGame(
    val opponent: Opponent,
    val seats: List<Seat>,
    val humanRole: Role?,
    val seed: Long,
    val killsToWin: Int,
    val actions: List<String>,
    val mode: ModeChoice = ModeChoice.KILLER_VS_INSPECTOR,
)

class GameSaveStore(context: Context) {
    private val prefs = context.getSharedPreferences("noir_save", Context.MODE_PRIVATE)

    fun save(g: SavedGame) {
        val e = prefs.edit().clear()
            .putInt("version", VERSION)
            .putString("opponent", g.opponent.name)
            .putString("humanRole", g.humanRole?.name)
            .putLong("seed", g.seed)
            .putInt("killsToWin", g.killsToWin)
            .putString("mode", g.mode.name)
            .putString("actions", g.actions.joinToString(","))
            .putInt("seatCount", g.seats.size)
        g.seats.forEachIndexed { i, seat ->
            e.putString("seat${i}_name", seat.name)
            e.putString("seat${i}_role", seat.role.name)
        }
        e.apply()
    }

    fun load(): SavedGame? = runCatching {
        if (prefs.getInt("version", -1) != VERSION) return null
        val seats = (0 until prefs.getInt("seatCount", 0)).map { i ->
            Seat(prefs.getString("seat${i}_name", null)!!, Role.valueOf(prefs.getString("seat${i}_role", null)!!))
        }
        SavedGame(
            opponent = Opponent.valueOf(prefs.getString("opponent", null)!!),
            seats = seats,
            humanRole = prefs.getString("humanRole", null)?.let(Role::valueOf),
            seed = prefs.getLong("seed", 0L),
            killsToWin = prefs.getInt("killsToWin", 14),
            actions = prefs.getString("actions", "")!!.split(",").filter { it.isNotBlank() },
            mode = ModeChoice.valueOf(prefs.getString("mode", null) ?: ModeChoice.KILLER_VS_INSPECTOR.name),
        )
    }.getOrNull()

    fun clear() = prefs.edit().clear().apply()

    private companion object {
        const val VERSION = 2
    }
}
