package com.plantiq.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Green = Color(0xFF2EBD59)
private val Bg = Color(0xFFF4F6F4)
private val Gray = Color(0xFF8A8F8A)

@Composable
fun PlantApp(vm: PlantViewModel) {
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Dashboard" to "🌿", "History" to "📊", "Device" to "📟", "Settings" to "⚙️")
    Scaffold(
        containerColor = Bg,
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                tabs.forEachIndexed { i, (label, emoji) ->
                    NavigationBarItem(
                        selected = tab == i, onClick = { tab = i },
                        icon = { Text(emoji, fontSize = 20.sp) },
                        label = { Text(label, fontSize = 11.sp) }
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> Dashboard(vm)
                1 -> History(vm)
                2 -> Device(vm)
                else -> SettingsScreen(vm)
            }
        }
    }
}

@Composable
private fun Card2(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(2.dp)
    ) { Column(Modifier.padding(16.dp), content = content) }
}

@Composable
private fun Dashboard(vm: PlantViewModel) {
    val ui by vm.ui.collectAsState()
    val name by vm.plantName.collectAsState()
    val species by vm.species.collectAsState()
    val a = PlantLogic.assess(ui.reading, ui.online)
    val r = ui.reading

    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("🌱 PlantIQ", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text("Your plant. Smarter.", color = Gray, fontSize = 13.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(if (ui.online) Green else Color.Red, CircleShape))
                Spacer(Modifier.width(6.dp))
                Text(if (ui.online) "ESP32 Online" else "ESP32 Offline", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        Card2(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(name, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text(species, color = Gray, fontSize = 12.sp)
                }
                Box(Modifier.background(a.status.color.copy(alpha = 0.15f), RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Text("${a.status.label} ${a.status.emoji}", color = a.status.color, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🍃", fontSize = 34.sp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Recommendation", color = Gray, fontSize = 11.sp)
                    Text(a.recommendation, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                }
            }
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = { vm.speakNow() },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Green.copy(alpha = 0.15f), contentColor = Green),
                shape = RoundedCornerShape(12.dp)
            ) { Text("🔊 Make Phone Speak Greeting", fontWeight = FontWeight.SemiBold) }
            if (ui.lastSpoken.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("“${ui.lastSpoken}”", color = Gray, fontSize = 12.sp)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            SensorCard("💧", "Soil Moisture", r?.let { "${it.soilMoisture}%" } ?: "--",
                (r?.soilMoisture ?: 0) / 100f, Color(0xFF2F80ED), "41–75% HEALTHY", Modifier.weight(1f))
            SensorCard("🌡️", "Temperature", r?.let { "%.1f°C".format(it.temperature) } ?: "--",
                ((r?.temperature ?: 0.0).toFloat() / 40f).coerceIn(0f, 1f), Color(0xFFF2994A), "Ideal: 18–28°C", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            SensorCard("💨", "Humidity", r?.let { "${it.humidity.toInt()}%" } ?: "--",
                ((r?.humidity ?: 0.0).toFloat() / 100f).coerceIn(0f, 1f), Color(0xFF00B8D4), "Ideal: 50–80%", Modifier.weight(1f))
            SensorCard("🔊", "Presence Distance",
                r?.let { if (it.distance > 0) "${it.distance.toInt()} cm" else "-- cm" } ?: "--",
                (1f - ((r?.distance ?: 0.0).toFloat() / 300f)).coerceIn(0f, 1f), Color(0xFF9B51E0),
                if (r?.personDetected == true) "Someone is near 👋" else "Clear Area", Modifier.weight(1f))
        }

        Text(
            if (ui.error != null) ui.error!! else "Last updated: ${ui.ageSeconds} seconds ago",
            color = Gray, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}

@Composable
private fun SensorCard(icon: String, title: String, value: String, progress: Float, accent: Color, footer: String, modifier: Modifier) {
    Card2(modifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(icon, fontSize = 20.sp)
            Text(title, color = Gray, fontSize = 11.sp)
        }
        Spacer(Modifier.height(8.dp))
        Text(value, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(progress = progress, modifier = Modifier.fillMaxWidth().height(5.dp), color = accent, trackColor = accent.copy(alpha = 0.15f))
        Spacer(Modifier.height(6.dp))
        Text(footer, color = Gray, fontSize = 10.sp)
    }
}

@Composable
private fun History(vm: PlantViewModel) {
    val ui by vm.ui.collectAsState()
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    Column(Modifier.padding(16.dp)) {
        Text("History", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        if (ui.history.isEmpty()) Text("No readings yet.", color = Gray)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ui.history.reversed()) { r ->
                Card2(Modifier.fillMaxWidth()) {
                    Text(fmt.format(Date(r.at)), color = Gray, fontSize = 11.sp)
                    val t = String.format(Locale.US, "%.1f", r.temperature)
                    Text("💧 ${r.soilMoisture}%   🌡️ ${t}°C   💨 ${r.humidity.toInt()}%   📏 ${r.distance.toInt()} cm", fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
private fun Device(vm: PlantViewModel) {
    val ui by vm.ui.collectAsState()
    val url by vm.serverUrl.collectAsState()
    val r = ui.reading
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Device", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Card2(Modifier.fillMaxWidth()) {
            Row2("Device ID", "plantiq-01")
            Row2("Status", if (ui.online) "Online 🟢" else "Offline 🔴")
            Row2("Server", url)
            Row2("Soil raw ADC", r?.soilRaw?.toString() ?: "--")
            Row2("Last reading", "${ui.ageSeconds}s ago")
            Row2("Sensors", "Soil · DHT22 · Ultrasonic")
        }
    }
}

@Composable
private fun Row2(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(k, color = Gray); Text(v, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SettingsScreen(vm: PlantViewModel) {
    val url by vm.serverUrl.collectAsState()
    val name by vm.plantName.collectAsState()
    val species by vm.species.collectAsState()
    val voice by vm.voiceOn.collectAsState()
    val cooldown by vm.cooldownSec.collectAsState()
    val notify by vm.notifyOn.collectAsState()
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Settings", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Card2(Modifier.fillMaxWidth()) {
            OutlinedTextField(url, { vm.setUrl(it) }, label = { Text("Backend URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text("Emulator: http://10.0.2.2:8000  ·  Real phone: http://<Mac-IP>:8000", color = Gray, fontSize = 11.sp)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(name, { vm.setName(it) }, label = { Text("Plant name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(species, { vm.setSpecies(it) }, label = { Text("Species") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        Card2(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Speak when someone comes near", fontWeight = FontWeight.Medium)
                Switch(checked = voice, onCheckedChange = { vm.setVoice(it) })
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Notify when someone is near", fontWeight = FontWeight.Medium)
                Switch(checked = notify, onCheckedChange = { vm.setNotify(it) })
            }
            Spacer(Modifier.height(8.dp))
            Text("Wait at least $cooldown s between greetings", color = Gray, fontSize = 12.sp)
            Slider(value = cooldown.toFloat(), onValueChange = { vm.setCooldown(it.toInt()) }, valueRange = 10f..300f)
        }
    }
}
