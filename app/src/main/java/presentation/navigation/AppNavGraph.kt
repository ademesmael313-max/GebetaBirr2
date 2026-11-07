package com.gebetabirr.ethiopia.presentation.navigation

import android.net.Uri
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.gebetabirr.ethiopia.presentation.screens.analytics.AnalyticsScreen
import com.gebetabirr.ethiopia.presentation.screens.analytics.AnalyticsViewModel
import com.gebetabirr.ethiopia.presentation.screens.more.MoreScreen
import com.gebetabirr.ethiopia.presentation.screens.detail.BankDetailScreen
import com.gebetabirr.ethiopia.presentation.screens.detail.BankDetailViewModel
import com.gebetabirr.ethiopia.presentation.screens.crypto.CryptoBalancesScreen
import com.gebetabirr.ethiopia.presentation.screens.settings.CryptoExchangeConnectionsScreen
import com.gebetabirr.ethiopia.presentation.screens.crypto.CryptoExchangeDetailScreen
import com.gebetabirr.ethiopia.presentation.screens.propfirm.PropFirmTrackingScreen
import com.gebetabirr.ethiopia.presentation.screens.home.HomeScreen
import com.gebetabirr.ethiopia.presentation.screens.home.HomeViewModel
import com.gebetabirr.ethiopia.presentation.screens.settings.SettingsScreen
import com.gebetabirr.ethiopia.presentation.screens.settings.SettingsViewModel
import com.gebetabirr.ethiopia.presentation.screens.review.ReviewSmsScreen
import com.gebetabirr.ethiopia.presentation.screens.review.ReviewSmsViewModel
import com.gebetabirr.ethiopia.presentation.screens.transactions.TransactionsScreen
import com.gebetabirr.ethiopia.presentation.screens.transactions.TransactionsViewModel
import com.gebetabirr.ethiopia.presentation.screens.qibla.QiblaScreen
import com.gebetabirr.ethiopia.presentation.screens.tradingjournal.TradeJournalScreen
import com.gebetabirr.ethiopia.presentation.screens.tradingjournal.TradeJournalViewModel

sealed class Screen(
    val route: String,
    val labelResId: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    data object Home : Screen("home", R.string.tab_home, Icons.Filled.Home, Icons.Outlined.Home)
    data object Transactions : Screen("transactions", R.string.transactions, Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong)
    data object CryptoBalances : Screen(
        "crypto_balances",
        R.string.crypto_balances,
        Icons.Filled.AccountBalanceWallet,
        Icons.Outlined.AccountBalanceWallet
    )
    data object CryptoExchangeDetail : Screen(
        "crypto_exchange/{exchangeCode}",
        R.string.crypto_balances,
        Icons.Filled.AccountBalanceWallet,
        Icons.Outlined.AccountBalanceWallet
    )
    data object CryptoApiConnections : Screen(
        "crypto_api_connections",
        R.string.crypto_api_connections,
        Icons.Filled.AccountBalanceWallet,
        Icons.Outlined.AccountBalanceWallet
    )
    data object PropFirmTracking : Screen(
        "prop_firm_tracking?accountKey={accountKey}",
        R.string.prop_firm_tracking,
        Icons.Filled.AccountBalanceWallet,
        Icons.Outlined.AccountBalanceWallet
    ) {
        fun routeFor(accountKey: String? = null): String =
            accountKey?.let { "prop_firm_tracking?accountKey=${Uri.encode(it)}" }
                ?: "prop_firm_tracking"
    }
    data object Analytics : Screen("analytics", R.string.analytics, Icons.Filled.Analytics, Icons.Outlined.Analytics)
    data object More : Screen("more", R.string.tab_more, Icons.Filled.MoreHoriz, Icons.Outlined.MoreHoriz)
    data object TradeJournal : Screen(
        "trade_journal",
        R.string.trade_journal_title,
        Icons.Filled.Analytics,
        Icons.Outlined.Analytics
    )
    data object Qibla : Screen("qibla", R.string.qibla, Icons.Filled.Explore, Icons.Outlined.Explore)
    data object Settings : Screen("settings", R.string.settings, Icons.Filled.Settings, Icons.Outlined.Settings)
    data object Detail : Screen("detail/{bankCode}", R.string.tab_banks, Icons.Filled.AccountBalance, Icons.Outlined.AccountBalance)
    data object ReviewSms : Screen("review_sms", R.string.review_sms, Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong)
}

