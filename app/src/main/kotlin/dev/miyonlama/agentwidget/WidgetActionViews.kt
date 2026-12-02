package dev.miyonlama.agentwidget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews

object WidgetActionViews {
    const val SETUP_ACTION = "dev.miyonlama.agentwidget.MEDIA_SETUP"
    const val SETUP_WIDGET_ID = "mediaSetupWidgetId"
    const val TRANSPORT_ACTION = "dev.miyonlama.agentwidget.MEDIA_TRANSPORT"

    fun setupIntent(context: Context, widgetId: Int): Intent = Intent(context, GuiActivity::class.java)
        .setAction(SETUP_ACTION).putExtra(SETUP_WIDGET_ID, widgetId)
        .setData(Uri.parse("agentwidget://media-setup/$widgetId"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun build(context: Context, widgetId: Int, revision: String, success: RenderOutcome.Success): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_image)
        views.setImageViewBitmap(R.id.image, success.bitmap)
        views.removeAllViews(R.id.action_regions)
        val interaction = success.interaction ?: return views
        val layout = interaction.layout
        layout.regions.forEach { region ->
            val pending = when (region.action) {
                MediaAction.OPEN -> interaction.sessionId?.let { MediaRuntime.openPlayer(context, it) }
                MediaAction.SETUP -> PendingIntent.getActivity(context, 0, setupIntent(context, widgetId), PendingIntent.FLAG_IMMUTABLE)
                else -> PendingIntent.getBroadcast(context, 0,
                    Intent(context, MediaActionReceiver::class.java).setAction(TRANSPORT_ACTION)
                        .setData(Uri.parse(ActionRequest(widgetId, revision, region.id).uri())), PendingIntent.FLAG_IMMUTABLE)
            } ?: return@forEach
            val child = RemoteViews(context.packageName, R.layout.widget_touch_region)
            val box = region.box
            child.setViewPadding(R.id.region_wrapper, box.left.toInt(), box.top.toInt(),
                layout.frameWidthPx - box.right.toInt(), layout.frameHeightPx - box.bottom.toInt())
            child.setContentDescription(R.id.region_target, region.label)
            child.setOnClickPendingIntent(R.id.region_target, pending)
            views.addView(R.id.action_regions, child)
        }
        return views
    }
}
