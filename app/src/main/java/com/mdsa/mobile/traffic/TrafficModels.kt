package com.mdsa.mobile.traffic

// Dữ liệu đọc từ JSON
data class SignConfig(
    val id: String,
    val description: String,
    val hasDynamicValue: Boolean
)

// Dữ liệu hiển thị lên UI
data class ActiveSign(
    val config: SignConfig,
    val centerText: String, // Chữ/Số bự hiện ở giữa hình tròn (Vd: "80", hoặc icon "📷")
    val bottomText: String, // Dòng text in phía dưới (Vd: "Tốc độ tối đa 80")
    val timestamp: Long = System.currentTimeMillis()
)