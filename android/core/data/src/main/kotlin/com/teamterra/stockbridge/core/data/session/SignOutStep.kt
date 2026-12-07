package com.teamterra.stockbridge.core.data.session

import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds

/**
 * Work an app does before its login ends, awaited by [SessionRepository.signOut] (task 24): the shop app clears the
 * old login's notifications here, so none of its Approve buttons is left in the shade once sign-out returns.
 */
fun interface SignOutStep {
    suspend fun beforeSignOut()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class SignOutStepsModule {
    /** None by default: the delivery app adds nothing. */
    @Multibinds
    abstract fun signOutSteps(): Set<SignOutStep>
}
