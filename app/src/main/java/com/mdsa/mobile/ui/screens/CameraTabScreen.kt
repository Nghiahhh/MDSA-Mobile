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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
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
import kotlin.math.abs
import kotlin.math.atan2

// Import các Manager mới
import com.mdsa.mobile.ai.AIDetector
import com.mdsa.mobile.device.CameraManager
import com.mdsa.mobile.device.LocationManager
import com.mdsa.mobile.device.TTSManager

@Composable
fun CameraTabScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val permissionsToRequest = arrayOf(
        Manifest.permission.CAMERA,
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    )

    var hasAllPermissions by remember { mutableStateOf(false) }
    var permissionsChecked by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val cameraGranted = permissions[Manifest.permission.CAMERA] == true
        val locationGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true

        hasAllPermissions = cameraGranted && locationGranted
        permissionsChecked = true

        if (hasAllPermissions && !LocationManager.isGpsHardwareOn(context)) {
            LocationManager.openLocationSettings(context)
        }
    }

    fun checkPermissions() {
        val cameraStatus = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
        val locationStatus = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        hasAllPermissions = cameraStatus == PackageManager.PERMISSION_GRANTED && locationStatus == PackageManager.PERMISSION_GRANTED
        permissionsChecked = true
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) checkPermissions()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        checkPermissions()
        if (!hasAllPermissions) {
            permissionLauncher.launch(permissionsToRequest)
        }
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (permissionsChecked) {
        if (hasAllPermissions) {
            CameraPreviewWithAIAndSensors()
        } else {
            Box(modifier = Modifier.fillMaxSize().background(Color.White), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Cần cấp quyền Camera và GPS để AI hoạt động", color = Color.Black, fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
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
}

@Composable
fun CameraPreviewWithAIAndSensors() {
    val context = LocalContext.current

    // Quản lý GPS
    val gpsData by LocationManager.currentLocation.collectAsState()
    val isGpsHardwareOn by LocationManager.observeGpsStatus(context).collectAsState(initial = true)

    val isLoading by AIDetector.isLoading

    // Trạng thái cảm biến
    var pitchAngle by remember { mutableFloatStateOf(0f) }
    var rollAngle by remember { mutableFloatStateOf(0f) }

    // THÊM ĐOẠN NÀY: Ép tải mức âm lượng đã lưu ngay khi vừa hiện giao diện
    LaunchedEffect(Unit) {
        TTSManager.loadSettings(context)
    }

    // --- LOGIC XIN MÀN HÌNH CAMERA ---
    DisposableEffect(Unit) {
        // Có quyền rồi, xin bật Camera để XEM
        CameraManager.requestCamera(context, "SCREEN")
        onDispose {
            // Đóng màn hình thì báo với quản lý là không XEM nữa
            CameraManager.releaseCamera("SCREEN")
        }
    }

    DisposableEffect(Unit) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var lastSensorUpdateTime = 0L
        val sensorEventListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                val currentTime = System.currentTimeMillis()
                if (currentTime - lastSensorUpdateTime > 300) {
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
        // --- LỚP 1: CAMERA (CHỈ CẦN VẼ LÊN) ---
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    implementationMode = PreviewView.ImplementationMode.PERFORMANCE
                    // Ném thẳng màn chiếu cho CameraManager tự lo
                    CameraManager.setSurfaceProvider(this.surfaceProvider)
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // --- LỚP 2: LƯỚI 9 Ô TĨNH ---
        StaticGridCanvas()

        // --- LỚP 3: THÔNG SỐ CẢM BIẾN ---
        SensorMonitorBox(pitchAngle, rollAngle, Modifier.align(Alignment.TopEnd))

        // --- LỚP 4: BẢNG MONITOR AI ---
        Box(modifier = Modifier.align(Alignment.TopStart).padding(20.dp).background(Color.Black.copy(0.6f), RoundedCornerShape(8.dp)).padding(10.dp)) {
            Column {
                Text(text = "AI: ${if (AIDetector.isDetecting.value) "ON" else "OFF"}", color = Color.Cyan, fontSize = 11.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                Text(text = AIDetector.lastResult.value, color = Color.Yellow, fontSize = 10.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                gpsData?.let {
                    // Bạn có thể mở comment nếu muốn hiển thị GPS
                } ?: Text("Đang đợi GPS...", color = Color.Red, fontSize = 10.sp)
            }
        }

        // --- LỚP 5: NÚT ĐIỀU KHIỂN ---
        Box(modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 32.dp, start = 16.dp, end = 16.dp)) {
            Button(
                onClick = {
                    if (AIDetector.isDetecting.value) {
                        AIDetector.stop()
                        LocationManager.stopSyncingLocation(context)
                    } else {
                        if (isGpsHardwareOn) {
                            AIDetector.start(context)
                            LocationManager.startSyncingLocation(context)
                        } else {
                            LocationManager.openLocationSettings(context)
                        }
                    }
                },
                enabled = !isLoading, // Khóa nút khi đang xoay để tránh bấm nhiều lần
                modifier = Modifier.align(Alignment.Center).height(56.dp).width(180.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (!isGpsHardwareOn) Color.Gray else if (AIDetector.isDetecting.value) Color.Red else Color(0xFF2E7D32)
                )
            ) {
                // KIỂM TRA ĐỂ HIỆN VÒNG XOAY HOẶC HIỆN CHỮ
                if (isLoading) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = if (!isGpsHardwareOn) "BẬT GPS" else if (AIDetector.isDetecting.value) "DỪNG QUÉT" else "BẮT ĐẦU QUÉT AI",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // --- LỚP 6: THANH CHỈNH ÂM LƯỢNG ---
        VolumeControlVertical(Modifier.align(Alignment.CenterEnd))
    }
}

@Composable
fun VolumeControlVertical(modifier: Modifier) {
    val context = LocalContext.current
    val currentVolume = if (TTSManager.isMuted.value) 0f else TTSManager.volume.floatValue
    val columnHeight = LocalConfiguration.current.screenHeightDp.dp / 4

    Box(modifier = modifier.padding(end = 16.dp)) {
        Column(
            modifier = Modifier.width(46.dp).height(columnHeight).background(Color.Black.copy(0.7f), RoundedCornerShape(23.dp)).padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = { TTSManager.toggleMute(context) }, modifier = Modifier.size(32.dp)) {
                @Suppress("DEPRECATION")
                val volumeIcon = if (TTSManager.isMuted.value || currentVolume == 0f) Icons.Default.VolumeOff else Icons.Default.VolumeUp
                Icon(imageVector = volumeIcon, contentDescription = "Mute", tint = if (TTSManager.isMuted.value || currentVolume == 0f) Color.Red else Color.White, modifier = Modifier.size(20.dp))
            }

            Box(
                modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 10.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(0.2f))
                    .pointerInput(Unit) {
                        awaitEachGesture {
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
                Box(modifier = Modifier.fillMaxWidth().fillMaxHeight(currentVolume).background(Color.White))
            }
        }
    }
}

@Composable
fun SensorMonitorBox(pitch: Float, roll: Float, modifier: Modifier) {
    Box(modifier = modifier.padding(20.dp).background(Color.Black.copy(0.6f), RoundedCornerShape(8.dp)).padding(12.dp)) {
        Column {
            Text("NGHIÊNG: ${abs(roll).toInt()}°", color = if (abs(roll) <= 5f) Color.Green else Color.Red, fontSize = 12.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
            Text("CHÚI: ${abs(pitch).toInt()}°", color = if (abs(pitch) <= 25f) Color.Green else Color.Red, fontSize = 12.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
        }
    }
}

@Composable
fun StaticGridCanvas() {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height; val color = Color.White.copy(alpha = 0.4f); val stroke = 3.dp.toPx()
        drawLine(color, Offset(w / 3f, 0f), Offset(w / 3f, h), stroke)
        drawLine(color, Offset(w * 2f / 3f, 0f), Offset(w * 2f / 3f, h), stroke)
        drawLine(color, Offset(0f, h / 3f), Offset(w, h / 3f), stroke)
        drawLine(color, Offset(0f, h * 2f / 3f), Offset(w, h * 2f / 3f), stroke)
    }
}