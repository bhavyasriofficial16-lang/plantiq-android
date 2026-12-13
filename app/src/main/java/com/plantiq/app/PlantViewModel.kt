package com.plantiq.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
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

class PlantViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("plantiq", 0)
    private val speaker = Speaker(app)

    val serverUrl = MutableStateFlow(prefs.getString("url", "http://10.0.2.2:8000")!!)
    val plantName = MutableStateFlow(prefs.getString("name", "Ferny")!!)
    val species = MutableStateFlow(prefs.getString("species", "Boston Fern")!!)
    val voiceOn = MutableStateFlow(prefs.getBoolean("voice", true))
    val cooldownSec = MutableStateFlow(prefs.getInt("cooldown", 60))
    val ui = MutableStateFlow(UiState())

    private var wasNear = false
    private var lastGreetAt = 0L
    private var lastSeq = -1L

    init {
        viewModelScope.launch {
            while (true) { poll(); delay(2000) }
        }
    }

    fun setUrl(v: String) { serverUrl.value = v; prefs.edit().putString("url", v).apply() }
    fun setName(v: String) { plantName.value = v; prefs.edit().putString("name", v).apply() }
    fun setSpecies(v: String) { species.value = v; prefs.edit().putString("species", v).apply() }
    fun setVoice(v: Boolean) { voiceOn.value = v; prefs.edit().putBoolean("voice", v).apply() }
    fun setCooldown(v: Int) { cooldownSec.value = v; prefs.edit().putInt("cooldown", v).apply() }

    /** Button on the dashboard: speaks regardless of presence/cooldown. */
    fun speakNow() {
        val s = ui.value
        val text = PlantLogic.greeting(plantName.value, PlantLogic.assess(s.reading, s.online))
        speaker.speak(text)
        ui.value = s.copy(lastSpoken = text)
    }

    private suspend fun poll() {
        try {
            val (r, age) = withContext(Dispatchers.IO) { fetch() } ?: run {
                ui.value = ui.value.copy(online = false, error = "No data from the server yet")
                return
            }
            val online = age < 20
            var history = ui.value.history
            if (r.seq != lastSeq) {
                history = (history + r).takeLast(60)
                lastSeq = r.seq
            }
            ui.value = ui.value.copy(reading = r, online = online, ageSeconds = age, history = history, error = null)

            // Greet when someone walks up (rising edge) and the cooldown has passed
            val near = online && r.personDetected
            val now = System.currentTimeMillis()
            if (near && !wasNear && voiceOn.value && now - lastGreetAt >= cooldownSec.value * 1000L) {
                lastGreetAt = now
                val text = PlantLogic.greeting(plantName.value, PlantLogic.assess(r, true))
                speaker.speak(text)
                ui.value = ui.value.copy(lastSpoken = text)
            }
            wasNear = near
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

    override fun onCleared() { speaker.shutdown() }
}
