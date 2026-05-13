package com.mdsa.mobile.ai.modules.detection

data class DetectionResult(
    val classId: Int,
    val confidence: Float,
    val xMin: Float,
    val yMin: Float,
    val xMax: Float,
    val yMax: Float,
    val label: String = ""
)