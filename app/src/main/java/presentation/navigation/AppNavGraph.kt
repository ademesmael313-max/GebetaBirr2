package com.gebetabirr.ethiopia.presentation.navigation

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.CryptoExchange
import com.gebetabirr.ethiopia.presentation.components.GebetaBlurEdge
import com.gebetabirr.ethiopia.presentation.components.GebetaLocaleTransitionContainer
import com.gebetabirr.ethiopia.presentation.components.GebetaProgressiveBackdrop
import com.gebetabirr.ethiopia.presentation.components.GebetaProgressiveChromeSurface
import com.gebetabirr.ethiopia.presentation.components.rememberGebetaProgressiveBackdrop
import com.gebetabirr.ethiopia.presentation.components.SharedCardTransitionContext
import com.gebetabirr.ethiopia.presentation.components.SharedCardTransitionNamespaces
import com.gebetabirr.ethiopia.presentation.screens.detail.BankDetailScreen
import com.gebetabirr.ethiopia.presentation.screens.detail.BankDetailViewModel
import com.gebetabirr.ethiopia.presentation.screens.crypto.CryptoBalancesScreen
import com.gebetabirr.ethiopia.presentation.screens.settings.CryptoExchangeConnectionsScreen
import com.gebetabirr.ethiopia.presentation.screens.crypto.CryptoExchangeDetailScreen
import com.gebetabirr.ethiopia.presentation.screens.home.HomeScreen
import com.gebetabirr.ethiopia.presentation.screens.home.HomeViewModel
import com.gebetabirr.ethiopia.presentation.screens.home.MonthlyMoneySummaryScreen
import com.gebetabirr.ethiopia.presentation.screens.propfirm.PropFirmImportScreen
import com.gebetabirr.ethiopia.presentation.screens.propfirm.PropFirmScreen
import com.gebetabirr.ethiopia.presentation.screens.settings.SettingsScreen
import com.gebetabirr.ethiopia.presentation.screens.settings.SettingsViewModel
import com.gebetabirr.ethiopia.presentation.screens.review.ReviewSmsScreen
import com.gebetabirr.ethiopia.presentation.screens.review.ReviewSmsViewModel
import com.gebetabirr.ethiopia.presentation.screens.transactions.TransactionsScreen
import com.gebetabirr.ethiopia.presentation.screens.transactions.TransactionsViewModel
import com.gebetabirr.ethiopia.presentation.feedback.TransactionArrivalFeedbackViewModel

