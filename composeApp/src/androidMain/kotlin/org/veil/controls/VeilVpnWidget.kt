package org.veil.controls

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import androidx.compose.ui.graphics.asAndroidBitmap
import org.veil.MainActivity
import org.veil.R
import org.veil.core.AppSettings
import org.veil.core.Appearance
import org.veil.core.BackgroundMode
import org.veil.platform.AndroidServerStore
import org.veil.platform.AndroidSettingsStore
import org.veil.platform.VeilVpnService
import org.veil.platform.VpnPhase
import org.veil.platform.VpnStatus
import org.veil.ui.Scenery
import org.veil.ui.readBackground
import org.veil.ui.renderScenery
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal val VpnPhase.controlLabel: Int
    get() = when (this) {
        VpnPhase.CONNECTED -> R.string.vpn_controls_connected
        VpnPhase.CONNECTING -> R.string.vpn_controls_connecting
        VpnPhase.PAUSED -> R.string.vpn_controls_paused
        VpnPhase.ERROR -> R.string.vpn_controls_error
        VpnPhase.DISCONNECTED -> R.string.vpn_controls_disconnected
    }

open class VeilVpnWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) =
        enqueue(context, goAsync())

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        enqueue(context, goAsync())

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            NEXT, LEGACY_NEXT -> enqueue(context, goAsync(), next = true)
            PREVIOUS, LEGACY_PREVIOUS -> enqueue(context, goAsync(), next = false)
            else -> super.onReceive(context, intent)
        }
    }

    companion object {
        private const val PROVIDER_CLASS = "dev.local.veil.controls.VeilVpnWidget"
        private const val NEXT = "org.veil.widget.NEXT"
        private const val PREVIOUS = "org.veil.widget.PREVIOUS"
        private const val LEGACY_NEXT = "dev.local.veil.widget.NEXT"
        private const val LEGACY_PREVIOUS = "dev.local.veil.widget.PREVIOUS"
        private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        // Serialize taps and refreshes. Profile decoding and bitmap rendering stay off the UI thread.
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

        internal fun refresh(context: Context) = enqueue(context)

        private fun enqueue(context: Context, pending: PendingResult? = null, next: Boolean? = null) {
            val app = context.applicationContext
            scope.launch {
                try {
                    val manager = AppWidgetManager.getInstance(app) ?: return@launch
                    val ids = manager.getAppWidgetIds(ComponentName(app, PROVIDER_CLASS))
                    if (ids.isEmpty()) return@launch
                    val store = AndroidServerStore(app)
                    val settings = AndroidSettingsStore(app).load().migrated()
                    val nodes = store.load()
                    var servers = WidgetServers(nodes, settings, store.loadSelectedId())
                    val status = VeilVpnService.status.value
                    if (next != null && !status.isBusy) {
                        val target = servers.neighbor(next)
                        if (target != null) {
                            if (status.isConnected || status.isPaused) {
                                VeilVpnService.switchFavorite(app, target.id)
                                return@launch
                            }
                            // Render the new selection before releasing the broadcast on a cold process.
                            store.saveSelectedId(target.id)
                            servers = WidgetServers(nodes, settings, target.id)
                        }
                    }
                    val bitmap = artwork(app, servers, settings)
                    val compact = views(app, status, servers, bitmap, compact = true)
                    val narrow = views(app, status, servers, bitmap, compact = false, narrow = true)
                    val full = views(app, status, servers, bitmap, compact = false)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        manager.updateAppWidget(ids, RemoteViews(mapOf(
                            SizeF(100f, 38f) to compact,
                            SizeF(170f, 116f) to narrow,
                            SizeF(272f, 116f) to full,
                        )))
                    } else {
                        for (id in ids) {
                            val options = manager.getAppWidgetOptions(id)
                            val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 120)
                            val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
                            manager.updateAppWidget(id, when {
                                height < 116 || width < 170 -> compact
                                width < 272 -> narrow
                                else -> full
                            })
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.w("VeilWidget", "Widget update failed: ${e.javaClass.simpleName}")
                    if (next != null) withContext(Dispatchers.Main) {
                        Toast.makeText(app, R.string.vpn_widget_switch_error, Toast.LENGTH_SHORT).show()
                    }
                } finally {
                    pending?.finish()
                }
            }
        }

        private fun artwork(context: Context, servers: WidgetServers, settings: AppSettings): Bitmap {
            if (settings.backgroundMode == BackgroundMode.PHOTO) {
                readBackground(context, sample = 2)?.let { return it }
            }
            val night = settings.pitchBlack || when (settings.appearance) {
                Appearance.SYSTEM -> context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
                Appearance.DARK -> true
                Appearance.LIGHT -> false
            }
            val scene = if (settings.backgroundMode == BackgroundMode.COUNTRY) {
                Scenery.detect(servers.name.orEmpty() + " " + servers.selected?.name.orEmpty())
            } else null
            return renderScenery(scene ?: Scenery.ALPINE, night, 640, 320).asAndroidBitmap()
        }

        private fun step(context: Context, action: String) = PendingIntent.getBroadcast(
            context,
            0,
            Intent(action).setComponent(ComponentName(context, PROVIDER_CLASS)),
            FLAGS,
        )

        private fun views(
            context: Context,
            status: VpnStatus,
            servers: WidgetServers,
            bitmap: Bitmap,
            compact: Boolean,
            narrow: Boolean = false,
        ) = RemoteViews(context.packageName, R.layout.veil_vpn_widget).apply {
            fun show(id: Int, visible: Boolean) = setViewVisibility(id, if (visible) View.VISIBLE else View.GONE)
            val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java)
                .setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), FLAGS)
            val state = context.getString(status.phase.controlLabel)
            val name = servers.name?.takeIf { it.isNotBlank() } ?: context.getString(R.string.vpn_controls_title)
            val timer = status.isConnected && status.connectedSince > 0
            val elapsed = (System.currentTimeMillis() - status.connectedSince).coerceAtLeast(0)
            val canSwitch = servers.canSwitch && !status.isBusy
            val activate = context.getString(if (status.isConnected) R.string.vpn_widget_toggle_off else R.string.vpn_widget_toggle_on)
            setImageViewBitmap(R.id.vpn_widget_art, bitmap)
            setOnClickPendingIntent(R.id.vpn_widget, open)
            setOnClickPendingIntent(R.id.vpn_widget_open, open)
            setContentDescription(R.id.vpn_widget_open, context.getString(R.string.vpn_widget_open) + " · " + name + " · " + state)
            setTextViewText(R.id.vpn_widget_title, name)
            setTextViewTextSize(R.id.vpn_widget_title, TypedValue.COMPLEX_UNIT_SP, when { compact -> 14f; narrow -> 18f; else -> 22f })
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val diameter = if (compact) 40f else 52f
                setViewLayoutWidth(R.id.vpn_widget_power, diameter, TypedValue.COMPLEX_UNIT_DIP)
                setViewLayoutHeight(R.id.vpn_widget_power, diameter, TypedValue.COMPLEX_UNIT_DIP)
            }
            setTextViewText(R.id.vpn_widget_state, state)
            show(R.id.vpn_widget_time, timer)
            show(R.id.vpn_widget_state, !timer || (!compact && !narrow))
            setChronometer(R.id.vpn_widget_time, if (timer) SystemClock.elapsedRealtime() - elapsed else 0L, null, timer)
            show(R.id.vpn_widget_progress, status.isBusy)
            show(R.id.vpn_widget_icon, !status.isBusy)
            setInt(R.id.vpn_widget_power, "setBackgroundResource",
                if (status.isConnected) R.drawable.vpn_widget_on else R.drawable.vpn_widget_off)
            setInt(R.id.vpn_widget_icon, "setColorFilter",
                if (status.isConnected) context.getColor(R.color.widget_power_ink) else Color.WHITE)
            setContentDescription(R.id.vpn_widget_power, if (status.isBusy) state else activate)
            setOnClickPendingIntent(R.id.vpn_widget_power, if (servers.selected == null && !status.isConnected) open else VpnControlActivity.pendingIntent(context))
            show(R.id.vpn_widget_gap, !compact)
            show(R.id.vpn_widget_rail, !compact)
            show(R.id.vpn_widget_prev, !compact && canSwitch)
            show(R.id.vpn_widget_next, !compact && canSwitch)
            show(R.id.vpn_widget_short_next, compact && canSwitch)
            val label = when {
                narrow && servers.index >= 0 -> "${servers.index + 1}/${servers.count}"
                narrow && canSwitch -> "☆"
                narrow -> "☆  " + context.getString(R.string.vpn_widget_favorite)
                servers.count == 0 -> "☆  " + context.getString(R.string.vpn_widget_empty)
                servers.index >= 0 -> "★  ${servers.index + 1} / ${servers.count}  ·  " + context.getString(R.string.vpn_widget_favorite)
                else -> "☆  " + context.getString(R.string.vpn_widget_favorite)
            }
            setTextViewText(R.id.vpn_widget_server, label)
            setTextViewTextSize(R.id.vpn_widget_server, TypedValue.COMPLEX_UNIT_SP, if (narrow) 12f else 14f)
            setContentDescription(R.id.vpn_widget_server, context.getString(R.string.vpn_widget_open) + " · " + label)
            setOnClickPendingIntent(R.id.vpn_widget_server, open)
            setOnClickPendingIntent(R.id.vpn_widget_prev, step(context, PREVIOUS))
            setOnClickPendingIntent(R.id.vpn_widget_next, step(context, NEXT))
            setOnClickPendingIntent(R.id.vpn_widget_short_next, step(context, NEXT))
            val pad = (context.resources.displayMetrics.density * if (compact) 3 else 8).toInt()
            setViewPadding(R.id.vpn_widget, pad, pad, pad, pad)
        }
    }
}
