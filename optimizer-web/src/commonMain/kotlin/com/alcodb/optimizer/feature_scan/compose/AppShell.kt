package com.alcodb.optimizer.feature_scan.compose

import alcodboptimizer.composeapp.generated.resources.Res
import alcodboptimizer.composeapp.generated.resources.session_messages
import alcodboptimizer.composeapp.generated.resources.tab_restore
import alcodboptimizer.composeapp.generated.resources.logout
import alcodboptimizer.composeapp.generated.resources.tab_scan
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alcodb.optimizer.common.compose.theme.isDarkTheme
import com.alcodb.optimizer.common.compose.base_components.AppButton
import com.alcodb.optimizer.common.compose.theme.spacing
import com.alcodb.optimizer.common.compose.utils.rememberViewModel
import org.kodein.di.compose.rememberInstance
import com.alcodb.optimizer.common.core.platform.PlatformConfiguration
import com.alcodb.optimizer.feature_scan.compose.components.DatabaseBackupOverlay
import com.alcodb.optimizer.feature_scan.compose.dialogs.SessionMessagesDialog
import com.alcodb.optimizer.feature_scan.presentation.RestoreViewModel
import com.alcodb.optimizer.feature_scan.presentation.ScanViewModel
import com.alcodb.optimizer.feature_scan.presentation.models.ScanScreenEvent
import org.jetbrains.compose.resources.stringResource

@Composable
fun AppShell(
    scanViewModel: ScanViewModel,
    modifier: Modifier = Modifier,
) {
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    val scanState by scanViewModel.viewStates().collectAsStateWithLifecycle()
    val restoreViewModel: RestoreViewModel by rememberViewModel()
    val restoreState by restoreViewModel.viewStates().collectAsStateWithLifecycle()
    val onScanEvent = scanViewModel::obtainEvent
    val platformConfiguration: PlatformConfiguration by rememberInstance()
    val isDesktop = platformConfiguration.isDesktop

    SessionMessagesDialog(state = scanState, onEvent = onScanEvent)

    // Подложка на весь экран, как в CalendarKMP: заливает статус-бар, нижнюю системную
    // панель и область выреза камеры. Контент и навигация ложатся поверх неё.
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.primaryContainer),
    ) {
        val useRail = maxWidth >= 600.dp
        val tabs = listOf(
            TabItem(title = stringResource(Res.string.tab_scan), icon = Icons.Rounded.Search),
            TabItem(title = stringResource(Res.string.tab_restore), icon = Icons.Rounded.Build),
        )

        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                // Рейл сам обходит системные панели: верхнее и нижнее поля не дублируем.
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Column(
                        modifier = Modifier.fillMaxHeight(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        tabs.forEachIndexed { index, tab ->
                            NavigationRailItem(
                                selected = selectedTab == index,
                                onClick = { selectedTab = index },
                                icon = { Icon(tab.icon, contentDescription = tab.title) },
                                label = {
                                    Text(
                                        text = tab.title,
                                        modifier = Modifier.padding(horizontal = MaterialTheme.spacing.sm),
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    indicatorColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f),
                                    unselectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                                    unselectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                                ),
                            )
                        }
                        NavigationRailItem(
                            selected = false,
                            onClick = { platformConfiguration.logout() },
                            icon = { Icon(Icons.Rounded.Logout, contentDescription = stringResource(Res.string.logout)) },
                            label = {
                                Text(
                                    text = stringResource(Res.string.logout),
                                    modifier = Modifier.padding(horizontal = MaterialTheme.spacing.sm),
                                )
                            },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                indicatorColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f),
                                unselectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                                unselectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                            ),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .then(
                            if (isDesktop) Modifier else Modifier
                                .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
                                .clip(RoundedCornerShape(topStart = 16.dp)),
                        )
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    TabContent(
                        selectedTab = selectedTab,
                        scanViewModel = scanViewModel,
                        restoreViewModel = restoreViewModel,
                        useRail = true,
                    )
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .then(
                            if (isDesktop) Modifier else Modifier
                                .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top)),
                        )
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    TabContent(
                        selectedTab = selectedTab,
                        scanViewModel = scanViewModel,
                        restoreViewModel = restoreViewModel,
                        useRail = false,
                    )
                }
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    tabs.forEachIndexed { index, tab ->
                        NavigationBarItem(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            icon = { Icon(tab.icon, contentDescription = tab.title) },
                            label = { Text(tab.title) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                indicatorColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f),
                                unselectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                                unselectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                            ),
                        )
                    }
                    NavigationBarItem(
                        selected = false,
                        onClick = { platformConfiguration.logout() },
                        icon = { Icon(Icons.Rounded.Logout, contentDescription = stringResource(Res.string.logout)) },
                        label = { Text(stringResource(Res.string.logout)) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            indicatorColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f),
                            unselectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                            unselectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                        ),
                    )
                }
            }
        }
        // Колокольчик поверх всей навигации в правом верхнем углу, как в CalendarKMP.
        val unreadMessages = (scanState.sessionMessages.size - scanState.sessionMessagesReadCount)
            .coerceAtLeast(0)
        val isDark = isDarkTheme()
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top + WindowInsetsSides.End,
                    ),
                )
                .padding(MaterialTheme.spacing.lg)
                .shadow(6.dp, CircleShape, clip = false),
        ) {
            BadgedBox(
                badge = {
                    if (unreadMessages > 0) {
                        Badge(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ) {
                            Text(unreadMessages.toString())
                        }
                    }
                },
            ) {
                Surface(
                    onClick = { onScanEvent(ScanScreenEvent.OnSessionMessagesClick) },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 0.dp,
                    border = if (isDark) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    } else {
                        null
                    },
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (unreadMessages > 0) {
                                Icons.Filled.Notifications
                            } else {
                                Icons.Outlined.Notifications
                            },
                            contentDescription = stringResource(
                                Res.string.session_messages,
                                scanState.sessionMessages.size,
                            ),
                            tint = MaterialTheme.colorScheme.primaryContainer,
                        )
                    }
                }
            }
        }
        if (scanState.isDatabaseRestoreRunning) {
            DatabaseBackupOverlay(isRestoring = true)
        } else if (scanState.isDatabaseBackupRunning || restoreState.isDatabaseBackupRunning) {
            DatabaseBackupOverlay()
        }
    }
}

@Composable
private fun TabContent(
    selectedTab: Int,
    scanViewModel: ScanViewModel,
    restoreViewModel: RestoreViewModel,
    useRail: Boolean = false,
) {
    AnimatedContent(
        targetState = selectedTab,
        transitionSpec = {
            if (useRail) {
                if (targetState > initialState) {
                    slideInVertically { it } + fadeIn() togetherWith slideOutVertically { -it } + fadeOut()
                } else {
                    slideInVertically { -it } + fadeIn() togetherWith slideOutVertically { it } + fadeOut()
                }
            } else {
                if (targetState > initialState) {
                    slideInHorizontally { it } + fadeIn() togetherWith slideOutHorizontally { -it } + fadeOut()
                } else {
                    slideInHorizontally { -it } + fadeIn() togetherWith slideOutHorizontally { it } + fadeOut()
                }
            }
        },
        label = "tab_content",
    ) { tab ->
        when (tab) {
            0 -> ScanScreen(viewModel = scanViewModel)
            1 -> RestoreScreen(
                scanViewModel = scanViewModel,
                restoreViewModel = restoreViewModel,
            )
        }
    }
}

private data class TabItem(
    val title: String,
    val icon: ImageVector,
)
