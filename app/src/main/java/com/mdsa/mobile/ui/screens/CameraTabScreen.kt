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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.draw.clip

// Các class nội bộ dự án của bạn
import com.mdsa.mobile.ai.AIDetector
import com.mdsa.mobile.location.LocationManager
import com.mdsa.mobile.ai.TTSManager

@Composable
fun CameraTabScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // 1. Quản lý danh sách các quyền cần thiết
    val permissionsToRequest = arrayOf(
        Manifest.permission.CAMERA,
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    )

    var hasAllPermissions by remember { mutableStateOf(false) }

    // 2. Launcher yêu cầu nhiều quyền cùng lúc
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val cameraGranted = permissions[Manifest.permission.CAMERA] == true
        val locationGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true

        hasAllPermissions = cameraGranted && locationGranted

        // Nếu đã có quyền nhưng phần cứng GPS đang tắt, mở bảng cài đặt
        if (hasAllPermissions && !LocationManager.isGpsHardwareOn(context)) {
            LocationManager.openLocationSettings(context)
        }
    }

    // 3. Hàm kiểm tra quyền thực tế
    fun checkPermissions() {
        val cameraStatus = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
        val locationStatus = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        hasAllPermissions = cameraStatus == PackageManager.PERMISSION_GRANTED && locationStatus == PackageManager.PERMISSION_GRANTED
    }

    // 4. Lắng nghe vòng đời để kiểm tra quyền khi quay lại app
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                checkPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        // Kiểm tra ngay khi vào
        checkPermissions()
        if (!hasAllPermissions) {
            // Bung bảng hỏi tất cả các quyền cùng lúc
            permissionLauncher.launch(permissionsToRequest)
        }
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (hasAllPermissions) {
        CameraPreviewWithAIAndSensors()
    } else {
        // Giao diện yêu cầu cấp quyền
        Box(
            modifier = Modifier.fillMaxSize().background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "Cần cấp quyền Camera và GPS để AI hoạt động",
                    color = Color.Black,
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                    }
                    context.startActivity(intent)
                }) {
                    Text("Mở Cài đặt")
                }
            }
        }
    }
}

