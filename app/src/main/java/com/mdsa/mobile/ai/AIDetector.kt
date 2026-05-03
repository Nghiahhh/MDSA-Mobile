package com.mdsa.mobile.ai

import android.graphics.Bitmap
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Trạm quản lý Logic AI (Object Singleton)
 */
object AIDetector {
    // Trạng thái Bật/Tắt hệ thống nhận diện.
    var isDetecting = mutableStateOf(false)

    // Cờ báo hiệu Camera cần gửi ảnh mới (Cơ chế Pull)
    @Volatile
    var isImageRequested = false

    // Lưu kết quả nhận diện mới nhất (để các màn hình khác truy xuất)
    var lastResult = mutableStateOf("Đang đợi dữ liệu...")

    // Scope để chạy AI ở luồng nền (bất đồng bộ, tránh treo giao diện Camera)
    private val aiScope = CoroutineScope(Dispatchers.Default)

    fun start() {
        if (!isDetecting.value) {
            isDetecting.value = true
            isImageRequested = true
            println("[AI] Hệ thống đã khởi động.")
        }
    }

    fun stop() {
        isDetecting.value = false
        isImageRequested = false
        lastResult.value = "Đã dừng quét"
    }

    private fun requestNext() {
        if (isDetecting.value) {
            isImageRequested = true
        }
    }

    /**
     * Hàm xử lý chính: Nhận Bitmap và tọa độ từ GPS chạy bất đồng bộ
     */
    fun processImage(bitmap: Bitmap, lat: Double, lon: Double) {
        aiScope.launch {
            try {
                // --- TODO: CHÈN MODEL YOLO CỦA BẠN TẠI ĐÂY ---
                // Ví dụ: val detection = yolo.detect(bitmap)

                // Giả lập thời gian xử lý của Model AI
                kotlinx.coroutines.delay(300)

                // Cập nhật kết quả vào biến State để UI khác đọc
                lastResult.value = "Phát hiện vật thể tại: ${String.format("%.5f", lat)}, ${String.format("%.5f", lon)}"

                println("[AI] Xử lý xong khung hình tại vị trí: $lat, $lon")
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                // Sau khi xử lý xong mới xin cắt bức ảnh tiếp theo từ Camera
                requestNext()
            }
        }
    }
}