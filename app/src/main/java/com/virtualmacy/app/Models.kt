package com.virtualmacy.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class MacVersion(
    val id: String,
    val name: String,
    val number: String,
    val board: String,
    val note: String = ""
)

/**
 * macOS presets, newest first. board = Apple recovery board ID passed to macrecovery.
 * Add or fix entries here; the app has no other hardcoded version list.
 */
object Presets {
    val versions = listOf(
        MacVersion("tahoe", "macOS Tahoe", "26", "Mac-827FAC58A8FDFA22", "Newest. Apple serves its current 'latest' image. Experimental."),
        MacVersion("sequoia", "macOS Sequoia", "15", "Mac-827FAC58A8FDFA22", "Experimental. Board serves Apple's current 'latest'."),
        MacVersion("sonoma", "macOS Sonoma", "14", "Mac-827FAC58A8FDFA22", "Board serves Apple's current 'latest'."),
        MacVersion("ventura", "macOS Ventura", "13", "Mac-4B682C642B45593E"),
        MacVersion("monterey", "macOS Monterey", "12", "Mac-FFE5EF870D7BA81A", "Good balance of compatibility."),
        MacVersion("bigsur", "macOS Big Sur", "11", "Mac-2BD1B31983FE1663"),
        MacVersion("catalina", "macOS Catalina", "10.15", "Mac-00BE6ED71E35EB86"),
        MacVersion("mojave", "macOS Mojave", "10.14", "Mac-7BA5B2D9E42DDD94"),
        MacVersion("highsierra", "macOS High Sierra", "10.13", "Mac-BE088AF8C5EB4FA2"),
    )

    fun byId(id: String): MacVersion = versions.firstOrNull { it.id == id } ?: versions.first()
}

val CPU_MODELS = listOf("Haswell-noTSX", "Penryn", "Skylake-Client-noTSX-IBRS")

data class VmConfig(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String = "My Mac",
    val versionId: String = "monterey",
    val cores: Int = 4,
    val ramMb: Int = 4096,
    val diskGb: Int = 64,
    val vncPort: Int = 5901,
    val cpu: String = "Haswell-noTSX",
) {
    val version: MacVersion get() = Presets.byId(versionId)

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("versionId", versionId)
        .put("cores", cores).put("ramMb", ramMb).put("diskGb", diskGb)
        .put("vncPort", vncPort).put("cpu", cpu)

    companion object {
        fun fromJson(o: JSONObject) = VmConfig(
            id = o.getString("id"),
            name = o.optString("name", "My Mac"),
            versionId = o.optString("versionId", "monterey"),
            cores = o.optInt("cores", 4),
            ramMb = o.optInt("ramMb", 4096),
            diskGb = o.optInt("diskGb", 64),
            vncPort = o.optInt("vncPort", 5901),
            cpu = o.optString("cpu", "Haswell-noTSX"),
        )
    }
}

object Store {
    private fun file(ctx: Context) = File(ctx.filesDir, "vms.json")

    fun load(ctx: Context): List<VmConfig> = runCatching {
        val f = file(ctx)
        if (!f.exists()) return emptyList()
        val arr = JSONArray(f.readText())
        (0 until arr.length()).map { VmConfig.fromJson(arr.getJSONObject(it)) }
    }.getOrElse { AppLog.log("Failed to load VM list: ${it.message}"); emptyList() }

    fun save(ctx: Context, vms: List<VmConfig>) {
        runCatching {
            val arr = JSONArray(); vms.forEach { arr.put(it.toJson()) }
            file(ctx).writeText(arr.toString(2))
        }.onFailure { AppLog.log("Failed to save VM list: ${it.message}") }
    }
}
