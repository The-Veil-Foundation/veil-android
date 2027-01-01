package org.veil

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import org.veil.platform.DesktopContainer
import org.veil.ui.App

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "Veil",
        state = rememberWindowState(width = 420.dp, height = 900.dp),
    ) {
        App(DesktopContainer())
    }
}
