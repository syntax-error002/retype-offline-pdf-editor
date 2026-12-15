package studio.retype.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import studio.retype.ui.components.LocalHapticsEnabled
import studio.retype.ui.screens.CompareScreen
import studio.retype.ui.screens.EditorScreen
import studio.retype.ui.screens.LibraryScreen
import studio.retype.ui.screens.OnboardingScreen
import studio.retype.ui.theme.Motion
import studio.retype.ui.theme.RetypeTheme

/** Scopes needed by screens that take part in shared-element transitions. */
class SharedScopes(val shared: SharedTransitionScope, val visibility: AnimatedVisibilityScope)

val LocalSharedScopes = staticCompositionLocalOf<SharedScopes?> { null }

private fun depth(r: Route) = when (r) {
    Route.Onboarding -> 0
    Route.Library -> 1
    is Route.Editor -> 2
    is Route.Compare -> 3
}

@Composable
fun RetypeRoot(vm: AppViewModel) {
    val theme by vm.theme.collectAsStateWithLifecycle()
    val haptics by vm.haptics.collectAsStateWithLifecycle()
    val stack by vm.stack.collectAsStateWithLifecycle()

    // Editor view models live as long as their document is on the back stack (Compare reuses them).
    val saveable = rememberSaveableStateHolder()
    val owners = remember { HashMap<String, ViewModelStoreOwner>() }
    fun ownerFor(id: String) = owners.getOrPut(id) {
        object : ViewModelStoreOwner { override val viewModelStore = ViewModelStore() }
    }
    LaunchedEffect(stack) {
        val live = stack.mapNotNull { (it as? Route.Editor)?.docId ?: (it as? Route.Compare)?.docId }.toSet()
        owners.keys.filter { it !in live }.forEach { id ->
            owners.remove(id)?.viewModelStore?.clear()
            saveable.removeState("editor-$id")
        }
    }

    RetypeTheme(theme) {
        CompositionLocalProvider(LocalHapticsEnabled provides haptics) {
            BackHandler(enabled = stack.size > 1) { vm.pop() }

            SharedTransitionLayout(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                AnimatedContent(
                    targetState = stack.last(),
                    contentKey = { r -> r.toString() },
                    transitionSpec = { transitionFor(initialState, targetState) },
                    label = "nav",
                ) { route ->
                    CompositionLocalProvider(LocalSharedScopes provides SharedScopes(this@SharedTransitionLayout, this)) {
                        when (route) {
                            Route.Onboarding -> OnboardingScreen(onDone = vm::finishOnboarding)
                            Route.Library -> saveable.SaveableStateProvider("library") { LibraryScreen(vm) }
                            is Route.Editor -> saveable.SaveableStateProvider("editor-${route.docId}") {
                                val owner = ownerFor(route.docId)
                                val evm: EditorViewModel = viewModel(
                                    viewModelStoreOwner = owner, key = route.docId,
                                    factory = EditorViewModel.Factory(vm.getApplication<android.app.Application>(), route.docId),
                                )
                                EditorScreen(
                                    docId = route.docId,
                                    vm = evm,
                                    onBack = { vm.pop() },
                                    onCompare = { page -> vm.push(Route.Compare(route.docId, page)) },
                                )
                            }
                            is Route.Compare -> {
                                val owner = ownerFor(route.docId)
                                val evm: EditorViewModel = viewModel(
                                    viewModelStoreOwner = owner, key = route.docId,
                                    factory = EditorViewModel.Factory(vm.getApplication<android.app.Application>(), route.docId),
                                )
                                CompareScreen(evm, route.page, onBack = { vm.pop() })
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun transitionFor(from: Route, to: Route): ContentTransform {
    val forward = depth(to) >= depth(from)
    return when {
        from is Route.Onboarding ->
            (fadeIn(tween(420, 120)) + scaleIn(spring(.85f, 260f), initialScale = .94f)) togetherWith
                (fadeOut(tween(260)) + scaleOut(tween(320), targetScale = 1.04f))

        // Library ⇄ Editor: the page thumbnail flies (shared element); the rest dissolves underneath.
        (from is Route.Library && to is Route.Editor) || (from is Route.Editor && to is Route.Library) ->
            fadeIn(tween(320, delayMillis = if (forward) 60 else 0, easing = Motion.Emphasized)) togetherWith
                fadeOut(tween(240, easing = Motion.Emphasized))

        to is Route.Compare || from is Route.Compare ->
            if (forward) (slideInVertically(spring(.86f, 300f)) { it / 6 } + fadeIn(tween(260))) togetherWith fadeOut(tween(200))
            else fadeIn(tween(260)) togetherWith (slideOutVertically(spring(.9f, 320f)) { it / 6 } + fadeOut(tween(200)))

        else ->
            if (forward) (slideInHorizontally(spring(.86f, 300f)) { it / 4 } + fadeIn(tween(240))) togetherWith
                (slideOutHorizontally(spring(.86f, 300f)) { -it / 8 } + fadeOut(tween(200)))
            else (slideInHorizontally(spring(.86f, 300f)) { -it / 8 } + fadeIn(tween(240))) togetherWith
                (slideOutHorizontally(spring(.86f, 300f)) { it / 4 } + fadeOut(tween(200)))
    }
}
