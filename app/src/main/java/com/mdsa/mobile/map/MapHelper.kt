package com.mdsa.mobile.map

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

// Hàm hỗ trợ chép file từ Assets ra bộ nhớ trong
suspend fun setupOfflineMap(context: Context, mbtilesName: String, styleJsonName: String): String {
    return withContext(Dispatchers.IO) {
        val mbtilesFile = File(context.filesDir, mbtilesName)
        if (!mbtilesFile.exists()) {
            context.assets.open(mbtilesName).use { input ->
                FileOutputStream(mbtilesFile).use { output ->
                    input.copyTo(output)
                }
            }
        }

        val styleFile = File(context.filesDir, styleJsonName)
        if (!styleFile.exists()) {
            context.assets.open(styleJsonName).use { input ->
                FileOutputStream(styleFile).use { output ->
                    input.copyTo(output)
                }
            }
        }

        val styleContent = styleFile.readText()
        val absoluteMbtilesPath = mbtilesFile.absolutePath
        val updatedStyleContent = styleContent.replace("mbtiles://{LOCAL_PATH}", "mbtiles://$absoluteMbtilesPath")

        val updatedStyleFile = File(context.filesDir, "updated_$styleJsonName")
        updatedStyleFile.writeText(updatedStyleContent)

        updatedStyleContent
    }
}