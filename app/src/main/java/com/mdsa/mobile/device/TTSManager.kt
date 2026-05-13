package com.mdsa.mobile.device

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.edit
import kotlinx.coroutines.CompletableDeferred
import java.util.Locale

object TTSManager {
    private var tts: TextToSpeech? = null
    private const val PREFS_NAME = "TTS_SETTINGS"
    private const val TAG = "TTS_MANAGER"

    var isMuted = mutableStateOf(false)
    var volume = mutableFloatStateOf(1.0f)

    fun loadSettings(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        isMuted.value = prefs.getBoolean("isMuted", false)
        volume.floatValue = prefs.getFloat("volume", 1.0f)
    }

    /**
     * Khởi tạo TTS bất đồng bộ. Treo luồng gọi cho đến khi TTS báo SUCCESS hoặc ERROR.
     */
    suspend fun init(context: Context): Boolean {
        Log.d(TAG, "--> Bắt đầu khởi tạo TTS...")

        // 2. GỌI HÀM NẠP SETTINGS Ở ĐÂY CHO CHẮC CHẮN
        loadSettings(context)

        // Luôn dùng ApplicationContext cho các Service hệ thống để tránh Leak Memory
        val appContext = context.applicationContext

        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        isMuted.value = prefs.getBoolean("isMuted", false)
        volume.floatValue = prefs.getFloat("volume", 1.0f)

        if (tts != null) {
            Log.d(TAG, "--> TTS đã tồn tại, bỏ qua init.")
            return true
        }

        val initResult = CompletableDeferred<Boolean>()

        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                Log.d(TAG, "--> Khởi tạo cơ bản THÀNH CÔNG. Đang set ngôn ngữ Tiếng Việt...")
                val result = tts?.setLanguage(Locale.forLanguageTag("vi-VN"))

                // XỬ LÝ LỖI: MÁY KHÔNG CÓ TIẾNG VIỆT
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    Log.e(TAG, "LỖI: Thiết bị KHÔNG hỗ trợ giọng Tiếng Việt hoặc thiếu Data ngôn ngữ.")

                    try {
                        Toast.makeText(appContext, "Vui lòng tải gói Tiếng Việt để sử dụng giọng nói!", Toast.LENGTH_LONG).show()
                        val intent = Intent().apply {
                            action = "com.android.settings.TTS_SETTINGS"
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        appContext.startActivity(intent)
                    } catch (e: Exception) {
                        Log.e(TAG, "Không thể mở màn hình cài đặt TTS: ${e.message}")
                    }

                    initResult.complete(false)
                } else {
                    Log.d(TAG, "--> THÀNH CÔNG: Đã nạp giọng Tiếng Việt xong! Sẵn sàng đọc.")
                    initResult.complete(true)
                }
            } else {
                Log.e(TAG, "LỖI: Không thể khởi tạo TextToSpeech (status: $status)")
                initResult.complete(false)
            }
        }

        return initResult.await()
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

        // Tự động Unmute khi kéo thanh âm lượng lên
        if (newVolume > 0f && isMuted.value) {
            isMuted.value = false
            prefs.edit { putBoolean("isMuted", false) }
        }
        // Tự động Mute khi kéo thanh âm lượng về 0
        else if (newVolume <= 0f && !isMuted.value) {
            isMuted.value = true
            prefs.edit { putBoolean("isMuted", true) }
        }
    }

    fun speak(text: String, interrupt: Boolean = false) {
        if (tts == null) {
            Log.e(TAG, "LỖI: Chưa khởi tạo xong TTS")
            return
        }

        // CHẶN ĐỌC KHI ĐANG MUTE ĐỂ TIẾT KIỆM CPU
        if (isMuted.value || volume.floatValue <= 0f) {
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