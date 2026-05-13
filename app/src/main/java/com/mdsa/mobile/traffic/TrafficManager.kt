package com.mdsa.mobile.traffic

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object TrafficManager {
    // 2 Biển đặc biệt
    private val _maxSpeed = MutableStateFlow("--")
    val maxSpeed = _maxSpeed.asStateFlow()

    private val _minSpeed = MutableStateFlow("--")
    val minSpeed = _minSpeed.asStateFlow()

    // Các biển cảnh báo khác (Camera, Tốc độ tiếp theo...)
    private val _activeSigns = MutableStateFlow<List<ActiveSign>>(emptyList())
    val activeSigns = _activeSigns.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.Default)
    private var job: Job? = null

    fun pushSign(signId: String, dynamicValue: String = "") {
        // NẾU LÀ 2 BIỂN ĐẶC BIỆT -> Cập nhật trực tiếp và thoát
        if (signId == "MAX_SPEED") { // Thay ID bằng ID trong JSON của bạn (VD: P.127)
            _maxSpeed.value = dynamicValue
            return
        }
        if (signId == "MIN_SPEED") {
            _minSpeed.value = dynamicValue
            return
        }

        // NẾU LÀ BIỂN KHÁC -> Đẩy vào mảng để rớt xuống dưới
        val config = SignDictionary.getConfig(signId) ?: return

        val formattedText = if (config.hasDynamicValue) {
            String.format(config.description, dynamicValue)
        } else {
            config.description
        }

        val newSign = ActiveSign(
            config = config,
            centerText = if (signId == "CAMERA") "📷" else dynamicValue,
            bottomText = formattedText
        )

        _activeSigns.update { current ->
            val list = current.toMutableList()
            list.removeAll { it.config.id == newSign.config.id }
            list.add(0, newSign)
            list
        }
    }

    // ... (Giữ nguyên hàm startCleanupTimer) ...
}