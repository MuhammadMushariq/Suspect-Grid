package com.noirgame.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noirgame.engine.model.Role
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(onDone: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(1200)
        onDone()
    }
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TitleMark(scale = 1.15f)
        Spacer(Modifier.height(12.dp))
        Text("a game of deduction", color = NoirPalette.Muted, fontSize = 16.sp)
    }
}

/**
 * The game's title: first word large in the display face, the rest smaller in the typewriter face
 * between two brass rules, e.g. SUSPECT / — GRID —. Built from APP_TITLE, so renaming stays one edit.
 */
@Composable
fun TitleMark(scale: Float = 1f) {
    val words = APP_TITLE.uppercase().split(" ")
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            words.first(),
            color = NoirPalette.Gold,
            fontSize = (40 * scale).sp,
            fontFamily = NoirFonts.Display,
            fontWeight = FontWeight.Black,
            letterSpacing = (4 * scale).sp,
            maxLines = 1,
        )
        if (words.size > 1) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((10 * scale).dp)) {
                Box(Modifier.width((36 * scale).dp).height(1.5.dp).background(NoirPalette.Gold))
                Text(
                    words.drop(1).joinToString(" "),
                    color = NoirPalette.Text,
                    fontSize = (18 * scale).sp,
                    fontFamily = NoirFonts.Typewriter,
                    letterSpacing = (8 * scale).sp,
                    maxLines = 1,
                )
                Box(Modifier.width((36 * scale).dp).height(1.5.dp).background(NoirPalette.Gold))
            }
        }
    }
}

@Composable
fun MenuScreen(vm: NoirViewModel) {
    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TitleMark(scale = 1f)
        Spacer(Modifier.height(24.dp))
        if (vm.hasGameInProgress) {
            Button(onClick = { vm.continueGame() }, modifier = Modifier.fillMaxWidth()) { Text("Continue case") }
        }
        Button(onClick = { vm.go(Screen.Setup) }, modifier = Modifier.fillMaxWidth()) { Text("New game") }
        OutlinedButton(onClick = { vm.go(Screen.Rules) }, modifier = Modifier.fillMaxWidth()) { Text("How to play") }
        OutlinedButton(onClick = { vm.go(Screen.Settings) }, modifier = Modifier.fillMaxWidth()) { Text("Settings") }
    }
}

