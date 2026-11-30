package com.jason.pulse

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun EqualizerPanel() {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = BottomSpace)) {
        Card {
            SettingRow(
                "Equalizer and effects",
                if (Effects.available) "Shape the sound of everything Pulse plays" else "This phone doesn't allow sound effects for this player",
                { Toggle(Effects.eqEnabled) { Effects.setEnabled(it) } },
            )
        }
        if (Effects.available && Effects.bandLevels.isNotEmpty()) {
            Column(Modifier.alpha(if (Effects.eqEnabled) 1f else 0.5f)) {
                if (Effects.presets.isNotEmpty()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip("Flat", Effects.presetIndex == -1 && Effects.bandLevels.all { it == 0 }) { Effects.flat() }
                        Effects.presets.forEachIndexed { i, name ->
                            Chip(name, Effects.presetIndex == i) { Effects.usePreset(i) }
                        }
                    }
                }
                Card {
                    Effects.bandLevels.forEachIndexed { i, level ->
                        val f = Effects.bandFreqs.getOrElse(i) { 0 }
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (f >= 1000) "%.1f kHz".format(f / 1000f) else "$f Hz",
                                color = colors.secondary, fontSize = 12.sp, modifier = Modifier.width(62.dp),
                            )
                            Box(Modifier.weight(1f)) {
                                PulseSlider(level.toFloat(), Effects.minLevel.toFloat(), Effects.maxLevel.toFloat(), { Effects.setBand(i, it.toInt()) })
                            }
                            Text("%+.1f".format(level / 100f), color = colors.text, fontSize = 12.sp, modifier = Modifier.width(44.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Card {
                    EffectSlider("Bass boost", Effects.bass) { Effects.changeBass(it) }
                    Divider()
                    EffectSlider("Loudness", Effects.loud) { Effects.changeLoud(it) }
                    Divider()
                    EffectSlider("Surround", Effects.surround) { Effects.changeSurround(it) }
                }
            }
            Text(
                "Effects are done by your phone's audio chip, so how strong they sound depends on the phone. They work with the speaker, wired earphones and Bluetooth.",
                color = colors.secondary, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
            )
        }
    }
}

@Composable
private fun EffectSlider(title: String, value: Int, onChange: (Int) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row {
            Text(title, color = colors.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Text("${value / 10}%", color = colors.secondary, fontSize = 14.sp)
        }
        PulseSlider(value.toFloat(), 0f, 1000f, { onChange(it.toInt()) })
    }
}
