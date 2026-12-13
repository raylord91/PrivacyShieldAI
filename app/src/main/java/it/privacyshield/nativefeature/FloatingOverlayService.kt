package it.privacyshield.nativefeature

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import it.privacyshield.MainActivity
import it.privacyshield.PrivacyShieldApp
import it.privacyshield.R
import it.privacyshield.domain.model.ProtectionPreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class FloatingOverlayService : Service() {

    companion object {
        private const val CHANNEL_ID = "privacyshield_overlay_channel"
        private const val NOTIFICATION_ID = 4102

        fun start(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, FloatingOverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingOverlayService::class.java))
        }
    }

    private lateinit var windowManager: WindowManager
    private var rootView: View? = null
    private var panelContainer: LinearLayout? = null
    private var bubbleView: TextView? = null
    private var isExpanded = false
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        attachOverlayView()
    }

    private fun attachOverlayView() {
        val density = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(180)
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val bubble = TextView(this).apply {
            text = getString(R.string.overlay_bubble_short)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#0F4C81"))
                setStroke(dp(2), Color.parseColor("#4BA3FF"))
            }
            elevation = dp(6).toFloat()
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.parseColor("#0F172A"))
                setStroke(dp(1), Color.parseColor("#334155"))
            }
            elevation = dp(8).toFloat()
        }

        fun makeActionButton(label: String, bgHex: String, onClick: () -> Unit): TextView {
            return TextView(this).apply {
                text = label
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                setPadding(dp(12), dp(8), dp(12), dp(8))
                background = GradientDrawable().apply {
                    cornerRadius = dp(10).toFloat()
                    setColor(Color.parseColor(bgHex))
                }
                this.layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(6) }
                setOnClickListener { onClick() }
            }
        }

        val headerTitle = TextView(this).apply {
            text = getString(R.string.overlay_header)
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#93C5FD"))
        }

        panel.addView(headerTitle)
        panel.addView(makeActionButton(getString(R.string.overlay_btn_anonymize), "#0F4C81") {
            anonymizeClipboard()
            togglePanel(layoutParams)
        })
        panel.addView(makeActionButton(getString(R.string.overlay_btn_rehydrate), "#065F46") {
            rehydrateClipboard()
            togglePanel(layoutParams)
        })
        panel.addView(makeActionButton(getString(R.string.overlay_btn_wipe), "#991B1B") {
            val app = applicationContext as PrivacyShieldApp
            app.clipboardSecurityManager.wipeClipboardNow()
            Toast.makeText(this, getString(R.string.overlay_toast_wiped), Toast.LENGTH_SHORT).show()
            togglePanel(layoutParams)
        })
        panel.addView(makeActionButton(getString(R.string.overlay_btn_close), "#334155") {
            val app = applicationContext as PrivacyShieldApp
            app.securityPreferences.setOverlayBubbleEnabled(false)
            stopSelf()
        })

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false

        bubble.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = layoutParams.x
                    initialY = layoutParams.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (kotlin.math.abs(dx) > 10 || kotlin.math.abs(dy) > 10) moved = true
                    layoutParams.x = initialX + dx
                    layoutParams.y = initialY + dy
                    windowManager.updateViewLayout(container, layoutParams)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        togglePanel(layoutParams)
                    }
                    true
                }
                else -> false
            }
        }

        container.addView(bubble)
        container.addView(panel)
        bubbleView = bubble
        panelContainer = panel
        rootView = container
        windowManager.addView(container, layoutParams)
    }

    private fun togglePanel(params: WindowManager.LayoutParams) {
        isExpanded = !isExpanded
        panelContainer?.visibility = if (isExpanded) View.VISIBLE else View.GONE
        // Allow temporary window focus when expanded so clipboard read works on Android 10+
        params.flags = if (isExpanded) {
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        rootView?.let { windowManager.updateViewLayout(it, params) }
    }

    private fun anonymizeClipboard() {
        val app = applicationContext as PrivacyShieldApp
        val clipText = app.clipboardSecurityManager.readClipboardText()
        if (clipText.isNullOrBlank()) {
            Toast.makeText(this, getString(R.string.overlay_toast_empty), Toast.LENGTH_SHORT).show()
            return
        }
        serviceScope.launch {
            val prefs = app.securityPreferences.preferences.value
            val session = app.repository.createSession(
                title = getString(R.string.overlay_session_prefix, java.time.LocalTime.now().withNano(0).toString()),
                preset = prefs.defaultPreset,
                isEphemeral = true,
                ttlMinutes = prefs.ephemeralTtlMinutes
            )
            val rules = runCatching { app.repository.getGlobalRulesOnce() }.getOrDefault(emptyList())
            val result = app.privacyEngine.anonymize(
                inputText = clipText,
                session = session,
                preset = prefs.defaultPreset,
                customCategories = prefs.customCategories,
                globalRules = rules,
                dateShiftingEnabled = prefs.dateShiftingEnabled || prefs.defaultPreset == ProtectionPreset.MASSIMO_GDPR,
                dateShiftDays = prefs.dateShiftDays
            )
            app.repository.saveSessionDictionary(session, result.updatedDictionary, result.privacyScore.score)
            val output = if (prefs.defaultIncludeCtxFooter) {
                "${result.anonymizedText}\n\n${session.shortCode}"
            } else {
                result.anonymizedText
            }
            app.clipboardSecurityManager.copySensitiveText(
                label = getString(R.string.clip_label_overlay),
                text = output,
                autoWipeSeconds = prefs.clipboardAutoWipeSeconds
            )
            Toast.makeText(
                this@FloatingOverlayService,
                getString(R.string.overlay_toast_anonymized, result.spans.size, result.privacyScore.score),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun rehydrateClipboard() {
        val app = applicationContext as PrivacyShieldApp
        val clipText = app.clipboardSecurityManager.readClipboardText()
        if (clipText.isNullOrBlank()) {
            Toast.makeText(this, getString(R.string.overlay_toast_empty_rehydrate), Toast.LENGTH_SHORT).show()
            return
        }
        serviceScope.launch {
            val prefs = app.securityPreferences.preferences.value
            val sessions = runCatching { app.repository.getAllSessionsOnce() }.getOrDefault(emptyList())
            val res = app.privacyEngine.rehydrate(clipText, sessions)
            if (res.restoredCount > 0) {
                app.clipboardSecurityManager.copySensitiveText(
                    label = getString(R.string.clip_label_rehydrated),
                    text = res.restoredText,
                    autoWipeSeconds = prefs.clipboardAutoWipeSeconds
                )
                Toast.makeText(
                    this@FloatingOverlayService,
                    getString(
                        R.string.overlay_toast_rehydrated,
                        res.restoredCount,
                        res.matchedSessionShortCode ?: getString(R.string.overlay_session_fallback)
                    ),
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                Toast.makeText(
                    this@FloatingOverlayService,
                    getString(R.string.overlay_toast_no_tags),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.overlay_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.overlay_channel_desc)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.overlay_notification_title))
            .setContentText(getString(R.string.overlay_notification_text))
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        rootView?.let { runCatching { windowManager.removeView(it) } }
        rootView = null
        super.onDestroy()
    }
}
