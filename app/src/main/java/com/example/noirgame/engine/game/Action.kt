package com.noirgame.engine.game

import com.noirgame.engine.board.Direction
import com.noirgame.engine.board.LineRef
import com.noirgame.engine.model.SuspectId

/** Everything a player can submit. Each mode decides which of these are legal and when. */
sealed interface Action {
    /** Slide row/column [index] one step in [direction] (LEFT/RIGHT for rows, UP/DOWN for columns). */
    data class Shift(val index: Int, val direction: Direction) : Action

    /** Remove a row or column whose suspects are all deceased. */
    data class Collapse(val line: LineRef) : Action

    /** Killer: kill a living suspect adjacent to the Killer's identity. */
    data class Kill(val target: SuspectId) : Action

    /** Killer: draw from the evidence deck and try to take that suspect as a new identity. */
    data object Disguise : Action

    /** Inspector's first turn: pick a secret identity from the opening hand. */
    data class ChooseIdentity(val suspect: SuspectId) : Action

    /** Inspector: accuse an adjacent suspect (or yourself, as a bluff). */
    data class Arrest(val target: SuspectId) : Action

    /** Inspector, step 1 of Exonerate: draw an evidence card into hand. */
    data object Exonerate : Action

    /** Inspector, step 2 of Exonerate: discard one hand card face-up, clearing that suspect. */
    data class ExonerateDiscard(val suspect: SuspectId) : Action

    /** Thief: take the treasure from an adjacent suspect or from your current identity. */
    data class Steal(val target: SuspectId) : Action

    /** Thief: switch the active identity to any card in hand (the current one goes back to hand). */
    data class QuickChange(val suspect: SuspectId) : Action

    /** Chief: draw an evidence card as a new uniformed officer (then discard one officer). */
    data object Deputize : Action

    /** Chief, step 2 of Deputize: dismiss one uniformed officer. */
    data class DismissOfficer(val officer: SuspectId) : Action

    /** Thief, right after a Deputize: take any one treasure on the board. */
    data class ClaimTreasure(val target: SuspectId) : Action
}
