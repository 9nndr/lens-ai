package com.lensai.app.ui.navigation

/** The app's five surfaces plus the two text pages that live under Settings. */
sealed interface Screen {
    data object Home : Screen
    data object Editor : Screen
    data object History : Screen
    data object Settings : Screen
    data object About : Screen
    data object Privacy : Screen
}
