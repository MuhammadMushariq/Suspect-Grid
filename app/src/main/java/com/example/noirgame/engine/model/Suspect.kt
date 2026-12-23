package com.noirgame.engine.model

/** Stable identifier of a suspect. Board cards and evidence cards share these ids. */
typealias SuspectId = Int

data class Suspect(val id: SuspectId, val name: String)

enum class LifeStatus { ALIVE, DECEASED }

/** A suspect card as it currently sits on the board. */
data class BoardCard(
    val suspect: Suspect,
    val status: LifeStatus = LifeStatus.ALIVE,
    /** True once an innocent/evidence card has been placed over this suspect. */
    val exonerated: Boolean = false,
) {
    val id: SuspectId get() = suspect.id
    val isAlive: Boolean get() = status == LifeStatus.ALIVE
}
