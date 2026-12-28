package com.lensai.app.ui

sealed interface Screen {
    data object Home : Screen
    data object Editor : Screen
    data object History : Screen
    data object Settings : Screen
    data object About : Screen
    data object Privacy : Screen
}
