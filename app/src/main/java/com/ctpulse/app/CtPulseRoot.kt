@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.X.tracker

import android.content.Intent
import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.compose.runtime.DisposableEffect
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.X.tracker.model.AnalysisReport
import com.X.tracker.model.HistoryItem
import com.X.tracker.model.PaymentQuote
import com.X.tracker.model.TimeRange
import com.X.tracker.model.WatchlistItem
import com.X.tracker.model.asDisplayString
import com.X.tracker.model.shortWallet
import com.X.tracker.ui.history.HistoryViewModel
import com.X.tracker.ui.home.HomeViewModel
import com.X.tracker.ui.navigation.Destination
import com.X.tracker.ui.settings.SettingsViewModel
import com.X.tracker.ui.theme.BluePulse
import com.X.tracker.ui.theme.CtPulseTheme
import com.X.tracker.ui.theme.Ink800
import com.X.tracker.ui.theme.Ink900
import com.X.tracker.ui.theme.LimeAlert
import com.X.tracker.ui.theme.SurfaceMuted
import com.X.tracker.ui.theme.SurfacePanel
import com.X.tracker.ui.theme.TextSecondary
import com.X.tracker.ui.watchlist.WatchlistViewModel
import com.solana.mobilewalletadapter.clientlib.ActivityResultSender
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CtPulseRoot(
    activityResultSender: ActivityResultSender,
    isMusicEnabled: Boolean,
    onToggleMusic: () -> Unit,
    mainViewModel: MainViewModel = hiltViewModel(),
) {
    CtPulseTheme {
        val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = Destination.entries.firstOrNull {
            it.route == navBackStackEntry?.destination?.route
        } ?: Destination.Home
        val authSession by mainViewModel.authSession.collectAsStateWithLifecycle()
        val emailAuthState by mainViewModel.emailAuthState.collectAsStateWithLifecycle()
        val user by mainViewModel.user.collectAsStateWithLifecycle()
        val walletGateState by mainViewModel.walletGateState.collectAsStateWithLifecycle()
        val snackbarHostState = remember { SnackbarHostState() }
        val context = LocalContext.current

        if (!authSession.isAuthenticated) {
            EmailAuthScreen(
                email = emailAuthState.email,
                password = emailAuthState.password,
                isLoading = emailAuthState.isLoading,
                message = emailAuthState.message,
                onEmailChange = mainViewModel::updateEmail,
                onPasswordChange = mainViewModel::updatePassword,
                onSignIn = mainViewModel::signInWithEmail,
                onCreateAccount = mainViewModel::createAccount,
            )
            return@CtPulseTheme
        }

        LaunchedEffect(authSession.isAuthenticated, user.isWalletConnected, activityResultSender) {
            if (authSession.isAuthenticated && !user.isWalletConnected) {
                mainViewModel.ensureWalletSignIn(activityResultSender)
            }
        }

        if (!user.isWalletConnected) {
            WalletRequiredScreen(
                isAuthorizing = walletGateState.isAuthorizing,
                message = walletGateState.message,
                onRetry = { mainViewModel.ensureWalletSignIn(activityResultSender) },
            )
            return@CtPulseTheme
        }

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.verticalGradient(
                        listOf(Ink800, Ink900)
                    )
                ),
            topBar = {
                CenterAlignedTopAppBar(
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = Ink800.copy(alpha = 0.96f)
                    ),
                    title = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Xtracker", fontWeight = FontWeight.Bold)
                            Text(
                                "Crypto signal tracker",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = onToggleMusic) {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = if (isMusicEnabled) "Disable music" else "Enable music",
                                tint = if (isMusicEnabled) LimeAlert else TextSecondary,
                            )
                        }
                        StatusChip(label = "${user.totalQueriesRemaining} left")
                        Spacer(Modifier.width(8.dp))
                        StatusChip(label = authSession.email ?: "Signed in")
                    }
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                NavigationBar(containerColor = Ink800.copy(alpha = 0.98f)) {
                    Destination.entries.forEach { destination ->
                        NavigationBarItem(
                            selected = currentDestination == destination,
                            onClick = {
                                navController.navigate(destination.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(destination.icon, contentDescription = destination.label) },
                            label = { Text(destination.label) }
                        )
                    }
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = Destination.Home.route,
                modifier = Modifier.padding(innerPadding)
            ) {
                composable(Destination.Home.route) {
                    HomeRoute(snackbarHostState = snackbarHostState)
                }
                composable(Destination.Watchlist.route) {
                    WatchlistRoute()
                }
                composable(Destination.History.route) {
                    HistoryRoute()
                }
                composable(Destination.Settings.route) {
                    SettingsRoute(snackbarHostState = snackbarHostState)
                }
            }
        }
    }
}

