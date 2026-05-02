package com.mdsa.mobile.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun BottomNavBar(
    currentTab: String,
    onTabSelected: (String) -> Unit
) {
    // Sử dụng NavigationBar và ép nó lấp đầy không gian 15% được giao
    NavigationBar(
        containerColor = Color(0xFFF5F5F5),
        tonalElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth() // Ép thanh này lấp đầy toàn bộ ô 0.15f từ MapScreen
            .drawWithContent {
                drawContent()
                // Vẽ đường kẻ phân cách mảnh ở đỉnh thanh điều hướng
                drawLine(
                    color = Color.LightGray.copy(alpha = 0.5f),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx()
                )
            }
    ) {
        // TAB 1: BẢN ĐỒ
        NavigationBarItem(
            selected = currentTab == "tab_1",
            onClick = { onTabSelected("tab_1") },
            icon = {
                Icon(
                    imageVector = Icons.Default.LocationOn,
                    contentDescription = "Bản đồ",
                    tint = if (currentTab == "tab_1") Color(0xFF2196F3) else Color.Gray
                )
            },
            label = { Text("Bản đồ") }
        )

        // TAB 2: TIỆN ÍCH AI (CAMERA)
        NavigationBarItem(
            selected = currentTab == "tab_2",
            onClick = { onTabSelected("tab_2") },
            icon = {
                Icon(
                    imageVector = Icons.Default.Camera,
                    contentDescription = "Tiện ích AI",
                    tint = if (currentTab == "tab_2") Color(0xFF2196F3) else Color.Gray
                )
            },
            label = { Text("Tiện ích AI") }
        )

        // TAB 3: CÀI ĐẶT
        NavigationBarItem(
            selected = currentTab == "tab_3",
            onClick = { onTabSelected("tab_3") },
            icon = {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Cài đặt",
                    tint = if (currentTab == "tab_3") Color(0xFF2196F3) else Color.Gray
                )
            },
            label = { Text("Cài đặt") }
        )
    }
}