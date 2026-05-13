package com.mdsa.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.mdsa.mobile.ui.theme.MDSAMobileTheme
import com.mdsa.mobile.navigation.AppNavigation
import com.mdsa.mobile.ai.AIDetector
class MainActivity :
ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MDSAMobileTheme {
                AppNavigation()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()

        AIDetector.stop()
        println("📱 [MainActivity] Ứng dụng đã đóng, dọn dẹp hoàn tất.")
    }
}