@Composable
private fun HomeRoute(
    snackbarHostState: SnackbarHostState,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val user by viewModel.user.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(state.errorMessage) {
        val message = state.errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
    }

    LaunchedEffect(state.paymentLaunchUrl) {
        val paymentUrl = state.paymentLaunchUrl ?: return@LaunchedEffect
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(paymentUrl)))
        }.onSuccess {
            viewModel.onPaymentLaunchHandled()
        }.onFailure {
            val message = if (it is ActivityNotFoundException) {
                "No Solana Pay compatible wallet was found."
            } else {
                it.message ?: "Failed to launch wallet payment."
            }
            viewModel.markWalletLaunchFailed(message)
        }
    }

    DisposableEffect(lifecycleOwner, state.showPaywall, state.paymentQuote?.intentId, state.isAwaitingPaymentConfirmation) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME &&
                state.showPaywall &&
                state.paymentQuote != null &&
                state.isAwaitingPaymentConfirmation
            ) {
                viewModel.verifyStarterPackPayment()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    if (state.showPaywall) {
        PaymentSheet(
            queriesRemaining = user.totalQueriesRemaining,
            paymentQuote = state.paymentQuote,
            isPreparingPayment = state.isPreparingPayment,
            isVerifyingPayment = state.isVerifyingPayment,
            isAwaitingPaymentConfirmation = state.isAwaitingPaymentConfirmation,
            paymentMessage = state.paymentMessage,
            onDismiss = viewModel::dismissPaywall,
            onUnlock = viewModel::unlockStarterPack,
            onVerifyPayment = viewModel::verifyStarterPackPayment,
        )
    }

    ScreenContainer {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SectionCard(title = "Search Screen") {
                OutlinedTextField(
                    value = state.keyword,
                    onValueChange = viewModel::updateKeyword,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Track a CT keyword") },
                    supportingText = { Text("Examples: RWA, DePIN, AI Agent, solana seeker. For tokens, include $, for example \$SKR.") }
                )
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("RWA", "DePIN", "AI Agent", "Memecoin", "Solana", "solana seeker").forEach { tag ->
                        AssistChip(
                            onClick = { viewModel.useSuggestedTag(tag) },
                            label = { Text(tag) }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TimeRange.entries.forEach { range ->
                        FilterChip(
                            selected = state.selectedRange == range,
                            onClick = { viewModel.selectRange(range) },
                            label = { Text(range.label) }
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = viewModel::analyze,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Bolt, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Analyze X signal")
                }
            }

            when {
                state.isLoading -> LoadingSection()
                state.report != null -> ReportSection(
                    report = state.report!!,
                    onShare = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, state.report!!.shareText())
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Xtracker report"))
                    }
                )
                else -> EmptyReportCard()
            }
        }
    }
}

