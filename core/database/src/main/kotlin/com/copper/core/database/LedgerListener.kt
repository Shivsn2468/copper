package com.copper.core.database

import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds

/**
 * Told after every save or delete that changed the ledger, so things outside the app's own
 * screens (such as the home-screen widget) can refresh. This is how Copper updates on events
 * instead of checking on a timer.
 *
 * A feature adds one with `@Provides @IntoSet`; removing the feature removes its listener.
 */
fun interface LedgerListener {
    suspend fun ledgerChanged()
}

@Module
@InstallIn(SingletonComponent::class)
interface LedgerListenerModule {
    /** Declares the set, so it is simply empty when no feature adds a listener. */
    @Multibinds
    fun ledgerListeners(): Set<LedgerListener>
}
