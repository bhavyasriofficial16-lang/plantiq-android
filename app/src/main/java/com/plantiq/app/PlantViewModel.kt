package com.plantiq.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel

/** Thin wrapper: all the real work lives in PlantMonitor so it keeps running in the background. */
class PlantViewModel(app: Application) : AndroidViewModel(app) {
    init {
        PlantMonitor.init(app)
        PlantMonitor.start()
    }

    val serverUrl = PlantMonitor.serverUrl
    val plantName = PlantMonitor.plantName
    val species = PlantMonitor.species
    val voiceOn = PlantMonitor.voiceOn
    val notifyOn = PlantMonitor.notifyOn
    val cooldownSec = PlantMonitor.cooldownSec
    val ui = PlantMonitor.ui

    fun setUrl(v: String) = PlantMonitor.setUrl(v)
    fun setName(v: String) = PlantMonitor.setName(v)
    fun setSpecies(v: String) = PlantMonitor.setSpecies(v)
    fun setVoice(v: Boolean) = PlantMonitor.setVoice(v)
    fun setNotify(v: Boolean) = PlantMonitor.setNotify(v)
    fun setCooldown(v: Int) = PlantMonitor.setCooldown(v)
    fun speakNow() = PlantMonitor.speakNow()
}
