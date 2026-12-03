package com.droiddeck.launcher.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.droiddeck.launcher.R
import com.droiddeck.launcher.frontend.Library
import com.droiddeck.launcher.runtime.UserApps
import com.droiddeck.launcher.store.UserAppsState

@Composable
internal fun AppPlaysRow(app: UserApps.App) {
    val ctx = LocalContext.current
    val host = rememberMenuHost()
    val current = remember(app) { Library.appEmulators(listOf(app)).firstOrNull()?.system?.folders?.first() }
    val options = listOf<Pair<String?, String>>(null to stringResource(R.string.emu_app_none)) +
        Library.systems.sortedBy { it.name.lowercase() }.map { it.folders.first() to it.name }
    Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(top = 12.dp)) {
        SettingsGroup(stringResource(R.string.emu_app_use)) {
            ChoiceRow(
                host, "app-emulator-system", stringResource(R.string.emu_app_plays), stringResource(R.string.emu_app_use_hint),
                options, current, enabled = UserAppsState.working == null,
            ) { folder ->
                val main = android.os.Handler(android.os.Looper.getMainLooper())
                Thread({
                    UserApps.setPlays(ctx, app, folder ?: UserApps.PLAYS_NONE)
                    main.post { UserAppsState.refresh(ctx) }
                }, "app-plays").start()
            }
        }
    }
}
