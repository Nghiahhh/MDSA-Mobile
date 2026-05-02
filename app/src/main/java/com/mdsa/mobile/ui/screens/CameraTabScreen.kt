package com.mdsa.mobile.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.provider.Settings
import android.util.Size
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

// CHÚ Ý: Import AIDetector từ package của dự án bạn
import com.mdsa.mobile.ai.AIDetector

@Composable
fun CameraTabScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasPermission by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasPermission = isGranted
    }

    fun checkPermission() {
        hasPermission = ContextCompat.checkSelfPermission(
            context, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    // Tự động kiểm tra lại quyền khi người dùng quay lại app từ màn hình Cài đặt
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) checkPermission()
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        // --- SỬA ĐOẠN NÀY ---
        checkPermission() // Cập nhật trạng thái hiện tại
        val status = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
        if (status != PackageManager.PERMISSION_GRANTED) {
            // Nếu chưa có quyền, ra lệnh bung bảng hỏi ngay lập tức
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
        // --------------------

        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (hasPermission) {
        CameraPreviewWithAIAndSensors()
    } else {
        // Giao diện yêu cầu cấp quyền
        Box(modifier = Modifier.fillMaxSize().background(Color.White), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Cần cấp quyền Camera để tiếp tục", color = Color.Black, fontSize = 16.sp)
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                    }
                    context.startActivity(intent)
                }) { Text("Mở Cài đặt") }
            }
        }
    }
}

