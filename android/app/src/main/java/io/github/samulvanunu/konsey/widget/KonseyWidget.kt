package io.github.samulvanunu.konsey.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import io.github.samulvanunu.konsey.MainActivity
import io.github.samulvanunu.konsey.R
import io.github.samulvanunu.konsey.core.Storage

/**
 * Ana ekran widget'ı: "Panodan indir" (uygulamayı açar ve panodaki bağlantıyı başlatır;
 * Android 10+ panoyu yalnızca açık uygulamaya okutur), Kitaplık ve son indirmeler.
 */
class KonseyWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, views(context)) }
    }

    companion object {
        const val ACTION_PASTE = "io.github.samulvanunu.konsey.PASTE_AND_GO"

        private fun views(context: Context): RemoteViews {
            val v = RemoteViews(context.packageName, R.layout.widget_konsey)
            val paste = PendingIntent.getActivity(
                context, 901,
                Intent(context, MainActivity::class.java)
                    .setAction(ACTION_PASTE)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val library = PendingIntent.getActivity(
                context, 902,
                Intent(context, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_OPEN_ROUTE, "library")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val open = PendingIntent.getActivity(
                context, 903,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            v.setOnClickPendingIntent(R.id.widget_paste, paste)
            v.setOnClickPendingIntent(R.id.widget_library, library)
            v.setOnClickPendingIntent(R.id.widget_root, open)

            val recent = runCatching {
                Storage.history.value.filter { it.ok }.take(3).joinToString("\n") { "• ${it.title}" }
            }.getOrDefault("")
            v.setTextViewText(R.id.widget_recent, recent.ifBlank { "Henüz indirme yok" })
            return v
        }

        /** İndirme bitince / geçmiş değişince çağrılır */
        fun refresh(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, KonseyWidget::class.java))
                if (ids.isNotEmpty()) ids.forEach { manager.updateAppWidget(it, views(context)) }
            }
        }
    }
}
