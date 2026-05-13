package com.mdsa.mobile.ui.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mdsa.mobile.map.setupOfflineMap
import com.mdsa.mobile.ui.components.BottomNavBar
import org.maplibre.android.MapLibre
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.mdsa.mobile.location.LocationManager
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.maps.MapLibreMap
import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import com.mdsa.mobile.traffic.TrafficDashboardWidget
import androidx.compose.runtime.saveable.rememberSaveable

@Composable
fun MapScreen(
    currentTab: String,
    onTabChange: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var showDeniedMessage by rememberSaveable  { mutableStateOf(false) }

    var finalStyleJson by rememberSaveable { mutableStateOf<String?>(null) }
    var showExitDialog by remember { mutableStateOf(false) }

    val gpsData by LocationManager.currentLocation.collectAsState()

    val maxSpeed by com.mdsa.mobile.traffic.TrafficManager.maxSpeed.collectAsState()
    val minSpeed by com.mdsa.mobile.traffic.TrafficManager.minSpeed.collectAsState()
    val activeSigns by com.mdsa.mobile.traffic.TrafficManager.activeSigns.collectAsState()

    // --- THÊM MỚI: QUẢN LÝ TRẠNG THÁI GPS & MAP ---
    var isGpsEnabled by rememberSaveable { mutableStateOf(false) }
    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }

    var showPermissionDialog by remember { mutableStateOf(false) }

    val isGpsHardwareOn by LocationManager.observeGpsStatus(context).collectAsState(initial = true)

    // Gọi hàm lưu tọa độ liên tục vào biến toàn cục
    LaunchedEffect(Unit) {
        LocationManager.startSyncingLocation(context)
    }

    // Tự động bật/tắt map khi thao tác thanh thông báo
    LaunchedEffect(isGpsHardwareOn) {
        if (isGpsHardwareOn) {
            // Nếu phần cứng vừa bật, yêu cầu LocationManager bắt đầu quét tọa độ ngay
            LocationManager.startSyncingLocation(context)

            if (LocationManager.hasLocationPermission(context)) {
                isGpsEnabled = true
                enableMapLocation(context, mapLibreMap, true)
            }
        } else {
            // Nếu tắt GPS, báo cho Map biết để ẩn chấm xanh
            isGpsEnabled = false
            enableMapLocation(context, mapLibreMap, false)
            // Dừng quét để tiết kiệm pin
            LocationManager.stopSyncingLocation(context)
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = { permissions ->
            val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                    permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true

            if (granted) {
                // CHỈ KHI phần cứng GPS đã mở, ta mới ép bộ máy quét tọa độ và bật Map
                if (LocationManager.isGpsHardwareOn(context)) {
                    LocationManager.startSyncingLocation(context) // Đưa vào đây!
                    isGpsEnabled = true
                    enableMapLocation(context, mapLibreMap, true)
                } else {
                    // Nếu chưa mở, KHÔNG startSyncingLocation, chỉ mở Cài đặt thôi.
                    // Khi nào người dùng bật GPS, LaunchedEffect sẽ tự động bắt sóng và làm nốt phần việc còn lại.
                    LocationManager.openLocationSettings(context)
                }
            } else {
                showDeniedMessage = true
            }
        }
    )

    BackHandler {
        if (currentTab != "tab_1") onTabChange("tab_1") else showExitDialog = true
    }

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { Text("Thoát ứng dụng") },
            text = { Text("Bạn có chắc chắn muốn thoát ứng dụng không?") },
            confirmButton = {
                TextButton(onClick = { (context as? Activity)?.finish() }) { Text("Thoát") }
            },
            dismissButton = {
                TextButton(onClick = { showExitDialog = false }) { Text("Hủy") }
            }
        )
    }

    MapLibre.getInstance(context)
    val mapView = remember { MapView(context) }
    LaunchedEffect(Unit) {
        finalStyleJson = setupOfflineMap(context, "vietnam_map.mbtiles", "MDAS_map.json")
    }

    if (showPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionDialog = false },
            title = { Text("Bật định vị") },
            text = { Text("Bạn có muốn cấp quyền vị trí để hiển thị vị trí hiện tại của mình trên bản đồ không?") },
            confirmButton = {
                TextButton(onClick = {
                    showPermissionDialog = false
                    // Nếu chấp nhận, lúc này mới gọi bảng xin quyền thật của hệ thống
                    locationPermissionLauncher.launch(
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                    )
                }) {
                    Text("Đồng ý")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionDialog = false }) {
                    Text("Không")
                }
            }
        )
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> {
                    // --- BẮT ĐẦU: LƯU TRẠNG THÁI CAMERA (ĐÃ FIX LỖI NULL) ---
                    mapView.getMapAsync { map ->
                        val camera = map.cameraPosition
                        // Kiểm tra an toàn: Nếu camera.target KHÔNG rỗng thì mới lưu
                        camera.target?.let { safeTarget ->
                            val prefs = context.getSharedPreferences("MapSettings", android.content.Context.MODE_PRIVATE)
                            prefs.edit().apply {
                                putFloat("lat", safeTarget.latitude.toFloat())
                                putFloat("lng", safeTarget.longitude.toFloat())
                                putFloat("zoom", camera.zoom.toFloat())
                                putFloat("bearing", camera.bearing.toFloat())
                                putFloat("tilt", camera.tilt.toFloat())
                                apply() // Lưu ngầm xuống máy
                            }
                        }
                    }
                    // --- KẾT THÚC LƯU ---
                    mapView.onStop()
                }
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // CẤU TRÚC CHIA TỈ LỆ 0.85 VÀ 0.15
        Column(modifier = Modifier.fillMaxSize()) {

            // PHẦN 1: NỘI DUNG CHÍNH (85%) - Chứa Map và các Panel Popup
            BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {

                // 2. CHÈN 2 DÒNG TÍNH TOÁN VÀO NGAY ĐÂY (Bên trong ngoặc nhọn)
                // Lấy chính xác 5% chiều rộng và chiều cao của cái khu vực 85% này
                val paddingRight = maxWidth * 0.05f
                val paddingBottom = maxHeight * 0.05f

                // Lớp nền: Bản đồ
                AndroidView(
                    factory = { mapView },
                    modifier = Modifier.fillMaxSize(),
                    update = { view ->
                        finalStyleJson?.let { styleString ->
                            view.getMapAsync { map ->
                                mapLibreMap = map

                                map.uiSettings.isLogoEnabled = false
                                map.uiSettings.isAttributionEnabled = false

                                // 2. Cấu hình La bàn (Compass)
                                map.uiSettings.isCompassEnabled = true
                                // Đưa xuống góc dưới (BOTTOM) bên trái (START)
                                map.uiSettings.compassGravity = android.view.Gravity.BOTTOM or android.view.Gravity.START

                                val width = view.resources.displayMetrics.widthPixels
                                val height = view.resources.displayMetrics.heightPixels

                                val marginLeft = (width * 0.05f).toInt()    // Cách lề trái 5% chiều rộng
                                val marginBottom = (height * 0.05f).toInt() // Cách đáy 05% chiều cao (để né thanh BottomBar)

                                // Áp dụng lề cho la bàn: setCompassMargins(left, top, right, bottom)
                                map.uiSettings.setCompassMargins(marginLeft, 0, 0, marginBottom)

                                // --- CẤU HÌNH GIỚI HẠN ZOOM Ở ĐÂY ---
                                // Thiết lập mức zoom nhỏ nhất (Zoom Out xa nhất)
                                map.setMinZoomPreference(2.0)

                                // Thiết lập mức zoom lớn nhất (Zoom In sát nhất)
                                map.setMaxZoomPreference(20.0)

                                if (map.style == null) {

                                    // --- BẮT ĐẦU: ĐỌC VÀ KHÔI PHỤC TRẠNG THÁI ---
                                    val prefs = context.getSharedPreferences("MapSettings", android.content.Context.MODE_PRIVATE)

                                    // Kiểm tra xem trước đó đã từng lưu tọa độ nào chưa
                                    if (prefs.contains("lat")) {
                                        val lat = prefs.getFloat("lat", 0f).toDouble()
                                        val lng = prefs.getFloat("lng", 0f).toDouble()
                                        val zoom = prefs.getFloat("zoom", 0f).toDouble()
                                        val bearing = prefs.getFloat("bearing", 0f).toDouble()
                                        val tilt = prefs.getFloat("tilt", 0f).toDouble()

                                        // Lắp ráp lại Camera y hệt lúc trước
                                        val restoredCamera = org.maplibre.android.camera.CameraPosition.Builder()
                                            .target(org.maplibre.android.geometry.LatLng(lat, lng))
                                            .zoom(zoom)
                                            .bearing(bearing)
                                            .tilt(tilt)
                                            .build()

                                        // Đẩy camera đến đúng vị trí đó
                                        map.cameraPosition = restoredCamera
                                    }
                                    // --- KẾT THÚC KHÔI PHỤC ---

                                    // Cuối cùng mới load giao diện bản đồ lên
                                    map.setStyle(Style.Builder().fromJson(styleString)) { style ->
                                        // --- SỬA LẠI: PHẢI CÓ CẢ QUYỀN VÀ GPS MÁY PHẢI MỞ ---
                                        if (LocationManager.hasLocationPermission(context) && LocationManager.isGpsHardwareOn(context)) {
                                            isGpsEnabled = true
                                            enableMapLocation(context, map, true)
                                        } else {
                                            isGpsEnabled = false
                                            enableMapLocation(context, map, false)
                                        }
                                    }
                                }
                            }
                        }
                    }
                )

                // ---------------------------------------------------------
                // THÊM MỚI: BẢNG ĐỒNG HỒ TỐC ĐỘ VÀ BIỂN BÁO
                // Sẽ tự động nằm ở góc trên bên trái do trong Widget đã set Padding
                // ---------------------------------------------------------
                TrafficDashboardWidget(
                    maxSpeed = maxSpeed,
                    minSpeed = minSpeed,
                    currentSpeed = gpsData?.speed?.toString() ?: "0", // Lấy tốc độ thật từ GPS
                    activeSigns = activeSigns
                )

//                // --- ĐOẠN CODE KIỂM TRA GPS (XÓA SAU KHI TEST XONG) ---
//                Column(
//                    modifier = Modifier
//                        .windowInsetsPadding(WindowInsets.safeDrawing)
//                        .padding(16.dp)
//                        .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
//                        .padding(8.dp)
//                        .align(Alignment.TopEnd) // Hiển thị ở góc trên bên phải
//                ) {
//                    Text("GPS INFO:", color = Color.Yellow, fontWeight = FontWeight.Bold, fontSize = 12.sp)
//                    gpsData?.let { data ->
//                        Text("Lat: ${data.latitude}", color = Color.White, fontSize = 11.sp)
//                        Text("Lng: ${data.longitude}", color = Color.White, fontSize = 11.sp)
//                        Text("Acc: ${data.accuracy}m", color = Color.White, fontSize = 11.sp)
//                        Text("Speed: ${data.speed}km/h", color = Color.White, fontSize = 11.sp)
//                    } ?: Text("Đang đợi tín hiệu GPS...", color = Color.Red, fontSize = 11.sp)
//
//                    Spacer(modifier = Modifier.height(4.dp))
//                    Text("Hardware: ${if(isGpsHardwareOn) "ON" else "OFF"}",
//                        color = if(isGpsHardwareOn) Color.Green else Color.Red, fontSize = 11.sp)
//                }
//                // -------------------------------------------------------

                // --- ĐÃ CHỈNH SỬA LẠI LOGIC VÀ LỀ NÚT BẤM ---
                GpsToggleButton(
                    isGpsEnabled = isGpsEnabled,
                    onClick = {
                        if (isGpsEnabled) {
                            moveCameraToUserLocation(mapLibreMap)
                        } else {
                            if (LocationManager.hasLocationPermission(context)) {
                                if (LocationManager.isGpsHardwareOn(context)) {
                                    isGpsEnabled = true
                                    enableMapLocation(context, mapLibreMap, true)
                                } else {
                                    LocationManager.openLocationSettings(context)
                                }
                            } else {
                                // GỌI THẲNG bảng xin quyền của Android ở đây
                                locationPermissionLauncher.launch(
                                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = paddingRight, bottom = paddingBottom)
                )
                // -------------------------------------------

                // Panel M2: Camera AI
                this@Column.AnimatedVisibility(
                    visible = currentTab == "tab_2",
                    enter = slideInVertically(initialOffsetY = { it }),
                    exit = slideOutVertically(targetOffsetY = { it }),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .background(Color.White, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    ) {
                        CameraTabScreen()
                    }
                }

                // Panel M3: Cài đặt
                this@Column.AnimatedVisibility(
                    visible = currentTab == "tab_3",
                    enter = slideInVertically(initialOffsetY = { it }),
                    exit = slideOutVertically(targetOffsetY = { it }),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .background(Color.White, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("CÀI ĐẶT", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("Chức năng đang phát triển", color = Color.Gray, textAlign = TextAlign.Center)
                        }
                    }
                }
            }

            // PHẦN 2: ĐIỀU HƯỚNG (15%) - Cố định ở đáy, không đè lên phần trên
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFF5F5F5))
                    .navigationBarsPadding(),
                contentAlignment = Alignment.BottomCenter
            ) {
                BottomNavBar(currentTab = currentTab, onTabSelected = onTabChange)
            }
        }
        // ------------------------------------------------------------------
        // 2. THÊM ĐOẠN CODE VẼ THÔNG BÁO VÀO ĐÂY (Nằm ngay trước dấu ngoặc nhọn đóng của Box ngoài cùng)
        // ------------------------------------------------------------------

        LaunchedEffect(showDeniedMessage) {
            if (showDeniedMessage) {
                kotlinx.coroutines.delay(4000L) // Cài đặt hiện 4 giây
                showDeniedMessage = false
            }
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = showDeniedMessage,
            modifier = Modifier
                .align(Alignment.BottomCenter) // Nằm ở đáy toàn màn hình
                .navigationBarsPadding() // Tránh dính phím ảo của điện thoại
                .padding(bottom = 24.dp, start = 16.dp, end = 16.dp), // Nâng lên 24dp để nằm đè ngay giữa thanh Menu
            enter = androidx.compose.animation.slideInVertically(initialOffsetY = { it }) + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.slideOutVertically(targetOffsetY = { it }) + androidx.compose.animation.fadeOut()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(6.dp, RoundedCornerShape(8.dp))
                    .background(Color.White, RoundedCornerShape(8.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Cần cấp quyền Vị trí để tiếp tục",
                    color = Color.Black,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f) // Ép dàn ngang, đẩy chữ Cài đặt sang phải
                )

                Spacer(modifier = Modifier.width(16.dp))

                Text(
                    text = "Cài đặt",
                    color = Color(0xFF1976D2),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                    modifier = Modifier.clickable {
                        showDeniedMessage = false
                        LocationManager.openAppSettings(context)
                    }
                )
            }
        }
    }
}

