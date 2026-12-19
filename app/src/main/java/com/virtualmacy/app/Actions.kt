package com.virtualmacy.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.compose.runtime.mutableStateListOf
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** In-app event log (also mirrored to /sdcard/VirtualMacy/app.log when storage allows). */
object AppLog {
    val lines = mutableStateListOf<String>()
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    fun log(msg: String) {
        val line = "[${fmt.format(Date())}] $msg"
        lines.add(line)
        if (lines.size > 2000) lines.removeRange(0, 500)
        runCatching {
            val f = File(Actions.root(), "app.log")
            f.parentFile?.mkdirs()
            f.appendText(line + "\n")
        }
    }
}

object Actions {
    private const val TERMUX_BASH = "/data/data/com.termux/files/usr/bin/bash"
    private const val TERMUX_HOME = "/data/data/com.termux/files/home"

    fun root() = File(Environment.getExternalStorageDirectory(), "VirtualMacy")
    fun vmDir(c: VmConfig) = File(root(), c.id)

    fun hasStorage(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()

    fun requestStorage(ctx: Context) {
        val i = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}"))
        else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
        ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun termuxInstalled(ctx: Context): Boolean = runCatching {
        ctx.packageManager.getPackageInfo("com.termux", 0); true
    }.getOrDefault(false)

    private fun asset(ctx: Context, name: String) =
        ctx.assets.open(name).bufferedReader().use { it.readText() }

    private fun runInTermux(ctx: Context, args: List<String>): Boolean {
        if (!termuxInstalled(ctx)) { AppLog.log("Termux is not installed."); return false }
        val i = Intent("com.termux.RUN_COMMAND").apply {
            setClassName("com.termux", "com.termux.app.RunCommandService")
            putExtra("com.termux.RUN_COMMAND_PATH", TERMUX_BASH)
            putExtra("com.termux.RUN_COMMAND_ARGUMENTS", args.toTypedArray())
            putExtra("com.termux.RUN_COMMAND_WORKDIR", TERMUX_HOME)
            putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
        }
        return try {
            ContextCompat.startForegroundService(ctx, i); true
        } catch (t: Throwable) {
            AppLog.log("Termux refused the command: ${t.message}. Set allow-external-apps=true in ~/.termux/termux.properties and restart Termux.")
            false
        }
    }

    fun prepare(ctx: Context, c: VmConfig) {
        if (!hasStorage()) { AppLog.log("Grant all-files access first."); return }
        runCatching {
            vmDir(c).mkdirs()
            val setup = File(root(), "setup.sh"); setup.writeText(asset(ctx, "setup.sh"))
        }.onFailure { AppLog.log("Could not write setup script: ${it.message}"); return }
        AppLog.log("Preparing '${c.name}' (${c.version.name}). Watch the Setup log tab.")
        runInTermux(ctx, listOf(File(root(), "setup.sh").path, c.id, c.version.board, c.diskGb.toString()))
    }

    fun start(ctx: Context, c: VmConfig) {
        if (!hasStorage()) { AppLog.log("Grant all-files access first."); return }
        val v = c.version
        val script = asset(ctx, "run.sh.tpl").replacePlaceholders(
            "ID" to c.id, "NAME" to c.name.replace("\"", ""), "VERSION" to v.name,
            "CORES" to c.cores.toString(), "RAM" to c.ramMb.toString(), "CPU" to c.cpu,
            "VNC_PORT" to c.vncPort.toString(), "VNC_DISPLAY" to (c.vncPort - 5900).toString(),
        )
        val f = File(vmDir(c), "run.sh")
        runCatching { f.parentFile?.mkdirs(); f.writeText(script) }
            .onFailure { AppLog.log("Could not write run script: ${it.message}"); return }
        AppLog.log("Starting '${c.name}' with ${c.cores} cores / ${c.ramMb} MB.")
        runInTermux(ctx, listOf(f.path))
    }

    fun stop(ctx: Context, c: VmConfig) {
        AppLog.log("Stopping '${c.name}'.")
        runInTermux(ctx, listOf("-c", "kill \$(cat \$HOME/virtualmacy/${c.id}/qemu.pid) 2>/dev/null && echo \"[stopped]\" >> /sdcard/VirtualMacy/${c.id}/qemu.log"))
    }

    fun openDisplay(ctx: Context, c: VmConfig) {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse("vnc://127.0.0.1:${c.vncPort}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { ctx.startActivity(i) } catch (t: Throwable) {
            AppLog.log("No VNC viewer installed. Install a VNC app (e.g. bVNC) and connect to 127.0.0.1:${c.vncPort}.")
        }
    }

    private fun String.replacePlaceholders(vararg p: Pair<String, String>) =
        p.fold(this) { acc, (k, v) -> acc.replace("{{$k}}", v) }
}

/** Polls a log file via the native reader and emits newly appended text. */
object LogTail {
    fun tail(path: String): Flow<String> = flow {
        var offset = 0L
        while (true) {
            val size = Native.size(path)
            if (size >= 0) {
                if (size < offset) offset = 0
                while (offset < size) {
                    val chunk = Native.read(path, offset, 64 * 1024)
                    if (chunk.isEmpty()) break
                    offset += chunk.size
                    emit(String(chunk, Charsets.UTF_8))
                }
            }
            delay(700)
        }
    }.flowOn(Dispatchers.IO)
}
