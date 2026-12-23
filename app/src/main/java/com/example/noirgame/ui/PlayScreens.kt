package com.noirgame.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.noirgame.engine.game.Action
import com.noirgame.engine.game.GameEvent
import com.noirgame.engine.game.GameState
import com.noirgame.engine.game.LoggedEvent
import com.noirgame.engine.model.Role
import com.noirgame.engine.model.SuspectId

// ------------------------------------------------------------------ handover

/** Blank screen between turns, so the next player never sees the previous player's secrets. */
@Composable
fun HandoverScreen(vm: NoirViewModel) {
    val state = vm.state ?: return
    val next = state.player(state.currentPlayer)
    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SectionLabel("Pass the phone to")
        Text(next.name, fontFamily = NoirFonts.Display, fontWeight = FontWeight.Black, fontSize = 44.sp,
            color = NoirPalette.Text, textAlign = TextAlign.Center)
        Text(
            "the ${next.role.label}",
            fontFamily = NoirFonts.Display, fontSize = 20.sp,
            color = if (next.role.team == com.noirgame.engine.model.Team.CRIMINALS) NoirPalette.BloodBright else NoirPalette.InkBlueBright,
        )
        Spacer(Modifier.height(24.dp))
        BrassButton("I'm ${next.name}, show my turn", { vm.revealTurn() }, Modifier.fillMaxWidth())
        Text("Everyone else, look away.", style = MaterialTheme.typography.bodySmall, color = NoirPalette.Muted)
    }
}

// ---------------------------------------------------------------------- turn

/** The active player's private view: only their own identity and hand are shown. */
@Composable
fun TurnScreen(vm: NoirViewModel) {
    val state = vm.state ?: return
    val view = vm.currentView ?: return
    var confirm by remember { mutableStateOf<Action?>(null) }
    val haptic = LocalHapticFeedback.current

    fun act(action: Action) {
        if (vm.settings.haptics) when (action) {
            is Action.Kill, is Action.Arrest, is Action.ExonerateDiscard, Action.Disguise ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            is Action.Shift, is Action.Collapse ->
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            else -> Unit
        }
        vm.submit(action)
    }

    val tapActions: Map<SuspectId, Action> = view.legalActions.mapNotNull { a ->
        when (a) {
            is Action.Kill -> a.target to a
            is Action.Arrest -> a.target to a
            is Action.Steal -> a.target to a
            is Action.ClaimTreasure -> a.target to a
            else -> null
        }
    }.toMap()
    // Law side: no brackets on suspects you already know are innocent (still tappable).
    val knownInnocent: Set<SuspectId> = if (view.me.role.team == com.noirgame.engine.model.Team.LAW) {
        view.board.allCards().filter { it.exonerated }.map { it.id }.toSet() + view.myHand + view.officers + view.discards
    } else emptySet()
    val badges: Map<SuspectId, CardBadge> = buildMap {
        view.officers.forEach { put(it, CardBadge.OFFICER) }
        view.currentTarget?.let { put(it, CardBadge.TARGET) }
    }
    val highlighted = tapActions.keys - knownInnocent
    val legalShifts = view.legalActions.filterIsInstance<Action.Shift>().toSet()
    val mine: Map<SuspectId, Role> = view.myIdentity?.let { mapOf(it to view.me.role) } ?: emptyMap()

    // Everything the opponent did on their last turn that this player is allowed to see.
    val lastTurn = view.log.filter { it.turn == state.turn - 1 && it.actor != view.me.id }

    // Replay the most recent shift (yours or the opponent's) as a slide.
    val shiftAnimation = view.log.withIndex()
        .lastOrNull { it.value.event is GameEvent.Shifted }
        ?.takeIf { it.value.turn >= state.turn - 1 }
        ?.let { (i, entry) ->
            val e = entry.event as GameEvent.Shifted
            ShiftAnimation(i, e.index, e.direction)
        }

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("${view.me.name} · ${view.me.role.label}", style = MaterialTheme.typography.titleLarge, color = NoirPalette.Text)
                Text("Turn ${state.turn} · Deck ${view.deckSize}", style = MaterialTheme.typography.bodySmall, color = NoirPalette.Muted)
            }
            ScoreBox(vm, view)
        }

        if (vm.isBotGame && !view.isMyTurn) {
            val opponentName = state.player(state.currentPlayer).name
            Text(
                if (vm.botThinking) "$opponentName is thinking…" else "$opponentName's turn",
                fontFamily = NoirFonts.Typewriter, color = NoirPalette.Brass, fontSize = 14.sp,
            )
        }

        if (lastTurn.isNotEmpty()) {
            Panel {
                Text("SINCE YOUR LAST TURN", fontFamily = NoirFonts.Typewriter, fontSize = 11.sp,
                    letterSpacing = 0.14.em, color = NoirPalette.Brass)
                lastTurn.forEach { LogLine(it, state, color = NoirPalette.Text) }
            }
        }

        BoardView(
            board = view.board,
            highlighted = if (view.isMyTurn) highlighted else emptySet(),
            legalShifts = legalShifts,
            identities = mine,
            shiftAnimation = shiftAnimation,
            treasure = view.treasure,
            badges = badges,
            onShift = { act(it) },
            onCardTap = { id ->
                val action = tapActions[id]
                if (action is Action.Steal || action is Action.ClaimTreasure) {
                    act(action)
                } else if (action != null) {
                    vm.tapSound()
                    confirm = action
                } else if (view.isMyTurn) vm.message = "${suspectName(id)} isn't a legal target right now"
            },
        )

        vm.message?.let { Text(it, color = NoirPalette.BloodBright, style = MaterialTheme.typography.bodySmall) }

        if (view.isMyTurn) ControlPanel(view, onAction = { act(it) })

        CaseLog(view.log, state)
    }

    confirm?.let { action ->
        val (verb, target) = when (action) {
            is Action.Kill -> "Kill" to action.target
            is Action.Arrest -> view.me.role.arrestVerb to action.target
            else -> "Do" to null
        }
        val card = target?.let { view.board.card(it) }
        AlertDialog(
            onDismissRequest = { confirm = null },
            containerColor = NoirPalette.Smoke,
            title = {
                Text("$verb ${target?.let(::suspectName) ?: ""}?", fontFamily = NoirFonts.Display,
                    fontWeight = FontWeight.Bold, color = NoirPalette.Text)
            },
            text = {
                if (card != null) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        SuspectCard(card, width = 150.dp, detail = true)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { confirm = null; act(action) }) {
                    Text(verb, color = if (action is Action.Kill) NoirPalette.BloodBright else NoirPalette.Brass)
                }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel", color = NoirPalette.Muted) } },
        )
    }
}

