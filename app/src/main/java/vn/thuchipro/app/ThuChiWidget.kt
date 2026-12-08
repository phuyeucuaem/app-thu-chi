package vn.thuchipro.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class ThuChiWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) { ids.forEach { update(context,manager,it) } }
    companion object {
        fun refresh(c: Context) { val m=AppWidgetManager.getInstance(c); val ids=m.getAppWidgetIds(ComponentName(c,ThuChiWidget::class.java)); ids.forEach{update(c,m,it)} }
        private fun update(c: Context,m: AppWidgetManager,id:Int) {
            val v=RemoteViews(c.packageName,R.layout.widget_layout)
            v.setTextViewText(R.id.widget_total_income,"Tổng thu: ${Store.money(Store.total(c, "THU"))}")
            v.setTextViewText(R.id.widget_total_expense,"Tổng chi: ${Store.money(Store.total(c, "CHI"))}")
            v.setOnClickPendingIntent(R.id.widget_income, pending(c,"THU",101))
            v.setOnClickPendingIntent(R.id.widget_expense, pending(c,"CHI",102))
            m.updateAppWidget(id,v)
        }
        private fun pending(c:Context,type:String,code:Int):PendingIntent {
            val i=Intent(c,MainActivity::class.java).putExtra("quick_type",type).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            return PendingIntent.getActivity(c,code,i,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
    }
}
