// MAIN FILE STRUCTURE FOR DERIV SYNTHETIC ZONE ALERT APP
// Language: Kotlin
// Platform: Android

// =========================
// 1. build.gradle (Module)
// =========================
/*
dependencies {
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("androidx.work:work-runtime-ktx:2.9.0")
    implementation("com.google.firebase:firebase-messaging-ktx:23.4.1")
}
*/

// =========================
// 2. WebSocket Manager (Single Socket – Multi Symbols)
// =========================
package com.deriv.zonealert

import okhttp3.*
import com.google.gson.JsonParser

class DerivWebSocketManager(
    private val symbols: List<String>,
    private val onPriceUpdate: (String, Double) -> Unit
) {
    private val client = OkHttpClient()
    private lateinit var webSocket: WebSocket

    fun connect() {
        val request = Request.Builder()
            .url("wss://ws.derivws.com/websockets/v3?app_id=1089")
            .build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                symbols.forEach { symbol ->
                    ws.send("{\"ticks\":\"$symbol\",\"subscribe\":1}")
                }
            }

            override fun onMessage(ws: WebSocket, text: String) {
                val json = JsonParser.parseString(text).asJsonObject
                if (json.has("tick")) {
                    val tick = json.getAsJsonObject("tick")
                    val symbol = tick.get("symbol").asString
                    val price = tick.get("quote").asDouble
                    onPriceUpdate(symbol, price)
                }
            }
        })
    }
}
                """
                ws.send(json)
            }

            override fun onMessage(ws: WebSocket, text: String) {
                val json = JsonParser.parseString(text).asJsonObject
                if (json.has("tick")) {
                    val price = json.getAsJsonObject("tick").get("quote").asDouble
                    onPriceUpdate(price)
                }
            }
        })
    }
}

// =========================
// 3. Zone Calculator (Support & Resistance)
// =========================
package com.deriv.zonealert

object ZoneCalculator {
    fun calculateZones(prices: List<Double>): Pair<Double, Double> {
        val support = prices.minOrNull() ?: 0.0
        val resistance = prices.maxOrNull() ?: 0.0
        return Pair(support, resistance)
    }
}

// =========================
// 4. Alert Checker
// =========================
package com.deriv.zonealert

class ZoneAlertManager(
    private val support: Double,
    private val resistance: Double,
    private val notify: (String) -> Unit
) {
    fun check(price: Double) {
        if (price <= support) notify("BUY ZONE REACHED at $price")
        if (price >= resistance) notify("SELL ZONE REACHED at $price")
    }
}

// =========================
// 5. Notification Helper
// =========================
package com.deriv.zonealert

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat

object NotificationHelper {
    fun show(context: Context, message: String, isCall: Boolean) {
        val channelId = if (isCall) "CALL_ALERT" else "PUT_ALERT"
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                if (isCall) "CALL Alerts" else "PUT Alerts",
                NotificationManager.IMPORTANCE_HIGH
            )
            manager.createNotificationChannel(channel)
        }

        val soundUri = if (isCall)
            android.provider.Settings.System.DEFAULT_NOTIFICATION_URI
        else
            android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI

        val notification = NotificationCompat.Builder(context, channelId)
            .setContentTitle("Deriv Zone Alert")
            .setContentText(message)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setSound(soundUri)
            .setAutoCancel(true)
            .build()

        manager.notify(System.currentTimeMillis().toInt(), notification)
    }
}

        val notification = NotificationCompat.Builder(context, channelId)
            .setContentTitle("Deriv Market Alert")
            .setContentText(message)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()

        manager.notify(System.currentTimeMillis().toInt(), notification)
    }
}

// =========================
// 6. MainActivity (FINAL + LIVE DASHBOARD)
// =========================
package com.deriv.zonealert

import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private val symbols = listOf(
        "R_25", "R_25_1S",
        "R_75", "R_75_1S",
        "R_100", "R_100_1S"
    )

    private val priceHistoryMap = mutableMapOf<String, MutableList<Double>>()
    private val priceViewMap = mutableMapOf<String, TextView>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 32, 32, 32)
        }

        symbols.forEach { symbol ->
            priceHistoryMap[symbol] = mutableListOf()

            val textView = TextView(this).apply {
                textSize = 18f
                text = "$symbol : waiting..."
            }
            priceViewMap[symbol] = textView
            layout.addView(textView)
        }

        setContentView(layout)

        val webSocketManager = DerivWebSocketManager(symbols) { symbol, price ->
            val history = priceHistoryMap[symbol] ?: return@DerivWebSocketManager
            history.add(price)
            if (history.size > 150) history.removeAt(0)

            val (support, resistance) = ZoneCalculator.calculateZones(history)

            val zoneLabel = when {
                price <= support * 1.002 -> "BUY ZONE"
                price >= resistance * 0.998 -> "SELL ZONE"
                else -> "NEUTRAL"
            }

            runOnUiThread {
                priceViewMap[symbol]?.text = "$symbol : $price  [$zoneLabel]"
            }

            if (price <= support || price >= resistance) {
                val callType = if (price <= support) "CALL" else "PUT"
                NotificationHelper.show(
                    this,
                    "$symbol $callType SIGNAL
Price: $price",
                    callType == "CALL"
                )
            }
        }

        webSocketManager.connect()
    }
}