// ----------------------------------------------------------------- game over

@Composable
fun GameOverScreen(vm: NoirViewModel) {
    val state = vm.state ?: return
    val outcome = state.outcome ?: return
    val everyone = state.identities.map { (p, s) -> s to state.player(p).role }.toMap()

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SectionLabel("Case closed")
        val winners = outcome.winners.joinToString { state.player(it).name }
        Text("$winners wins", style = MaterialTheme.typography.headlineMedium, color = NoirPalette.Text)
        Text(outcome.reason.label(), style = MaterialTheme.typography.bodyLarge, color = NoirPalette.Muted)

        // The two identities, revealed at detail size
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) {
            state.identities.forEach { (p, s) ->
                val player = state.player(p)
                val card = state.board.card(s)
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (card != null) SuspectCard(card, width = 140.dp, detail = true, mine = player.role)
                    Text(player.name, fontFamily = NoirFonts.Display, fontWeight = FontWeight.Bold, color = NoirPalette.Text)
                }
            }
        }

        BoardView(
            board = state.board,
            highlighted = emptySet(),
            legalShifts = emptySet(),
            identities = everyone,
            treasure = state.treasure,
            badges = state.officers.associateWith { CardBadge.OFFICER },
            onShift = {},
            onCardTap = {},
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton("Menu", { vm.go(Screen.Menu) }, Modifier.weight(1f))
            BrassButton("Rematch (switch sides)", { vm.rematch() }, Modifier.weight(1f))
        }

        // Full log, secrets included: everything is fair game once the case is closed.
        CaseLog(state.log, state, limit = state.log.size)
    }
}

// ------------------------------------------------------------------- helpers

/** Top-right score: kills, hit list or treasure, depending on the mode. */
@Composable
private fun ScoreBox(vm: NoirViewModel, view: com.noirgame.engine.game.PlayerView) {
    val state = vm.state ?: return
    data class Score(val label: String, val value: String, val of: String, val color: androidx.compose.ui.graphics.Color)
    val score = when {
        state.treasure.isNotEmpty() || state.stolen > 0 -> Score("Stolen", "${state.stolen}", " / 25", NoirPalette.Brass)
        state.hitList.isNotEmpty() -> Score("Hit list", "${view.hitListRemaining}", " left", NoirPalette.BloodBright)
        else -> Score("Kills", "${state.killCount}", " / ${vm.mode.killsToWin ?: "?"}", NoirPalette.BloodBright)
    }
    Column(horizontalAlignment = Alignment.End) {
        SectionLabel(score.label)
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = score.color)) { append(score.value) }
                withStyle(SpanStyle(color = NoirPalette.Muted, fontSize = 14.sp)) { append(score.of) }
            },
            fontFamily = NoirFonts.Display, fontWeight = FontWeight.Bold, fontSize = 22.sp,
        )
        view.currentTarget?.let {
            Text("Target: ${suspectName(it)}", fontFamily = NoirFonts.Typewriter, fontSize = 12.sp, color = NoirPalette.BloodBright)
        }
    }
}

@Composable
private fun Panel(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(NoirPalette.Smoke, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) { content() }
}

@Composable
private fun LogLine(entry: LoggedEvent, state: GameState, color: androidx.compose.ui.graphics.Color = NoirPalette.Muted) {
    Text(describe(entry, state), fontFamily = NoirFonts.Typewriter, fontSize = 13.sp, lineHeight = 18.sp, color = color)
}

@Composable
private fun CaseLog(entries: List<LoggedEvent>, state: GameState, limit: Int = 12) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionLabel("Case log")
        entries.asReversed().take(limit).forEach { entry ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("T${entry.turn}", fontFamily = NoirFonts.Typewriter, fontSize = 13.sp, color = NoirPalette.Muted.copy(alpha = 0.6f))
                LogLine(entry, state)
            }
        }
    }
}
