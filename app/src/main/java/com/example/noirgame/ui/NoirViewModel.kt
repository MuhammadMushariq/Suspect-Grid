package com.noirgame.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.noirgame.engine.bot.Bot
import com.noirgame.engine.bot.BotLevel
import com.noirgame.engine.bot.Bots
import com.noirgame.engine.game.Action
import com.noirgame.engine.game.ActionCodec
import com.noirgame.engine.game.ActionResult
import com.noirgame.engine.game.GameEvent
import com.noirgame.engine.game.GameMode
import com.noirgame.engine.game.GameState
import com.noirgame.engine.game.PlayerView
import com.noirgame.engine.game.replay
import com.noirgame.engine.game.viewFor
import com.noirgame.engine.model.PlayerId
import com.noirgame.engine.model.Role
import com.noirgame.engine.model.Seat
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

/** Which screen is showing. Simple state-based navigation, no extra libraries. */
sealed interface Screen {
    data object Splash : Screen
    data object Menu : Screen
    data object Setup : Screen
    data object Rules : Screen
    data object Settings : Screen
    /** "Pass the phone to X". Only used in two-human games. */
    data object Handover : Screen
    data object Turn : Screen
    data object GameOver : Screen
}

enum class Opponent(val label: String) {
    HUMAN("Friend"),
    BOT_EASY("Bot · Easy"),
    BOT_MEDIUM("Bot · Medium"),
}

/**
 * Owns the game, the bot, sound, settings and the save file.
 * The game is saved after every move as seed + move list, and rebuilt on launch.
 */
class NoirViewModel(app: Application) : AndroidViewModel(app) {

    private val settingsStore = SettingsStore(app)
    private val saveStore = GameSaveStore(app)
    private val sound = SoundFx(app)

    var settings by mutableStateOf(settingsStore.load())
        private set

    var mode by mutableStateOf<GameMode>(ModeChoice.KILLER_VS_INSPECTOR.create(settings.killsToWin))
        private set

    var screen by mutableStateOf<Screen>(Screen.Splash)
        private set

    var state by mutableStateOf<GameState?>(null)
        private set

    /** Last rejected-move reason, shown under the board. */
    var message by mutableStateOf<String?>(null)

    // ---- setup choices (remembered for rematches)
    var modeChoice by mutableStateOf(ModeChoice.KILLER_VS_INSPECTOR)
        private set
    var opponent by mutableStateOf(Opponent.BOT_MEDIUM)
    var killerName by mutableStateOf("Player 1")      // two-human games
    var inspectorName by mutableStateOf("Player 2")   // two-human games
    var playerName by mutableStateOf("Detective")     // vs-bot games
    var humanRole by mutableStateOf(Role.INSPECTOR)   // vs-bot games

    fun selectMode(choice: ModeChoice) {
        modeChoice = choice
        humanRole = choice.law
    }

    // ---- current game, for saving
    private var seats: List<Seat> = emptyList()
    private var seed: Long = 0L
    private val actions = mutableListOf<Action>()
    private var gameOpponent = Opponent.HUMAN
    private var gameMode = ModeChoice.KILLER_VS_INSPECTOR

    // ---- bot
    private var bot: Bot? = null
    private var botPlayer: PlayerId? = null
    private var humanPlayer: PlayerId? = null
    private var botJob: Job? = null

    var botThinking by mutableStateOf(false)
        private set

    val isBotGame: Boolean get() = bot != null
    val hasGameInProgress: Boolean get() = state?.isOver == false

    /** What the person holding the phone may see. */
    val currentView: PlayerView?
        get() {
            val s = state ?: return null
            val viewer = humanPlayer ?: s.currentPlayer
            return s.viewFor(viewer, mode)
        }

    init {
        sound.enabled = settings.sound
        resumeSavedGame()
    }

    fun go(to: Screen) {
        message = null
        screen = to
    }

    fun updateSettings(new: NoirSettings) {
        settings = new
        settingsStore.save(new)
        sound.enabled = new.sound
    }

    /** UI feedback sound (buttons, dialogs). */
    fun tapSound() = sound.play(Sfx.TAP, 0.6f)

    // ------------------------------------------------------------ game setup

    fun startGame() {
        botJob?.cancel()
        botThinking = false
        gameMode = modeChoice
        mode = modeChoice.create(settings.killsToWin)
        gameOpponent = opponent
        if (humanRole != modeChoice.criminal && humanRole != modeChoice.law) humanRole = modeChoice.law
        seed = Random.nextLong()
        actions.clear()

        seats = if (opponent == Opponent.HUMAN) {
            listOf(
                Seat(killerName.ifBlank { modeChoice.criminal.label }, modeChoice.criminal),
                Seat(inspectorName.ifBlank { modeChoice.law.label }, modeChoice.law),
            )
        } else {
            listOf(Seat(playerName.ifBlank { "You" }, humanRole), Seat(opponent.label, opposite(humanRole)))
        }
        val s = mode.setup(seats, Random(seed))
        state = s
        attachBot(s, opponent, if (opponent == Opponent.HUMAN) null else humanRole)
        persist()

        go(if (isBotGame) Screen.Turn else Screen.Handover)
        runBotIfNeeded()
    }

    /** Same players, sides swapped. */
    fun rematch() {
        if (opponent == Opponent.HUMAN) {
            val k = killerName
            killerName = inspectorName
            inspectorName = k
        } else {
            humanRole = opposite(humanRole)
        }
        startGame()
    }

