package com.quantumcaller.nexus

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray
import org.json.JSONObject

@Composable
fun PublicBusinessDirectoryCard(
    matches: List<PublicBusinessMatch>,
    loading: Boolean,
    error: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xE906142B))
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Text("فهرست عمومی کسب‌وکارها", color = Color(0xFF28DFFF), style = MaterialTheme.typography.titleMedium)
            Text(
                "شماره فقط برای جست‌وجوی تطبیق در داده‌های عمومی OpenStreetMap به سرویس بیرونی فرستاده می‌شود. نتیجه، مالکیت شخصی شماره را اثبات نمی‌کند.",
                color = Color(0xFFAAC9E8), style = MaterialTheme.typography.bodySmall
            )
            when {
                loading -> {
                    CircularProgressIndicator(color = Color(0xFF28DFFF))
                    Text("در حال بررسی فهرست عمومی…", color = Color(0xFFAAC9E8))
                }
                error.isNotBlank() -> Text(error, color = Color(0xFFFF5577))
                matches.isEmpty() -> Text(
                    "برای این شماره تطبیقی در داده‌های عمومی کسب‌وکارها پیدا نشد. این به معنی نبود هویت یا حساب پیام‌رسان نیست.",
                    color = Color(0xFFAAC9E8)
                )
                else -> {
                    matches.forEach { item ->
                        Text(item.name, color = Color.White, style = MaterialTheme.typography.titleSmall)
                        Text(item.category, color = Color(0xFF28DFFF), style = MaterialTheme.typography.labelMedium)
                        if (item.address.isNotBlank()) {
                            Text(item.address, color = Color(0xFFAAC9E8), style = MaterialTheme.typography.bodySmall)
                        }
                        Text("منبع: ${item.source}", color = Color(0xFFAAC9E8), style = MaterialTheme.typography.labelSmall)
                    }
                    BusinessMatchesMap(matches)
                }
            }
        }
    }
}

@Composable
private fun BusinessMatchesMap(matches: List<PublicBusinessMatch>) {
    val pointsJson = JSONArray().apply {
        matches.forEach { item ->
            put(
                JSONObject()
                    .put("lat", item.latitude)
                    .put("lon", item.longitude)
                    .put("name", item.name)
                    .put("address", item.address)
            )
        }
    }.toString()

    AndroidView(
        modifier = Modifier.fillMaxWidth().height(230.dp),
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = false
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                webViewClient = WebViewClient()
                val html = """<!doctype html>
<html><head><meta name="viewport" content="width=device-width, initial-scale=1.0">
<link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css"/>
<style>html,body,#map{height:100%;margin:0;background:#06152c}</style>
<script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
</head><body><div id="map"></div><script>
const points = $pointsJson;
const map = L.map('map').setView([points[0].lat, points[0].lon], 13);
L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',{maxZoom:19,attribution:'© OpenStreetMap'}).addTo(map);
const bounds = [];
points.forEach(function(p) {
  const marker = L.marker([p.lat,p.lon]).addTo(map);
  const popup = document.createElement('div');
  const title = document.createElement('strong');
  title.textContent = p.name;
  popup.appendChild(title);
  if (p.address) {
    popup.appendChild(document.createElement('br'));
    const address = document.createElement('span');
    address.textContent = p.address;
    popup.appendChild(address);
  }
  marker.bindPopup(popup);
  bounds.push([p.lat,p.lon]);
});
if (bounds.length > 1) map.fitBounds(bounds,{padding:[20,20]});
setTimeout(function(){map.invalidateSize();},350);
</script></body></html>"""
                loadDataWithBaseURL("https://quantum-caller.local/", html, "text/html", "UTF-8", null)
            }
        }
    )
}
