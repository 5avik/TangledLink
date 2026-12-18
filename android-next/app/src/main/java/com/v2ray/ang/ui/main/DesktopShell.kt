package com.v2ray.ang.ui.main
import com.v2ray.ang.ui.compose.MintChoice
import com.v2ray.ang.ui.compose.LocalMintMotion
import com.v2ray.ang.ui.compose.MintBrackets
import com.v2ray.ang.ui.compose.MintBusyIndicator
import com.v2ray.ang.ui.compose.MintRefreshButton
import com.v2ray.ang.ui.compose.MintStatus
import com.v2ray.ang.ui.compose.MintUnreadBadge
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import com.v2ray.ang.ui.compose.mintGrid

import android.Manifest
import android.os.Build
import android.text.format.Formatter
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import com.v2ray.ang.ui.compose.MintLogo
import com.v2ray.ang.ui.compose.MintPower
import com.v2ray.ang.ui.compose.MintGlobe
import com.v2ray.ang.ui.compose.mintFrame
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.v2ray.ang.AppConfig
import com.v2ray.ang.R
import com.v2ray.ang.dto.entities.SubscriptionUsageInfo
import com.v2ray.ang.ui.compose.ThemeManager
import com.v2ray.ang.ui.compose.sceneMotionAllowed
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs

private enum class DesktopTab {
    Connection, Subscription, Settings;

    val route: String get() = name.lowercase(java.util.Locale.ROOT)
    val label: Int get() = when (this) {
        Connection -> R.string.next_connection
        Subscription -> R.string.premium_subscription
        Settings -> R.string.title_settings
    }
    val icon: Int get() = when (this) {
        Connection -> R.drawable.ic_premium_home
        Subscription -> R.drawable.ic_subscriptions_24dp
        Settings -> R.drawable.ic_settings_24dp
    }
}

