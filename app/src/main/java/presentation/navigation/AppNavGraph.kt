package com.gebetabirr.ethiopia.presentation.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import com.gebetabirr.ethiopia.presentation.screens.detail.BankDetailScreen
import com.gebetabirr.ethiopia.presentation.screens.detail.BankDetailViewModel
import com.gebetabirr.ethiopia.presentation.screens.crypto.CryptoBalancesScreen
import com.gebetabirr.ethiopia.presentation.screens.settings.CryptoExchangeConnectionsScreen
import com.gebetabirr.ethiopia.presentation.screens.crypto.CryptoExchangeDetailScreen
import com.gebetabirr.ethiopia.presentation.screens.home.HomeScreen
import com.gebetabirr.ethiopia.presentation.screens.home.HomeViewModel
import com.gebetabirr.ethiopia.presentation.screens.propfirm.PropFirmImportScreen
import com.gebetabirr.ethiopia.presentation.screens.propfirm.PropFirmScreen
import com.gebetabirr.ethiopia.presentation.screens.settings.SettingsScreen
import com.gebetabirr.ethiopia.presentation.screens.settings.SettingsViewModel
import com.gebetabirr.ethiopia.presentation.screens.review.ReviewSmsScreen
import com.gebetabirr.ethiopia.presentation.screens.review.ReviewSmsViewModel
import com.gebetabirr.ethiopia.presentation.screens.transactions.TransactionsScreen
import com.gebetabirr.ethiopia.presentation.screens.transactions.TransactionsViewModel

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
    data object Detail : Screen("detail/{bankCode}", R.string.tab_banks, Icons.Filled.AccountBalance, Icons.Outlined.AccountBalance)
    data object ReviewSms : Screen("review_sms", R.string.review_sms, Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong)
}

@Composable
fun AppNavGraph(
    cryptoEnabled: Boolean,
    playLaunchMotion: Boolean
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val bottomNavItems = buildList<Screen> {
        add(Screen.Home)
        add(Screen.Transactions)
        if (cryptoEnabled) add(Screen.CryptoBalances)
        add(Screen.PropFirm)
        add(Screen.Settings)
    }

    val showBottomBar = currentDestination?.route in bottomNavItems.map { it.route }
    val selectedBottomIndex = bottomNavItems.indexOfFirst { screen ->
        currentDestination?.hierarchy?.any { it.route == screen.route } == true
    }.coerceAtLeast(0)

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
                            // One shared pill glides between destinations instead of the
                            // selected background popping independently inside each tab.
                            GlidingNavigationPill(
                                selectedIndex = selectedBottomIndex,
                                itemCount = bottomNavItems.size,
                                modifier = Modifier.matchParentSize()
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
                                            indicatorColor = Color.Transparent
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
                fadeIn(animationSpec = tween(220)) +
                    scaleIn(
                        initialScale = 0.965f,
                        animationSpec = spring(dampingRatio = 0.9f, stiffness = 520f)
                    ) + slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Start,
                        animationSpec = tween(300),
                        initialOffset = { fullSlide -> fullSlide / 7 }
                    )
            },
            exitTransition = {
                fadeOut(animationSpec = tween(180)) +
                    scaleOut(
                        targetScale = 0.975f,
                        animationSpec = tween(260)
                    ) + slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Start,
                        animationSpec = tween(260),
                        targetOffset = { fullSlide -> fullSlide / 9 }
                    )
            },
            popEnterTransition = {
                fadeIn(animationSpec = tween(220)) +
                    scaleIn(
                        initialScale = 0.975f,
                        animationSpec = spring(dampingRatio = 0.9f, stiffness = 520f)
                    ) + slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.End,
                        animationSpec = tween(300),
                        initialOffset = { fullSlide -> fullSlide / 7 }
                    )
            },
            popExitTransition = {
                fadeOut(animationSpec = tween(180)) +
                    scaleOut(
                        targetScale = 0.965f,
                        animationSpec = tween(260)
                    ) + slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.End,
                        animationSpec = tween(260),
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

            composable(Screen.PropFirm.route) {
                PropFirmScreen(
                    onOpenImport = { navController.navigate(Screen.PropFirmImport.route) }
                )
            }

            composable(Screen.PropFirmImport.route) {
                PropFirmImportScreen(
                    onBack = { navController.popBackStack() },
                    onViewDashboard = {
                        // Back from the import screen returns to the Prop firm tab.
                        navController.popBackStack()
                    }
                )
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


@Composable
private fun GlidingNavigationPill(
    selectedIndex: Int,
    itemCount: Int,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier) {
        val pillWidth = 58.dp
        val itemWidth = maxWidth / itemCount.toFloat()
        val targetOffset = itemWidth * selectedIndex.toFloat() + (itemWidth - pillWidth) / 2f
        val pillOffset by animateDpAsState(
            targetValue = targetOffset,
            animationSpec = spring(
                dampingRatio = 0.78f,
                stiffness = 430f
            ),
            label = "navigation-pill-glide"
        )

        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = 12.dp)
                .offset(x = pillOffset)
                .size(width = pillWidth, height = 32.dp)
                .shadow(
                    elevation = 4.dp,
                    shape = RoundedCornerShape(50),
                    clip = false,
                    ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.26f)
                )
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f))
        )
    }
}
