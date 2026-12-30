package org.onekash.kashcal.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

/**
 * Closes an open [drawerState] on back; Material's drawer leaves back to the app, which would
 * close instead. The handler exists only while the drawer is open, which makes it newer than what
 * was on screen before, a running search included.
 */
@Composable
internal fun DrawerBackHandler(drawerState: DrawerState?) {
    // Taken before the return: a scope that left with the handler would cancel the close halfway.
    val scope = rememberCoroutineScope()
    if (drawerState?.targetValue != DrawerValue.Open) return
    BackHandler { scope.launch { drawerState.close() } }
}
