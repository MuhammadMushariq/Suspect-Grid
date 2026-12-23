package com.noirgame.ui

import com.noirgame.engine.game.GameMode
import com.noirgame.engine.model.Role
import com.noirgame.engine.modes.HitmanVsSleuth
import com.noirgame.engine.modes.KillerVsInspector
import com.noirgame.engine.modes.KillerVsInspectorConfig
import com.noirgame.engine.modes.ThiefVsChief

/** The game modes on the setup screen. The criminal side always moves first. */
enum class ModeChoice(
    val title: String,
    val blurb: String,
    val criminal: Role,
    val law: Role,
) {
    KILLER_VS_INSPECTOR(
        "Killer vs. Inspector",
        "The classic. Hunt the Killer before they hunt you.",
        Role.KILLER, Role.INSPECTOR,
    ),
    HITMAN_VS_SLEUTH(
        "Hitman vs. Sleuth",
        "The Hitman works through a hit list everyone can see. Catch her before the list is done.",
        Role.HITMAN, Role.SLEUTH,
    ),
    THIEF_VS_CHIEF(
        "Thief vs. Chief",
        "No murders: the Thief steals every treasure in town while the Chief closes in. Longer game.",
        Role.THIEF, Role.CHIEF,
    ),
    ;

    val shortTitle: String
        get() = when (this) {
            KILLER_VS_INSPECTOR -> "Killer"
            HITMAN_VS_SLEUTH -> "Hitman"
            THIEF_VS_CHIEF -> "Thief"
        }

    fun create(killsToWin: Int): GameMode = when (this) {
        KILLER_VS_INSPECTOR -> KillerVsInspector(KillerVsInspectorConfig(killsToWin = killsToWin))
        HITMAN_VS_SLEUTH -> HitmanVsSleuth()
        THIEF_VS_CHIEF -> ThiefVsChief()
    }

    fun goal(role: Role, killsToWin: Int): String = when (role) {
        Role.KILLER -> "You move first. Kill $killsToWin, or find and kill the Inspector, without getting arrested."
        Role.INSPECTOR -> "Find the Killer hiding among the suspects and arrest them before they find you."
        Role.HITMAN -> "Kill every name on your hit list. Each target is revealed to both of you."
        Role.SLEUTH -> "Investigate the Hitman. Each wrong guess still strikes a name off her list."
        Role.THIEF -> "Steal all 25 treasures. You have three identities to switch between."
        Role.CHIEF -> "Catch the Thief red-handed. Accuse anyone next to you or your two uniformed officers."
    }
}

/** The kill quota, for modes that have one. */
val GameMode.killsToWin: Int?
    get() = (this as? KillerVsInspector)?.config?.killsToWin
