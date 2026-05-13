package com.mdsa.mobile.traffic

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

object SignDictionary {
    private val dictionary = mutableMapOf<String, SignConfig>()

    fun init(context: Context) {
        try {
            val jsonString = context.assets.open("traffic_signs.json").bufferedReader().use { it.readText() }
            val listType = object : TypeToken<List<SignConfig>>() {}.type
            val signs: List<SignConfig> = Gson().fromJson(jsonString, listType)
            signs.forEach { dictionary[it.id] = it }
            println("[SignDictionary] Nạp thành công ${dictionary.size} biển báo.")
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun getConfig(id: String): SignConfig? = dictionary[id]
}