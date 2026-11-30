package com.paco.scanner
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import java.io.File

/** Shows a new photo so it can be kept, retaken, trashed or straightened. Always dark, so the page stands out. */
class ScanReviewActivity:ComponentActivity(){
 companion object{const val RESULT_RETAKE=android.app.Activity.RESULT_FIRST_USER}
 private lateinit var source:File
 private var currentPath:String=""
 private val p=Style.DARK
 private fun dp(n:Number)=Style.dp(this,n)
 private val crop=registerForActivityResult(ActivityResultContracts.StartActivityForResult()){r->
  if(r.resultCode==RESULT_OK)r.data?.getStringExtra("corrected_path")?.let{currentPath=it;render()}
 }
 override fun onCreate(state:Bundle?){
  setTheme(R.style.Theme_Paco_Dark)
  super.onCreate(state)
  source=File(intent.getStringExtra("path")?:run{finish();return})
  currentPath=source.absolutePath
  Style.setUpWindow(this,p)
  render()
 }
 private fun render(){
  val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setBackgroundColor(p.bg)}
  Style.padForSystemBars(root,dp(18),dp(14),dp(18),dp(18))
  root.addView(Style.text(this,"Review scan",24f,p.text,Style.display).apply{gravity=Gravity.CENTER})
  root.addView(Style.text(this,"Make sure the whole page is clear and readable.",13f,p.muted).apply{gravity=Gravity.CENTER;setPadding(0,dp(4),0,dp(14))})
  val image=ImageView(this).apply{
   setImageURI(android.net.Uri.fromFile(File(currentPath)));scaleType=ImageView.ScaleType.FIT_CENTER
   background=Style.rounded(this@ScanReviewActivity,p.surface,20,p.border);setPadding(dp(8),dp(8),dp(8),dp(8))
   contentDescription="The page you just took"
  }
  root.addView(image,LinearLayout.LayoutParams(-1,0,1f))
  root.addView(LinearLayout(this).apply{
   orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER;setPadding(0,dp(12),0,dp(12))
   addView(Style.iconView(this@ScanReviewActivity,R.drawable.ic_check,p.accent),LinearLayout.LayoutParams(dp(16),dp(16)))
   addView(Style.text(this@ScanReviewActivity,"Page captured. Check the corners before keeping it.",13f,p.accent).apply{setPadding(dp(6),0,0,0)})
  },LinearLayout.LayoutParams(-1,-2))
  root.addView(Style.button(this,p,"Adjust corners / straighten",R.drawable.ic_straighten,Style.Kind.OUTLINED,52){
   crop.launch(Intent(this@ScanReviewActivity,CropActivity::class.java).putExtra("path",currentPath))
  },LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(10)})
  val buttons=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
  val discard=Style.button(this,p,"Trash",R.drawable.ic_delete,Style.Kind.DANGER,54){
   File(currentPath).delete();if(currentPath!=source.absolutePath)source.delete()
   Toast.makeText(this@ScanReviewActivity,"Picture trashed",Toast.LENGTH_SHORT).show()
   setResult(RESULT_CANCELED);finish()
  }
  val retake=Style.button(this,p,"Retake",R.drawable.ic_retake,Style.Kind.SOFT,54){setResult(RESULT_RETAKE);finish()}
  val keep=Style.button(this,p,"Keep",R.drawable.ic_check,Style.Kind.FILLED,54){setResult(RESULT_OK,Intent().putExtra("accepted_path",currentPath));finish()}
  buttons.addView(discard,LinearLayout.LayoutParams(0,-2,1f).apply{rightMargin=dp(8)})
  buttons.addView(retake,LinearLayout.LayoutParams(0,-2,1f).apply{rightMargin=dp(8)})
  buttons.addView(keep,LinearLayout.LayoutParams(0,-2,1.15f))
  root.addView(buttons)
  setContentView(root)
 }
}
