package com.teamterra.stockbridge.delivery.navigation

import kotlinx.serialization.Serializable

/** Type-safe destinations: every delivery screen in design/screens/delivery/DESIGN.md, plus settings, catalogue, debug. */
@Serializable data object Today

@Serializable data object Route

/** One stop. Typed argument: the visit key (shop and action), which survives a re-plan; stop ids do not. */
@Serializable data class Stop(val visitKey: String)

@Serializable data object Replan

@Serializable data object Exceptions

@Serializable data object DayEnd

@Serializable data object Settings

@Serializable data object Catalogue

@Serializable data object Debug
