package com.mdsa.mobile.ai

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import java.util.Locale
import androidx.core.content.edit

object TTSManager {
    private var tts: TextToSpeech? = null
    private const val PREFS_NAME = "TTS_SETTINGS"
    private const val TAG = "TTS_TEST" // Đặt tag chung để dễ lọc log

    var isMuted = mutableStateOf(false)
    var volume = mutableFloatStateOf(1.0f)

    fun init(context: Context) {
        Log.d(TAG, "--> Bắt đầu gọi hàm init()")
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        isMuted.value = prefs.getBoolean("isMuted", false)
        volume.floatValue = prefs.getFloat("volume", 1.0f)

        if (tts == null) {
            Log.d(TAG, "--> TTS đang null, bắt đầu khởi tạo TextToSpeech...")
            tts = TextToSpeech(context) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    Log.d(TAG, "--> Khởi tạo TTS cơ bản THÀNH CÔNG. Đang set ngôn ngữ Tiếng Việt...")
                    val result = tts?.setLanguage(Locale.forLanguageTag("vi-VN"))

                    // KIỂM TRA VÀ XỬ LÝ LỖI THIẾU TIẾNG VIỆT
                    if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                        Log.e(TAG, "LỖI: Thiết bị KHÔNG hỗ trợ giọng Tiếng Việt hoặc thiếu Data ngôn ngữ.")

                        // 1. Hiện thông báo cho người dùng
                        android.widget.Toast.makeText(
                            context,
                            "Vui lòng tải gói Tiếng Việt để sử dụng giọng nói!",
                            android.widget.Toast.LENGTH_LONG
                        ).show()

                        // 2. Chuyển hướng thẳng đến Cài đặt TTS của máy
                        val intent = android.content.Intent().apply {
                            action = "com.android.settings.TTS_SETTINGS"
                            flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        try {
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            Log.e(TAG, "Không thể mở màn hình cài đặt TTS: ${e.message}")
                        }
                    } else {
                        Log.d(TAG, "--> THÀNH CÔNG: Đã nạp giọng Tiếng Việt xong! Sẵn sàng đọc.")
                    }
                } else {
                    Log.e(TAG, "LỖI: Không thể khởi tạo TextToSpeech (status: $status)")
                }
            }
        } else {
            Log.d(TAG, "--> TTS đã được khởi tạo từ trước, bỏ qua init.")
        }
    }

    fun toggleMute(context: Context) {
        val newState = !isMuted.value
        isMuted.value = newState
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean("isMuted", newState)
        }
        Log.d(TAG, "--> Đã đổi trạng thái Mute thành: $newState")
    }

    fun setVolume(context: Context, newVolume: Float) {
        volume.floatValue = newVolume
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        prefs.edit { putFloat("volume", newVolume) }

        // Tự động Unmute khi kéo lên
        if (newVolume > 0f && isMuted.value) {
            isMuted.value = false
            prefs.edit { putBoolean("isMuted", false) }
        }
        // Tự động Mute khi kéo về 0
        else if (newVolume <= 0f && !isMuted.value) {
            isMuted.value = true
            prefs.edit { putBoolean("isMuted", true) }
        }
    }

    fun speak(text: String, interrupt: Boolean = false) {
        Log.d(TAG, "--> Gọi hàm speak() với text: '$text', interrupt: $interrupt")
        if (tts == null) {
            Log.e(TAG, "LỖI: Chưa khởi tạo xong TTS")
            return
        }

        // CHẶN ĐỌC TỐI ƯU TÀI NGUYÊN KHI XUỐNG 0 HOẶC BỊ MUTE
        if (isMuted.value || volume.floatValue <= 0f) {
            Log.d(TAG, "--> Đang MUTE hoặc Volume = 0. Hủy lệnh đọc để tiết kiệm CPU.")
            return
        }

        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.floatValue)
        }
        val queueMode = if (interrupt) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        tts?.speak(text, queueMode, params, null)
    }

    fun shutdown() {
        Log.d(TAG, "--> Đã gọi hàm shutdown() để tắt TTS.")
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}