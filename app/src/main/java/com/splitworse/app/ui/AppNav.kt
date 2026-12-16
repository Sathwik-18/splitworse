package com.splitworse.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import com.splitworse.app.ui.theme.Motion
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.splitworse.app.ui.theme.LocalToaster
import com.splitworse.app.ui.theme.Toaster
import com.splitworse.app.ui.theme.Celebrator
import com.splitworse.app.ui.theme.ConfettiOverlay
import com.splitworse.app.ui.theme.LocalCelebrate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.splitworse.app.app

/** Every screen and how you get from one to another. */
@Composable
fun AppNav(openGroup: String? = null, coldStart: Boolean = false) {
    val app = LocalContext.current.app
    val nav = rememberNavController()
    val start = remember { app.nextRoute() }
    val snackHost = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val toaster = remember { Toaster(snackHost, scope) }
    val celebrator = remember { Celebrator() }
    val calcBar = remember { CalcBarState() }

    /** After each setup step, go to whatever step comes next, clearing the history. */
    fun advance() {
        nav.navigate(app.nextRoute()) { popUpTo(0) { inclusive = true } }
    }

    LaunchedEffect(Unit) {
        if (openGroup != null && start == "groups") nav.navigate("group/$openGroup")
    }

    // iOS-style push: the new screen slides fully in from the right while the old one drifts
    // a quarter-width left and dims. Back (button or predictive back swipe) plays it in reverse.
    val push = tween<IntOffset>(Motion.PUSH_MS, easing = Motion.Push)
    val dim = tween<Float>(Motion.PUSH_MS, easing = Motion.Push)
    // Opening animation on a cold start: the long one the first time, a short one after.
    var intro by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(coldStart) }
    val fullIntro = remember { !com.splitworse.app.ui.theme.Appearance.introSeen }
    CompositionLocalProvider(
        LocalToaster provides toaster, LocalCelebrate provides celebrator, LocalCalcBar provides calcBar,
        com.splitworse.app.ui.theme.LocalRevealed provides !intro,
    ) {
    Box(Modifier.fillMaxSize()) {
    NavHost(
        nav, startDestination = start,
        enterTransition = { slideInHorizontally(push) { it } },
        exitTransition = { slideOutHorizontally(push) { -it / 4 } + fadeOut(dim, targetAlpha = 0.6f) },
        popEnterTransition = { slideInHorizontally(push) { -it / 4 } + fadeIn(dim, initialAlpha = 0.6f) },
        popExitTransition = { slideOutHorizontally(push) { it } },
    ) {
        composable("signin") { SignInScreen(onDone = ::advance) }
        composable("onboarding") { OnboardingScreen(onDone = ::advance) }
        composable("recovery") { RecoveryScreen(onDone = ::advance) }
        composable("groups") {
            HomeShell(
                onOpenGroup = { nav.navigate("group/$it") },
                onNewGroup = { nav.navigate("newGroup") },
                onJoin = { nav.navigate("join") },
                onAddExpense = { g -> nav.navigate("group/$g/form") },
                onOpenExpense = { g, e -> nav.navigate("group/$g/expense/$e") },
                onSignedOut = ::advance,
                onAppearance = { nav.navigate("appearance") },
                onOpenPerson = { nav.navigate("person/" + android.net.Uri.encode(it)) },
            )
        }
        composable("person/{k}") { b ->
            PersonScreen(
                b.arguments!!.getString("k")!!,
                onBack = { nav.popBackStack() },
                onOpenExpense = { g, e -> nav.navigate("group/$g/expense/$e") },
                onOpenGroup = { g -> nav.navigate("group/$g") },
            )
        }
        composable("appearance") { AppearanceScreen(onBack = { nav.popBackStack() }) }
        composable("search") {
            SearchScreen(onBack = { nav.popBackStack() }, onOpenExpense = { g, e -> nav.navigate("group/$g/expense/$e") }, onOpenGroup = { nav.navigate("group/$it") }, onOpenPerson = { nav.navigate("person/" + android.net.Uri.encode(it)) })
        }
        composable("group/{g}/charts") { b -> ChartsScreen(b.arguments!!.getString("g")!!, onBack = { nav.popBackStack() }) }
        composable("activity") {
            ActivityScreen(
                onBack = { nav.popBackStack() },
                onOpenExpense = { g, e -> nav.navigate("group/$g/expense/$e") },
                onOpenGroup = { g -> nav.navigate("group/$g") },
            )
        }
        composable("account") { AccountScreen(onBack = { nav.popBackStack() }, onSignedOut = ::advance, onAppearance = { nav.navigate("appearance") }) }
        composable("join") {
            JoinScreen(onBack = { nav.popBackStack() }, onJoined = { g -> nav.navigate("group/$g") { popUpTo("groups") } })
        }
        composable("group/{g}/invite") { b -> InviteScreen(b.arguments!!.getString("g")!!, onBack = { nav.popBackStack() }) }
        composable("newGroup") {
            NewGroupScreen(
                onBack = { nav.popBackStack() },
                onCreated = { id -> nav.navigate("group/$id") { popUpTo("groups") } },
            )
        }
        composable("group/{g}") { b ->
            val g = b.arguments!!.getString("g")!!
            GroupScreen(
                groupId = g,
                onBack = { nav.popBackStack() },
                onAddExpense = { nav.navigate("group/$g/form") },
                onOpenExpense = { nav.navigate("group/$g/expense/$it") },
                onSettleUp = { nav.navigate("group/$g/settle") },
                onBalances = { nav.navigate("group/$g/balances") },
                onSettings = { nav.navigate("group/$g/settings") },
                onInvite = { nav.navigate("group/$g/invite") },
                onCharts = { nav.navigate("group/$g/charts") },
            )
        }
        composable(
            "group/{g}/form?e={e}",
            arguments = listOf(navArgument("e") { type = NavType.StringType; nullable = true; defaultValue = null }),
        ) { b ->
            ExpenseFormScreen(b.arguments!!.getString("g")!!, b.arguments?.getString("e"), onDone = { nav.popBackStack() })
        }
        composable("group/{g}/expense/{e}") { b ->
            val g = b.arguments!!.getString("g")!!
            val e = b.arguments!!.getString("e")!!
            ExpenseDetailScreen(g, e, onBack = { nav.popBackStack() }, onEdit = { nav.navigate("group/$g/form?e=$e") })
        }
        composable("group/{g}/settle") { b -> SettleUpScreen(b.arguments!!.getString("g")!!, onBack = { nav.popBackStack() }) }
        composable("group/{g}/balances") { b -> BalancesScreen(b.arguments!!.getString("g")!!, onBack = { nav.popBackStack() }) }
        composable("group/{g}/settings") { b ->
            GroupSettingsScreen(
                b.arguments!!.getString("g")!!,
                onBack = { nav.popBackStack() },
                onDeleted = { nav.popBackStack("groups", inclusive = false) },
            )
        }
    }
    SnackbarHost(
        snackHost,
        Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 88.dp),
    ) {
        Snackbar(
            it, shape = RoundedCornerShape(20.dp),
            containerColor = com.splitworse.app.ui.theme.Deep, contentColor = androidx.compose.ui.graphics.Color.White,
            actionColor = com.splitworse.app.ui.theme.Glow, dismissActionContentColor = androidx.compose.ui.graphics.Color.White,
        )
    }
    CalcBar(calcBar, Modifier.align(Alignment.BottomCenter))
    ConfettiOverlay(celebrator)
    if (intro) IntroOverlay(full = fullIntro) {
        com.splitworse.app.ui.theme.Appearance.markIntroSeen()
        intro = false
    }
    }
    }
}
