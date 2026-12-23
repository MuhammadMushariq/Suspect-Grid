package com.noirgame.engine.model

/**
 * Placeholder cast of 25 original suspects. Swap names freely; only ids matter to the engine.
 * Ids are 0-based and contiguous.
 */
object Roster {
    private val names = listOf(
        "Vera Lane", "Silas Crane", "Mabel Frost", "Otto Grimm", "Della Shaw",
        "Rex Calloway", "Ivy Marlowe", "Hugo Vance", "Lola Pierce", "Felix Dunn",
        "Greta Sloane", "Marty Kowalski", "Nora Quill", "Duke Harrow", "Ruby Fenn",
        "Cyrus Blake", "Hazel Moreau", "Bruno Salt", "Edith Wren", "Jack Ransome",
        "Pearl Ashby", "Leon Varga", "Opal Finch", "Sid Morrow", "Clara Voss",
    )

    val default: List<Suspect> = names.mapIndexed { i, n -> Suspect(i, n) }
}
