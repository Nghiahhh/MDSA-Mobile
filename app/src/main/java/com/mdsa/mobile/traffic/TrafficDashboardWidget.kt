package com.mdsa.mobile.traffic

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun TrafficDashboardWidget(
    maxSpeed: String,
    minSpeed: String,
    currentSpeed: String,
    activeSigns: List<ActiveSign>
) {
    // 1. LẤY CẠNH NGẮN NHẤT CỦA MÀN HÌNH (Luôn cố định trên 1 máy, bất kể xoay dọc/ngang)
    val configuration = LocalConfiguration.current
    val baseSize = configuration.smallestScreenWidthDp.dp

    // 2. KHAI BÁO CÁC THÔNG SỐ TỈ LỆ
    // Nhân đôi % lên vì baseSize (cạnh ngắn) nhỏ hơn screenHeight (cạnh dài)
    val mainSize = baseSize * 0.20f   // Khoảng 16% của cạnh ngắn
    val subSize = baseSize * 0.15f    // Biển phụ chiếm khoảng 13% của cạnh ngắn

    // Font chữ tự động tỷ lệ thuận với kích thước biển
    val mainTextSp = (mainSize.value * 0.45f).sp
    val subTextSp = (subSize.value * 0.45f).sp

// ROW TO BỌC LẠI: Chia làm 2 cột Trái - Phải
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .statusBarsPadding()
            .padding(start = 16.dp, top = 16.dp)
    ) {
        // --- CỘT TRÁI: Toàn bộ biển báo (Max, Min, Biển phụ) ---
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Biển Đỏ (Tốc độ tối đa)
            SpeedCircleBox(value = maxSpeed, borderColor = Color(0xFFFF5252), size = mainSize, textSize = mainTextSp)

            // 2. Biển Xanh (Tốc độ tối thiểu) - ĐÃ ĐƯỢC CHUYỂN SANG ĐÂY
            if (minSpeed != "--" && minSpeed.isNotBlank() && minSpeed != "0") {
                SpeedCircleBox(value = minSpeed, borderColor = Color(0xFF03A9F4), size = mainSize, textSize = mainTextSp)
            }

            // 3. Các biển cảnh báo dọc xuống (Cấm rẽ...)
            activeSigns.forEach { sign ->
                ActiveSignItem(sign, size = subSize, textSize = subTextSp)
            }
        }

        // --- CỘT PHẢI: CHỈ HIỂN THỊ TỐC ĐỘ XE CHẠY ---
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 4. Tốc độ hiện tại (Biển xanh có chữ km/h)
            CurrentSpeedBox(speed = currentSpeed, size = mainSize, textSize = mainTextSp)
        }
    }
}

// ==========================================
// CÁC HÀM VẼ COMPONENT NHỎ (Đã được truyền thông số động)
// ==========================================

// Biển tốc độ chung (Cho Đỏ và Xanh tối thiểu)
@Composable
fun SpeedCircleBox(value: String, borderColor: Color, size: Dp, textSize: TextUnit) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.White)
            .border(size * 0.08f, borderColor, CircleShape), // Viền dày 8% so với đường kính
        contentAlignment = Alignment.Center
    ) {
        Text(text = value, fontSize = textSize, fontWeight = FontWeight.Bold, color = Color(0xFF2C3E50))
    }
}

// Biển tốc độ hiện hành (Có chữ km/h nhỏ ở dưới số 40)
@Composable
fun CurrentSpeedBox(speed: String, size: Dp, textSize: TextUnit) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.White)
            .border(size * 0.06f, Color(0xFF03A9F4), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = speed, fontSize = textSize * 0.9f, fontWeight = FontWeight.Bold, color = Color(0xFF2C3E50))
            Text(text = "km/h", fontSize = textSize * 0.4f, fontWeight = FontWeight.Bold, color = Color(0xFF2C3E50))
        }
    }
}

// Biển cảnh báo kèm Text trắng viền xanh đen ở dưới
@Composable
fun ActiveSignItem(sign: ActiveSign, size: Dp, textSize: TextUnit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // Biển tròn
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(Color.White)
                .border(size * 0.08f, if (sign.config.id == "CAMERA") Color(0xFFFF5252) else Color(0xFF788394), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(text = sign.centerText, fontSize = textSize, fontWeight = FontWeight.Bold, color = Color(0xFF2C3E50))
        }

        // Text ở dưới (Ví dụ: "200m") - Nền trắng, viền nhẹ
        Box(
            modifier = Modifier
                .offset(y = (-size * 0.08f)) // Kéo nhích lên tự động theo tỉ lệ biển
                .background(Color.White, RoundedCornerShape(4.dp))
                .padding(horizontal = 4.dp, vertical = 2.dp)
        ) {
            Text(
                text = sign.bottomText,
                fontSize = textSize * 0.6f, // Font chữ phụ bằng 60% font chữ chính
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF1E272E)
            )
        }
    }
}