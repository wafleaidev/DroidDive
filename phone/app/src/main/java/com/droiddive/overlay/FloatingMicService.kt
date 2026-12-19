package com.droiddive.overlay

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.droiddive.R
import com.droiddive.accessibility.DroidDiveAccessibilityService
import com.droiddive.stt.WhisperStt
import com.droiddive.tts.LocalTts
import com.droiddive.network.NimRelayClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class FloatingMicService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var micView: View
    private lateinit var stt: WhisperStt
    private lateinit var tts: LocalTts
    private lateinit var relay: NimRelayClient
    private var isListening = false

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        stt = (application as com.droiddive.DroidDiveApp).stt
        tts = (application as com.droiddive.DroidDiveApp).tts
        relay = NimRelayClient("http://100.69.133.97:8000")

        micView = LayoutInflater.from(this).inflate(R.layout.floating_mic, null)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START
        params.x = 24
        params.y = 24

        micView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    isListening = true
                    micView.setBackgroundColor(0x99000000)
                    stt.startListening()
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    isListening = false
                    micView.setBackgroundColor(0x77000000)
                    val text = stt.stopListening()
                    if (text.isNotEmpty()) {
                        handleCommand(text)
                    }
                    true
                }
                else -> false
            }
        }

        windowManager.addView(micView, params)
        startForeground(1, buildNotification())
    }

    override fun onDestroy() {
        windowManager.removeView(micView)
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onBind(intent: Intent): IBinder? = null

    private fun buildNotification(): Notification {
        val channel = "droiddive"
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            mgr.createNotificationChannel(
                android.app.NotificationChannel(channel, "DroidDive", android.app.NotificationManager.IMPORTANCE_LOW)
            )
        }
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pi = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, channel)
            .setContentTitle("DroidDive")
            .setContentText("Hold mic to speak")
            .setSmallIcon(android.R.drawable.ic_input_get)
            .setContentIntent(pi)
            .build()
    }

    private fun handleCommand(text: String) {
        tts.speak("Sure.")
        val uiTree = DroidDiveAccessibilityService.lastTreeSnapshot ?: "no tree available"
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val result = relay.act(text, uiTree)
                if (result.confirmRequired) {
                    tts.speak("Confirm $text? Say yes or no.")
                    // Wait briefly for voice confirmation; simplified for v1.
                } else {
                    tts.speak(result.speak)
                }
                // Execute action via accessibility service.
                val svc = DroidDiveAccessibilityService.instance
                if (svc != null) {
                    svc.performAction(
                        DroidDiveAccessibilityService.ActionResult(
                            action = result.action,
                            target = result.target,
                            value = result.value,
                            confirmRequired = result.confirmRequired,
                            speak = result.speak
                        )
                    )
                } else {
                    tts.speak("Accessibility service not ready.")
                }
            } catch (e: Exception) {
                tts.speak("Relay failed. Check the server.")
            }
        }
    }
}
