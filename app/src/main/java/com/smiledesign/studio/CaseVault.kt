package com.smiledesign.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONObject
import java.io.File

data class SavedSmileCase(
    val id: String,
    val patientName: String,
    val createdAt: Long,
    val folder: File
)

object CaseVault {
    private fun root(context: Context) = File(context.filesDir, "smile_cases").apply { mkdirs() }

    fun save(context: Context, patientName: String, original: Bitmap, design: Bitmap, settings: JSONObject): SavedSmileCase {
        val id = "case_${System.currentTimeMillis()}"
        val folder = File(root(context), id)
        check(folder.mkdirs()) { "ساخت پوشه پرونده ناموفق بود" }
        try {
            File(folder, "original.jpg").outputStream().use {
                check(original.compress(Bitmap.CompressFormat.JPEG, 94, it)) { "ذخیره عکس اصلی ناموفق بود" }
            }
            File(folder, "design.png").outputStream().use {
                check(design.compress(Bitmap.CompressFormat.PNG, 100, it)) { "ذخیره طرح ناموفق بود" }
            }
            val metadata = JSONObject().apply {
                put("id", id)
                put("patientName", patientName)
                put("createdAt", System.currentTimeMillis())
                put("settings", settings)
            }
            File(folder, "case.json").writeText(metadata.toString(), Charsets.UTF_8)
            return SavedSmileCase(id, patientName, metadata.getLong("createdAt"), folder)
        } catch (e: Exception) {
            folder.deleteRecursively()
            throw e
        }
    }

    fun list(context: Context): List<SavedSmileCase> =
        root(context).listFiles()?.filter { File(it, "case.json").exists() }?.mapNotNull { folder ->
            runCatching {
                val json = JSONObject(File(folder, "case.json").readText(Charsets.UTF_8))
                SavedSmileCase(json.getString("id"), json.optString("patientName"), json.optLong("createdAt"), folder)
            }.getOrNull()
        }?.sortedByDescending { it.createdAt } ?: emptyList()

    fun loadPhoto(case: SavedSmileCase): Bitmap? = BitmapFactory.decodeFile(File(case.folder, "original.jpg").absolutePath)
    fun loadSettings(case: SavedSmileCase): JSONObject = JSONObject(File(case.folder, "case.json").readText(Charsets.UTF_8)).optJSONObject("settings") ?: JSONObject()
    fun delete(case: SavedSmileCase): Boolean = case.folder.deleteRecursively()
}