@Composable
fun CameraPreviewWithAIAndSensors() {
    val context = LocalContext.current
    val activityLifecycleOwner = context as ComponentActivity
    val cameraProviderFuture = remember { ProcessCameraProvider.getInstance(context) }

    var monitorInfo by remember { mutableStateOf("Đang khởi tạo...") }
    var cameraErrorMsg by remember { mutableStateOf<String?>(null) }

    // State lưu trữ dữ liệu cảm biến
    var pitchAngle by remember { mutableFloatStateOf(0f) }
    var rollAngle by remember { mutableFloatStateOf(0f) }

    // Quản lý cảm biến: Chỉ chạy khi đang ở trong màn hình này
    DisposableEffect(Unit) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var lastSensorUpdateTime = 0L

        val sensorEventListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                val currentTime = System.currentTimeMillis()
                if (currentTime - lastSensorUpdateTime > 300) { // Cập nhật 3 lần/giây
                    event?.let {
                        val x = it.values[0]; val y = it.values[1]; val z = it.values[2]
                        pitchAngle = Math.toDegrees(atan2(z.toDouble(), y.toDouble())).toInt().toFloat()
                        rollAngle = Math.toDegrees(atan2(x.toDouble(), y.toDouble())).toInt().toFloat()
                    }
                    lastSensorUpdateTime = currentTime
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        sensorManager.registerListener(sensorEventListener, accelerometer, SensorManager.SENSOR_DELAY_UI)
        onDispose { sensorManager.unregisterListener(sensorEventListener) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // --- LỚP 1: CAMERA (Tự giải phóng khi thoát màn hình) ---
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    implementationMode = PreviewView.ImplementationMode.PERFORMANCE
                }
                val executor = ContextCompat.getMainExecutor(ctx)
                val analysisExecutor = Executors.newSingleThreadExecutor()

                cameraProviderFuture.addListener({
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }

                    val imageAnalysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setResolutionSelector(
                            ResolutionSelector.Builder()
                                .setResolutionStrategy(ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER))
                                .build()
                        )
                        .build()

                    var frameCount = 0
                    var lastMonitorTime = System.currentTimeMillis()

                    imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
                        frameCount++
                        // CHỈ CHẠY AI KHI NHẤN NÚT (HỖ TRỢ CHẠY NGẦM KHI CHUYỂN TAB)
                        if (AIDetector.isDetecting.value && AIDetector.isImageRequested) {
                            AIDetector.isImageRequested = false
                            AIDetector.processImage(imageProxy.toBitmap())
                        }
                        if (System.currentTimeMillis() - lastMonitorTime >= 1000) {
                            monitorInfo = "FPS: $frameCount | AI: ${if (AIDetector.isDetecting.value) "ON" else "OFF"}"
                            frameCount = 0
                            lastMonitorTime = System.currentTimeMillis()
                        }
                        imageProxy.close()
                    }

                    try {
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(activityLifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageAnalysis)
                        cameraErrorMsg = null
                    } catch (e: Exception) {
                        cameraErrorMsg = "Lỗi Camera: ${e.message}"
                    }
                }, executor)
                previewView
            },
            modifier = Modifier.fillMaxSize()
        )

        // --- LỚP 2: LƯỚI 9 Ô TĨNH ---
        StaticGridCanvas()

        // --- LỚP 3: THÔNG SỐ CẢM BIẾN (TỰ ĐỔI MÀU DÒNG BỊ LỆCH) ---
        SensorMonitorBox(pitchAngle, rollAngle, Modifier.align(Alignment.TopEnd))

        // --- LỚP 4: THÔNG SỐ CAMERA/FPS ---
        Box(modifier = Modifier.align(Alignment.TopStart).padding(20.dp).background(Color.Black.copy(0.6f), RoundedCornerShape(8.dp)).padding(10.dp)) {
            Text(text = monitorInfo, color = Color.Cyan, fontSize = 11.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
        }

        // --- LỚP 5: NÚT BẤM ĐIỀU KHIỂN QUÉT NGẦM ---
        Button(
            onClick = { if (AIDetector.isDetecting.value) AIDetector.stop() else AIDetector.start() },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 32.dp).height(56.dp).width(220.dp),
            colors = ButtonDefaults.buttonColors(containerColor = if (AIDetector.isDetecting.value) Color.Red else Color(0xFF2E7D32))
        ) {
            Text(if (AIDetector.isDetecting.value) "DỪNG QUÉT" else "BẮT ĐẦU QUÉT AI", color = Color.White, fontWeight = FontWeight.Bold)
        }

        // --- LỚP 6: MÀN CHẮN LỖI ---
        if (cameraErrorMsg != null) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(0.85f)).pointerInput(Unit) { detectTapGestures { } }, contentAlignment = Alignment.Center) {
                Surface(color = Color.White, shape = RoundedCornerShape(12.dp)) {
                    Text(cameraErrorMsg!!, modifier = Modifier.padding(24.dp), color = Color.Red, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun SensorMonitorBox(pitch: Float, roll: Float, modifier: Modifier) {
    Box(modifier = modifier.padding(20.dp).background(Color.Black.copy(0.6f), RoundedCornerShape(8.dp)).padding(12.dp)) {
        Column {
            // Nghiêng: Chỉ hiện màu đỏ khi góc lệch tuyệt đối > 5 độ
            Text(
                text = "NGHIÊNG: ${abs(roll).toInt()}°",
                color = if (abs(roll) <= 5f) Color.Green else Color.Red,
                fontSize = 12.sp,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
            )
            // Chúi: Chỉ hiện màu đỏ khi góc lệch tuyệt đối > 5 độ
            Text(
                text = "CHÚI: ${abs(pitch).toInt()}°",
                color = if (abs(pitch) <= 5f) Color.Green else Color.Red,
                fontSize = 12.sp,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
            )
        }
    }
}

@Composable
fun StaticGridCanvas() {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val color = Color.White.copy(alpha = 0.4f) // Tăng độ đậm lên một chút
        val stroke = 2.dp.toPx() // Dùng dp.toPx() để độ dày luôn chuẩn trên mọi màn hình

        // Vẽ 2 đường dọc
        drawLine(color, Offset(w / 3f, 0f), Offset(w / 3f, h), stroke)
        drawLine(color, Offset(w * 2f / 3f, 0f), Offset(w * 2f / 3f, h), stroke)

        // Vẽ 2 đường ngang (Sửa w thành 0f và w để kẻ hết chiều ngang)
        drawLine(color, Offset(0f, h / 3f), Offset(w, h / 3f), stroke)
        drawLine(color, Offset(0f, h * 2f / 3f), Offset(w, h * 2f / 3f), stroke)
    }
}