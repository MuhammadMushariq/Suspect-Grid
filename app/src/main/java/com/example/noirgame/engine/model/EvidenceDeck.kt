package com.noirgame.engine.model

/** Face-down evidence deck; the first element is the top card. */
data class EvidenceDeck(val cards: List<SuspectId>) {
    val size: Int get() = cards.size
    val isEmpty: Boolean get() = cards.isEmpty()

    fun draw(): Pair<SuspectId, EvidenceDeck> {
        check(cards.isNotEmpty()) { "Evidence deck is empty" }
        return cards.first() to EvidenceDeck(cards.drop(1))
    }

    fun draw(count: Int): Pair<List<SuspectId>, EvidenceDeck> {
        check(count <= cards.size) { "Cannot draw $count from a deck of ${cards.size}" }
        return cards.take(count) to EvidenceDeck(cards.drop(count))
    }
}