sealed class Screen(
    val route: String,
    val labelResId: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    data object Home : Screen("home", R.string.tab_home, Icons.Filled.Home, Icons.Outlined.Home)
    data object MonthlySummary : Screen(
        "monthly_summary",
        R.string.monthly_summary_title,
        Icons.Filled.ReceiptLong,
        Icons.Outlined.ReceiptLong
    )
    data object Transactions : Screen("transactions", R.string.transactions, Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong)
    data object CryptoBalances : Screen(
        "crypto_balances",
        R.string.crypto_balances,
        Icons.Filled.AccountBalanceWallet,
        Icons.Outlined.AccountBalanceWallet
    )
    data object CryptoExchangeDetail : Screen(
        "crypto_exchange/{exchangeCode}?balancesHidden={balancesHidden}&source={source}",
        R.string.crypto_balances,
        Icons.Filled.AccountBalanceWallet,
        Icons.Outlined.AccountBalanceWallet
    ) {
        fun createRoute(
            exchange: CryptoExchange,
            balancesHidden: Boolean,
            source: String
        ): String = "crypto_exchange/${exchange.code}?balancesHidden=$balancesHidden&source=$source"
    }
    data object CryptoApiConnections : Screen(
        "crypto_api_connections",
        R.string.crypto_api_connections,
        Icons.Filled.AccountBalanceWallet,
        Icons.Outlined.AccountBalanceWallet
    )
    data object PropFirm : Screen(
        "prop_firm",
        R.string.prop_firm_title,
        Icons.Filled.AccountBalance,
        Icons.Outlined.AccountBalance
    )
    data object PropFirmImport : Screen(
        "prop_firm_import",
        R.string.prop_firm_import_title,
        Icons.Filled.AccountBalance,
        Icons.Outlined.AccountBalance
    )
    data object Settings : Screen("settings", R.string.settings, Icons.Filled.Settings, Icons.Outlined.Settings)
    data object Detail : Screen(
        "detail/{bankCode}?accountId={accountId}&balancesHidden={balancesHidden}",
        R.string.tab_banks,
        Icons.Filled.AccountBalance,
        Icons.Outlined.AccountBalance
    ) {
        fun createRoute(bankCode: String, accountId: Long, balancesHidden: Boolean): String =
            "detail/$bankCode?accountId=$accountId&balancesHidden=$balancesHidden"
    }
    data object ReviewSms : Screen("review_sms", R.string.review_sms, Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong)
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AppNavGraph(
    cryptoEnabled: Boolean,
    playLaunchMotion: Boolean,
    languageTag: String,
    arrivalFeedbackViewModel: TransactionArrivalFeedbackViewModel,
    widgetManualEntryRequestId: Long = 0L,
    onWidgetManualEntryRequestConsumed: (Long) -> Unit = {}
) {
    val feedbackState by arrivalFeedbackViewModel.state.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    var lifecycleStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> lifecycleStarted = true
                Lifecycle.Event.ON_STOP -> lifecycleStarted = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    LaunchedEffect(widgetManualEntryRequestId, currentDestination?.route) {
        if (
            widgetManualEntryRequestId == 0L ||
            currentDestination?.route == null ||
            currentDestination.route == Screen.Home.route
        ) {
            return@LaunchedEffect
        }
        navController.navigate(Screen.Home.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    val homeBackdrop = rememberGebetaProgressiveBackdrop()
    val homeScrollProgress = remember { mutableFloatStateOf(0f) }

    val bottomNavItems = remember(cryptoEnabled) {
        buildList<Screen> {
            add(Screen.Home)
            add(Screen.Transactions)
            if (cryptoEnabled) add(Screen.CryptoBalances)
            add(Screen.PropFirm)
            add(Screen.Settings)
        }
    }
    val bottomBarItems = remember(cryptoEnabled) {
        bottomNavItems.map { screen ->
            GebetaBottomBarItem(
                route = screen.route,
                labelResId = screen.labelResId,
                selectedIcon = screen.selectedIcon,
                unselectedIcon = screen.unselectedIcon
            )
        }
    }
    val selectedBottomScreen = bottomNavItems.firstOrNull { screen ->
        currentDestination?.hierarchy?.any { it.route == screen.route } == true
    } ?: Screen.Home

    val showBottomBar = bottomNavItems.any { it.route == currentDestination?.route }
    val showingHome = selectedBottomScreen.route == Screen.Home.route

    LaunchedEffect(lifecycleStarted, currentDestination?.route) {
        arrivalFeedbackViewModel.setActiveDestination(
            destination = currentDestination?.route,
            isStarted = lifecycleStarted
        )
    }

    LaunchedEffect(cryptoEnabled, currentDestination?.route) {
        val disabledCryptoRoute = !cryptoEnabled && (
            currentDestination?.route == Screen.CryptoBalances.route ||
                currentDestination?.route == Screen.CryptoExchangeDetail.route
            )
        if (disabledCryptoRoute && !navController.popBackStack()) {
            navController.navigate(Screen.Home.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    inclusive = false
                }
                launchSingleTop = true
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar && !showingHome) {
                AppNavigationChrome(
                    items = bottomBarItems,
                    selectedRoute = selectedBottomScreen.route,
                    onItemClick = { item ->
                        navController.navigate(item.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    falloffHeight = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            SharedTransitionLayout(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(MaterialTheme.colorScheme.background)
            ) {
                val sharedTransitionScope = this
                val motionSpecs = rememberGebetaNavTransitionSpecs()
                val sharedAxisOffsetPx = with(LocalDensity.current) { 28.dp.roundToPx() }
                NavHost(
                    navController = navController,
                    startDestination = Screen.Home.route,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                    enterTransition = {
                        gebetaEnterTransition(sharedAxisOffsetPx, motionSpecs)
                    },
                    exitTransition = {
                        gebetaExitTransition(sharedAxisOffsetPx, motionSpecs)
                    },
                    popEnterTransition = {
                        gebetaPopEnterTransition(sharedAxisOffsetPx, motionSpecs)
                    },
                    popExitTransition = {
                        gebetaPopExitTransition(sharedAxisOffsetPx, motionSpecs)
                    }
                ) {
                    composable(Screen.Home.route) {
                        LocaleTransitionDestination(
                            languageTag = languageTag,
                            animatedVisibilityScope = this,
                            roundOnPredictivePop = false
                        ) {
                            val viewModel: HomeViewModel = hiltViewModel()
                            val sharedTransition = SharedCardTransitionContext(
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = this,
                                keyNamespace = SharedCardTransitionNamespaces.HOME
                            )
                            HomeScreen(
                                sharedTransition = sharedTransition,
                                viewModel = viewModel,
                                widgetManualEntryRequestId = widgetManualEntryRequestId,
                                onWidgetManualEntryRequestConsumed = onWidgetManualEntryRequestConsumed,
                                arrivalUpdate = feedbackState.activeUpdate
                                    ?.takeIf {
                                        lifecycleStarted && it.destination == Screen.Home.route
                                    }
                                    ?.update,
                                onArrivalUpdateConsumed = arrivalFeedbackViewModel::onUpdateConsumed,
                                isArrivalFeedbackActive = lifecycleStarted &&
                                    currentDestination?.route == Screen.Home.route,
                                cryptoEnabled = cryptoEnabled,
                                onCryptoClick = {
                                    if (cryptoEnabled) navController.navigate(Screen.CryptoBalances.route)
                                },
                                onCryptoExchangeClick = { exchange, balancesHidden ->
                                    if (cryptoEnabled) {
                                        navController.navigate(
                                            Screen.CryptoExchangeDetail.createRoute(
                                                exchange,
                                                balancesHidden,
                                                SharedCardTransitionNamespaces.HOME
                                            )
                                        )
                                    }
                                },
                                playLaunchMotion = playLaunchMotion,
                                progressiveBackdrop = homeBackdrop,
                                onChromeScrollProgressChanged = { homeScrollProgress.floatValue = it },
                                onAccountClick = { accountId, bankCode, balancesHidden ->
                                    navController.navigate(
                                        Screen.Detail.createRoute(bankCode, accountId, balancesHidden)
                                    )
                                },
                                onReviewSms = { navController.navigate(Screen.ReviewSms.route) },
                                onMonthlySummaryClick = {
                                    navController.navigate(Screen.MonthlySummary.route) {
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }
                    }

                    composable(Screen.MonthlySummary.route) {
                        LocaleTransitionDestination(
                            languageTag = languageTag,
                            animatedVisibilityScope = this,
                            roundOnPredictivePop = true
                        ) {
                            val homeBackStackEntry = remember(navController) {
                                navController.getBackStackEntry(Screen.Home.route)
                            }
                            val viewModel: HomeViewModel = hiltViewModel(homeBackStackEntry)
                            MonthlyMoneySummaryScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }

                    composable(Screen.Transactions.route) {
                        LocaleTransitionDestination(
                            languageTag = languageTag,
                            animatedVisibilityScope = this,
                            roundOnPredictivePop = false
                        ) {
                            val viewModel: TransactionsViewModel = hiltViewModel()
                            val sharedTransition = SharedCardTransitionContext(
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = this,
                                keyNamespace = SharedCardTransitionNamespaces.TRANSACTIONS
                            )
                            TransactionsScreen(
                                viewModel = viewModel,
                                onReviewSms = { navController.navigate(Screen.ReviewSms.route) },
                                sharedTransition = sharedTransition,
                                arrivalUpdate = feedbackState.activeUpdate
                                    ?.takeIf {
                                        lifecycleStarted && it.destination == Screen.Transactions.route
                                    }
                                    ?.update,
                                onArrivalUpdateConsumed = arrivalFeedbackViewModel::onUpdateConsumed,
                                isArrivalFeedbackActive = lifecycleStarted &&
                                    currentDestination?.route == Screen.Transactions.route
                            )
                        }
                    }

                    composable(Screen.ReviewSms.route) {
                        LocaleTransitionDestination(
                            languageTag = languageTag,
                            animatedVisibilityScope = this,
                            roundOnPredictivePop = true
                        ) {
                            val viewModel: ReviewSmsViewModel = hiltViewModel()
                            ReviewSmsScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }

                    composable(Screen.CryptoBalances.route) {
                        LocaleTransitionDestination(
                            languageTag = languageTag,
                            animatedVisibilityScope = this,
                            roundOnPredictivePop = false
                        ) {
                            if (cryptoEnabled) {
                                val sharedTransition = SharedCardTransitionContext(
                                    sharedTransitionScope = sharedTransitionScope,
                                    animatedVisibilityScope = this,
                                    keyNamespace = SharedCardTransitionNamespaces.CRYPTO_BALANCES
                                )
                                CryptoBalancesScreen(
                                    sharedTransition = sharedTransition,
                                    onExchangeClick = { exchange, balancesHidden ->
                                        navController.navigate(
                                            Screen.CryptoExchangeDetail.createRoute(
                                                exchange,
                                                balancesHidden,
                                                SharedCardTransitionNamespaces.CRYPTO_BALANCES
                                            )
                                        )
                                    }
                                )
                            }
                        }
                    }

                    composable(
                        route = Screen.CryptoExchangeDetail.route,
                        arguments = listOf(
                            navArgument("exchangeCode") { type = NavType.StringType },
                            navArgument("balancesHidden") {
                                type = NavType.BoolType
                                defaultValue = false
                            },
                            navArgument("source") {
                                type = NavType.StringType
                                defaultValue = SharedCardTransitionNamespaces.HOME
                            }
                        )
                    ) { entry ->
                        LocaleTransitionDestination(
                            languageTag = languageTag,
                            animatedVisibilityScope = this,
                            roundOnPredictivePop = true
                        ) {
                            val exchangeCode = entry.arguments?.getString("exchangeCode")
                            val sourceNamespace = entry.arguments?.getString("source")
                                ?.takeIf {
                                    it == SharedCardTransitionNamespaces.HOME ||
                                        it == SharedCardTransitionNamespaces.CRYPTO_BALANCES
                                }
                                ?: SharedCardTransitionNamespaces.HOME
                            val exchange = CryptoExchange.entries.firstOrNull { it.code == exchangeCode }
                            if (cryptoEnabled && exchange != null) {
                                val sharedTransition = SharedCardTransitionContext(
                                    sharedTransitionScope = sharedTransitionScope,
                                    animatedVisibilityScope = this,
                                    keyNamespace = sourceNamespace
                                )
                                CryptoExchangeDetailScreen(
                                    exchange = exchange,
                                    sharedTransition = sharedTransition,
                                    onBack = { navController.popBackStack() },
                                    onManageCrypto = { navController.navigate(Screen.CryptoBalances.route) }
                                )
                            } else {
                                LaunchedEffect(exchangeCode, cryptoEnabled) {
                                    navController.popBackStack()
                                }
                            }
                        }
                    }

                    composable(Screen.CryptoApiConnections.route) {
                        LocaleTransitionDestination(
                            languageTag = languageTag,
                            animatedVisibilityScope = this,
                            roundOnPredictivePop = true
                        ) {
                            CryptoExchangeConnectionsScreen(onBack = { navController.popBackStack() })
                        }
                    }

                    composable(Screen.PropFirm.route) {
                        LocaleTransitionDestination(
                            languageTag = languageTag,
                            animatedVisibilityScope = this,
                            roundOnPredictivePop = false
                        ) {
                            PropFirmScreen(
                                onOpenImport = { navController.navigate(Screen.PropFirmImport.route) }
                            )
                        }
                    }

                    composable(Screen.PropFirmImport.route) {
                        LocaleTransitionDestination(
                            languageTag = languageTag,
                            animatedVisibilityScope = this,
                            roundOnPredictivePop = true
                        ) {
                            PropFirmImportScreen(
                                onBack = { navController.popBackStack() },
                                onViewDashboard = {
                                    // Back from the import screen returns to the Prop firm tab.
                                    navController.popBackStack()
                                }
                            )
                        }
                    }

                    composable(Screen.Settings.route) {
                        LocaleTransitionDestination(
                            languageTag = languageTag,
                            animatedVisibilityScope = this,
                            roundOnPredictivePop = false
                        ) {
                            val viewModel: SettingsViewModel = hiltViewModel()
                            SettingsScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenCrypto = {
                                    if (cryptoEnabled) navController.navigate(Screen.CryptoBalances.route)
                                },
                                onManageCryptoConnections = {
                                    navController.navigate(Screen.CryptoApiConnections.route)
                                }
                            )
                        }
                    }

                    composable(
                        route = Screen.Detail.route,
                        arguments = listOf(
                            navArgument("bankCode") { type = NavType.StringType },
                            navArgument("accountId") {
                                type = NavType.LongType
                                defaultValue = -1L
                            },
                            navArgument("balancesHidden") {
                                type = NavType.BoolType
                                defaultValue = false
                            }
                        )
                    ) {
                        LocaleTransitionDestination(
                            languageTag = languageTag,
                            animatedVisibilityScope = this,
                            roundOnPredictivePop = true
                        ) {
                            val viewModel: BankDetailViewModel = hiltViewModel()
                            val sharedTransition = SharedCardTransitionContext(
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = this
                            )
                            BankDetailScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                sharedTransition = sharedTransition
                            )
                        }
                    }
                }
            }
            if (showBottomBar && showingHome) {
                AppNavigationChrome(
                    items = bottomBarItems,
                    selectedRoute = selectedBottomScreen.route,
                    onItemClick = { item ->
                        navController.navigate(item.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    scrollProgressState = homeScrollProgress,
                    falloffHeight = 48.dp,
                    backdrop = homeBackdrop,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                )
            }
        }
    }
}

@Composable
private fun AppNavigationChrome(
    items: List<GebetaBottomBarItem>,
    selectedRoute: String,
    onItemClick: (GebetaBottomBarItem) -> Unit,
    modifier: Modifier = Modifier,
    scrollProgress: Float = 0f,
    scrollProgressState: State<Float>? = null,
    falloffHeight: Dp = 0.dp,
    backdrop: GebetaProgressiveBackdrop? = null
) {
    val colors = MaterialTheme.colorScheme
    val borderBrush = remember(colors.surfaceVariant, colors.outline, colors.primary) {
        Brush.linearGradient(
            listOf(
                colors.surfaceVariant.copy(alpha = 0.72f),
                colors.outline.copy(alpha = 0.22f),
                colors.primary.copy(alpha = 0.3f),
                colors.surfaceVariant.copy(alpha = 0.42f)
            )
        )
    }
    val surfaceSheenBrush = remember(colors.surfaceVariant, colors.surface, colors.primary) {
        Brush.verticalGradient(
            listOf(
                colors.surfaceVariant.copy(alpha = 0.16f),
                colors.surface.copy(alpha = 0.02f),
                colors.primary.copy(alpha = 0.08f)
            )
        )
    }
    val topEdgeBrush = remember(colors.surfaceVariant) {
        Brush.horizontalGradient(
            listOf(
                Color.Transparent,
                colors.surfaceVariant.copy(alpha = 0.28f),
                Color.Transparent
            )
        )
    }

    GebetaProgressiveChromeSurface(
        scrollProgress = scrollProgress,
        scrollProgressState = scrollProgressState,
        edge = GebetaBlurEdge.BOTTOM,
        chromeHeight = 90.dp,
        falloffHeight = falloffHeight,
        backdrop = backdrop,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp)
                .padding(bottom = 10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = colors.surface.copy(alpha = 0.78f),
                shadowElevation = 14.dp,
                border = BorderStroke(1.dp, borderBrush)
            ) {
                Box {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(surfaceSheenBrush)
                    )
                    GebetaLiquidBottomBar(
                        items = items,
                        selectedRoute = selectedRoute,
                        onItemClick = onItemClick,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp)
                            .height(1.dp)
                            .background(topEdgeBrush)
                    )
                }
            }
        }
    }
}

/**
 * Keep locale transitions inside the destination so the NavHost/NavController stays mounted and
 * its active route and back stack survive an in-place language change.
 */
@Composable
private fun LocaleTransitionDestination(
    languageTag: String,
    animatedVisibilityScope: AnimatedVisibilityScope,
    roundOnPredictivePop: Boolean,
    content: @Composable () -> Unit
) {
    GebetaPredictiveBackContainer(
        animatedVisibilityScope = animatedVisibilityScope,
        roundOnPredictivePop = roundOnPredictivePop,
        modifier = Modifier.fillMaxSize()
    ) {
        GebetaLocaleTransitionContainer(
            languageTag = languageTag,
            modifier = Modifier.fillMaxSize()
        ) {
            content()
        }
    }
}
