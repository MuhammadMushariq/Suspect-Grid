package com.noirgame.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.noirgame.engine.game.Action
import com.noirgame.engine.game.PlayerView
import com.noirgame.engine.model.Role
import com.noirgame.engine.model.SuspectId

/** Typewriter section label, e.g. "YOUR EVIDENCE". */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        fontFamily = NoirFonts.Typewriter,
        fontSize = 11.sp,
        letterSpacing = 0.14.em,
        color = NoirPalette.Muted,
        modifier = modifier,
    )
}

@Composable
fun BrassButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = NoirPalette.Brass, contentColor = NoirPalette.OnBrass),
        modifier = modifier.height(48.dp),
    ) { Text(text) }
}

@Composable
fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Color4A),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = NoirPalette.Text),
        modifier = modifier.height(48.dp),
    ) { Text(text) }
}

private val Color4A = androidx.compose.ui.graphics.Color(0xFF4A4850)

/** Hand, hints and action buttons for the player whose turn it is. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ControlPanel(view: PlayerView, onAction: (Action) -> Unit, modifier: Modifier = Modifier) {
    val legal = view.legalActions
    val role = view.me.role
    val chooseIdentity = legal.filterIsInstance<Action.ChooseIdentity>()
    val discards = legal.filterIsInstance<Action.ExonerateDiscard>()
    val dismiss = legal.filterIsInstance<Action.DismissOfficer>()
    val claims = legal.filterIsInstance<Action.ClaimTreasure>()
    val quickChanges = legal.filterIsInstance<Action.QuickChange>()
    val collapses = legal.filterIsInstance<Action.Collapse>()
    val small = androidx.compose.material3.MaterialTheme.typography.bodySmall

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
            chooseIdentity.isNotEmpty() -> {
                SectionLabel("Choose your secret identity")
                Text(
                    when (role) {
                        Role.THIEF -> "The other two stay in your hand as disguises for Quick Change."
                        else -> "The other cards stay in your hand as evidence: you know they're innocent."
                    },
                    style = small, color = NoirPalette.Muted,
                )
                CardPicker(view, chooseIdentity.map { it.suspect }) { onAction(Action.ChooseIdentity(it)) }
            }

            discards.isNotEmpty() -> {
                SectionLabel("Place one to exonerate")
                Text("That suspect is cleared, and your opponent must reveal whether they're next to them.",
                    style = small, color = NoirPalette.Muted)
                CardPicker(view, discards.map { it.suspect }) { onAction(Action.ExonerateDiscard(it)) }
            }

            dismiss.isNotEmpty() -> {
                SectionLabel("Dismiss one officer")
                Text("Keep the officers best placed to corner the Thief.", style = small, color = NoirPalette.Muted)
                CardPicker(view, dismiss.map { it.officer }) { onAction(Action.DismissOfficer(it)) }
            }

            claims.isNotEmpty() -> {
                SectionLabel("Free grab")
                Text("The Chief deputized someone: in the confusion, tap any treasure on the board to take it.",
                    style = small, color = NoirPalette.Text)
            }

            else -> {
                val tapVerb = when {
                    legal.any { it is Action.Kill } -> "kill" to NoirPalette.BloodBright
                    legal.any { it is Action.Steal } -> "steal from" to NoirPalette.Brass
                    legal.any { it is Action.Arrest } -> role.arrestVerb.lowercase() to NoirPalette.Brass
                    else -> null
                }
                Text(
                    buildAnnotatedString {
                        if (tapVerb != null) {
                            append("Tap a bracketed suspect to ")
                            withStyle(SpanStyle(color = tapVerb.second, fontWeight = FontWeight.SemiBold)) { append(tapVerb.first) }
                        } else {
                            append("Nobody in reach")
                        }
                        append(" · swipe a row or column to shift")
                    },
                    style = small, color = NoirPalette.Muted, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )

                // Thief: her three identities, tap one to Quick Change.
                if (quickChanges.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionLabel("Quick change · tap an identity")
                        CardPicker(view, quickChanges.map { it.suspect }, highlight = false) { onAction(Action.QuickChange(it)) }
                    }
                } else if (role.team == com.noirgame.engine.model.Team.LAW && view.myHand.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionLabel("Your evidence · known innocent")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            view.myHand.forEach { id ->
                                Text(
                                    suspectName(id),
                                    style = small,
                                    color = NoirPalette.Text,
                                    modifier = Modifier
                                        .background(NoirPalette.Smoke, RoundedCornerShape(14.dp))
                                        .border(1.dp, NoirPalette.Line, RoundedCornerShape(14.dp))
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }

                val buttons = buildList<Pair<String, Action>> {
                    if (Action.Disguise in legal) add(role.disguiseVerb to Action.Disguise)
                    if (Action.Exonerate in legal) add("Exonerate" to Action.Exonerate)
                    if (Action.Deputize in legal) add("Deputize" to Action.Deputize)
                }
                if (buttons.isNotEmpty() || collapses.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        buttons.forEach { (label, action) ->
                            BrassButton(label, { onAction(action) }, Modifier.weight(1f))
                        }
                        collapses.take(2).forEach { a ->
                            GhostButton("Collapse ${a.line.label()}", { onAction(a) }, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

/** A row of tappable board-size cards, for choosing an identity or a discard. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CardPicker(view: PlayerView, ids: List<SuspectId>, highlight: Boolean = true, onPick: (SuspectId) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        ids.forEach { id ->
            val card = view.board.card(id)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (card != null) {
                    SuspectCard(
                        card, width = 64.dp,
                        target = highlight && card.isAlive,
                        mine = if (id == view.myIdentity) view.me.role else null,
                        treasure = id in view.treasure,
                        modifier = Modifier.clickable { onPick(id) },
                    )
                }
                Text(suspectName(id), fontSize = 11.sp, color = NoirPalette.Text,
                    modifier = Modifier.clickable { onPick(id) })
            }
        }
    }
}
