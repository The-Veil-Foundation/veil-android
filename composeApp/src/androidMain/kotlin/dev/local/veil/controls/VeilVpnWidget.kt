package dev.local.veil.controls

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.graphics.Color
import android.widget.RemoteViews
import dev.local.veil.R
import dev.local.veil.platform.VeilVpnService
import dev.local.veil.platform.VpnPhase

internal val VpnPhase.controlLabel: Int
    get() = when (this) {
        VpnPhase.CONNECTED -> R.string.vpn_controls_connected
        VpnPhase.CONNECTING -> R.string.vpn_controls_connecting
        VpnPhase.PAUSED -> R.string.vpn_controls_paused
        VpnPhase.ERROR -> R.string.vpn_controls_error
        VpnPhase.DISCONNECTED -> R.string.vpn_controls_disconnected
    }

class VeilVpnWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        update(context, manager, appWidgetIds, VeilVpnService.status.value.phase)
    }

    companion object {
        internal fun refresh(context: Context, phase: VpnPhase) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, VeilVpnWidget::class.java))
            update(context, manager, ids, phase)
        }

        private fun update(context: Context, manager: AppWidgetManager, ids: IntArray, phase: VpnPhase) {
            if (ids.isEmpty()) return
            val views = RemoteViews(context.packageName, R.layout.veil_vpn_widget).apply {
                val state = context.getString(phase.controlLabel)
                setTextViewText(R.id.vpn_widget_state, state)
                val accent = if (phase == VpnPhase.CONNECTED) 0xFFA9EEC9.toInt() else Color.WHITE
                setTextColor(R.id.vpn_widget_state, accent)
                setInt(R.id.vpn_widget_icon, "setColorFilter", accent)
                setContentDescription(R.id.vpn_widget, context.getString(R.string.vpn_widget_status, state))
                setOnClickPendingIntent(R.id.vpn_widget, VpnControlActivity.pendingIntent(context))
            }
            manager.updateAppWidget(ids, views)
        }
    }
}
