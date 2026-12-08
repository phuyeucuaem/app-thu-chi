package vn.thuchipro.app

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private val bg=Color.rgb(16,19,27); private val panel=Color.rgb(31,38,51); private val muted=Color.rgb(160,170,186)
    private val green=Color.rgb(35,205,128); private val red=Color.rgb(245,91,91)
    private lateinit var root: LinearLayout
    private val CREATE_BACKUP=71; private val RESTORE_BACKUP=72

    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); window.statusBarColor=bg; window.navigationBarColor=bg; render(); ThuChiWidget.refresh(this); handleQuick() }
    override fun onNewIntent(intent: Intent?) { super.onNewIntent(intent); setIntent(intent); handleQuick() }
    private fun handleQuick(){ val t=intent.getStringExtra("quick_type"); if(t=="THU"||t=="CHI"){intent.removeExtra("quick_type"); showEntry(t)} }

    private fun render(){
        root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setBackgroundColor(bg);setPadding(dp(18),dp(18),dp(18),dp(18))}
        val scroll=ScrollView(this); val body=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        val title=TextView(this).apply{text="THUCHI PRO";textSize=22f;setTextColor(Color.WHITE);typeface=Typeface.DEFAULT_BOLD}
        body.addView(title); body.addView(txt("Quản lý tiền bạc mỗi ngày",13f,muted).also{it.setPadding(0,dp(4),0,dp(18))})
        val balance=Store.balance(this)
        val card=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(18),dp(18),dp(18),dp(18));background=round(panel,18)}
        card.addView(txt("SỐ DƯ HIỆN TẠI",12f,muted)); card.addView(txt(Store.money(balance),29f,if(balance>=0)green else red,true).apply{setPadding(0,dp(6),0,dp(14))})
        val sums=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
        val incomes=Store.total(this,"THU"); val expenses=Store.total(this,"CHI")
        sums.addView(txt("↑ Thu\n${Store.money(incomes)}",14f,green),LinearLayout.LayoutParams(0,-2,1f)); sums.addView(txt("↓ Chi\n${Store.money(expenses)}",14f,red),LinearLayout.LayoutParams(0,-2,1f)); card.addView(sums); body.addView(card)
        val actions=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;setPadding(0,dp(16),0,dp(18))}
        actions.addView(action("＋  THU",green){showEntry("THU")},LinearLayout.LayoutParams(0,dp(58),1f)); actions.addView(space(10),LinearLayout.LayoutParams(dp(10),1)); actions.addView(action("－  CHI",red){showEntry("CHI")},LinearLayout.LayoutParams(0,dp(58),1f)); body.addView(actions)
        body.addView(txt("GIAO DỊCH GẦN ĐÂY",15f,Color.WHITE,true).apply{setPadding(0,0,0,dp(10))})
        val entries=Store.all(this)
        if(entries.isEmpty()) body.addView(txt("Chưa có giao dịch. Nhấn THU hoặc CHI để bắt đầu.",14f,muted).apply{setPadding(0,dp(20),0,dp(20))})
        entries.take(60).forEach { e ->
            val row=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(13),dp(12),dp(13),dp(12));background=round(panel,12)}
            val line=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
            val left=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
            left.addView(txt(e.category,15f,Color.WHITE,true)); left.addView(txt((if(e.note.isBlank()) "" else e.note+" · ")+SimpleDateFormat("dd/MM/yyyy HH:mm",Locale("vi")).format(Date(e.time)),12f,muted))
            line.addView(left,LinearLayout.LayoutParams(0,-2,1f)); line.addView(txt((if(e.type=="THU") "+ " else "− ")+Store.money(e.amount),15f,if(e.type=="THU")green else red,true)); row.addView(line)
            row.setOnLongClickListener { AlertDialog.Builder(this).setTitle("Xóa giao dịch?").setMessage("Bạn có chắc muốn xóa khoản ${e.category}?").setNegativeButton("Hủy",null).setPositiveButton("Xóa"){_,_->val l=Store.all(this);l.removeAll{it.id==e.id};Store.save(this,l);render()}.show();true }
            val lp=LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(8);body.addView(row,lp)
        }
        body.addView(txt("SAO LƯU DỮ LIỆU",15f,Color.WHITE,true).apply{setPadding(0,dp(16),0,dp(10))})
        val backupRow=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
        backupRow.addView(action("Xuất bản sao",Color.rgb(62,105,190)){backupExport()},LinearLayout.LayoutParams(0,dp(48),1f));backupRow.addView(space(8),LinearLayout.LayoutParams(dp(8),1));backupRow.addView(action("Khôi phục",Color.rgb(91,102,125)){backupImport()},LinearLayout.LayoutParams(0,dp(48),1f));body.addView(backupRow)
        body.addView(txt("Dữ liệu được lưu trên điện thoại. Hãy xuất bản sao định kỳ để tránh mất dữ liệu khi đổi hoặc đặt lại máy.",12f,muted).apply{setPadding(0,dp(10),0,dp(20))})
        scroll.addView(body);root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f));setContentView(root)
    }

    private fun showEntry(type:String){
        val box=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(20),dp(12),dp(20),0)}
        // Số tiền: chỉ hiện bàn phím SỐ (chỉ nhận chữ số 0-9)
        val amount=EditText(this).apply{hint="Số tiền (VNĐ)";inputType=InputType.TYPE_CLASS_NUMBER;imeOptions=EditorInfo.IME_ACTION_NEXT;setTextColor(Color.WHITE);setHintTextColor(muted)}
        // Nguồn thu / mục đích chi và ghi chú: hiện bàn phím CHỮ (một dòng, tự viết hoa đầu câu)
        val textType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        val category=EditText(this).apply{hint=if(type=="THU")"Nguồn tiền (ví dụ: Lương, bán hàng)" else "Mục đích chi (ví dụ: Ăn uống, xăng xe)";inputType=textType;imeOptions=EditorInfo.IME_ACTION_NEXT;setTextColor(Color.WHITE);setHintTextColor(muted)}
        val note=EditText(this).apply{hint="Ghi chú (không bắt buộc)";inputType=textType;imeOptions=EditorInfo.IME_ACTION_DONE;setTextColor(Color.WHITE);setHintTextColor(muted)}
        box.addView(amount);box.addView(category);box.addView(note)
        val dialog=AlertDialog.Builder(this).setTitle(if(type=="THU")"Ghi khoản thu" else "Ghi khoản chi").setView(box).setNegativeButton("Hủy",null).setPositiveButton("Lưu",null).create()
        // Mở hộp thoại là bật bàn phím ngay (kể cả khi mở từ widget), ô đầu tiên là Số tiền nên hiện bàn phím số
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        fun submit(){
            val n=amount.text.toString().trim().toLongOrNull();val c=category.text.toString().trim()
            // Báo lỗi ở ô nào thì đưa con trỏ về ô đó: bàn phím tự đổi đúng loại (số / chữ)
            if(n==null||n<=0){amount.error="Nhập số tiền hợp lệ";amount.requestFocus();return}
            if(c.isBlank()){category.error="Hãy nhập nguồn thu hoặc mục đích chi";category.requestFocus();return}
            Store.add(this,type,n,c,note.text.toString().trim());dialog.dismiss();render()
        }
        note.setOnEditorActionListener { _,actionId,_ -> if(actionId==EditorInfo.IME_ACTION_DONE){submit();true} else false }
        dialog.setOnShowListener { amount.requestFocus(); dialog.getButton(-1).setOnClickListener { submit() } }
        dialog.show()
    }
    private fun backupExport(){ val i=Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE,"ThuChiPro_backup_${System.currentTimeMillis()}.json");startActivityForResult(i,CREATE_BACKUP) }
    private fun backupImport(){ val i=Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json");startActivityForResult(i,RESTORE_BACKUP) }
    @Deprecated("Deprecated in Android API; retained for broad device compatibility")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){super.onActivityResult(requestCode,resultCode,data);if(resultCode!=RESULT_OK)return;val uri=data?.data?:return;try{if(requestCode==CREATE_BACKUP){contentResolver.openOutputStream(uri)?.bufferedWriter()?.use{it.write(Store.export(this))};Toast.makeText(this,"Đã xuất bản sao dữ liệu",Toast.LENGTH_LONG).show()}else if(requestCode==RESTORE_BACKUP){val json=contentResolver.openInputStream(uri)?.bufferedReader()?.use{it.readText()}?:return;AlertDialog.Builder(this).setTitle("Khôi phục dữ liệu?").setMessage("Dữ liệu hiện tại sẽ được thay thế bằng bản sao đã chọn.").setNegativeButton("Hủy",null).setPositiveButton("Khôi phục"){_,_->try{Store.replace(this,json);render();Toast.makeText(this,"Khôi phục thành công",Toast.LENGTH_LONG).show()}catch(e:Exception){Toast.makeText(this,"Tệp sao lưu không hợp lệ",Toast.LENGTH_LONG).show()}}.show()}}catch(e:Exception){Toast.makeText(this,"Không thể xử lý tệp: ${e.message}",Toast.LENGTH_LONG).show()}}

    private fun txt(s:String,size:Float,color:Int,bold:Boolean=false)=TextView(this).apply{text=s;textSize=size;setTextColor(color);if(bold)typeface=Typeface.DEFAULT_BOLD}
    private fun action(label:String,color:Int,click:()->Unit)=TextView(this).apply{text=label;textSize=15f;gravity=Gravity.CENTER;setTextColor(Color.WHITE);typeface=Typeface.DEFAULT_BOLD;background=round(color,14);setOnClickListener{click()}}
    private fun space(w:Int)=View(this)
    private fun round(color:Int,r:Int):android.graphics.drawable.GradientDrawable=android.graphics.drawable.GradientDrawable().apply{setColor(color);cornerRadius=dp(r).toFloat()}
    private fun dp(v:Int)= (v*resources.displayMetrics.density).toInt()
}