@Composable
private fun WatchlistRoute() {
    ScreenContainer {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SectionCard(title = "Watchlist") {
                Text(
                    "Watchlist will become Xtracker's always-on monitoring layer. In the full version, you will be able to save keywords, token tickers, and narratives for continuous background tracking across X.",
                    color = TextSecondary
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "The system will watch for unusual attention spikes, narrative acceleration, and renewed KOL activity, then proactively notify you when a tracked topic starts moving before you manually search for it.",
                    color = TextSecondary
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "This feature is planned for the next version update and is not supported yet.",
                    color = LimeAlert,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun HistoryRoute(viewModel: HistoryViewModel = hiltViewModel()) {
    val history by viewModel.history.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var selectedHistoryId by remember { mutableStateOf<String?>(null) }
    val selectedItem = history.firstOrNull { it.id == selectedHistoryId }

    LaunchedEffect(history) {
        if (selectedHistoryId != null && history.none { it.id == selectedHistoryId }) {
            selectedHistoryId = null
        }
    }

    ScreenContainer {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SectionCard(title = "History") {
                Text(
                    "Recent analyses sync from your Firebase account history and update after each verified report run.",
                    color = TextSecondary
                )
            }
            if (history.isEmpty()) {
                EmptyStateCard("No reports yet", "Run your first hotspot analysis from Home.")
            } else {
                selectedItem?.let { item ->
                    ReportSection(
                        report = item.report,
                        onShare = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, item.report.shareText())
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share Xtracker report"))
                        }
                    )
                }
                history.forEach { item ->
                    HistoryCard(
                        item = item,
                        isSelected = item.id == selectedItem?.id,
                        onClick = {
                            selectedHistoryId = if (selectedHistoryId == item.id) null else item.id
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsRoute(
    snackbarHostState: SnackbarHostState,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val user by viewModel.user.collectAsStateWithLifecycle()
    val authSession by viewModel.authSession.collectAsStateWithLifecycle()
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.statusMessage) {
        val message = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
    }

    ScreenContainer {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SectionCard(title = "Wallet Session") {
                Text("Account email: ${authSession.email ?: "Not available"}")
                Spacer(Modifier.height(12.dp))
                Text("Free queries: ${user.freeQueriesRemaining}")
                Text("Paid queries: ${user.paidQueriesRemaining}")
                Spacer(Modifier.height(16.dp))
                OutlinedButton(onClick = viewModel::signOut) {
                    Icon(Icons.Default.Logout, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Sign out")
                }
            }

            SectionCard(title = "Disclaimer") {
                Text(
                    "The content provided by this app is based on public posts from the X platform and is organized by algorithmic analysis. It does not constitute investment advice.",
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun EmailAuthScreen(
    email: String,
    password: String,
    isLoading: Boolean,
    message: String?,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onSignIn: () -> Unit,
    onCreateAccount: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    listOf(Ink800, Ink900)
                )
            )
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        ElevatedCard(
            colors = CardDefaults.elevatedCardColors(containerColor = SurfacePanel),
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Sign In", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Use your email and password to access your Xtracker account. After sign-in, you will still need to connect a wallet before entering the app.",
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = onEmailChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Email") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = onPasswordChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                )
                if (!message.isNullOrBlank()) {
                    Text(message, color = LimeAlert)
                }
                Button(
                    onClick = onSignIn,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isLoading,
                ) {
                    Text(if (isLoading) "Signing in..." else "Sign in")
                }
                OutlinedButton(
                    onClick = onCreateAccount,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isLoading,
                ) {
                    Text("Create account")
                }
            }
        }
    }
}

@Composable
private fun WalletRequiredScreen(
    isAuthorizing: Boolean,
    message: String?,
    onRetry: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    listOf(Ink800, Ink900)
                )
            )
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        ElevatedCard(
            colors = CardDefaults.elevatedCardColors(containerColor = SurfacePanel),
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Connect Wallet", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    "A Solana wallet connection is required before Xtracker becomes available. Your login identity remains your email account.",
                    color = TextSecondary
                )
                Text(
                    if (isAuthorizing) {
                        "Connecting to your wallet and starting sign-in automatically."
                    } else {
                        "Complete wallet connection to continue."
                    },
                    color = TextSecondary
                )
                if (!message.isNullOrBlank()) {
                    Text(message, color = LimeAlert)
                }
                Button(
                    onClick = onRetry,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isAuthorizing,
                ) {
                    Text(if (isAuthorizing) "Connecting wallet..." else "Connect wallet")
                }
            }
        }
    }
}

@Composable
private fun ScreenContainer(content: @Composable ColumnScope.() -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(content = content)
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    ElevatedCard(
        colors = CardDefaults.elevatedCardColors(
            containerColor = SurfacePanel
        ),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                content()
            }
        )
    }
}

@Composable
private fun LoadingSection() {
    val transition = rememberInfiniteTransition(label = "loading")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "loadingAlpha"
    )

    SectionCard(title = "Analyzing live CT signal") {
        Text("Pulling posts, clustering narratives, ranking KOLs, and scoring signal quality.", color = TextSecondary)
        repeat(4) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .alpha(alpha)
                    .background(
                        color = SurfaceMuted,
                        shape = RoundedCornerShape(18.dp)
                    )
            )
        }
    }
}