@Composable
fun GpsToggleButton(
    isGpsEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .shadow(4.dp, RoundedCornerShape(8.dp))
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(24.dp)) {
            val center = Offset(size.width / 2, size.height / 2)
            val radius = size.width / 2

            if (isGpsEnabled) {
                // TRẠNG THÁI BẬT: Vòng tròn kính mờ ngoài, chấm xanh viền trắng trong
                drawCircle(color = Color(0x334285F4), radius = radius, center = center) // Vòng kính
                drawCircle(color = Color.White, radius = radius * 0.6f, center = center) // Viền trắng
                drawCircle(color = Color(0xFF4285F4), radius = radius * 0.45f, center = center) // Chấm xanh
            } else {
                // TRẠNG THÁI TẮT: Vòng đứt nét, gạch chéo
                drawCircle(
                    color = Color.Gray,
                    radius = radius,
                    center = center,
                    style = Stroke(width = 4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f))
                )
                drawLine(
                    color = Color.Gray,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height),
                    strokeWidth = 4f
                )
            }
        }
    }
}

// --- THÊM MỚI: HÀM XỬ LÝ MAPLIBRE LOCATION COMPONENT ---
// Đặt hàm này ở ngoài cùng file MapScreen.kt (cùng cấp với @Composable MapScreen)
@SuppressLint("MissingPermission")
private fun enableMapLocation(context: android.content.Context, map: MapLibreMap?, enable: Boolean) {
    if (map == null) return
    map.getStyle { style ->
        if (!style.isFullyLoaded) {
            Handler(Looper.getMainLooper()).postDelayed({
                enableMapLocation(context, map, enable)
            }, 100)
            return@getStyle
        }
        val locationComponent = map.locationComponent

        if (enable) {
            val locationComponentActivationOptions = org.maplibre.android.location.LocationComponentActivationOptions
                .builder(context, style)
                .useDefaultLocationEngine(true) // Bắt buộc true để MapLibre dùng La bàn của máy
                .build()

            locationComponent.activateLocationComponent(locationComponentActivationOptions)
            locationComponent.isLocationComponentEnabled = true

            // 1. CHỈNH RENDER_MODE THÀNH COMPASS ĐỂ CÓ MŨI TÊN
            locationComponent.renderMode = org.maplibre.android.location.modes.RenderMode.COMPASS

            // 2. CHỈNH CAMERA_MODE ĐỂ BẢN ĐỒ TỰ XOAY THEO ĐIỆN THOẠI
            //locationComponent.cameraMode = org.maplibre.android.location.modes.CameraMode.TRACKING_COMPASS

            // Xóa hàm moveCameraToUserLocation(map) ở đây đi vì TRACKING_COMPASS đã tự lo việc di chuyển rồi.
            moveCameraToUserLocation(map)

        } else {
            if (locationComponent.isLocationComponentActivated) {
                locationComponent.isLocationComponentEnabled = false
            }
        }
    }
}

// --- HÀM MỚI: CHUYỂN CAMERA VỀ VỊ TRÍ HIỆN TẠI VỚI THÔNG SỐ CHUẨN ---
private fun moveCameraToUserLocation(map: MapLibreMap?) {
    if (map == null) return

    // Gọi một hàm duy nhất để thực hiện ĐỒNG THỜI 3 việc:
    // - Bám GPS và xoay La bàn (TRACKING_COMPASS)
    // - Zoom về 16.0
    // - Dựng thẳng góc nhìn (Tilt = 0.0)
    // Tất cả diễn ra mượt mà trong 1000ms (1 giây)
    map.locationComponent.setCameraMode(
        CameraMode.TRACKING_COMPASS, // Chế độ la bàn
        1000L,                       // Thời gian bay (1 giây)
        16.0,                        // Độ phóng (Zoom)
        null,                        // Bearing (Để null để La bàn tự quyết định hướng)
        0.0,                         // Độ xéo (Tilt)
        null                         // Listener (Không cần dùng)
    )
}