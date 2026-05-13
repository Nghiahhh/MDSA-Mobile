package com.mdsa.mobile.ai.modules

import android.content.Context
import android.graphics.Bitmap
import com.mdsa.mobile.ai.modules.detection.ImageDetection
import com.mdsa.mobile.ai.modules.detection.DetectionResult

class AIPipeline(context: Context) {
    // Khởi tạo bộ nhận diện YOLO
    private val imageDetection = ImageDetection(context)

    fun analyze(bitmap: Bitmap): List<DetectionResult> {
        // Gọi thằng chuyên trách xử lý YOLO
        val results = imageDetection.runInference(bitmap)

        // Lệnh in kết quả ra Logcat
        if (results.isNotEmpty()) {
            println("---------- [AIPipeline Result] ----------")
            results.forEachIndexed { index, res ->
                val info = String.format(
                    "#%d: Class[%d] Conf[%.2f%%] Box[L:%.2f, T:%.2f, R:%.2f, B:%.2f]",
                    index,
                    res.classId,
                    res.confidence * 100,
                    res.xMin, res.yMin, res.xMax, res.yMax
                )
                println(info)
            }
            println("------------------------------------------")
        }

        // Sau này bạn có thể thêm các bước xử lý khác ở đây (Classification, Filter...)

        return results
    }

    fun release() {
        imageDetection.close()
    }
}