package com.mdsa.mobile.ai

import android.content.Context
import androidx.camera.core.ImageAnalysis
import androidx.compose.runtime.mutableStateOf
import com.mdsa.mobile.device.CameraManager
import com.mdsa.mobile.device.LocationManager
import com.mdsa.mobile.device.TTSManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import com.mdsa.mobile.ai.modules.AIPipeline

/**
 * Trạm quản lý Logic AI (Object Singleton)
 */
object AIDetector {
    // Trạng thái Bật/Tắt hệ thống nhận diện.
    var isDetecting = mutableStateOf(false)
    var isLoading = mutableStateOf(false)

    // 1. Thêm biến này để giữ "thực thể" của Pipeline
    private var pipeline: AIPipeline? = null

    // Cờ báo hiệu Camera cần gửi ảnh mới (Cơ chế Pull/Throttle)
    @Volatile
    var isImageRequested = false

    // Lưu kết quả nhận diện mới nhất (để UI truy xuất)
    var lastResult = mutableStateOf("Sẵn sàng...")

    private val aiScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val analysisExecutor = Executors.newSingleThreadExecutor()

    /**
     * Khởi động hệ thống AI: Nạp Loa và Xin Camera
     */
    fun start(context: Context) {
        // Chỉ chạy khi không phải đang detect VÀ không phải đang loading
        if (!isDetecting.value && !isLoading.value) {
            isLoading.value = true // ---> BẬT VÒNG XOAY
            lastResult.value = "Đang kết nối hệ thống..."

            aiScope.launch {
                try {
                    // Đợi nạp Loa
                    TTSManager.init(context)

                    // 2. KHỞI TẠO PIPELINE TẠI ĐÂY (Chỉ khởi tạo 1 lần)
                    if (pipeline == null) {
                        pipeline = AIPipeline(context.applicationContext)
                    }

                    // Xin luồng Camera
                    CameraManager.setAnalyzer(analysisExecutor, imageAnalyzer)
                    CameraManager.requestCamera(context, "AI")

                    // Nạp xong xuôi mới chốt trạng thái BẬT
                    isDetecting.value = true
                    isImageRequested = true
                    lastResult.value = "Hệ thống đã khởi động."
                    TTSManager.speak("Hệ thống hỗ trợ lái xe đã bắt đầu", interrupt = true)
                } catch (e: Exception) {
                    lastResult.value = "Lỗi khởi động AI"
                    e.printStackTrace()
                } finally {
                    isLoading.value = false // ---> TẮT VÒNG XOAY DÙ THÀNH CÔNG HAY LỖI
                }
            }
        }
    }

    /**
     * Dừng hệ thống AI: Ngắt kết nối Camera
     */
    fun stop() {
        if (isDetecting.value) {
            isDetecting.value = false
            isImageRequested = false

            // Báo với CameraManager là AI không dùng ảnh nữa
            CameraManager.releaseCamera("AI")

            // 3. GIẢI PHÓNG PIPELINE KHI DỪNG
            pipeline?.release()
            pipeline = null

            lastResult.value = "Đã dừng quét"
            TTSManager.speak("Hệ thống đã dừng")
        }
    }

    /**
     * Bộ phân tích khung hình: Được CameraManager gọi tự động liên tục
     */
    private val imageAnalyzer = ImageAnalysis.Analyzer { imageProxy ->
        if (isDetecting.value && isImageRequested) {
            isImageRequested = false

            val bitmap = imageProxy.toBitmap()

            aiScope.launch {
                try {
                    // GỌI QUA BIẾN pipeline (viết thường), KHÔNG GỌI QUA Class AIPipeline (viết hoa)
                    val results = pipeline?.analyze(bitmap)

                    // Xử lý kết quả trả về từ AIPipeline
                    if (!results.isNullOrEmpty()) {
                        val top = results.maxByOrNull { it.confidence }!!
                        lastResult.value = "Phát hiện: Class ${top.classId} (${(top.confidence * 100).toInt()}%)"
                    } else {
                        lastResult.value = "Đang quét..."
                    }

                } catch (e: Exception) {
                    // Nếu lỗi AI, in ra log và có thể cho dừng 1 chút để hệ thống hồi phục
                    e.printStackTrace()
                } finally {
                    imageProxy.close()
                    if (isDetecting.value) isImageRequested = true
                }
            }
        } else {
            imageProxy.close()
        }
    }
}