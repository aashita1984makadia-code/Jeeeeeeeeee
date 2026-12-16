package com.example.ui.navigation

import kotlinx.serialization.Serializable

sealed interface JeelRoute {
    @Serializable data object Dashboard : JeelRoute
    @Serializable data object Discovery : JeelRoute
    @Serializable data class Controller(val initialTab: String = "KEYBOARD") : JeelRoute
    @Serializable data object Receiver : JeelRoute
    @Serializable data object ManageHub : JeelRoute
    @Serializable data object QrPairing : JeelRoute
    @Serializable data object BluetoothSettings : JeelRoute
    @Serializable data object WifiSettings : JeelRoute
    @Serializable data object DeviceManagement : JeelRoute
    @Serializable data object Diagnostics : JeelRoute
}
