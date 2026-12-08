package vn.thuchipro.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ThuChiWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) { ids.forEach { update(context,manager,it) } }
    companion object {
        private val GREEN = 0xFF35CD80.toInt()
        private val RED = 0xFFF55B5B.toInt()
        private val MUTED = 0xFFA0AABA.toInt()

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

            // Hàng 2: Thu gần nhất | Chi gần nhất
            showLast(v,incomes.firstOrNull(),"+",GREEN,R.id.widget_last_income_amount,R.id.widget_last_income_info)
            showLast(v,expenses.firstOrNull(),"−",RED,R.id.widget_last_expense_amount,R.id.widget_last_expense_info)

            // Hàng 3: nút THU / CHI
            v.setOnClickPendingIntent(R.id.widget_income, pending(c,"THU",101))
            v.setOnClickPendingIntent(R.id.widget_expense, pending(c,"CHI",102))
            m.updateAppWidget(id,v)
        }

        private fun showLast(v:RemoteViews,e:Entry?,sign:String,color:Int,amountId:Int,infoId:Int) {
            if(e==null){
                v.setTextViewText(amountId,"Chưa có")
                v.setTextColor(amountId,MUTED)
                v.setTextViewText(infoId,"")
            } else {
                v.setTextViewText(amountId,sign+Store.money(e.amount))
                v.setTextColor(amountId,color)
                v.setTextViewText(infoId,e.category+" · "+SimpleDateFormat("dd/MM HH:mm",Locale.forLanguageTag("vi")).format(Date(e.time)))
            }
        }

        private fun pending(c:Context,type:String,code:Int):PendingIntent {
            val i=Intent(c,MainActivity::class.java).putExtra("quick_type",type).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            return PendingIntent.getActivity(c,code,i,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
    }
}
