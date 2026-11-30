package com.paco.scanner

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The home screen: a big Scan button, quick shortcuts, folders and recent PDFs. */
class HomeActivity : Activity() {
 private lateinit var p:Style.Palette
 private lateinit var root:LinearLayout
 private fun dp(n:Number)=Style.dp(this,n)
 private fun text(value:String,size:Float=16f,color:Int=p.text,face:Typeface=Style.regular)=Style.text(this,value,size,color,face)
 private fun container():LinearLayout=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
 private fun row():LinearLayout=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
 private fun card(radius:Int=20)=Style.touchable(Style.rounded(this,p.surface,radius,p.border),Style.withAlpha(p.accent,40))
 private fun docsRoot()=File(filesDir,"documents")
 private fun allPdfs():List<File> = docsRoot().walkTopDown().filter{it.isFile&&it.extension.equals("pdf",true)}.toList().sortedByDescending{it.lastModified()}
 override fun onCreate(savedInstanceState:Bundle?){
  setTheme(Style.themeRes(this))
  super.onCreate(savedInstanceState)
  p=Style.palette(this)
  Style.setUpWindow(this,p)
  root=container().apply{setPadding(dp(20),dp(14),dp(20),dp(28))}
  val scroller=ScrollView(this).apply{isFillViewport=true;addView(root)}
  // The frame keeps the list from sliding under the clock and status icons.
  val frame=FrameLayout(this).apply{setBackgroundColor(p.bg);addView(scroller)}
  Style.padForSystemBars(frame)
  setContentView(frame)
  if(savedInstanceState==null)SiteUpload.handleLink(this,intent?.data)
 }
 override fun onNewIntent(intent:Intent){super.onNewIntent(intent);setIntent(intent);SiteUpload.handleLink(this,intent.data)}
 override fun onResume(){super.onResume();render()}
 private fun render(){
  root.removeAllViews()
  header()
  scanCard()
  quickActions()
  section("Your folders","View all"){showFolders()}
  val dirs=docsRoot().listFiles()?.filter{it.isDirectory}?.sortedBy{it.name.lowercase(Locale.getDefault())}?.take(4).orEmpty()
  if(dirs.isEmpty())emptyNote("Your saved document folders will appear here.")
  else dirs.forEachIndexed{i,f->folderRow(f,Style.folderColors[i%Style.folderColors.size])}
  section("Recent documents","View all"){showRecent()}
  val docs=allPdfs().take(5)
  if(docs.isEmpty())emptyNote("Your first scanned PDF will show up here.")
  docs.forEach{docCard(it)}
  root.addView(text(if(SiteUpload.isSetUp(this))"Saved on this phone  \u00b7  Uploads to ${SiteUpload.siteName(this)}" else "Saved privately on this phone  \u00b7  No account needed",12f,p.muted).apply{gravity=Gravity.CENTER;setPadding(0,dp(30),0,0)},LinearLayout.LayoutParams(-1,-2))
 }
 /** Brand mark, the app's name in a serif face, a quiet tagline, and Settings. */
 private fun header(){
  val header=row().apply{setPadding(0,dp(6),0,0)}
  header.addView(Style.iconBadge(this,R.drawable.ic_scan,p.gold,Style.rounded(this,p.surface,14,p.border),46,24))
  val titles=container().apply{setPadding(dp(14),0,dp(8),0)}
  titles.addView(text("Paco's Scanner",25f,p.text,Style.display))
  titles.addView(Style.label(this,"Scan  \u00b7  Straighten  \u00b7  Save",p.muted).apply{setPadding(0,dp(2),0,0)})
  header.addView(titles,LinearLayout.LayoutParams(0,-2,1f))
  val settings=Style.iconBadge(this,R.drawable.ic_tune,p.text,Style.touchable(Style.oval(this,p.surface,p.border,1),Style.withAlpha(p.accent,50)),46,22).apply{
   isClickable=true;contentDescription="Settings";setOnClickListener{showSettings()}
  }
  header.addView(settings)
  root.addView(header)
 }
 /** The main action: a large teal card that opens Google's scanner. */
 private fun scanCard(){
  val hero=row().apply{
   setPadding(dp(20),dp(20),dp(16),dp(20))
   background=Style.touchable(GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(p.heroStart,p.heroEnd)).apply{cornerRadius=dp(24).toFloat()},Style.withAlpha(Color.WHITE,60))
   if(!p.dark)elevation=dp(3).toFloat()
   isClickable=true;contentDescription="Scan a document"
   setOnClickListener{startActivity(Intent(this@HomeActivity,MainActivity::class.java).putExtra(MainActivity.EXTRA_START_SCAN,true))}
  }
  hero.addView(Style.iconBadge(this,R.drawable.ic_scan,Color.WHITE,Style.oval(this,Style.withAlpha(Color.WHITE,40),Style.withAlpha(Color.WHITE,70),1),60,30))
  val words=container().apply{setPadding(dp(16),0,dp(8),0)}
  words.addView(text("Scan a document",20f,Color.WHITE,Style.medium))
  words.addView(text("Edges found and straightened for you",13f,Style.withAlpha(Color.WHITE,215)).apply{setPadding(0,dp(3),0,0)})
  hero.addView(words,LinearLayout.LayoutParams(0,-2,1f))
  hero.addView(Style.iconView(this,R.drawable.ic_chevron_right,Style.withAlpha(Color.WHITE,200)),LinearLayout.LayoutParams(dp(22),dp(22)))
  root.addView(hero,LinearLayout.LayoutParams(-1,dp(116)).apply{topMargin=dp(24);bottomMargin=dp(14)})
 }
 /** Three even shortcuts under the Scan card. */
 private fun quickActions(){
  val actions=row()
  val items=listOf(Triple("Photos",R.drawable.ic_photo){startActivity(Intent(this,MainActivity::class.java))},
   Triple("Folders",R.drawable.ic_folder){showFolders()},
   Triple("All PDFs",R.drawable.ic_files){showRecent()})
  items.forEachIndexed{i,(label,icon,action)->
   val tile=container().apply{
    gravity=Gravity.CENTER;setPadding(0,dp(14),0,dp(13));background=card(18)
    isClickable=true;contentDescription=label;setOnClickListener{action()}
    addView(Style.iconBadge(this@HomeActivity,icon,p.accent,Style.oval(this@HomeActivity,Style.withAlpha(p.accent,if(p.dark)34 else 26)),42,22))
    addView(text(label,13f,p.text,Style.medium).apply{gravity=Gravity.CENTER;setPadding(0,dp(8),0,0)})
   }
   actions.addView(tile,LinearLayout.LayoutParams(0,-2,1f).apply{rightMargin=if(i<items.size-1)dp(10) else 0})
  }
  root.addView(actions,LinearLayout.LayoutParams(-1,-2))
 }
 private fun section(title:String,action:String,onClick:()->Unit){
  val r=row().apply{setPadding(dp(2),dp(26),0,dp(8))}
  r.addView(Style.label(this,title,p.muted),LinearLayout.LayoutParams(0,-2,1f))
  r.addView(text(action,13.5f,p.accent,Style.medium).apply{gravity=Gravity.CENTER;minHeight=dp(40);setPadding(dp(12),0,dp(2),0);setOnClickListener{onClick()}})
  root.addView(r,LinearLayout.LayoutParams(-1,-2))
 }
 private fun emptyNote(message:String){
  root.addView(text(message,14f,p.muted).apply{
   gravity=Gravity.CENTER;setPadding(dp(16),dp(20),dp(16),dp(20))
   background=Style.rounded(this@HomeActivity,Color.TRANSPARENT,18,p.border,1.2,dashed=true)
  },LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(8)})
 }
 private fun folderRow(f:File,color:Int){
  val item=row().apply{setPadding(dp(14),dp(12),dp(12),dp(12));background=card(18);isClickable=true;setOnClickListener{showFolder(f)}}
  item.addView(Style.iconBadge(this,R.drawable.ic_folder,color,Style.rounded(this,Style.withAlpha(color,if(p.dark)40 else 34),13),44,22))
  val count=f.walkTopDown().count{it.isFile&&it.extension.equals("pdf",true)}
  val words=container().apply{setPadding(dp(14),0,dp(8),0)}
  words.addView(text(f.name,16f,p.text,Style.medium).apply{maxLines=1;ellipsize=TextUtils.TruncateAt.END})
  words.addView(text(if(count==1)"1 document" else "$count documents",12.5f,p.muted).apply{setPadding(0,dp(2),0,0)})
  item.addView(words,LinearLayout.LayoutParams(0,-2,1f))
  item.addView(Style.iconView(this,R.drawable.ic_chevron_right,p.muted),LinearLayout.LayoutParams(dp(20),dp(20)))
  root.addView(item,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(10)})
 }
 /** One recent PDF: a picture of its first page, name and details, the round Upload button, then Rename, Share and Delete. */
 private fun docCard(file:File){
  val item=container().apply{setPadding(dp(14),dp(14),dp(14),dp(12));background=card(22);isClickable=true;setOnClickListener{Documents.open(this@HomeActivity,file)}}
  val top=row()
  val thumbW=dp(54);val thumbH=dp(70)
  val thumb=PdfThumbs.get(file,thumbW)
  val frame=FrameLayout(this).apply{background=Style.rounded(this@HomeActivity,Color.WHITE,9,p.border);clipToOutline=true}
  if(thumb.bitmap!=null)frame.addView(ImageView(this).apply{setImageBitmap(thumb.bitmap);scaleType=ImageView.ScaleType.CENTER_CROP},FrameLayout.LayoutParams(-1,-1))
  else frame.addView(Style.iconView(this,R.drawable.ic_document,Color.rgb(120,130,145)),FrameLayout.LayoutParams(dp(26),dp(26),Gravity.CENTER))
  top.addView(frame,LinearLayout.LayoutParams(thumbW,thumbH))
  val words=container().apply{setPadding(dp(14),0,dp(8),0)}
  words.addView(text(file.nameWithoutExtension,15.5f,p.text,Style.medium).apply{maxLines=2;ellipsize=TextUtils.TruncateAt.END})
  val date=SimpleDateFormat("MMM d, yyyy",Locale.getDefault()).format(Date(file.lastModified()))
  val pages=when(thumb.pages){0->"";1->"  \u00b7  1 page";else->"  \u00b7  ${thumb.pages} pages"}
  words.addView(text(date+pages,12.5f,p.muted).apply{setPadding(0,dp(3),0,0)})
  val folder=folderOf(file).joinToString(" / ")
  if(folder.isNotEmpty())words.addView(row().apply{
   setPadding(0,dp(5),0,0)
   addView(Style.iconView(this@HomeActivity,R.drawable.ic_folder,p.muted),LinearLayout.LayoutParams(dp(13),dp(13)))
   addView(text(folder,12f,p.muted).apply{setPadding(dp(5),0,0,0);maxLines=1;ellipsize=TextUtils.TruncateAt.END})
  })
  top.addView(words,LinearLayout.LayoutParams(0,-2,1f))
  top.addView(uploadButton(file))
  item.addView(top)
  item.addView(View(this).apply{setBackgroundColor(p.border)},LinearLayout.LayoutParams(-1,dp(1).coerceAtLeast(1)).apply{topMargin=dp(12);bottomMargin=dp(10)})
  val actions=row()
  val buttons=listOf(
   Style.button(this,p,"Rename",R.drawable.ic_edit,Style.Kind.SOFT,46,14f){renameDoc(file)},
   Style.button(this,p,"Share",R.drawable.ic_share,Style.Kind.SOFT,46,14f){Documents.share(this,file)},
   Style.button(this,p,"Delete",R.drawable.ic_delete,Style.Kind.DANGER,46,14f){confirmDelete(file)})
  buttons.forEachIndexed{i,b->actions.addView(b,LinearLayout.LayoutParams(0,-2,1f).apply{rightMargin=if(i<buttons.size-1)dp(8) else 0})}
  item.addView(actions,LinearLayout.LayoutParams(-1,-2))
  root.addView(item,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(12)})
 }
 private fun showFolders(){
  val dirs=docsRoot().walkTopDown().filter{it.isDirectory&&it!=docsRoot()}.toList().sortedBy{it.relativeTo(docsRoot()).path.lowercase(Locale.US)}
  val b=android.app.AlertDialog.Builder(this).setTitle("Document folders")
   .setPositiveButton("Close",null)
   .setNeutralButton("New folder"){_,_->newFolder()}
  if(dirs.isEmpty())b.setMessage("No folders yet. Tap New folder to make one, or save a PDF.")
  else b.setItems(dirs.map{it.relativeTo(docsRoot()).path}.toTypedArray()){_,i->showFolder(dirs[i])}
  b.show()
 }
 /** Makes and names a new folder, ready to save into. */
 private fun newFolder(){
  Documents.askNewFolder(this){path->
   Toast.makeText(this,"Folder $path is ready. It's picked for your next save.",Toast.LENGTH_LONG).show()
   render()
  }
 }
 /** Lists the PDFs in one folder; tapping one opens it. */
 private fun showFolder(dir:File){
  val files=dir.walkTopDown().filter{it.isFile&&it.extension.equals("pdf",true)}.toList().sortedByDescending{it.lastModified()}
  showPdfList(dir.relativeTo(docsRoot()).path,files)
 }
 private fun showRecent(){showPdfList("Saved PDFs",allPdfs())}
 /** Tap a PDF to open it; press and hold for Rename and Share. */
 private fun showPdfList(title:String,files:List<File>){
  val b=android.app.AlertDialog.Builder(this).setTitle(title).setPositiveButton("Close",null)
  if(files.isEmpty()){b.setMessage("No PDFs here yet.");b.show();return}
  b.setItems(files.map{it.nameWithoutExtension}.toTypedArray()){_,i->Documents.open(this,files[i])}
  val dialog=b.show()
  dialog.listView?.setOnItemLongClickListener{_,_,i,_->dialog.dismiss();fileActions(files[i]);true}
  Toast.makeText(this,"Tap to open. Press and hold to rename, share, upload or delete.",Toast.LENGTH_SHORT).show()
 }
 private fun fileActions(file:File){
  android.app.AlertDialog.Builder(this).setTitle(file.nameWithoutExtension)
   .setItems(arrayOf("Open","Rename","Share","Upload to my site","Delete")){_,i->when(i){0->Documents.open(this,file);1->renameDoc(file);2->Documents.share(this,file);3->uploadDoc(file);else->confirmDelete(file)}}
   .setNegativeButton("Cancel",null).show()
 }
 private fun folderOf(file:File)=(file.parentFile?:docsRoot()).relativeTo(docsRoot()).path.split('/',File.separatorChar).filter{it.isNotBlank()}
 /** Asks first, then deletes the PDF from the app and from Documents/PacosScanner. */
 private fun confirmDelete(file:File){
  android.app.AlertDialog.Builder(this).setTitle("Delete ${file.nameWithoutExtension}?")
   .setMessage("This removes it from the app and from Documents/PacosScanner on your phone. It can't be undone.")
   .setPositiveButton("Delete"){_,_->
    var phoneOk=true
    val ok=Documents.delete(this,file,folderOf(file)){phoneOk=it}
    val msg=when{
     !ok->"Couldn't delete that document."
     !phoneOk->"Deleted from the app. If a copy is still in Documents/PacosScanner, delete it in My Files."
     else->"Deleted ${file.nameWithoutExtension}"
    }
    Toast.makeText(this,msg,Toast.LENGTH_LONG).show()
    render()
   }
   .setNegativeButton("Cancel",null).show()
 }
 private fun renameDoc(file:File){
  Documents.askName(this,"Rename document",file.nameWithoutExtension,"Rename"){newName->
   val folder=(file.parentFile?:docsRoot()).relativeTo(docsRoot()).path.split('/',File.separatorChar).filter{it.isNotBlank()}
   var phoneOk=true
   val renamed=Documents.rename(this,file,folder,newName){phoneOk=it}
   if(renamed!=null&&renamed!=file)SiteUpload.moveMark(this,file,renamed)
   val msg=when{
    renamed==null->"Couldn't rename that document."
    !phoneOk->"Renamed to ${renamed.nameWithoutExtension} here, but the copy in Documents/PacosScanner kept its old name."
    else->"Renamed to ${renamed.nameWithoutExtension}"
   }
   Toast.makeText(this,msg,Toast.LENGTH_LONG).show()
   render()
  }
 }
 /** The big round upload button on each document: cloud to send, a spinner while sending, a green check once it's on the site. */
 private fun uploadButton(file:File):LinearLayout{
  val uploading=SiteUpload.isUploading(file)
  val onSite=SiteUpload.isUploaded(this,file)&&!uploading
  val label=when{uploading->"Sending";onSite->"On site";else->"Upload"}
  val circle=FrameLayout(this).apply{
   background=Style.touchable(
    if(onSite)Style.oval(this@HomeActivity,p.success) else Style.oval(this@HomeActivity,Style.withAlpha(p.accent,if(p.dark)30 else 22),p.accent,1.5),
    Style.withAlpha(p.accent,70))
   when{
    uploading->addView(ProgressBar(this@HomeActivity).apply{isIndeterminate=true;indeterminateTintList=ColorStateList.valueOf(p.accent)},FrameLayout.LayoutParams(dp(28),dp(28),Gravity.CENTER))
    onSite->addView(Style.iconView(this@HomeActivity,R.drawable.ic_check,Color.WHITE),FrameLayout.LayoutParams(dp(26),dp(26),Gravity.CENTER))
    else->addView(Style.iconView(this@HomeActivity,R.drawable.ic_upload,p.accent),FrameLayout.LayoutParams(dp(28),dp(28),Gravity.CENTER))
   }
  }
  return container().apply{
   gravity=Gravity.CENTER_HORIZONTAL;setPadding(dp(4),0,0,0);minimumWidth=dp(72)
   addView(circle,LinearLayout.LayoutParams(dp(58),dp(58)))
   addView(text(label,11.5f,if(onSite)p.success else p.muted,Style.medium).apply{gravity=Gravity.CENTER;setPadding(0,dp(4),0,0)})
   contentDescription=if(onSite)"Already on your site" else "Upload to your site"
   isEnabled=!uploading
   setOnClickListener{uploadDoc(file)}
   circle.setOnClickListener{uploadDoc(file)}
   circle.isEnabled=!uploading
  }
 }
 /** Sends one saved PDF to the site; pairs first if needed, ignores repeat taps, asks before a second copy. */
 private fun uploadDoc(file:File){
  if(!SiteUpload.isSetUp(this)){SiteUpload.showPairPrompt(this){if(SiteUpload.isSetUp(this))uploadDoc(file)};return}
  if(SiteUpload.isUploading(file)){Toast.makeText(this,"Still uploading ${file.nameWithoutExtension}. One moment.",Toast.LENGTH_SHORT).show();return}
  if(SiteUpload.isUploaded(this,file)){
   android.app.AlertDialog.Builder(this).setTitle("Already on your site")
    .setMessage("${file.nameWithoutExtension} is already uploaded to ${SiteUpload.siteName(this)}. Sending it again saves a second copy there.")
    .setPositiveButton("Keep one copy",null)
    .setNegativeButton("Send again"){_,_->sendDoc(file)}
    .show()
   return
  }
  sendDoc(file)
 }
 private fun sendDoc(file:File){
  SiteUpload.upload(this,file,folderOf(file)){if(!it.busy)Toast.makeText(this,it.message,Toast.LENGTH_LONG).show();render()}
  render()
 }
 private fun showSettings(){
  android.app.AlertDialog.Builder(this).setTitle("Settings")
   .setItems(arrayOf("Appearance","Upload to my site")){_,i->if(i==0)showAppearance() else if(SiteUpload.isSetUp(this))SiteUpload.showSetup(this){render()} else SiteUpload.showPairPrompt(this){render()}}
   .setNegativeButton("Close",null).show()
 }
 private fun showAppearance(){
  val options=arrayOf("Follow phone settings","Dark","Light")
  val selected=when(Style.themeChoice(this)){"dark"->1;"light"->2;else->0}
  android.app.AlertDialog.Builder(this).setTitle("Appearance")
   .setSingleChoiceItems(options,selected){dialog,index->
    Style.setThemeChoice(this,arrayOf("system","dark","light")[index])
    dialog.dismiss();recreate()
   }.setNegativeButton("Cancel",null).show()
 }
}
