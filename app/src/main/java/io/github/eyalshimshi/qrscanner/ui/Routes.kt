package io.github.eyalshimshi.qrscanner.ui

import kotlinx.serialization.Serializable

@Serializable
object ScanRoute

/** A scan's result, full screen; what it shows comes from [MainViewModel.result]. */
@Serializable
object ResultRoute

@Serializable
object HistoryRoute

@Serializable
object CreateRoute

@Serializable
object SettingsRoute

@Serializable
object LicensesRoute

@Serializable
data class DetailRoute(val id: Long)

@Serializable
data class EditorRoute(val template: String)