@Composable
fun CameraPreviewWithAIAndSensors() {
    val context = LocalContext.current
    val activityLifecycleOwner = context as ComponentActivity
    val cameraProviderFuture = remember { ProcessCameraProvider.getInstance(context) }

    // Quản lý GPS
    val gpsData by LocationManager.currentLocation.collectAsState()
    val isGpsHardwareOn by LocationManager.observeGpsStatus(context).collectAsState(initial = true)

    var monitorInfo by remember { mutableStateOf("Đang khởi tạo...") }
    var cameraErrorMsg by remember { mutableStateOf<String?>(null) }

    // State lưu trữ dữ liệu cảm biến
    var pitchAngle by remember { mutableFloatStateOf(0f) }
    var rollAngle by remember { mutableFloatStateOf(0f) }

    // Quản lý cảm biến góc nghiêng
    DisposableEffect(Unit) {
        TTSManager.init(context)

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var lastSensorUpdateTime = 0L
        val sensorEventListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                val currentTime = System.currentTimeMillis()
                if (currentTime - lastSensorUpdateTime > 300) { // Cập nhật 3 lần/giây
                    event?.let {
                        val x = it.values[0]
                        val y = it.values[1]
                        val z = it.values[2]
                        pitchAngle = Math.toDegrees(atan2(z.toDouble(), y.toDouble())).toInt().toFloat()
                        rollAngle = Math.toDegrees(atan2(x.toDouble(), y.toDouble())).toInt().toFloat()
                    }
                    lastSensorUpdateTime = currentTime
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        sensorManager.registerListener(sensorEventListener, accelerometer, SensorManager.SENSOR_DELAY_UI)
        onDispose {
            sensorManager.unregisterListener(sensorEventListener)
            TTSManager.shutdown()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // --- LỚP 1: CAMERA VÀ AI ---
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

                        // CHẠY AI KÈM TỌA ĐỘ GPS BẤT ĐỒNG BỘ
                        if (AIDetector.isDetecting.value && AIDetector.isImageRequested) {
                            AIDetector.isImageRequested = false
                            val lat = gpsData?.latitude ?: 0.0
                            val lon = gpsData?.longitude ?: 0.0
                            AIDetector.processImage(imageProxy.toBitmap(), lat, lon)
                        }

                        // Cập nhật thông số FPS và trạng thái lên UI mỗi giây
                        if (System.currentTimeMillis() - lastMonitorTime >= 1000) {
                            monitorInfo = "FPS: $frameCount | AI: ${if (AIDetector.isDetecting.value) "ON" else "OFF"}"
                            frameCount = 0
                            lastMonitorTime = System.currentTimeMillis()
                        }

                        imageProxy.close()
                    }

                    try {
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            activityLifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            imageAnalysis
                        )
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

        // --- LỚP 3: THÔNG SỐ CẢM BIẾN ---
        SensorMonitorBox(pitchAngle, rollAngle, Modifier.align(Alignment.TopEnd))

        // --- LỚP 4: BẢNG MONITOR (Thông số Camera & GPS) ---
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(20.dp)
                .background(Color.Black.copy(0.6f), RoundedCornerShape(8.dp))
                .padding(10.dp)
        ) {
            Column {
                Text(text = monitorInfo, color = Color.Cyan, fontSize = 11.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                gpsData?.let {
//                    Text("LAT: ${it.latitude}", color = Color.Yellow, fontSize = 10.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
//                    Text("LNG: ${it.longitude}", color = Color.Yellow, fontSize = 10.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                } ?: Text("Đang đợi GPS...", color = Color.Red, fontSize = 10.sp)
                // Lưu ý: Đã loại bỏ phần in text kết quả AI (AIDetector.lastResult.value) khỏi đây theo yêu cầu
            }
        }

        // --- LỚP 5: NÚT BẤM ĐIỀU KHIỂN VÀ NÚT TEST TTS ---
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter) // Ép toàn bộ khối này xuống đáy
                .fillMaxWidth() // Trải dài 100% chiều ngang màn hình
                .padding(bottom = 32.dp, start = 16.dp, end = 16.dp)
        ) {
            // 2. NÚT AI (Giữ nguyên logic của bạn, chỉ thu nhỏ width lại xíu để vừa màn hình)
            Button(
                onClick = {
                    if (AIDetector.isDetecting.value) {
                        AIDetector.stop()
                        LocationManager.stopSyncingLocation(context)
                    } else {
                        if (isGpsHardwareOn) {
                            AIDetector.start()
                            LocationManager.startSyncingLocation(context)
                        } else {
                            LocationManager.openLocationSettings(context)
                        }
                    }
                },
                modifier = Modifier
                    .align(Alignment.Center)
                    .height(56.dp)
                    .width(180.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (!isGpsHardwareOn) Color.Gray
                    else if (AIDetector.isDetecting.value) Color.Red
                    else Color(0xFF2E7D32)
                )
            ) {
                Text(
                    text = if (!isGpsHardwareOn) "BẬT GPS"
                    else if (AIDetector.isDetecting.value) "DỪNG QUÉT"
                    else "BẮT ĐẦU QUÉT AI",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }

//            // 3. NÚT TEST LOA
//            Button(
//                onClick = {
//                    android.util.Log.d("TTS_TEST", "Đã bấm nút TEST LOA trên màn hình")
//                    TTSManager.speak("Nhìn cái gì mà nhìn 1, 2, 3, 4.", interrupt = false)
//                },
//                modifier = Modifier
//                    .align(Alignment.CenterEnd)
//                    .height(56.dp),
//                colors = ButtonDefaults.buttonColors(containerColor = Color.Blue)
//            ) {
//                Text("TEST LOA", color = Color.White, fontWeight = FontWeight.Bold)
//            }
        }

        // --- LỚP 6: THANH CHỈNH ÂM LƯỢNG (BÊN PHẢI - CHIẾM 1/4 MÀN HÌNH - TỰ VẼ) ---
        val configuration = LocalConfiguration.current
        val screenHeight = configuration.screenHeightDp.dp
        val columnHeight = screenHeight / 4 // Thiết lập chiều cao bằng 1/4 màn hình

        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .width(46.dp)
                    .height(columnHeight)
                    .background(Color.Black.copy(0.7f), RoundedCornerShape(23.dp))
                    .padding(vertical = 12.dp), // Khoảng cách viền trên/dưới
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp) // Tạo khoảng cách giữa Loa và Slider
            ) {
                // 1. Nút Loa
                IconButton(
                    onClick = { TTSManager.toggleMute(context) },
                    modifier = Modifier.size(32.dp)
                ) {
                    @Suppress("DEPRECATION")
                    val volumeIcon = if (TTSManager.isMuted.value || TTSManager.volume.floatValue == 0f)
                        Icons.Default.VolumeOff else Icons.Default.VolumeUp
                    Icon(
                        imageVector = volumeIcon,
                        contentDescription = "Mute",
                        tint = if (TTSManager.isMuted.value || TTSManager.volume.floatValue == 0f) Color.Red else Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // 2. KHU VỰC SLIDER TỰ VẼ (CUSTOM VERTICAL SLIDER)
                val currentVolume = if (TTSManager.isMuted.value) 0f else TTSManager.volume.floatValue

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f) // Lấy toàn bộ chiều cao còn lại
                        .padding(horizontal = 10.dp)
                        .clip(RoundedCornerShape(50)) // Đã sửa cú pháp
                        .background(Color.White.copy(alpha = 0.2f))
                        .pointerInput(Unit) {
                            awaitEachGesture { // Đã sửa cú pháp
                                val down = awaitFirstDown()
                                var yPos = down.position.y
                                var newVol = 1f - (yPos / size.height).coerceIn(0f, 1f)
                                TTSManager.setVolume(context, newVol)

                                do {
                                    val event = awaitPointerEvent()
                                    event.changes.forEach { change ->
                                        if (change.pressed) {
                                            change.consume()
                                            yPos = change.position.y
                                            newVol = 1f - (yPos / size.height).coerceIn(0f, 1f)
                                            TTSManager.setVolume(context, newVol)
                                        }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        },
                    contentAlignment = Alignment.BottomCenter
                ) {
                    // Thanh gạt màu trắng
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(currentVolume)
                            .background(Color.White)
                    )
                }
            }
        }

        // --- LỚP 7: MÀN CHẮN LỖI ---
        if (cameraErrorMsg != null) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black.copy(0.85f)).pointerInput(Unit) { detectTapGestures { } },
                contentAlignment = Alignment.Center
            ) {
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
            Text(
                text = "NGHIÊNG: ${abs(roll).toInt()}°",
                color = if (abs(roll) <= 5f) Color.Green else Color.Red,
                fontSize = 12.sp,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
            )
            Text(
                text = "CHÚI: ${abs(pitch).toInt()}°",
                color = if (abs(pitch) <= 25f) Color.Green else Color.Red,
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
        val color = Color.White.copy(alpha = 0.4f)
        val stroke = 3.dp.toPx()

        drawLine(color, Offset(w / 3f, 0f), Offset(w / 3f, h), stroke)
        drawLine(color, Offset(w * 2f / 3f, 0f), Offset(w * 2f / 3f, h), stroke)
        drawLine(color, Offset(0f, h / 3f), Offset(w, h / 3f), stroke)
        drawLine(color, Offset(0f, h * 2f / 3f), Offset(w, h * 2f / 3f), stroke)
    }
}