@Composable
fun AppNavGraph(
    cryptoEnabled: Boolean,
    propFirmTrackingEnabled: Boolean,
    playLaunchMotion: Boolean
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val bottomNavItems = buildList<Screen> {
        add(Screen.Home)
        add(Screen.Transactions)
        add(Screen.Analytics)
        if (cryptoEnabled) add(Screen.CryptoBalances)
        add(Screen.More)
        add(Screen.Settings)
    }

    val showBottomBar = currentDestination?.route in bottomNavItems.map { it.route }

    LaunchedEffect(cryptoEnabled, propFirmTrackingEnabled, currentDestination?.route) {
        val disabledFeatureRoute =
            (!cryptoEnabled && currentDestination?.route == Screen.CryptoBalances.route) ||
                (!cryptoEnabled && currentDestination?.route == Screen.CryptoExchangeDetail.route) ||
                (!propFirmTrackingEnabled && currentDestination?.route == Screen.PropFirmTracking.route)
        if (disabledFeatureRoute && !navController.popBackStack()) {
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
            if (showBottomBar) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                        shadowElevation = 14.dp,
                        border = BorderStroke(
                            1.dp,
                            Brush.linearGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.72f),
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.22f),
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                                    Color.White.copy(alpha = 0.42f)
                                )
                            )
                        )
                    ) {
                        Box {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.White.copy(alpha = 0.12f),
                                                MaterialTheme.colorScheme.surface.copy(alpha = 0.02f),
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                                            )
                                        )
                                    )
                            )
                            NavigationBar(
                                containerColor = Color.Transparent,
                                tonalElevation = 0.dp,
                                windowInsets = WindowInsets(0, 0, 0, 0)
                            ) {
                                bottomNavItems.forEach { screen ->
                                    val selected =
                                        currentDestination?.hierarchy?.any { it.route == screen.route } == true
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            navController.navigate(screen.route) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        icon = {
                                            val iconScale by animateFloatAsState(
                                                targetValue = if (selected) 1.08f else 1f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                                    stiffness = Spring.StiffnessMedium
                                                ),
                                                label = "navigation-icon-scale"
                                            )
                                            Icon(
                                                imageVector = if (selected) screen.selectedIcon
                                                else screen.unselectedIcon,
                                                contentDescription = stringResource(screen.labelResId),
                                                modifier = Modifier.graphicsLayer {
                                                    scaleX = iconScale
                                                    scaleY = iconScale
                                                }
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = stringResource(screen.labelResId),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                maxLines = 1
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
                                        )
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .padding(horizontal = 28.dp)
                                    .height(1.dp)
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                Color.Transparent,
                                                Color.White.copy(alpha = 0.7f),
                                                Color.Transparent
                                            )
                                        )
                                    )
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
            modifier = Modifier.padding(innerPadding),
            enterTransition = {
                fadeIn(animationSpec = tween(220)) + slideIntoContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.Start,
                    animationSpec = tween(260),
                    initialOffset = { fullSlide -> fullSlide / 7 }
                )
            },
            exitTransition = {
                fadeOut(animationSpec = tween(160)) + slideOutOfContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.Start,
                    animationSpec = tween(220),
                    targetOffset = { fullSlide -> fullSlide / 9 }
                )
            },
            popEnterTransition = {
                fadeIn(animationSpec = tween(220)) + slideIntoContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.End,
                    animationSpec = tween(260),
                    initialOffset = { fullSlide -> fullSlide / 7 }
                )
            },
            popExitTransition = {
                fadeOut(animationSpec = tween(160)) + slideOutOfContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.End,
                    animationSpec = tween(220),
                    targetOffset = { fullSlide -> fullSlide / 9 }
                )
            }
        ) {
            composable(Screen.Home.route) {
                val viewModel: HomeViewModel = hiltViewModel()
                HomeScreen(
                    viewModel = viewModel,
                    cryptoEnabled = cryptoEnabled,
                    onCryptoClick = {
                        if (cryptoEnabled) navController.navigate(Screen.CryptoBalances.route)
                    },
                    onCryptoExchangeClick = { exchange ->
                        if (cryptoEnabled) navController.navigate("crypto_exchange/${exchange.code}")
                    },
                    playLaunchMotion = playLaunchMotion,
                    onAccountClick = { _, bankCode ->
                        navController.navigate("detail/$bankCode")
                    },
                    onReviewSms = { navController.navigate(Screen.ReviewSms.route) }
                )
            }

            composable(Screen.More.route) {
                val homeEntry = remember(navController) {
                    navController.getBackStackEntry(Screen.Home.route)
                }
                val homeViewModel: HomeViewModel = hiltViewModel(homeEntry)
                val tradeJournalViewModel: TradeJournalViewModel = hiltViewModel()
                MoreScreen(
                    viewModel = homeViewModel,
                    tradeJournalViewModel = tradeJournalViewModel,
                    propFirmTrackingEnabled = propFirmTrackingEnabled,
                    onOpenPropFirm = { accountKey ->
                        if (propFirmTrackingEnabled) {
                            navController.navigate(Screen.PropFirmTracking.routeFor(accountKey))
                        }
                    },
                    onOpenTradingJournal = {
                        navController.navigate(Screen.TradeJournal.route)
                    },
                    onOpenQibla = { navController.navigate(Screen.Qibla.route) }
                )
            }

            composable(Screen.Transactions.route) {
                val viewModel: TransactionsViewModel = hiltViewModel()
                TransactionsScreen(
                    viewModel = viewModel,
                    onReviewSms = { navController.navigate(Screen.ReviewSms.route) }
                )
            }

            composable(Screen.ReviewSms.route) {
                val viewModel: ReviewSmsViewModel = hiltViewModel()
                ReviewSmsScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Screen.CryptoBalances.route) {
                if (cryptoEnabled) {
                    CryptoBalancesScreen(
                        onExchangeClick = { exchange ->
                            navController.navigate("crypto_exchange/${exchange.code}")
                        }
                    )
                }
            }

            composable(
                route = Screen.CryptoExchangeDetail.route,
                arguments = listOf(navArgument("exchangeCode") { type = NavType.StringType })
            ) { entry ->
                val exchangeCode = entry.arguments?.getString("exchangeCode")
                val exchange = CryptoExchange.entries.firstOrNull { it.code == exchangeCode }
                if (cryptoEnabled && exchange != null) {
                    CryptoExchangeDetailScreen(
                        exchange = exchange,
                        onBack = { navController.popBackStack() },
                        onManageCrypto = { navController.navigate(Screen.CryptoBalances.route) }
                    )
                } else {
                    LaunchedEffect(exchangeCode, cryptoEnabled) {
                        navController.popBackStack()
                    }
                }
            }

            composable(Screen.CryptoApiConnections.route) {
                CryptoExchangeConnectionsScreen(onBack = { navController.popBackStack() })
            }

            composable(
                route = Screen.PropFirmTracking.route,
                arguments = listOf(
                    navArgument("accountKey") {
                        type = NavType.StringType
                        defaultValue = ""
                    }
                )
            ) { entry ->
                if (propFirmTrackingEnabled) {
                    PropFirmTrackingScreen(
                        onBack = { navController.popBackStack() },
                        initialAccountKey = entry.arguments?.getString("accountKey")
                    )
                }
            }

            composable(Screen.TradeJournal.route) {
                val viewModel: TradeJournalViewModel = hiltViewModel()
                TradeJournalScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Screen.Analytics.route) {
                val viewModel: AnalyticsViewModel = hiltViewModel()
                AnalyticsScreen(
                    viewModel = viewModel,
                    onOpenTradingJournal = { navController.navigate(Screen.TradeJournal.route) }
                )
            }

            composable(Screen.Qibla.route) {
                QiblaScreen(onBack = { navController.popBackStack() })
            }

            composable(Screen.Settings.route) {
                val viewModel: SettingsViewModel = hiltViewModel()
                SettingsScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onOpenCrypto = {
                        if (cryptoEnabled) navController.navigate(Screen.CryptoBalances.route)
                    },
                    onManageCryptoConnections = {
                        navController.navigate(Screen.CryptoApiConnections.route)
                    },
                    onOpenPropFirmTracker = {
                        if (propFirmTrackingEnabled) {
                            navController.navigate(Screen.PropFirmTracking.routeFor())
                        }
                    },
                    onOpenTradingJournal = {
                        navController.navigate(Screen.TradeJournal.route)
                    }
                )
            }

            composable(
                route = Screen.Detail.route,
                arguments = listOf(navArgument("bankCode") { type = NavType.StringType })
            ) {
                val viewModel: BankDetailViewModel = hiltViewModel()
                BankDetailScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
