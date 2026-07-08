package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner

/**
 * A [ViewModelStoreOwner] scoped to [key] rather than to the enclosing screen's Compose Navigation
 * back-stack entry — for a ViewModel-backed sheet that opens and closes repeatedly within a single
 * screen visit (e.g. [com.jpishimwe.yatta.ui.metadata.MetadataEditSheet]). A plain
 * `hiltViewModel(key = ...)` call from inside the sheet's conditionally-composed content would
 * cache the ViewModel instance in the *screen's* store forever — never cleared on dismiss, and
 * reopening for the same key would rehydrate the stale instance. This owner's store is cleared the
 * moment [key]'s content leaves composition, so every open gets a genuinely fresh ViewModel.
 *
 * [viewModelStore] is local to [key], but [defaultViewModelProviderFactory] /
 * [defaultViewModelCreationExtras] delegate to the enclosing screen's real owner (its
 * `NavBackStackEntry`) — `hiltViewModel()`'s assisted-injection overload only resolves the Hilt DI
 * graph when the owner it's given implements [HasDefaultViewModelProviderFactory], so dropping
 * that delegation would silently fall back to a non-Hilt-aware factory and crash on construction.
 */
@Composable
fun rememberScopedViewModelStoreOwner(key: Any): ViewModelStoreOwner {
    val parentOwner =
        checkNotNull(LocalViewModelStoreOwner.current) {
            "No ViewModelStoreOwner was provided via LocalViewModelStoreOwner"
        }
    val store = remember(key) { ViewModelStore() }
    DisposableEffect(key) {
        onDispose { store.clear() }
    }
    return remember(store, parentOwner) {
        ScopedViewModelStoreOwnerImpl(store, parentOwner)
    }
}

private class ScopedViewModelStoreOwnerImpl(
    override val viewModelStore: ViewModelStore,
    private val parentOwner: ViewModelStoreOwner,
) : ViewModelStoreOwner,
    HasDefaultViewModelProviderFactory {
    override val defaultViewModelProviderFactory: ViewModelProvider.Factory
        get() = (parentOwner as HasDefaultViewModelProviderFactory).defaultViewModelProviderFactory

    override val defaultViewModelCreationExtras: CreationExtras
        get() = (parentOwner as HasDefaultViewModelProviderFactory).defaultViewModelCreationExtras
}
