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

/** The map for choosing a place in Create → Place, starting at the editor's coordinates when it has some. */
@Serializable
data class PlacePickerRoute(val latitude: String = "", val longitude: String = "")
