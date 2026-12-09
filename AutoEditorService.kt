package com.autoeditor.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.os.PowerManager
import android.system.Os
import android.util.Log
import androidx.core.app.NotificationCompat
import java.io.File
import java.io.FileOutputStream

class AutoEditorService : Service() {

    companion object {
        const val TAG = "AutoEditorService"
        const val CHANNEL_ID = "autoeditor_service_channel"
        const val NOTIF_ID = 1001
        const val PORT = 4000
        const val ACTION_STOP = "com.autoeditor.app.STOP"

        @Volatile
        var isRunning = false

        init {
            System.loadLibrary("native-lib")
            System.loadLibrary("node")
        }
    }

    private external fun startNodeWithArguments(arguments: Array<String>): Int
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        startForeground(NOTIF_ID, buildNotification("AutoEditor is running"))

        if (!isRunning) {
            isRunning = true
            acquireWakeLock()
            Thread {
                try {
                    val workDir = File(filesDir, "autoeditor")
                    extractAssetsIfNeeded(workDir)
                    startNodeServer(workDir)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to start AutoEditor server", e)
                    isRunning = false
                }
            }.start()
        }
        return START_STICKY
    }

    private fun extractAssetsIfNeeded(targetDir: File) {
        val marker = File(targetDir, ".extracted_v2")
        if (marker.exists()) return
        if (targetDir.exists()) targetDir.deleteRecursively()
        targetDir.mkdirs()
        copyAssetFolder("autoeditor", targetDir)
        marker.writeText("ok")
    }

    private fun copyAssetFolder(assetPath: String, outDir: File) {
        val list = assets.list(assetPath) ?: return
        if (list.isEmpty()) {
            assets.open(assetPath).use { input ->
                FileOutputStream(outDir).use { output ->
                    input.copyTo(output)
                }
            }
        } else {
            outDir.mkdirs()
            for (item in list) {
                copyAssetFolder("$assetPath/$item", File(outDir, item))
            }
        }
    }

    private fun startNodeServer(workDir: File) {
        val nativeDir = File(applicationInfo.nativeLibraryDir)
        val ffmpegBin = File(nativeDir, "libffmpeg.so")

        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val outputDir = File(downloadsDir, "AutoEditor").apply { mkdirs() }

        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)
        val renderThreads = if (cores > 2) (cores + 1) / 2 else 1

        Os.setenv("PORT", PORT.toString(), true)
        Os.setenv("OPEN_BROWSER", "0", true)
        Os.setenv("FRONTEND_DIR", File(workDir, "out").absolutePath, true)
        Os.setenv("CAPTION_FONT_PATH", File(workDir, "caption.ttf").absolutePath, true)
        Os.setenv("FFMPEG_PATH", ffmpegBin.absolutePath, true)
        Os.setenv("OUTPUT_DIR", outputDir.absolutePath, true)
        Os.setenv("RENDER_THREADS", renderThreads.toString(), true)
        Os.setenv("RENDER_NICE", "18", true)
        Os.setenv("RENDER_ZOOM_SS", "2", true)

        val bundlePath = File(workDir, "bundle.cjs").absolutePath
        startNodeWithArguments(arrayOf("node", bundlePath))
        isRunning = false
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AutoEditor::RenderLock").apply {
            acquire(60 * 60 * 1000L)
        }
    }

    override fun onDestroy() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "AutoEditor Render Service",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this, 1, Intent(this, AutoEditorService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("AutoEditor 4K")
            .setContentText(text)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .setOngoing(true)
            .build()
    }
}
