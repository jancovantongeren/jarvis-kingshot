package nl.jarvis.kingshot

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.WindowManager
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.json.JSONArray
import org.json.JSONObject

internal object LiveScans {
    private const val PREFS = "jarvis_live_v2"
    fun read(context: Context): JSONArray = try {
        JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("scans", "[]") ?: "[]")
    } catch (_: Exception) { JSONArray() }
    fun add(context: Context, text: String) {
        val clean = text.trim().take(12000)
        if (clean.length < 5) return
        val old = read(context)
        if ((0 until old.length()).any { old.optJSONObject(it)?.optString("text") == clean }) return
        val next = JSONArray()
        for (i in maxOf(0, old.length() - 19) until old.length()) next.put(old.get(i))
        next.put(JSONObject().put("text", clean).put("captured_at_ms", System.currentTimeMillis()))
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("scans", next.toString()).apply()
    }
    fun clear(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove("scans").apply()
}

class CaptureService : Service() {
    companion object {
        const val ACTION_START = "nl.jarvis.kingshot.START_CAPTURE"
        const val ACTION_STOP = "nl.jarvis.kingshot.STOP_CAPTURE"
        const val EXTRA_RESULT = "capture_result"
        const val EXTRA_DATA = "capture_data"
        private const val CHANNEL = "live_scanner"
        private const val ID = 21
        @Volatile var running = false
            private set
        @Volatile var message = "Live scan is uit."
            private set
    }
    private val handler = Handler(Looper.getMainLooper())
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var width = 0
    private var height = 0
    private var density = 0
    private var busy = false
    private var lastScan = 0L
    private var visible = true
    private var stopped = false
    private val callback = object : MediaProjection.Callback() {
        override fun onStop() { finish("Schermdeling gestopt.") }
        override fun onCapturedContentResize(width: Int, height: Int) {
            if (running && width > 0 && height > 0 && (width != this@CaptureService.width || height != this@CaptureService.height)) {
                try {
                    val old = reader
                    val next = makeReader(width, height)
                    reader = next
                    display?.resize(width, height, density)
                    display?.setSurface(next.surface)
                    old?.close()
                    this@CaptureService.width = width
                    this@CaptureService.height = height
                } catch (_: Exception) { finish("Schermformaat wijzigen mislukt.") }
            }
        }
        override fun onCapturedContentVisibilityChanged(isVisible: Boolean) { visible = isVisible }
    }
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { finish("Live scan handmatig gestopt."); return START_NOT_STICKY }
        if (running || stopped) return START_NOT_STICKY
        if (intent?.action != ACTION_START) { stopSelf(); return START_NOT_STICKY }
        val result = intent.getIntExtra(EXTRA_RESULT, Activity.RESULT_CANCELED)
        @Suppress("DEPRECATION")
        val data = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(EXTRA_DATA, Intent::class.java) else intent.getParcelableExtra<Intent>(EXTRA_DATA)
        if (data == null || result != Activity.RESULT_OK) { finish("Geen toestemming voor schermdeling."); return START_NOT_STICKY }
        try {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "JARVIS live scan", NotificationManager.IMPORTANCE_LOW))
            val stop = PendingIntent.getService(this, 1, Intent(this, CaptureService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val open = PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val notification = Notification.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentTitle("JARVIS live scan actief").setContentText("Lokale tekstherkenning · tik Stop om te stoppen")
                .setOngoing(true).setContentIntent(open).addAction(Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stop).build()).build()
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION) else startForeground(ID, notification)
            val manager = getSystemService(MediaProjectionManager::class.java)
            projection = manager.getMediaProjection(result, data) ?: error("Geen schermsessie")
            projection!!.registerCallback(callback, handler)
            density = resources.displayMetrics.densityDpi
            val wm = getSystemService(WindowManager::class.java)
            if (Build.VERSION.SDK_INT >= 30) { val bounds = wm.maximumWindowMetrics.bounds; width = bounds.width(); height = bounds.height() }
            else { @Suppress("DEPRECATION") val dm = resources.displayMetrics; width = dm.widthPixels; height = dm.heightPixels }
            reader = makeReader(width, height)
            running = true
            message = "Live scan actief. Open Kingshot."
            display = projection!!.createVirtualDisplay("JARVIS Live", width, height, density, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader!!.surface, null, handler)
            handler.postDelayed({ finish("Live scan na 10 minuten gestopt.") }, 10 * 60 * 1000L)
        } catch (e: Exception) { finish("Start mislukt: ${e.message}") }
        return START_NOT_STICKY
    }
    private fun makeReader(w: Int, h: Int): ImageReader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3).apply {
        setOnImageAvailableListener({ source ->
            val image = try { source.acquireLatestImage() } catch (_: Exception) { null } ?: return@setOnImageAvailableListener
            var bitmap: Bitmap? = null
            try {
                val now = SystemClock.elapsedRealtime()
                if (!running || !visible || busy || now - lastScan < 5000) return@setOnImageAvailableListener
                val plane = image.planes[0]
                val paddedWidth = plane.rowStride / plane.pixelStride
                val padded = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
                try {
                    plane.buffer.rewind()
                    padded.copyPixelsFromBuffer(plane.buffer)
                    bitmap = Bitmap.createBitmap(padded, 0, 0, image.width, image.height)
                } finally { if (bitmap !== padded) padded.recycle() }
                lastScan = now
            } catch (e: Exception) { message = "Scherm lezen mislukt: ${e.message}" }
            finally { image.close() }
            val frame = bitmap ?: return@setOnImageAvailableListener
            busy = true
            try {
                recognizer.process(InputImage.fromBitmap(frame, 0))
                    .addOnSuccessListener { if (running && visible) { LiveScans.add(this@CaptureService, it.text); message = "Live scan actief: ${LiveScans.read(this@CaptureService).length()} conceptscans." } }
                    .addOnFailureListener { if (running) message = "Tekstherkenning mislukt: ${it.message}" }
                    .addOnCompleteListener { frame.recycle(); busy = false }
            } catch (e: Exception) { frame.recycle(); busy = false; message = "Scan mislukt: ${e.message}" }
        }, handler)
    }
    private fun finish(reason: String) {
        if (stopped) return
        stopped = true
        running = false
        message = reason
        handler.removeCallbacksAndMessages(null)
        display?.release(); display = null
        reader?.close(); reader = null
        projection?.unregisterCallback(callback)
        projection?.stop(); projection = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
    override fun onDestroy() { finish("Live scan gestopt."); recognizer.close(); super.onDestroy() }
}