@Composable
private fun ReportSection(
    report: AnalysisReport,
    onShare: () -> Unit,
) {
    SectionCard(title = "Analysis Report") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricPill("Heat", "${report.heatScore} ${report.heatLabel}")
            MetricPill("Sentiment", "${report.sentimentScore} ${report.sentimentLabel}")
            MetricPill("Updated", report.generatedAt.asDisplayString())
        }
        Text(report.summary, color = TextSecondary)
        HorizontalDivider(color = SurfaceMuted)
        ReportListSection("Core narratives", report.coreNarratives)
        ReportListSection("Key events", report.keyEvents)
        ReportListSection("KOL activity", report.kolActivity)
        ReportListSection("Trading signals", report.tradingSignals)
        ReportListSection("Risk flags", report.riskFlags)
        Text("Source posts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        report.sources.forEach { source ->
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceMuted),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(source.author, fontWeight = FontWeight.SemiBold)
                            Text("@${source.handle}", color = TextSecondary)
                        }
                        Text("${source.engagement} eng.", color = LimeAlert)
                    }
                    Text(source.excerpt, color = TextSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text(
                            source.url,
                            color = BluePulse,
                            modifier = Modifier.clickable { }
                        )
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onShare) {
                Icon(Icons.Default.Share, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Share")
            }
            OutlinedButton(onClick = {}) {
                Icon(Icons.Default.OpenInNew, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Save to history")
            }
        }
    }
}

@Composable
private fun PaymentSheet(
    queriesRemaining: Int,
    paymentQuote: PaymentQuote?,
    isPreparingPayment: Boolean,
    isVerifyingPayment: Boolean,
    isAwaitingPaymentConfirmation: Boolean,
    paymentMessage: String?,
    onDismiss: () -> Unit,
    onUnlock: () -> Unit,
    onVerifyPayment: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Free credits used up", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("You have $queriesRemaining credits left. Continue using Xtracker by purchasing 30 more credits for 0.1 SOL.")
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceMuted),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Starter Pack", style = MaterialTheme.typography.titleLarge)
                    Text("0.1 SOL one-time", color = LimeAlert, fontWeight = FontWeight.SemiBold)
                    Text("Tap More credits to open your Solana wallet and approve the payment. Credits unlock after on-chain confirmation.")
                    if (paymentQuote != null) {
                        Spacer(Modifier.height(8.dp))
                        Text("Treasury: ${paymentQuote.treasuryWallet}", color = TextSecondary)
                        Text("Credits on success: ${paymentQuote.credits}", color = TextSecondary)
                        Text("Reference: ${paymentQuote.reference.take(8)}...", color = TextSecondary)
                    }
                }
            }
            if (!paymentMessage.isNullOrBlank()) {
                Text(paymentMessage, color = TextSecondary)
            }
            Button(
                onClick = onUnlock,
                modifier = Modifier.fillMaxWidth(),
                enabled = !isPreparingPayment && !isVerifyingPayment && !isAwaitingPaymentConfirmation,
            ) {
                Text(if (isPreparingPayment) "Opening wallet..." else "More credits")
            }
            if (paymentQuote != null && isAwaitingPaymentConfirmation) {
                Button(
                    onClick = onVerifyPayment,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isPreparingPayment && !isVerifyingPayment,
                ) {
                    Text(if (isVerifyingPayment) "Checking on-chain payment..." else "Check payment status")
                }
            }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Maybe later")
            }
        }
    }
}

@Composable
private fun HistoryCard(
    item: HistoryItem,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) SurfaceMuted else SurfacePanel
        ),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(item.report.keyword, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(item.report.generatedAt.asDisplayString(), color = TextSecondary)
            Text(item.report.summary, color = TextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricPill("Heat", item.report.heatLabel)
                MetricPill("Sentiment", item.report.sentimentLabel)
            }
        }
    }
}

@Composable
private fun EmptyReportCard() {
    EmptyStateCard(
        title = "No report yet",
        description = "Run a query to see heat, sentiment, KOL activity, risks, and source links."
    )
}

@Composable
private fun EmptyStateCard(title: String, description: String) {
    SectionCard(title = title) {
        Text(description, color = TextSecondary)
    }
}

@Composable
private fun MetricPill(label: String, value: String) {
    Column(
        modifier = Modifier
            .background(
                color = SurfaceMuted,
                shape = RoundedCornerShape(18.dp)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        AnimatedContent(targetState = value, label = label) { text ->
            Text(text, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ReportListSection(title: String, items: List<String>) {
    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    items.forEach { item -> BulletLine(item) }
}

@Composable
private fun BulletLine(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            modifier = Modifier
                .padding(top = 8.dp)
                .size(8.dp)
                .background(BluePulse, CircleShape)
        )
        Text(text, color = TextSecondary)
    }
}

@Composable
private fun StatusChip(label: String) {
    Box(
        modifier = Modifier
            .background(
                color = SurfaceMuted,
                shape = RoundedCornerShape(999.dp)
            )
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}
