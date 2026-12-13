package com.plantiq.app

import androidx.compose.ui.graphics.Color
import java.util.Calendar

data class SensorReading(
    val seq: Long,
    val soilMoisture: Int,
    val soilRaw: Int,
    val temperature: Double,
    val humidity: Double,
    val distance: Double,
    val personDetected: Boolean,
    val at: Long = System.currentTimeMillis()
)

enum class PlantStatus(val label: String, val emoji: String, val color: Color) {
    HEALTHY("Healthy", "🟢", Color(0xFF2EBD59)),
    NEEDS_WATER("Needs Water", "💧", Color(0xFF2F80ED)),
    VERY_DRY("Very Dry", "🚨", Color(0xFFE53935)),
    TOO_WET("Too Wet", "🌊", Color(0xFF00A99D)),
    HIGH_TEMP("High Temp", "🌡️", Color(0xFFF2994A)),
    LOW_TEMP("Low Temp", "❄️", Color(0xFF5C6BC0)),
    LOW_HUMIDITY("Low Humidity", "💨", Color(0xFFE0A800)),
    SENSOR_ERROR("Sensor Check", "⚠️", Color(0xFF8E44AD)),
    OFFLINE("Device Offline", "🔴", Color(0xFF8E44AD))
}

data class PlantAssessment(val status: PlantStatus, val recommendation: String, val feeling: String)

object PlantLogic {
    fun assess(r: SensorReading?, online: Boolean): PlantAssessment {
        if (!online || r == null) return PlantAssessment(
            PlantStatus.OFFLINE,
            "Can't reach the plant. Check the ESP32 power and Wi-Fi.",
            "I can't feel my sensors right now."
        )
        if (r.temperature == 0.0 && r.humidity == 0.0) return PlantAssessment(
            PlantStatus.SENSOR_ERROR,
            "Temperature sensor isn't responding. Check the DHT22 wiring.",
            "My temperature sensor seems stuck, so I can't tell how warm it is."
        )
        return when {
            r.soilMoisture < 20 -> PlantAssessment(PlantStatus.VERY_DRY,
                "Very dry! Water me right away.",
                "I'm really thirsty! My soil is almost completely dry. Please give me some water right now.")
            r.soilMoisture < 41 -> PlantAssessment(PlantStatus.NEEDS_WATER,
                "Soil is getting dry. Time to water.",
                "My soil is getting a little dry. I would love some water soon.")
            r.soilMoisture > 75 -> PlantAssessment(PlantStatus.TOO_WET,
                "Soil is too wet. Skip watering for now.",
                "My soil feels soggy. Please hold off on watering for a few days.")
            r.temperature > 28 -> PlantAssessment(PlantStatus.HIGH_TEMP,
                "It's hot. Move me away from harsh sun.",
                "It's quite warm around me. A cooler, shaded spot would help.")
            r.temperature < 18 -> PlantAssessment(PlantStatus.LOW_TEMP,
                "It's cold. Move me somewhere warmer.",
                "I'm feeling chilly. Could you move me somewhere warmer?")
            r.humidity < 50 -> PlantAssessment(PlantStatus.LOW_HUMIDITY,
                "Air is dry. Mist me or add a humidifier.",
                "The air feels dry. A little misting would make me happy.")
            else -> PlantAssessment(PlantStatus.HEALTHY,
                "Your plant is healthy.",
                "I'm feeling great. My soil, temperature and air are all just right.")
        }
    }

    fun greeting(name: String, a: PlantAssessment): String {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val hi = when { h < 12 -> "Good morning"; h < 17 -> "Good afternoon"; else -> "Good evening" }
        return "$hi! I'm $name. ${a.feeling}"
    }
}
