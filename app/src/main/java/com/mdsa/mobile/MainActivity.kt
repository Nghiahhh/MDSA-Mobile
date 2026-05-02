package com.mdsa.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.mdsa.mobile.ui.theme.MDSAMobileTheme
import com.mdsa.mobile.navigation.AppNavigation

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MDSAMobileTheme {
                AppNavigation()
            }
        }
    }
}