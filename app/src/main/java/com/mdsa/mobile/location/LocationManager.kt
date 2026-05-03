package com.mdsa.mobile.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.roundToInt
import android.location.LocationManager as AndroidLocationManager
import android.util.Log

// 1. Data Class chứa thông tin tọa độ
data class LocationData(
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float,
    val bearing: Float,
    val speed: Int
)

object LocationManager {

    // 2. BIẾN TOÀN CỤC CHỨA DỮ LIỆU GPS MỚI NHẤT
    private val _currentLocation = MutableStateFlow<LocationData?>(null)
    val currentLocation: StateFlow<LocationData?> = _currentLocation.asStateFlow()

    private var isObservingLocation = false
    private var locationListener: LocationListener? = null // Lưu lại listener để hủy khi cần

    // 3. KIỂM TRA QUYỀN HỆ THỐNG
    fun hasLocationPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    // 4. KIỂM TRA PHẦN CỨNG GPS (TỨC THÌ)
    fun isGpsHardwareOn(context: Context): Boolean {
        val locManager = context.getSystemService(Context.LOCATION_SERVICE) as AndroidLocationManager
        return try {
            locManager.isProviderEnabled(AndroidLocationManager.GPS_PROVIDER) ||
                    locManager.isProviderEnabled(AndroidLocationManager.NETWORK_PROVIDER)
        } catch (e: Exception) {
            Log.e("LocationManager", "Lỗi khi kiểm tra phần cứng GPS", e) // Ghi log lỗi
            true
        }
    }

    // 5. LẮNG NGHE BẤT ĐỒNG BỘ: KHI NGƯỜI DÙNG KÉO THANH TRẠNG THÁI TẮT/BẬT GPS
    fun observeGpsStatus(context: Context): Flow<Boolean> = callbackFlow {
        val locManager = context.getSystemService(Context.LOCATION_SERVICE) as AndroidLocationManager

        fun checkGps(): Boolean {
            return try {
                locManager.isProviderEnabled(AndroidLocationManager.GPS_PROVIDER) ||
                        locManager.isProviderEnabled(AndroidLocationManager.NETWORK_PROVIDER)
            } catch (e: Exception) {
                Log.e("LocationManager", "Lỗi khi kiểm tra trạng thái GPS", e) // Ghi log lỗi
                true
            }
        }

        trySend(checkGps()) // Gửi trạng thái ban đầu

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action == AndroidLocationManager.PROVIDERS_CHANGED_ACTION) {
                    trySend(checkGps()) // Gửi trạng thái mới khi có thay đổi
                }
            }
        }

        try {
            context.registerReceiver(receiver, IntentFilter(AndroidLocationManager.PROVIDERS_CHANGED_ACTION))
        } catch (e: Exception) { e.printStackTrace() }

        awaitClose {
            try {
                context.unregisterReceiver(receiver)
            } catch (e: Exception) {
                Log.e("LocationManager", "Lỗi khi hủy Receiver GPS", e) // Ghi log lỗi
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startSyncingLocation(context: Context) {
        // Nếu đang quét rồi thì không quét đè lên nữa
        if (isObservingLocation || !hasLocationPermission(context)) return

        val locManager = context.getSystemService(Context.LOCATION_SERVICE) as AndroidLocationManager

        locationListener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                // Nhân 3.6 và làm tròn thành số nguyên (Int)
                val speedKmh = (location.speed * 3.6).roundToInt()

                _currentLocation.value = LocationData(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    accuracy = location.accuracy,
                    bearing = location.bearing,
                    speed = speedKmh
                )
            }
            override fun onProviderEnabled(provider: String) {
                // Khi một provider (như GPS) được bật, ép cập nhật ngay
            }
            override fun onProviderDisabled(provider: String) {
                _currentLocation.value = null // Xóa dữ liệu cũ khi mất tín hiệu
            }
        }

        try {
            // Đăng ký nhận cập nhật từ cả vệ tinh và mạng
            locManager.requestLocationUpdates(AndroidLocationManager.GPS_PROVIDER, 1000L, 0f, locationListener!!)
            locManager.requestLocationUpdates(AndroidLocationManager.NETWORK_PROVIDER, 1000L, 0f, locationListener!!)
            isObservingLocation = true
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // --- THÊM HÀM NÀY ĐỂ RESET KHI BẬT GPS ---
    fun stopSyncingLocation(context: Context) {
        val locManager = context.getSystemService(Context.LOCATION_SERVICE) as AndroidLocationManager
        locationListener?.let { locManager.removeUpdates(it) }
        isObservingLocation = false
        locationListener = null
    }

    // 7. CÔNG CỤ TRỢ GIÚP: MỞ CÀI ĐẶT
    fun openAppSettings(context: Context) {
        val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        intent.data = android.net.Uri.fromParts("package", context.packageName, null)
        context.startActivity(intent)
    }

    fun openLocationSettings(context: Context) {
        val intent = Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        context.startActivity(intent)
    }
}