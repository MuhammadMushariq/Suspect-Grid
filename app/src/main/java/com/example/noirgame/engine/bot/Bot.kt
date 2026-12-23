package com.noirgame.engine.bot

import com.noirgame.engine.game.Action
import com.noirgame.engine.game.PlayerView
import com.noirgame.engine.model.Role
import kotlin.random.Random

/**
 * A computer player. Bots only ever see a [PlayerView], exactly what a human in
 * that seat would see, so they can't cheat.
 * A bot may keep memory between calls; create a new one for every game.
 */
interface Bot {
    fun chooseAction(view: PlayerView): Action
}

enum class BotLevel { EASY, MEDIUM }

object Bots {
    fun create(level: BotLevel, role: Role, random: Random = Random.Default): Bot = when (level) {
        BotLevel.EASY -> RandomBot(random)
        BotLevel.MEDIUM -> DeductionBot(role, random)
    }
}

/** Easy: any legal move at random. */
class RandomBot(private val random: Random = Random.Default) : Bot {
    override fun chooseAction(view: PlayerView): Action = view.legalActions.random(random)
}