    /** Resume from the menu. Two-human games go through the handover screen, never straight onto secrets. */
    fun continueGame() {
        if (!hasGameInProgress) return
        go(if (isBotGame) Screen.Turn else Screen.Handover)
        runBotIfNeeded()
    }

    fun revealTurn() = go(Screen.Turn)

    // ----------------------------------------------------------------- moves

    /** A move made by the person holding the phone. */
    fun submit(action: Action) {
        val s = state ?: return
        val actor = humanPlayer ?: s.currentPlayer
        if (s.currentPlayer != actor) {
            message = "Wait for your turn"
            return
        }
        apply(actor, action)
        runBotIfNeeded()
    }

    private fun apply(actor: PlayerId, action: Action) {
        val before = state ?: return
        when (val result = mode.apply(before, actor, action)) {
            is ActionResult.Rejected -> {
                message = result.reason
                sound.play(Sfx.WRONG, 0.5f)
            }
            is ActionResult.Ok -> {
                val after = result.state
                state = after
                message = null
                actions += action
                playSounds(before, after)
                persist()
                when {
                    after.isOver -> go(Screen.GameOver)
                    !isBotGame && after.currentPlayer != before.currentPlayer -> go(Screen.Handover)
                    else -> Unit
                }
            }
        }
    }

    private fun playSounds(before: GameState, after: GameState) {
        for (entry in after.log.drop(before.log.size)) {
            when (val e = entry.event) {
                is GameEvent.Shifted, is GameEvent.Collapsed -> sound.play(Sfx.SLIDE)
                is GameEvent.Killed -> sound.play(Sfx.KILL)
                is GameEvent.EvidenceDiscarded, is GameEvent.DisguiseSucceeded,
                is GameEvent.Deputized, is GameEvent.HitListExtended -> sound.play(Sfx.STAMP)
                is GameEvent.Stole, is GameEvent.TreasureClaimed -> sound.play(Sfx.TAP)
                GameEvent.QuickChanged -> sound.play(Sfx.SLIDE, 0.6f)
                is GameEvent.ArrestFailed, is GameEvent.DisguiseFailed -> sound.play(Sfx.WRONG)
                is GameEvent.GameOver -> {
                    val human = humanPlayer
                    val humanWon = human == null || human in e.outcome.winners
                    sound.play(if (humanWon) Sfx.WIN else Sfx.LOSE)
                }
                else -> Unit
            }
        }
    }

    // ------------------------------------------------------------------ bot

    private fun attachBot(s: GameState, opp: Opponent, human: Role?) {
        if (opp == Opponent.HUMAN || human == null) {
            bot = null
            botPlayer = null
            humanPlayer = null
            return
        }
        val botRole = opposite(human)
        val level = if (opp == Opponent.BOT_EASY) BotLevel.EASY else BotLevel.MEDIUM
        bot = Bots.create(level, botRole, Random(seed xor 0x5EEDL))
        botPlayer = s.playerWith(botRole).id
        humanPlayer = s.playerWith(human).id
    }

    /** If it's the bot's turn, let it play (with a pause so the human can follow). */
    private fun runBotIfNeeded() {
        val b = bot ?: return
        val me = botPlayer ?: return
        val s = state ?: return
        if (s.isOver || s.currentPlayer != me || botJob?.isActive == true) return

        botJob = viewModelScope.launch {
            botThinking = true
            try {
                while (true) {
                    val current = state ?: break
                    if (current.isOver || current.currentPlayer != me) break
                    delay(settings.botSpeed.delayMs)
                    apply(me, b.chooseAction(current.viewFor(me, mode)))
                    if (state === current) break // move rejected: stop rather than loop forever
                }
            } finally {
                botThinking = false
            }
        }
    }

    // --------------------------------------------------------------- saving

    private fun persist() {
        val s = state
        if (s == null || s.isOver) {
            saveStore.clear()
            return
        }
        saveStore.save(
            SavedGame(
                opponent = gameOpponent,
                seats = seats,
                humanRole = if (gameOpponent == Opponent.HUMAN) null else seats.first().role,
                seed = seed,
                killsToWin = mode.killsToWin ?: settings.killsToWin,
                mode = gameMode,
                actions = actions.map(ActionCodec::encode),
            ),
        )
    }

    private fun resumeSavedGame() {
        val saved = saveStore.load() ?: return
        val savedMode = saved.mode.create(saved.killsToWin)
        val decoded = runCatching { saved.actions.map(ActionCodec::decode) }.getOrNull()
        val states = decoded?.let { replay(savedMode, saved.seats, saved.seed, it) }
        if (decoded == null || states == null) {
            saveStore.clear() // unreadable save: start fresh rather than crash
            return
        }

        mode = savedMode
        seats = saved.seats
        seed = saved.seed
        gameOpponent = saved.opponent
        gameMode = saved.mode
        modeChoice = saved.mode
        opponent = saved.opponent
        saved.humanRole?.let { humanRole = it }
        actions.clear()
        actions += decoded
        val current = states.last()
        state = current
        attachBot(current, saved.opponent, saved.humanRole)

        // The bot remembers clues between turns, so let it re-watch the game up to now.
        val b = bot
        val me = botPlayer
        if (b != null && me != null) {
            states.dropLast(1)
                .filter { !it.isOver && it.currentPlayer == me }
                .forEach { b.chooseAction(it.viewFor(me, savedMode)) }
        }
    }

    override fun onCleared() {
        sound.release()
    }

    /** The other side in the mode being set up or played. */
    private fun opposite(role: Role): Role = if (role == gameMode.criminal) gameMode.law else gameMode.criminal
}