@Composable
fun SetupScreen(vm: NoirViewModel) {
    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("New case", color = NoirPalette.Gold, fontSize = 28.sp, fontFamily = NoirFonts.Display, fontWeight = FontWeight.Bold)

        val m = vm.modeChoice
        Text("Case", color = NoirPalette.Text, fontWeight = FontWeight.Bold)
        ChoiceRow(
            options = ModeChoice.entries,
            selected = m,
            label = { "${it.shortTitle}\nvs.\n${it.law.label}" },
            onSelect = { vm.selectMode(it) },
        )
        Text("${m.title}: ${m.blurb}", color = NoirPalette.Muted, fontSize = 14.sp)

        Text("Opponent", color = NoirPalette.Text, fontWeight = FontWeight.Bold)
        ChoiceRow(
            options = Opponent.entries,
            selected = vm.opponent,
            label = { it.label },
            onSelect = { vm.opponent = it },
        )

        if (vm.opponent == Opponent.HUMAN) {
            Text("Two players, one phone. You'll pass it back and forth: never look at the other player's turn.",
                color = NoirPalette.Muted)
            OutlinedTextField(
                value = vm.killerName,
                onValueChange = { vm.killerName = it.take(16) },
                label = { Text("${m.criminal.label} (moves first)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = vm.inspectorName,
                onValueChange = { vm.inspectorName = it.take(16) },
                label = { Text(m.law.label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(onClick = {
                val k = vm.killerName
                vm.killerName = vm.inspectorName
                vm.inspectorName = k
            }) { Text("⇅ Swap roles") }
        } else {
            OutlinedTextField(
                value = vm.playerName,
                onValueChange = { vm.playerName = it.take(16) },
                label = { Text("Your name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Play as", color = NoirPalette.Text, fontWeight = FontWeight.Bold)
            ChoiceRow(
                options = listOf(m.law, m.criminal),
                selected = vm.humanRole,
                label = { it.label },
                onSelect = { vm.humanRole = it },
            )
            Text(m.goal(vm.humanRole, vm.settings.killsToWin), color = NoirPalette.Muted, fontSize = 14.sp)
        }

        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { vm.go(Screen.Menu) }, modifier = Modifier.weight(1f)) { Text("Back") }
            Button(onClick = { vm.startGame() }, modifier = Modifier.weight(1f)) { Text("Start") }
        }
    }
}

private enum class RulesTab(val label: String) {
    BASICS("Basics"),
    KILLER("Killer"),
    HITMAN("Hitman"),
    THIEF("Thief"),
}

@Composable
fun RulesScreen(killsToWin: Int, onBack: () -> Unit) {
    var tab by remember { mutableStateOf(RulesTab.BASICS) }
    val scroll = rememberScrollState()
    LaunchedEffect(tab) { scroll.scrollTo(0) }

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("How to play", color = NoirPalette.Gold, fontSize = 28.sp, fontFamily = NoirFonts.Display, fontWeight = FontWeight.Bold)
        ChoiceRow(options = RulesTab.entries, selected = tab, label = { it.label }, onSelect = { tab = it })

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            when (tab) {
                RulesTab.BASICS -> BasicsRules()
                RulesTab.KILLER -> KillerRules(killsToWin)
                RulesTab.HITMAN -> HitmanRules()
                RulesTab.THIEF -> ThiefRules()
            }
            Spacer(Modifier.height(4.dp))
        }
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Got it") }
    }
}

// ------------------------------------------------------------------ rules text

@Composable
private fun BasicsRules() {
    RulesIntro("Every case is played on the same board. Learn these once and all three modes make sense.")
    RulesSection("The board",
        "25 suspects sit face up in a 5 × 5 grid. Each player is secretly one of them: that card is your " +
                "secret identity. Nobody else knows which card you are, and finding out which card your opponent is " +
                "is the whole game.")
    RulesSection("Neighbours",
        "Almost everything you do works on your neighbours: the up to 8 cards touching your identity, " +
                "diagonals included. Adjacency does not wrap around the edges: a card on the left edge is not " +
                "next to the card on the right edge.")
    RulesSection("The evidence deck",
        "A shuffled deck holds one card for each suspect. It deals out the secret identities at the start, and " +
                "some abilities draw from it later (Disguise, Evade, Exonerate, Deputize). When it runs out, those " +
                "abilities stop working.")
    RulesSection("One action per turn",
        "Players take turns, doing exactly one action each turn. Every mode gives both players Shift, " +
                "plus special abilities for each role, explained in the mode tabs.")
    Ability("Shift (everyone)",
        "Slide one whole row left or right, or one whole column up or down, by one space. The card pushed off " +
                "the edge comes back in on the other side. Shifting moves everyone in that line, including you and your " +
                "opponent, so it changes who is next to whom. You can't undo the shift your opponent just made: that " +
                "arrow is greyed out for one turn.\nHow: swipe along a row or column, or tap one of the arrows around the board.")
    Ability("Collapse (Killer and Hitman modes)",
        "When every suspect in a row or column is dead, either player can spend their turn removing that line. " +
                "The board gets smaller and the cards on either side become neighbours.")
    RulesSection("Clues",
        "You never see your opponent's card, but the game tells you things that are always true:\n" +
                "• Kills, steals and arrests are public, and each one shows where someone must have been.\n" +
                "• A canvass is a forced, honest yes-or-no answer: \"Is the Killer next to this suspect?\" " +
                "The app answers for the player, so nobody can lie.\n" +
                "• Clues are true at the moment they happen. The board shifts afterwards, so keep track of what moved.\n" +
                "Everything your opponent did shows up in the \"Since your last turn\" box and in the Case log.")
    RulesSection("Reading the cards",
        "• Brass corner brackets: you can act on this suspect right now (tap it).\n" +
                "• YOU band: your own secret identity, which only you can see.\n" +
                "• Blue tick or CLEARED stamp: exonerated, known to be innocent.\n" +
                "• Charcoal card with a red cross: dead.\n" +
                "• Red crosshair: the Hitman's current target.\n" +
                "• Blue OFFICER band: one of the Chief's uniformed officers.\n" +
                "• Brass coin: this suspect still has a treasure.")
    RulesSection("Playing with a friend",
        "Two players share one phone. After every turn the screen goes blank and asks you to pass the phone. " +
                "Only tap \"show my turn\" when the right player is holding it, and don't look at each other's turns.")
    RulesSection("Playing against the bot",
        "Choose Bot · Easy (random moves) or Bot · Medium (it reads the same clues you do and hunts you down) " +
                "and pick your side. The bot only ever sees what a human in its seat would see: it can't peek at your card.")
}

@Composable
private fun KillerRules(killsToWin: Int) {
    RulesIntro("The classic duel. A Killer hides among the suspects, murdering one by one. An Inspector, also in " +
            "disguise, closes in. Whoever finds the other first usually wins.")
    RulesSection("Setup",
        "The Killer is dealt a random secret identity. The Inspector is dealt 4 evidence cards, and on their first " +
                "turn chooses one as their secret identity. The other 3 stay in the Inspector's hand as evidence: those " +
                "suspects are known to be innocent.")
    RulesSection("Turn order",
        "The Killer goes first, and their first action must be a kill. After that the players alternate.")
    RoleHeader("Killer", criminal = true)
    Ability("Kill",
        "Kill one living neighbour. The card turns over to its dead side. Every kill tells the Inspector you " +
                "were next to the victim at that moment, so killing is also how you give yourself away.")
    Ability("Disguise",
        "Draw the top card of the evidence deck. If that suspect is alive, you become them: your old identity is " +
                "revealed to both players and marked innocent. If the drawn suspect is already dead, the disguise fails, " +
                "the card is discarded, and you keep your old identity. Use it when the Inspector is getting close: " +
                "every clue about your old position becomes useless.")
    Ability("Shift / Collapse", "Move the board to bring victims (or the Inspector) next to you, or to slip away.")
    RoleHeader("Inspector", criminal = false)
    Ability("Arrest",
        "Accuse a living neighbour of being the Killer. Right, and you win at once. Wrong, and everyone learns " +
                "that suspect isn't the Killer. You may also \"arrest\" yourself as a bluff, to hide where you are.")
    Ability("Exonerate",
        "Draw an evidence card, then place one card from your hand on the board. That suspect is cleared " +
                "(blue CLEARED stamp), and the Killer must answer honestly: \"Am I next to this suspect?\" " +
                "Choose the card whose answer rules out the most suspects.")
    Ability("Shift / Collapse", "Pull the suspects you're most worried about next to you so you can arrest them.")
    RulesSection("Special rule",
        "If the Killer kills a cleared suspect, the Inspector must answer honestly whether they are next to it. " +
                "Killing cleared suspects is the Killer's way of hunting the Inspector.")
    RulesSection("How to win",
        "Killer: kill the Inspector's secret identity, or reach $killsToWin kills in total (you can change this " +
                "number in Settings).\nInspector: arrest the Killer.")
    RulesSection("Tips",
        "• Inspector: every kill narrows the Killer down to the victim's neighbours. Cross-check several kills.\n" +
                "• Killer: don't kill the same area every turn, and disguise before the net closes.\n" +
                "• Both: you are a suspect too. Don't stand next to the same cards turn after turn.")
}

@Composable
private fun HitmanRules() {
    RulesIntro("A contract killing. The Hitman isn't killing at random: she has a hit list, and both players can " +
            "see who's next. The Sleuth knows where she wants to go, and has to catch her on the way.")
    RulesSection("Setup",
        "The Hitman gets a hit list of 4 face-down evidence cards. The first one is turned face up for both " +
                "players: that's the current target (red crosshair). The Hitman is dealt a secret identity. The Sleuth " +
                "is dealt 3 cards and picks one as his secret identity before the Hitman's first turn. The other 2 stay " +
                "in his hand as evidence.")
    RulesSection("Turn order", "The Hitman moves first, then the players alternate. There is no forced first kill.")
    RoleHeader("Hitman", criminal = true)
    Ability("Kill",
        "Kill one living neighbour. If it's your current target, it's struck off and the next living name on the " +
                "list is turned face up (names that have already died are skipped). Killing other suspects is allowed, " +
                "but it shows the Sleuth where you are.\n" +
                "• If you kill a card the Sleuth holds as evidence, he loses that card.\n" +
                "• If you kill the Sleuth himself, he must take a new identity from his hand. If he has none left, you win.")
    Ability("Evade",
        "Like the Killer's Disguise: draw the top card and become that suspect if they're alive (your old identity " +
                "is revealed and cleared). The price: when it works, another face-down name is added to the end of your " +
                "hit list. Needs at least 2 cards in the deck. If the drawn suspect is dead, it fails.")
    Ability("Shift / Collapse", "Move the board until your target is next to you.")
    RoleHeader("Sleuth", criminal = false)
    Ability("Investigate",
        "Name a living neighbour (or yourself, as a bluff) and ask if they're the Hitman. Right, and you win. " +
                "Wrong, and the last face-down name is struck from the hit list and goes back into the deck. " +
                "So even a wrong guess slows her down, and guessing often is a real strategy.")
    Ability("Exonerate",
        "Draw a card (if the deck has any), then place one card from your hand on the board. That suspect is " +
                "cleared, and the Hitman must answer honestly whether she is next to it. You can't exonerate with an " +
                "empty hand and an empty deck.")
    Ability("Shift / Collapse", "Stand near the current target. You know that's where she's heading.")
    RulesSection("Differences from Killer vs. Inspector",
        "• Killing a cleared suspect does NOT force the Sleuth to answer anything.\n" +
                "• The Hitman's goal is public, so her moves are more predictable, but she can't be stopped from " +
                "eventually reaching the target unless you catch her.")
    RulesSection("How to win",
        "Hitman: kill every name on the hit list, or kill the Sleuth when he has no cards left to become.\n" +
                "Sleuth: investigate the Hitman.")
    RulesSection("Tips",
        "• Sleuth: the Hitman must get next to the target. Watch which suspects keep ending up beside it.\n" +
                "• Hitman: let the board bring the target to you sometimes, rather than walking straight to it.")
}

@Composable
private fun ThiefRules() {
    RulesIntro("Nobody dies in this one. A Master Thief is robbing the whole neighbourhood, and the Chief of " +
            "Police has two uniformed officers and one undercover cop to catch her. It's a longer game.")
    RulesSection("Setup",
        "Every suspect starts with a treasure (brass coin). The Thief is dealt 3 cards: before her first turn " +
                "she chooses one as her active identity and keeps the other 2 as disguises. The Chief is dealt a secret " +
                "plain-clothes identity and 2 uniformed officers, which are placed face up for everyone to see " +
                "(OFFICER band). Since nobody dies, there is no Collapse.")
    RulesSection("Turn order", "The Thief moves first, then the players alternate.")
    RoleHeader("Thief", criminal = true)
    Ability("Steal",
        "Take the treasure from a neighbour of your active identity, or from your active identity itself. Both " +
                "players see which treasure disappeared, so the Chief learns you're on that card or next to it.\n" +
                "How: tap a bracketed suspect. No confirmation needed.")
    Ability("Quick Change",
        "Make any of your 3 identities the active one. Everyone is told you changed, but not which card you " +
                "picked. You may even \"change\" into the same identity, as a bluff. Do it after a couple of steals, " +
                "so the Chief's clues stop pointing at you.\nHow: tap one of your identity cards under the board.")
    Ability("Shift", "Bring suspects with treasure next to you, and keep away from the officers.")
    RoleHeader("Chief of Police", criminal = false)
    Ability("Accuse",
        "Accuse anyone who is next to your plain-clothes identity OR next to either uniformed officer, so " +
                "your reach is much wider than in the other modes. If it's the Thief's active identity, you win. Her " +
                "2 spare disguises don't count. A wrong accusation costs nothing but your turn.")
    Ability("Deputize",
        "Draw a new uniformed officer from the deck, then dismiss one of your officers. Use it to reposition " +
                "your reach. The catch: in the confusion, the Thief grabs any one treasure on the board for free, " +
                "before her next turn.")
    Ability("Shift", "Bring the suspects who could be the Thief next to you or your officers.")
    RulesSection("How to win",
        "Thief: steal all 25 treasures.\nChief: accuse the Thief's active identity.")
    RulesSection("Tips",
        "• Chief: each steal means she's on or beside that card. Overlap two steals and very few suspects fit.\n" +
                "• Thief: officers are public, so never linger next to one. After a Quick Change, the Chief has to start over.")
}

@Composable
private fun RulesIntro(text: String) {
    Text(text, color = NoirPalette.Text, fontSize = 15.sp, lineHeight = 22.sp, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
}

@Composable
private fun RoleHeader(role: String, criminal: Boolean) {
    Text(
        role.uppercase(),
        fontFamily = NoirFonts.Typewriter,
        fontSize = 13.sp,
        letterSpacing = 1.5.sp,
        color = if (criminal) NoirPalette.BloodBright else NoirPalette.InkBlueBright,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun Ability(name: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(name, color = NoirPalette.Gold, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        Text(body, color = NoirPalette.Muted, fontSize = 14.sp, lineHeight = 20.sp)
    }
}

/** A row of mutually exclusive buttons; the selected one is filled. */
@Composable
fun <T> ChoiceRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        options.forEach { option ->
            // Equal-height buttons; "Bot · Easy" style labels break onto two centred lines.
            val mod = Modifier.weight(1f).heightIn(min = 56.dp)
            val padding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
            val text = label(option).replace(" · ", "\n")
            if (option == selected) {
                Button(onClick = { onSelect(option) }, modifier = mod, contentPadding = padding) {
                    ChoiceText(text)
                }
            } else {
                OutlinedButton(onClick = { onSelect(option) }, modifier = mod, contentPadding = padding) {
                    ChoiceText(text)
                }
            }
        }
    }
}

@Composable
private fun ChoiceText(text: String) {
    Text(
        text,
        fontSize = 13.sp,
        lineHeight = 16.sp,
        maxLines = 3,
        softWrap = false,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun RulesSection(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, color = NoirPalette.Text, fontFamily = NoirFonts.Display, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text(body, color = NoirPalette.Muted, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Start)
    }
}