package com.noirgame.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Working title, kept in one place so it is easy to rename before release. */
const val APP_TITLE = "Suspect Grid"

/** Root composable. MainActivity passes in the ViewModel. */
@Composable
fun NoirApp(vm: NoirViewModel) {
    NoirTheme {
        Surface(Modifier.fillMaxSize(), color = NoirPalette.Background) {
            // System back goes to the menu from anywhere except the menu and splash.
            BackHandler(enabled = vm.screen != Screen.Menu && vm.screen != Screen.Splash) {
                vm.go(Screen.Menu)
            }

            when (vm.screen) {
                Screen.Splash -> SplashScreen(onDone = { vm.go(Screen.Menu) })
                Screen.Menu -> MenuScreen(vm)
                Screen.Setup -> SetupScreen(vm)
                Screen.Settings -> SettingsScreen(vm)
                Screen.Rules -> RulesScreen(vm.settings.killsToWin, onBack = { vm.go(Screen.Menu) })
                Screen.Handover -> HandoverScreen(vm)
                Screen.Turn -> TurnScreen(vm)
                Screen.GameOver -> GameOverScreen(vm)
            }
        }
    }
}