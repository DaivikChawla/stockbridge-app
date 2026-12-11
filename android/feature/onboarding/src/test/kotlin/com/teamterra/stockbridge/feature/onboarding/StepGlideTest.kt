package com.teamterra.stockbridge.feature.onboarding

import com.teamterra.stockbridge.core.model.api.ConsentKind
import com.teamterra.stockbridge.core.network.http.ApiError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Task 32c: onboarding's steps glide forwards and back, the leaving page always on top when going back. */
class StepGlideTest {
    private fun consent(kind: ConsentKind, number: Int) =
        Step.Consent(kind, number, total = 3, assisted = false, phase = ConsentPhase.Asking)

    @Test
    fun theOwnersWayThroughGoesForwards() {
        val path =
            listOf(
                Step.Language,
                Step.SignIn,
                consent(ConsentKind.MICROPHONE, 1),
                Step.ManualOnly(assisted = false),
                consent(ConsentKind.NOTIFICATION_ACCESS, 2),
                consent(ConsentKind.DATA_USE, 3),
                Step.DataDeclined(assisted = false),
                Step.Review
            )
        path.zipWithNext().forEach { (a, b) -> assertEquals("$a to $b", StepMove.Forward, stepDirection(a, b)) }
    }

    @Test
    fun theHelpersWayThroughGoesForwards() {
        val path =
            listOf(
                Step.SignIn,
                Step.HelperShop,
                Step.HelperOwner,
                consent(ConsentKind.MICROPHONE, 1),
                Step.Catalogue,
                Step.Budget,
                Step.HandOff
            )
        path.zipWithNext().forEach { (a, b) -> assertEquals("$a to $b", StepMove.Forward, stepDirection(a, b)) }
    }

    @Test
    fun theBackStepsGoBack() {
        assertEquals(StepMove.Back, stepDirection(Step.SignIn, Step.Language))
        assertEquals(StepMove.Back, stepDirection(Step.HelperOwner, Step.HelperShop))
        assertEquals(StepMove.Back, stepDirection(Step.HelperOwnerLater, Step.HelperShop))
        assertEquals(StepMove.Back, stepDirection(Step.HelperAlreadyDone("Sri Sai Stores"), Step.HelperShop))
    }

    @Test
    fun loadingFailuresAndTheEndPagesSimplyChange() {
        assertNull(stepDirection(Step.Loading, Step.Language))
        assertNull(stepDirection(Step.SignIn, Step.Failed(ApiError.Offline)))
        assertNull(stepDirection(Step.HelperShop, Step.NoShop))
        assertNull(stepDirection(Step.Review, Step.Done))
    }

    @Test
    fun aPageThatChangesInPlaceCountsAsForwards() = assertEquals(StepMove.Forward, stepDirection(Step.SignIn, Step.SignIn))
}
