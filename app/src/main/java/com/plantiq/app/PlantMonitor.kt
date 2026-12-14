package com.plantiq.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class UiState(
    val reading: SensorReading? = null,
    val online: Boolean = false,
    val ageSeconds: Int = 0,
    val history: List<SensorReading> = emptyList(),
    val error: String? = null,
    val lastSpoken: String = ""
)

/** Lives as long as the app process: polls the backend, speaks and notifies, even with the screen off. */
object PlantMonitor {
    const val CH_WATCH = "plantiq_watch"
    const val CH_NEAR = "plantiq_near"
    private const val DEFAULT_URL = "http://192.168.29.83:8000"

    private lateinit var appCtx: Context
    private lateinit var prefs: SharedPreferences
    private var speaker: Speaker? = null
    private var started = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val serverUrl = MutableStateFlow(DEFAULT_URL)
    val plantName = MutableStateFlow("Ferny")
    val species = MutableStateFlow("Boston Fern")
    val voiceOn = MutableStateFlow(true)
    val notifyOn = MutableStateFlow(true)
    val cooldownSec = MutableStateFlow(30)
    val ui = MutableStateFlow(UiState())

    private var lastGreetAt = 0L
    private var lastSeq = -1L

    fun init(ctx: Context) {
        if (::appCtx.isInitialized) return
        appCtx = ctx.applicationContext
        prefs = appCtx.getSharedPreferences("plantiq", 0)
        serverUrl.value = prefs.getString("url", DEFAULT_URL)!!
        plantName.value = prefs.getString("name", "Ferny")!!
        species.value = prefs.getString("species", "Boston Fern")!!
        voiceOn.value = prefs.getBoolean("voice", true)
        notifyOn.value = prefs.getBoolean("notify", true)
        cooldownSec.value = prefs.getInt("cooldown", 30)
        speaker = Speaker(appCtx)
        createChannels()
    }

    fun start() {
        if (started) return
        started = true
        scope.launch { while (true) { poll(); delay(2000) } }
    }

    fun setUrl(v: String) { serverUrl.value = v; prefs.edit().putString("url", v).apply() }
    fun setName(v: String) { plantName.value = v; prefs.edit().putString("name", v).apply() }
    fun setSpecies(v: String) { species.value = v; prefs.edit().putString("species", v).apply() }
    fun setVoice(v: Boolean) { voiceOn.value = v; prefs.edit().putBoolean("voice", v).apply() }
    fun setNotify(v: Boolean) { notifyOn.value = v; prefs.edit().putBoolean("notify", v).apply() }
    fun setCooldown(v: Int) { cooldownSec.value = v; prefs.edit().putInt("cooldown", v).apply() }

    /** Dashboard button: speaks regardless of presence/cooldown. */
    fun speakNow() {
        val s = ui.value
        val text = PlantLogic.greeting(plantName.value, PlantLogic.assess(s.reading, s.online))
        speaker?.speak(text)
        ui.value = s.copy(lastSpoken = text)
    }

    private suspend fun poll() {
        try {
            val result = withContext(Dispatchers.IO) { fetch() }
            if (result == null) {
                ui.value = ui.value.copy(online = false, error = "No data from the server yet")
                return
            }
            val (r, age) = result
            val online = age < 20
            var history = ui.value.history
            if (r.seq != lastSeq) {
                history = (history + r).takeLast(60)
                lastSeq = r.seq
            }
            ui.value = ui.value.copy(reading = r, online = online, ageSeconds = age, history = history, error = null)

            // Someone is near: speak + notify (at most once per cooldown)
            val near = online && r.personDetected
            val now = System.currentTimeMillis()
            if (near && now - lastGreetAt >= cooldownSec.value * 1000L) {
                lastGreetAt = now
                val text = PlantLogic.greeting(plantName.value, PlantLogic.assess(r, true))
                if (voiceOn.value) speaker?.speak(text)
                if (notifyOn.value) notifyNearby(text)
                ui.value = ui.value.copy(lastSpoken = text)
            }
        } catch (e: Exception) {
            ui.value = ui.value.copy(online = false, error = "Can't reach server: ${e.message}")
        }
    }

    private fun fetch(): Pair<SensorReading, Int>? {
        val base = serverUrl.value.trim().trimEnd('/')
        val conn = URL("$base/api/latest").openConnection() as HttpURLConnection
        conn.connectTimeout = 2500
        conn.readTimeout = 2500
        try {
            val j = JSONObject(conn.inputStream.bufferedReader().readText())
            if (!j.optBoolean("hasData", false)) return null
            val r = SensorReading(
                seq = j.getLong("seq"),
                soilMoisture = j.getInt("soilMoisture"),
                soilRaw = j.optInt("soilRaw", 0),
                temperature = j.getDouble("temperature"),
                humidity = j.getDouble("humidity"),
                distance = j.optDouble("distance", 0.0),
                personDetected = j.optBoolean("personDetected", false)
            )
            return r to j.optInt("ageSeconds", 0)
        } finally { conn.disconnect() }
    }

    // ---------------- notifications ----------------

    private fun createChannels() {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = appCtx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_WATCH, "PlantIQ monitoring", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_NEAR, "Someone nearby", NotificationManager.IMPORTANCE_HIGH))
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        appCtx, 0,
        Intent(appCtx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    /** The small always-on notification that keeps the monitor alive in the background. */
    fun watchNotification(): Notification =
        NotificationCompat.Builder(appCtx, CH_WATCH)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("PlantIQ is watching ${plantName.value}")
            .setContentText("Will speak and notify when someone comes near")
            .setOngoing(true)
            .setContentIntent(openAppIntent())
            .build()

    @SuppressLint("MissingPermission")
    private fun notifyNearby(text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(appCtx, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return
        val n = NotificationCompat.Builder(appCtx, CH_NEAR)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("👋 Someone is near ${plantName.value}")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
        NotificationManagerCompat.from(appCtx).notify(2, n)
    }
}
