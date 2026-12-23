package com.noirgame.engine.model

@JvmInline
value class PlayerId(val value: Int)

enum class Team { CRIMINALS, LAW }

/** Open roles. New modes add entries here. */
enum class Role(val team: Team) {
    KILLER(Team.CRIMINALS), INSPECTOR(Team.LAW),
    HITMAN(Team.CRIMINALS), SLEUTH(Team.LAW),
    THIEF(Team.CRIMINALS), CHIEF(Team.LAW),
}

data class Player(val id: PlayerId, val name: String, val role: Role, val team: Team)

/** What a mode needs to seat a player: a display name and the role they asked for. */
data class Seat(val name: String, val role: Role)