@Composable
internal fun DesktopShell(vm: MainViewModel, action: (MainAction) -> Unit, navigate: (MainDestination) -> Unit) {
    val desktop: DesktopViewModel = viewModel()
    val state by vm.uiState.collectAsStateWithLifecycle()
    val target by vm.connectionGate.targetState.collectAsStateWithLifecycle()
    val preferences by vm.premiumState.collectAsStateWithLifecycle()
    val billing by vm.billingState.collectAsStateWithLifecycle()
    val refreshCount by vm.refreshingSubscriptions.collectAsStateWithLifecycle()
    val loading by vm.isLoading.collectAsStateWithLifecycle()
    val group by remember(state.selectedGroupId) { vm.serverGroupState(state.selectedGroupId) }.collectAsStateWithLifecycle()
    val selected = group.rows.firstOrNull { it.guid == state.selectedGuid }
    val info = state.groups.firstOrNull { it.id == AppConfig.TNGL_SUB_ID }?.usageInfo
    val animations by desktop.animations.collectAsStateWithLifecycle()
    val history by desktop.history.collectAsStateWithLifecycle()
    val historyItems = history.items.filter { it.owner.isEmpty() || it.owner == state.accountLogin }
    val noticeError by desktop.noticeError.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: DesktopTab.Connection.route
    val requestNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val motion = sceneMotionAllowed() && animations
    val selectTab: (DesktopTab) -> Unit = { tab ->
        nav.navigate(tab.route) {
            popUpTo(DesktopTab.Connection.route)
            launchSingleTop = true
        }
    }

    LaunchedEffect(state.accountLogin) { desktop.setAccount(state.accountLogin) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { desktop.pollNotices() }
    }
    LaunchedEffect(route, historyItems) {
        if (route == "notices") desktop.markNoticesRead(historyItems.filterNot { it.read })
    }
    var billingReturnHandled by rememberSaveable { mutableLongStateOf(0L) }
    LaunchedEffect(billing.returnSequence) {
        if (billing.returnSequence > billingReturnHandled) {
            billingReturnHandled = billing.returnSequence
            selectTab(DesktopTab.Subscription)
        }
    }
    val unread = remember(history, state.accountLogin) {
        historyItems.filterNot { it.read }.mapTo(mutableSetOf()) { it.owner to it.id }
    }
    CompositionLocalProvider(LocalMintMotion provides motion) {
        if (billing.visible) BillingDialog(billing, action)

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 700.dp
            Scaffold(
                topBar = {
                    Surface(color = MaterialTheme.colorScheme.background) {
                        Column(Modifier.statusBarsPadding().padding(start = 20.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                val name = stringResource(R.string.app_name)
                                Box(Modifier.weight(1f)) {
                                    MintLogo(Modifier.widthIn(max = 260.dp).fillMaxWidth().height(36.dp)
                                        .semantics { contentDescription = name })
                                }
                                Spacer(Modifier.width(28.dp))
                                IconButton(onClick = { nav.navigate("notices") { launchSingleTop = true } }) {
                                    BadgedBox(badge = {
                                        MintUnreadBadge(unread)
                                    }) {
                                        Icon(painterResource(R.drawable.ic_next_bell), stringResource(
                                            if (unread.isNotEmpty()) R.string.next_notices_unread else R.string.next_notices
                                        ))
                                    }
                                }
                                IconButton(onClick = { nav.navigate("account") { launchSingleTop = true } }) {
                                    Icon(painterResource(R.drawable.ic_next_account), stringResource(R.string.premium_manage_account))
                                }
                            }
                        }
                    }
                },
                bottomBar = {
                    if (!wide && DesktopTab.entries.any { it.route == route }) {
                        Surface(color = MaterialTheme.colorScheme.background) {
                            Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
                                Row(Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant).padding(1.dp)) {
                                    DesktopTab.entries.forEach { tab ->
                                        DesktopTabButton(tab, route == tab.route, false, Modifier.weight(1f)) { selectTab(tab) }
                                    }
                                }
                            }
                        }
                    }
                },
            ) { padding ->
                Row(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                    if (wide) {
                        Column(Modifier.width(208.dp).fillMaxHeight().padding(top = 12.dp)) {
                            DesktopTab.entries.forEach { tab ->
                                DesktopTabButton(tab, route == tab.route || tab == DesktopTab.Connection && route == "servers", true,
                                    Modifier.fillMaxWidth()) { selectTab(tab) }
                            }
                        }
                        VerticalDivider()
                    }
                    NavHost(nav, DesktopTab.Connection.route, Modifier.weight(1f).fillMaxHeight().imePadding()
                        .then(if (route == DesktopTab.Connection.route) Modifier else Modifier.mintGrid()),
                        enterTransition = { if (motion) fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 48 } else EnterTransition.None },
                        exitTransition = { if (motion) fadeOut(tween(120)) else ExitTransition.None },
                    ) {
                        composable(DesktopTab.Connection.route) {
                            ConnectionPage(state, target, selected, animations,
                                openServers = { nav.navigate("servers") }, action = action, refreshing = refreshCount > 0)
                        }
                        composable("servers") {
                            if (state.accountAccess.managed && !state.accountAccess.subscribed) {
                                RegistrationAccessScreen(state, action, PaddingValues(0.dp), 0.dp)
                            } else {
                                DesktopServers(group.rows, state, target, loading, { nav.popBackStack() }, action)
                            }
                        }
                        composable(DesktopTab.Subscription.route) {
                            DesktopSubscription(info, preferences.months, action, refreshCount > 0)
                        }
                        composable(DesktopTab.Settings.route) {
                            val error by desktop.settingsError.collectAsStateWithLifecycle()
                            DesktopSettings(preferences, animations, error, desktop::setAnimations, action, navigate)
                        }
                        composable("account") {
                            AccountScreen(state.accountLogin, info, action, { nav.popBackStack() },
                                verifiedEmail = state.verifiedEmail, emailLoaded = state.emailLoaded)
                        }
                        composable("notices") {
                            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                item { DesktopHeading(R.string.next_notices) { nav.popBackStack() } }
                                item {
                                    val context = LocalContext.current
                                    OutlinedButton(shape = MaterialTheme.shapes.small, onClick = {
                                        if (Build.VERSION.SDK_INT >= 33 &&
                                            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
                                        ) {
                                            requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            action(MainAction.OpenNotificationSettings)
                                        }
                                    }) {
                                        Text(stringResource(R.string.next_notice_settings))
                                    }
                                }
                                if (noticeError) item { Text(stringResource(R.string.next_notice_error), color = MaterialTheme.colorScheme.error) }
                                if (historyItems.isEmpty() && !noticeError) item { Text(stringResource(R.string.next_notice_empty)) }
                                items(historyItems, key = { "${it.owner}:${it.id}" }) { notice ->
                                    DesktopPanel {
                                        Text(notice.title, style = MaterialTheme.typography.titleMedium)
                                        Text(notice.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopTabButton(tab: DesktopTab, selected: Boolean, wide: Boolean, modifier: Modifier, click: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val foreground = if (selected) colors.primary else colors.onSurfaceVariant
    Box(modifier.heightIn(min = 60.dp).background(if (wide && selected) colors.surfaceVariant else colors.surface)
        .selectable(selected, role = Role.Tab, onClick = click)) {
        if (wide && selected) {
            Box(Modifier.matchParentSize()) {
                Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().width(2.dp).background(colors.primary))
            }
        }
        if (wide) {
            Row(Modifier.align(Alignment.CenterStart).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(tab.icon), null, Modifier.size(20.dp), tint = foreground)
                Text(stringResource(tab.label), color = foreground, style = MaterialTheme.typography.labelLarge)
            }
        } else {
            Column(Modifier.align(Alignment.Center).padding(horizontal = 3.dp, vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                MintBrackets(selected) {
                    Icon(painterResource(tab.icon), null, Modifier.size(24.dp), tint = foreground)
                }
                Text(stringResource(tab.label), color = foreground, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
internal fun DesktopPanel(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth().mintFrame(), shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun DesktopHeading(title: Int, back: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = back) {
            Icon(painterResource(R.drawable.ic_arrow_back_24dp), stringResource(R.string.terminal_back))
        }
        Text(stringResource(title), style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
internal fun ConnectionPage(
    state: MainUiState, target: Boolean?, selected: ServerRowUiModel?, animations: Boolean,
    openServers: () -> Unit, action: (MainAction) -> Unit, refreshing: Boolean = false,
) {
    val connected = state.isRunning && target != false
    val connecting = target == true || state.isConnecting
    val status = when {
        target == false -> R.string.next_disconnecting
        connecting -> R.string.next_connecting
        connected -> R.string.next_connected
        state.connectionFailed -> R.string.next_connection_error
        else -> R.string.next_disconnected
    }
    val colors = MaterialTheme.colorScheme
    val statusColor = when (status) {
        R.string.next_connected -> colors.primary
        R.string.next_connecting, R.string.next_disconnecting -> colors.tertiary
        R.string.next_connection_error -> colors.error
        else -> colors.onSurfaceVariant
    }
    val motion = sceneMotionAllowed() && animations
    val traffic = state.traffic.latest?.takeIf { state.isRunning }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val diameter = minOf(maxWidth * .66f, (maxHeight - 420.dp).coerceIn(128.dp, 260.dp))
        ConnectionGrid(Modifier.matchParentSize(), motion, connected, connecting)
        Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MintGlobe(connected, Modifier.align(Alignment.CenterHorizontally).size(diameter), animate = motion, connecting = connecting)
            MintStatus(stringResource(status), statusColor, status == R.string.next_connecting, motion,
                Modifier.align(Alignment.CenterHorizontally))
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val invert = motion && pressed
            val fill by animateColorAsState(if (invert) colors.onPrimary else colors.primary,
                if (motion) tween(85) else snap(), label = "button fill")
            val ink by animateColorAsState(if (invert) colors.primary else colors.onPrimary,
                if (motion) tween(85) else snap(), label = "button ink")
            Button(onClick = { action(MainAction.ToggleService) }, interactionSource = interaction,
                colors = ButtonDefaults.buttonColors(containerColor = fill, contentColor = ink),
                modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
                enabled = state.connectionActionAvailable(target != null), shape = MaterialTheme.shapes.small) {
                MintPower()
                Spacer(Modifier.width(10.dp))
                Text(stringResource(if (state.isRunning) R.string.premium_disconnect else R.string.premium_connect),
                    style = MaterialTheme.typography.titleMedium)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.premium_server), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium)
                val seconds = traffic?.connectedMillis?.div(1000L)?.takeIf { connected }
                // Keep both columns stable even before the first traffic sample arrives.
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    if (seconds != null) {
                        Text(stringResource(R.string.premium_elapsed, seconds / 3600, seconds / 60 % 60, seconds % 60),
                            color = colors.primary, style = MaterialTheme.typography.labelMedium,
                            maxLines = 1, autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(
                                minFontSize = 9.sp, maxFontSize = MaterialTheme.typography.bodyMedium.fontSize))
                    }
                }
            }
            Surface(onClick = openServers, modifier = Modifier.fillMaxWidth().mintFrame(), shape = MaterialTheme.shapes.medium,
                color = colors.surface, border = BorderStroke(1.dp, colors.outlineVariant)) {
                Row(Modifier.padding(14.dp).heightIn(min = 30.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (selected == null) Text(stringResource(R.string.next_choose_server), Modifier.weight(1f))
                    else ServerIdentity(selected, Modifier.weight(1f))
                    Icon(painterResource(R.drawable.ic_expand_more_24dp), null)
                }
            }
            MintRefreshButton(stringResource(R.string.premium_refresh), refreshing) {
                action(MainAction.UpdateSubscriptions)
            }
            val context = LocalContext.current
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(R.string.next_received to traffic?.receivedBytes, R.string.next_sent to traffic?.sentBytes).forEach { (label, bytes) ->
                    Surface(Modifier.weight(1f).mintFrame(), shape = MaterialTheme.shapes.medium, color = colors.surface,
                        border = BorderStroke(1.dp, colors.outlineVariant)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                            Text(bytes?.let { Formatter.formatFileSize(context, it) } ?: "—", fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionGrid(modifier: Modifier, motion: Boolean, connected: Boolean, connecting: Boolean) {
    val accent = MaterialTheme.colorScheme.primary
    val phase = if (motion && (connected || connecting)) {
        rememberInfiniteTransition(label = "connection grid").animateFloat(0f, 1f,
            infiniteRepeatable(tween(if (connected) 3000 else 750, easing = LinearEasing),
                if (connected) RepeatMode.Restart else RepeatMode.Reverse), label = "connection phase")
    } else null
    Canvas(modifier) {
        val tick = phase?.value ?: 0f
        val step = 14.dp.toPx()
        val wave = (tick * 1.4f - .2f) * size.width
        for (column in 1..(size.width / step).toInt()) {
            val x = column * step
            val glow = if (connected && phase != null)
                (1f - abs(x - wave) / (size.width * .15f)).coerceAtLeast(0f) else 0f
            val alpha = when {
                connecting && phase != null -> .13f + tick * .24f
                else -> .16f + glow * .54f
            }
            for (row in 1..(size.height / step).toInt()) {
                drawCircle(accent.copy(alpha = alpha), .65.dp.toPx(), Offset(x, row * step))
            }
        }
    }
}

private fun serverName(row: ServerRowUiModel, locale: java.util.Locale, auto: String): String {
    if (row.label.automatic) return auto
    val country = countryNameFromFlag(row.label.countryFlag, locale)
    val number = Regex("[№#]\\s*(\\d+)").find(row.remarks)?.groupValues?.get(1)
    return if (country != null) listOfNotNull(country, number?.let { "№$it" }).joinToString(" ")
        else row.label.detail.ifBlank { row.remarks }
}

private fun serverTransport(row: ServerRowUiModel): String {
    if (row.label.automatic) return ""
    return when (row.profile.network?.lowercase()) {
        "tcp", "raw" -> "TCP"
        "grpc" -> "gRPC"
        "xhttp", "splithttp" -> "XHTTP"
        null, "" -> row.label.detail.takeIf { it in setOf("TCP", "gRPC", "XHTTP") } ?: row.profile.configType.name
        else -> row.profile.network.orEmpty().uppercase()
    }
}

@Composable
private fun ServerIdentity(row: ServerRowUiModel, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val name = serverName(row, locale, stringResource(R.string.premium_auto_select))
    val protocol = serverTransport(row)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        row.label.countryFlag?.let { Text(it) }
        Text(name, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (protocol.isNotEmpty() && !name.endsWith(protocol, ignoreCase = true)) {
            Surface(shape = MaterialTheme.shapes.extraSmall, color = MaterialTheme.colorScheme.surfaceVariant) {
                Text(protocol, Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun DesktopServers(
    rows: List<ServerRowUiModel>, state: MainUiState, target: Boolean?, loading: Boolean,
    back: () -> Unit, action: (MainAction) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var sorted by rememberSaveable { mutableStateOf(false) }
    var warn by rememberSaveable { mutableStateOf(false) }
    val locale = LocalConfiguration.current.locales[0]
    val auto = stringResource(R.string.premium_auto_select)
    val visible = remember(rows, query, sorted, locale, auto) {
        val found = rows.filter { row ->
            serverName(row, locale, auto).contains(query.trim(), true) ||
                row.remarks.contains(query.trim(), true) || serverTransport(row).contains(query.trim(), true)
        }
        if (sorted) found.sortedBy { it.testDelayMillis.takeIf { value -> value > 0 } ?: Long.MAX_VALUE } else found
    }
    fun measure(request: MainAction) {
        if (state.isRunning || target != null || state.isConnecting) warn = true else action(request)
    }
    if (warn) AlertDialog(
        modifier = Modifier.mintFrame(),
        onDismissRequest = { warn = false },
        title = { Text(stringResource(R.string.premium_latency)) },
        text = { Text(stringResource(R.string.next_disconnect_to_measure)) },
        confirmButton = { TextButton({ warn = false }) { Text(stringResource(android.R.string.ok)) } },
    )
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { DesktopHeading(R.string.premium_servers, back) }
        item {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().tvFieldNavigation(),
                singleLine = true, label = { Text(stringResource(R.string.premium_search)) })
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { measure(MainAction.TestAllServers) }, enabled = !state.isTesting && rows.isNotEmpty()) {
                    Text(stringResource(R.string.title_ping_all_server))
                }
                OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { measure(MainAction.TestRealAllServers) }, enabled = !state.isTesting && rows.isNotEmpty()) {
                    Text(stringResource(R.string.title_real_ping_all_server))
                }
                MintChoice(sorted, { sorted = !sorted }, label = { Text(stringResource(R.string.premium_sort)) })
                if (state.isTesting) TextButton({ action(MainAction.CancelTesting) }) { Text(stringResource(android.R.string.cancel)) }
            }
        }
        if (state.isTesting || loading) item {
            MintBusyIndicator(bar = state.isTesting, modifier = Modifier.fillMaxWidth().height(18.dp))
        }
        if (visible.isEmpty() && !loading) item {
            Text(stringResource(if (rows.isEmpty()) R.string.premium_empty else R.string.premium_no_results))
        }
        items(visible, key = { it.guid }) { row ->
            val selected = state.selectedGuid == row.guid
            Surface(
                modifier = Modifier.fillMaxWidth().mintFrame().selectable(selected, enabled = target == null, role = Role.RadioButton) {
                    action(MainAction.SelectServer(row.guid))
                    back()
                },
                shape = MaterialTheme.shapes.small,
                color = if (selected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(Modifier.heightIn(min = 58.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(3.dp).height(34.dp)
                        .background(if (selected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent))
                    Row(Modifier.weight(1f).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        ServerIdentity(row, Modifier.weight(1f))
                        Text(if (row.testDelayMillis > 0) stringResource(R.string.premium_ping, row.testDelayMillis) else "—",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopSubscription(info: SubscriptionUsageInfo?, months: Int, action: (MainAction) -> Unit, refreshing: Boolean) {
    val context = LocalContext.current
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text(stringResource(R.string.premium_subscription), style = MaterialTheme.typography.headlineSmall) }
        item {
            DesktopPanel {
                val now = System.currentTimeMillis()
                val expires = info?.expire?.times(1000L) ?: 0L
                val label = when {
                    info == null -> R.string.premium_unknown_subscription
                    expires in 1..now -> R.string.premium_expired
                    info.total > 0 && info.used >= info.total -> R.string.premium_depleted
                    else -> R.string.premium_active
                }
                Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
                if (expires > 0) Text(stringResource(R.string.premium_expiry,
                    DateFormat.getDateInstance(DateFormat.MEDIUM, LocalConfiguration.current.locales[0]).format(Date(expires)),
                    ((expires - now).coerceAtLeast(0) / 86_400_000).toInt()))
                if (info != null) {
                    Text(stringResource(R.string.next_subscription_usage,
                        Formatter.formatFileSize(context, info.used),
                        if (info.total > 0) Formatter.formatFileSize(context, info.total) else stringResource(R.string.next_unlimited)))
                }
            }
        }
        item {
            MintRefreshButton(stringResource(R.string.premium_refresh), refreshing) {
                action(MainAction.UpdateSubscriptions)
            }
        }
        item {
            DesktopPanel {
                Text(stringResource(R.string.premium_renew), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 3, 6, 12).forEach { period ->
                        MintChoice(months == period, { action(MainAction.SelectPremiumPlan(period)) },
                            label = { Text(stringResource(R.string.premium_plan, period)) })
                    }
                }
                Button({ action(MainAction.BeginBilling(months)) }, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small) {
                    Text(stringResource(R.string.premium_renew))
                }
            }
        }
    }
}

@Composable
private fun DesktopSettings(
    preferences: PremiumPreferences, animations: Boolean, saveError: Boolean,
    setAnimations: (Boolean) -> Unit, action: (MainAction) -> Unit, navigate: (MainDestination) -> Unit,
) {
    val theme by ThemeManager.themeMode.collectAsStateWithLifecycle()
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text(stringResource(R.string.title_settings), style = MaterialTheme.typography.headlineSmall) }
        item {
            DesktopPanel {
                Text(stringResource(R.string.next_appearance), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(R.string.next_system, R.string.next_light, R.string.next_dark).forEachIndexed { index, label ->
                        MintChoice(theme == index.toString(), { ThemeManager.setThemeMode(index.toString()) },
                            label = { Text(stringResource(label)) })
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.next_animations), Modifier.weight(1f))
                    Switch(animations, setAnimations)
                }
                if (saveError) Text(stringResource(R.string.next_settings_error), color = MaterialTheme.colorScheme.error)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { action(MainAction.SetLanguage("ru")) }) { Text("Русский") }
                    OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { action(MainAction.SetLanguage("en")) }) { Text("English") }
                }
            }
        }
        item {
            DesktopPanel {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.premium_start_connect), Modifier.weight(1f))
                    Switch(preferences.connectOnLaunch, { action(MainAction.SetConnectOnLaunch(it)) })
                }
            }
        }
        items(listOf(MainDestination.Settings, MainDestination.Routing, MainDestination.PerAppProxy,
            MainDestination.UserAssets, MainDestination.BackupRestore, MainDestination.Logcat, MainDestination.About)) { destination ->
            OutlinedButton({ navigate(destination) }, Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = MaterialTheme.shapes.small) {
                Text(stringResource(if (destination == MainDestination.Settings) R.string.next_vpn_core else destination.labelRes))
            }
        }
    }
}
