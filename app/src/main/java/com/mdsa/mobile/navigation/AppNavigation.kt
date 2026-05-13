package com.mdsa.mobile.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.mdsa.mobile.ui.screens.MapScreen
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    // Trạng thái trung tâm quản lý bởi AppNavigation
    var currentTab by rememberSaveable { mutableStateOf("tab_1") }

    NavHost(navController = navController, startDestination = "map_screen") {
        composable("map_screen") {
            MapScreen(
                currentTab = currentTab,
                onTabChange = { newTab -> currentTab = newTab }
            )
        }
    }
}