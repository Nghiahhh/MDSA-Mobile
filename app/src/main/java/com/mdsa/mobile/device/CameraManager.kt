package com.mdsa.mobile.device

import android.content.Context
import android.util.Log
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.ProcessLifecycleOwner
import java.util.concurrent.Executor

object CameraManager {
    private const val TAG = "CAMERA_MANAGER"

    // Trạng thái đếm tham chiếu
    private var isCameraActive = false
    private var isScreenWatching = false
    private var isAiProcessing = false

    private var cameraProvider: ProcessCameraProvider? = null
    private var preview: Preview? = null
    private var imageAnalysis: ImageAnalysis? = null

    // Lưu trữ khách hàng đăng ký để cấp lại luồng dữ liệu khi Camera khởi động xong
    private var lastSurfaceProvider: Preview.SurfaceProvider? = null
    private var lastAnalyzer: ImageAnalysis.Analyzer? = null
    private var lastExecutor: Executor? = null

    /**
     * Khách hàng (SCREEN hoặc AI) gọi hàm này để xin dùng Camera
     */
    fun requestCamera(context: Context, target: String) {
        Log.d(TAG, "--> Yêu cầu Camera từ: $target")

        if (target == "SCREEN") {
            isScreenWatching = true
            // Nếu Camera đang chạy rồi, chỉ việc gắn màn chiếu vào lại
            if (isCameraActive && lastSurfaceProvider != null) {
                preview?.setSurfaceProvider(lastSurfaceProvider)
            }
        }

        if (target == "AI") {
            isAiProcessing = true
            // Bắt đầu bơm ảnh cho AI nếu phần cứng đã sẵn sàng
            if (isCameraActive && lastAnalyzer != null && lastExecutor != null) {
                imageAnalysis?.setAnalyzer(lastExecutor!!, lastAnalyzer!!)
            }
        }

        // Nếu phần cứng chưa bật, tiến hành bật 1 lần duy nhất
        if (!isCameraActive) {
            setupCameraHardware(context)
        }
    }

    /**
     * Khách hàng báo cáo ngưng dùng Camera
     */
    fun releaseCamera(target: String) {
        Log.d(TAG, "--> Nhả Camera từ: $target")

        if (target == "SCREEN") {
            isScreenWatching = false
            // Khi tắt màn hình, XÓA màn chiếu để tránh lỗi Surface Abandoned
            // Nhưng KHÔNG tắt phần cứng Camera nếu AI đang chạy
            preview?.setSurfaceProvider(null)
//            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
//                preview?.setSurfaceProvider(null)
//            }, 100)
        }

        if (target == "AI") {
            isAiProcessing = false
            imageAnalysis?.clearAnalyzer() // Cắt nguồn bơm ảnh cho AI
        }

        // CHỐT CHẶN: Chỉ ngắt điện phần cứng khi KHÔNG có giao diện VÀ KHÔNG CÓ AI
        if (!isScreenWatching && !isAiProcessing) {
            Log.d(TAG, "--> Không còn ai dùng. Đóng hoàn toàn phần cứng Camera!")
            cameraProvider?.unbindAll()
            isCameraActive = false
        }
    }

    private fun setupCameraHardware(context: Context) {
        Log.d(TAG, "--> Đang khởi động phần cứng Camera...")
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)

        cameraProviderFuture.addListener({
            cameraProvider = cameraProviderFuture.get()

            // 1. Luồng xuất hình ảnh cho Giao diện (Độ phân giải do máy tự quyết định cho nét)
            preview = Preview.Builder().build()
            lastSurfaceProvider?.let { preview?.setSurfaceProvider(it) }

            // 2. Luồng cắt ảnh cho AI (Ép về 640x480 để tính toán cực nhanh, đỡ nóng máy)
            imageAnalysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setTargetResolution(Size(640, 480))
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build()

            if (isAiProcessing && lastAnalyzer != null && lastExecutor != null) {
                imageAnalysis?.setAnalyzer(lastExecutor!!, lastAnalyzer!!)
            }

            try {
                cameraProvider?.unbindAll()

                // QUAN TRỌNG: Gắn vào ProcessLifecycleOwner để Camera sống xuyên qua các tab
                cameraProvider?.bindToLifecycle(
                    ProcessLifecycleOwner.get(),
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageAnalysis
                )
                isCameraActive = true
                Log.d(TAG, "--> Khởi động Camera THÀNH CÔNG.")
            } catch (e: Exception) {
                Log.e(TAG, "Lỗi Bind Camera", e)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    /**
     * Dành cho UI (Màn hình): Truyền cái màn chiếu vào để Camera phóng hình lên
     */
    fun setSurfaceProvider(surfaceProvider: Preview.SurfaceProvider?) {
        lastSurfaceProvider = surfaceProvider
        preview?.setSurfaceProvider(surfaceProvider)
    }

    fun clearSurfaceProvider() {
        lastSurfaceProvider = null
        preview?.setSurfaceProvider(null)
    }

    /**
     * Dành cho AI: Truyền cái hàm xử lý vào để Camera bơm từng khung hình (Frame) ra cho AI tính
     */
    fun setAnalyzer(executor: Executor, analyzer: ImageAnalysis.Analyzer) {
        lastExecutor = executor
        lastAnalyzer = analyzer
        // Nếu AI đang có nhu cầu chạy thì gắn vào luôn
        if (isAiProcessing) {
            imageAnalysis?.setAnalyzer(executor, analyzer)
        }
    }
}