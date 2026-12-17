package com.quantorix.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Ink = Color(0xFF090910)
private val Panel = Color(0xFF171522)
private val Violet = Color(0xFF9A70FF)
private val Silver = Color(0xFFD9D7E2)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { QuantorixApp() }
    }
}

@Composable
private fun QuantorixApp() {
    var message by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<ScamResult?>(null) }
    MaterialTheme(colorScheme = darkColorScheme(
        background = Ink, surface = Panel, primary = Violet, onBackground = Silver
    )) {
        Surface(Modifier.fillMaxSize(), color = Ink) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Text("QUANTORIX", color = Silver, fontSize = 29.sp, fontWeight = FontWeight.Black)
                Text("NEXT-GENERATION CYBER SECURITY", color = Violet, fontSize = 11.sp, letterSpacing = 2.sp)
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("SECURITY OVERVIEW", color = Silver, fontWeight = FontWeight.Bold)
                        Text("Prototype dashboard", color = Violet)
                        Text("Offline text analysis is available. Other security modules are not active in this build.",
                            color = Silver.copy(alpha = .75f), fontSize = 13.sp)
                    }
                }
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("SCAM & PHISHING REVIEW", color = Silver, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = message, onValueChange = { message = it; result = null },
                            modifier = Modifier.fillMaxWidth(), minLines = 4,
                            label = { Text("Paste a suspicious message") },
                            placeholder = { Text("Analysis happens locally on this device") }
                        )
                        Button(onClick = { result = ScamAnalyzer.analyze(message) },
                            modifier = Modifier.fillMaxWidth()) { Text("ANALYZE TEXT") }
                        result?.let { r ->
                            Text(r.level, color = if (r.level == "HIGH") Color(0xFFFF7777) else Violet,
                                fontWeight = FontWeight.Bold)
                            Text(r.explanation, color = Silver, fontSize = 13.sp)
                            r.signals.forEach { Text("• $it", color = Silver.copy(alpha = .8f), fontSize = 12.sp) }
                        }
                    }
                }
                Text("A LOW result does not mean a message or link is safe. Verify requests through official channels.",
                    color = Silver.copy(alpha = .6f), fontSize = 11.sp)
            }
        }
    }
}
