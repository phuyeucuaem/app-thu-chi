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
        private val GREEN = 0xFF35CD80.toInt()
        private val RED = 0xFFF55B5B.toInt()
        private val MUTED = 0xFFA0AABA.toInt()
        private val IN_IDS = intArrayOf(R.id.widget_in_1, R.id.widget_in_2, R.id.widget_in_3)
        private val OUT_IDS = intArrayOf(R.id.widget_out_1, R.id.widget_out_2, R.id.widget_out_3)

        fun refresh(c: Context) { val m=AppWidgetManager.getInstance(c); val ids=m.getAppWidgetIds(ComponentName(c,ThuChiWidget::class.java)); ids.forEach{update(c,m,it)} }

        private fun update(c: Context,m: AppWidgetManager,id:Int) {
            val v=RemoteViews(c.packageName,R.layout.widget_layout)
            val list=Store.all(c)                                   // đã sắp xếp: mới nhất ở đầu
            val incomes=list.filter{it.type=="THU"}
            val expenses=list.filter{it.type=="CHI"}
            val totalIn=incomes.sumOf{it.amount}
            val totalOut=expenses.sumOf{it.amount}
            val balance=totalIn-totalOut

            // Hàng 1: Tổng thu | Còn lại | Tổng chi
            v.setTextViewText(R.id.widget_total_income,Store.money(totalIn))
            v.setTextViewText(R.id.widget_total_expense,Store.money(totalOut))
            v.setTextViewText(R.id.widget_balance,Store.money(balance))
            v.setTextColor(R.id.widget_balance,if(balance>=0)GREEN else RED)

            // Hàng 2: 3 khoản thu gần nhất | 3 khoản chi gần nhất (chỉ số tiền, ngày giờ xem trong app)
            showLatest(v,incomes,"+",GREEN,IN_IDS)
            showLatest(v,expenses,"−",RED,OUT_IDS)

            // Hàng 3: nút THU / CHI
            v.setOnClickPendingIntent(R.id.widget_income, pending(c,"THU",101))
            v.setOnClickPendingIntent(R.id.widget_expense, pending(c,"CHI",102))
            m.updateAppWidget(id,v)
        }

        private fun showLatest(v:RemoteViews,items:List<Entry>,sign:String,color:Int,ids:IntArray) {
            ids.forEachIndexed { i,viewId ->
                val e=items.getOrNull(i)
                if(e!=null){
                    v.setTextViewText(viewId,sign+Store.money(e.amount))
                    v.setTextColor(viewId,color)
                } else if(i==0){
                    v.setTextViewText(viewId,"Chưa có")
                    v.setTextColor(viewId,MUTED)
                } else {
                    v.setTextViewText(viewId,"")
                }
            }
        }

        private fun pending(c:Context,type:String,code:Int):PendingIntent {
            val i=Intent(c,MainActivity::class.java).putExtra("quick_type",type).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            return PendingIntent.getActivity(c,code,i,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
    }
}
