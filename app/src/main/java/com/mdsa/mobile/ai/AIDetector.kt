package com.mdsa.mobile.ai

import android.graphics.Bitmap
import androidx.compose.runtime.mutableStateOf

/**
 * Trạm quản lý Logic AI (Object Singleton)
 * Độc lập hoàn toàn với Giao diện (UI).
 */
object AIDetector {
    // Trạng thái Bật/Tắt hệ thống nhận diện. UI sẽ theo dõi biến này để đổi màu nút.
    var isDetecting = mutableStateOf(false)

    // Cờ báo hiệu Camera cần gửi ảnh mới (Cơ chế Pull - Xin ảnh khi rảnh)
    @Volatile
    var isImageRequested = false

    // Khởi động hệ thống quét
    fun start() {
        if (!isDetecting.value) {
            isDetecting.value = true
            isImageRequested = true // Phát súng đầu tiên: Xin bức ảnh đầu tiên để khởi động vòng lặp
            println("[AI] Đã BẮT ĐẦU hệ thống nhận diện.")
        }
    }

    // Tạm dừng hệ thống quét
    fun stop() {
        isDetecting.value = false
        isImageRequested = false
        println("[AI] Đã TẠM DỪNG hệ thống nhận diện.")
    }

    // Yêu cầu bức ảnh tiếp theo (Hàm nội bộ)
    private fun requestNext() {
        if (isDetecting.value) {
            isImageRequested = true
        }
    }

    // Hàm Lõi: Xử lý khung hình nhận được từ Camera
    fun processImage(bitmap: Bitmap) {
        // ---------------------------------------------------------
        // TODO: CHÈN LOGIC MODEL AI (VÍ DỤ YOLO) CỦA BẠN VÀO ĐÂY
        // Ví dụ: val results = yoloModel.detect(bitmap)
        // ---------------------------------------------------------

        // Mô phỏng thời gian AI phân tích (Ví dụ: Model mất 300ms để chạy).
        // Trong thực tế, hàm detect() của Yolo sẽ tự tiêu tốn khoảng thời gian này.
        // Việc thiết lập độ trễ giúp khống chế FPS, tránh quá tải CPU/RAM.
        Thread.sleep(300)

        // Sau khi xử lý xong, thông báo Camera cắt bức ảnh tiếp theo
        requestNext()
    }
}