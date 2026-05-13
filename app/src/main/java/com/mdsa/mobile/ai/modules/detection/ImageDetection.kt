package com.mdsa.mobile.ai.modules.detection

import android.content.Context
import android.graphics.Bitmap
import com.mdsa.mobile.ai.modules.detection.DetectionResult
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

class ImageDetection(context: Context) {
    private var interpreter: Interpreter? = null

    @Volatile
    private var isClosing = false

    private var inputSize = 640 // Mặc định, sẽ tự động cập nhật từ model

    init {
        try {
            val modelPath = "model/29_4_2026_15_48_float16.tflite"
            val modelBuffer = loadModelFile(context, modelPath)

            // Cấu hình chạy đa luồng (4 threads) để đạt tốc độ ~10 FPS như logcat
            val options = Interpreter.Options().apply {
                setNumThreads(4)
            }

            interpreter = Interpreter(modelBuffer, options)

            // Tự động lấy kích thước đầu vào mà model yêu cầu (thường là 640)
            val inputShape = interpreter?.getInputTensor(0)?.shape()
            inputSize = inputShape?.get(1) ?: 640

            println("✅ [AI] YOLO Ready: ${inputSize}x${inputSize} | Output: 1x300x6")
        } catch (e: Exception) {
            println("❌ [AI] Lỗi nạp Model: ${e.message}")
        }
    }

    /**
     * Chuyển đổi Bitmap sang ByteBuffer và chuẩn hóa pixel về khoảng [0, 1]
     */
    private fun convertBitmapToByteBuffer(bitmap: Bitmap): ByteBuffer {
        val byteBuffer = ByteBuffer.allocateDirect(1 * inputSize * inputSize * 3 * 4).apply {
            order(ByteOrder.nativeOrder())
        }

        val resizedBitmap = Bitmap.createScaledBitmap(bitmap, inputSize, inputSize, true)
        val intValues = IntArray(inputSize * inputSize)
        resizedBitmap.getPixels(intValues, 0, resizedBitmap.width, 0, 0, resizedBitmap.width, resizedBitmap.height)

        for (pixelValue in intValues) {
            // Trích xuất các kênh màu R-G-B và chia 255.0f để chuẩn hóa
            byteBuffer.putFloat(((pixelValue shr 16) and 0xFF) / 255.0f)
            byteBuffer.putFloat(((pixelValue shr 8) and 0xFF) / 255.0f)
            byteBuffer.putFloat((pixelValue and 0xFF) / 255.0f)
        }
        return byteBuffer
    }

    /**
     * Hàm chạy nhận diện chính
     * Trả về danh sách các đối tượng DetectionResult đã được lọc theo ngưỡng tin cậy
     */
    fun runInference(bitmap: Bitmap): List<DetectionResult> {
        // Kiểm tra an toàn để tránh crash khi đang đóng ứng dụng
        if (isClosing) return emptyList()
        val currentInterpreter = interpreter ?: return emptyList()

        try {
            val inputBuffer = convertBitmapToByteBuffer(bitmap)

            // Khởi tạo mảng đầu ra đúng chuẩn 1x300x6 của model
            // Mỗi box gồm: [xMin, yMin, xMax, yMax, confidence, classId]
            val output = Array(1) { Array(300) { FloatArray(6) } }

            val startTime = System.currentTimeMillis()

            // Đồng bộ hóa luồng để tránh lỗi Fatal Signal 11
            synchronized(this) {
                if (!isClosing) {
                    currentInterpreter.run(inputBuffer, output)
                }
            }

            val inferenceTime = System.currentTimeMillis() - startTime
            val detectedList = mutableListOf<DetectionResult>()

            // Duyệt qua 300 kết quả tiềm năng
            for (i in 0 until 300) {
                val box = output[0][i]
                val conf = box[4]

                // Chỉ lấy những biển báo có độ tin cậy > 45%
                if (conf > 0.45f) {
                    detectedList.add(
                        DetectionResult(
                            xMin = box[0],
                            yMin = box[1],
                            xMax = box[2],
                            yMax = box[3],
                            confidence = conf,
                            classId = box[5].toInt()
                        )
                    )
                }
            }

            // In log ngắn gọn để theo dõi hiệu năng thực tế
            if (detectedList.isNotEmpty()) {
                println("⚡ [AI Run] Time: ${inferenceTime}ms | Found: ${detectedList.size} objects")
            }

            return detectedList

        } catch (e: Exception) {
            println("❌ [AI Run] Lỗi thực thi: ${e.message}")
            return emptyList()
        }
    }

    @Throws(IOException::class)
    private fun loadModelFile(context: Context, modelPath: String): MappedByteBuffer {
        val fileDescriptor = context.assets.openFd(modelPath)
        val inputStream = FileInputStream(fileDescriptor.fileDescriptor)
        val fileChannel = inputStream.channel
        return fileChannel.map(FileChannel.MapMode.READ_ONLY, fileDescriptor.startOffset, fileDescriptor.declaredLength)
    }

    /**
     * Giải phóng tài nguyên an toàn
     */
    fun close() {
        isClosing = true
        synchronized(this) {
            interpreter?.close()
            interpreter = null
        }
        println("✅ [AI] Resources released.")
    }
}