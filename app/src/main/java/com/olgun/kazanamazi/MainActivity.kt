package com.olgun.kazanamazi

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import kotlinx.coroutines.withTimeoutOrNull
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import org.json.JSONArray
import org.json.JSONObject

private val green=Color(0xFF006B45)
private val lightGreen=Color(0xFFFFD9D9)
private val prayers=listOf("Sabah","Öğle","İkindi","Akşam","Yatsı","Vitir")
private data class Goal(val id:Long,val title:String,val remaining:List<Int>)
private class Store(private val activity:ComponentActivity){
 private val prefs=activity.getSharedPreferences("prayer_data",0)
 fun read():Pair<List<Int>,List<Goal>> {
  return try {
   val root=JSONObject(prefs.getString("data","{}") ?: "{}")
   val debts=root.optJSONArray("debts") ?: JSONArray()
   val goals=root.optJSONArray("goals") ?: JSONArray()
   (0..5).map{debts.optInt(it,0)} to (0 until goals.length()).map { i ->
    val g=goals.getJSONObject(i)
    val remaining=g.optJSONArray("remaining")
    val values=if(remaining!=null) (0..5).map{remaining.optInt(it,0)} else {
     val daily=g.optJSONArray("daily") ?: JSONArray()
     val done=g.optJSONArray("done") ?: JSONArray()
     val days=g.optInt("days",0)
     (0..5).map{(days*daily.optInt(it,0)-done.optInt(it,0)).coerceAtLeast(0)}
    }
    Goal(g.optLong("id",i.toLong()),g.optString("title","Nafile"),values)
   }
  } catch (_:Exception){List(6){0} to emptyList()}
 }
 fun save(debts:List<Int>,goals:List<Goal>){
  val root=JSONObject().put("debts",JSONArray(debts))
  val arr=JSONArray()
  goals.forEach{arr.put(JSONObject().put("id",it.id).put("title",it.title).put("remaining",JSONArray(it.remaining)))}
  root.put("goals",arr)
  prefs.edit().putString("data",root.toString()).apply()
 }
 fun export():String=prefs.getString("data","{}") ?: "{}"
 fun importText(text:String):Pair<List<Int>,List<Goal>> {
  val root=JSONObject(text)
  val ds=root.getJSONArray("debts")
  val gs=root.getJSONArray("goals")
  require(ds.length()==6 && gs.length()<=1000)
  val debts=(0..5).map{val v=ds.getInt(it);require(v>=0);v}
  val goals=(0 until gs.length()).map { i ->
   val g=gs.getJSONObject(i)
   val values=g.getJSONArray("remaining")
   require(values.length()==6)
   val remaining=(0..5).map{val v=values.getInt(it);require(v>=0);v}
   val title=g.getString("title").trim()
   require(title.isNotEmpty())
   Goal(g.getLong("id"),title,remaining)
  }
  save(debts,goals)
  return debts to goals
 }
}
class MainActivity:ComponentActivity(){
 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState)
  val store=Store(this)
  setContent {
   val initial=remember{store.read()}
   val backupLauncher=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")){uri->
    if(uri!=null) try { contentResolver.openOutputStream(uri)?.use{it.write(store.export().toByteArray(Charsets.UTF_8))} } catch (_:Exception){}
   }
   var importedData by remember{mutableStateOf<Pair<List<Int>,List<Goal>>?>(null)}
   val importLauncher=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
    if(uri!=null) try {
     val content=contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use{it.readText()}
     if(content!=null) importedData=store.importText(content)
    } catch (_:Exception){}
   }
   var debts by remember{mutableStateOf(initial.first)}
   var goals by remember{mutableStateOf(initial.second)}
   LaunchedEffect(importedData){importedData?.let{debts=it.first;goals=it.second}}
   var expanded by remember{mutableStateOf<Long?>(null)}
   var dialog by remember{mutableStateOf("")}
   var target by remember{mutableStateOf<Long?>(null)}
   var prayer by remember{mutableIntStateOf(0)}
   var title by remember{mutableStateOf("")}
   var amount by remember{mutableStateOf("")}
   var confirm by remember{mutableIntStateOf(0)}
   fun persist(d:List<Int> = debts,g:List<Goal> = goals){debts=d;goals=g;store.save(d,g)}
   fun open(kind:String,id:Long?=null,index:Int=0){
    dialog=kind;target=id;prayer=index;amount="";confirm=0
    title=goals.find{it.id==id}?.title ?: ""
     if(kind=="rename") amount=goals.find{it.id==id}?.remaining?.firstOrNull()?.toString() ?: "0"
   }
   MaterialTheme(colorScheme=lightColorScheme(primary=green)){
    Column(Modifier.fillMaxSize().background(Color.White).statusBarsPadding()){
     Box(Modifier.fillMaxWidth().padding(horizontal=10.dp,vertical=5.dp).background(green,RoundedCornerShape(16.dp)).padding(vertical=10.dp),contentAlignment=Alignment.Center){
      Text("Namaz Borcu",color=Color.White,fontSize=22.sp,fontWeight=FontWeight.Bold,
       modifier=Modifier.pointerInput(Unit){
        var tapCount=0
        var lastTap=0L
        awaitEachGesture {
         awaitFirstDown(requireUnconsumed=false)
         val released=withTimeoutOrNull(3000L){waitForUpOrCancellation()}
         if(released==null){
          tapCount=0
          try {
           val vibrator=getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
           if(vibrator.hasVibrator()) vibrator.vibrate(VibrationEffect.createOneShot(35L,VibrationEffect.DEFAULT_AMPLITUDE))
          } catch (_:Exception){}
          importLauncher.launch(arrayOf("text/plain","application/json","*/*"))
          waitForUpOrCancellation()
         } else {
          val now=SystemClock.uptimeMillis()
          tapCount=if(now-lastTap<=650L)tapCount+1 else 1
          lastTap=now
          if(tapCount>=3){
           tapCount=0
           try {
            val vibrator=getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if(vibrator.hasVibrator()) vibrator.vibrate(VibrationEffect.createOneShot(35L,VibrationEffect.DEFAULT_AMPLITUDE))
           } catch (_:Exception){}
           backupLauncher.launch("Namaz-Borcu.txt")
          }
         }
        }
       })
     }
     LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal=14.dp),contentPadding=PaddingValues(vertical=16.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
      item {Text("Nafile Namazı",modifier=Modifier.fillMaxWidth(),textAlign=TextAlign.Center,fontSize=20.sp,fontWeight=FontWeight.Bold,color=Color(0xFFC62828))}
      items(goals.size){i->
       val g=goals[i]
       Column {
        Row(Modifier.fillMaxWidth().pointerInput(g.id){awaitEachGesture {
          awaitFirstDown(requireUnconsumed=false)
          val released=withTimeoutOrNull(3000L){waitForUpOrCancellation()}
          if(released==null){
           try {
            val vibrator=getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if(vibrator.hasVibrator()) vibrator.vibrate(VibrationEffect.createOneShot(35L,VibrationEffect.DEFAULT_AMPLITUDE))
           } catch (_:Exception){}
           open("delete",g.id)
           waitForUpOrCancellation()
          } else {
           expanded=if(expanded==g.id)null else g.id
          }
         }}.padding(vertical=5.dp),
         verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
         Text(g.title,fontWeight=FontWeight.SemiBold,color=Color.Black,modifier=Modifier.weight(1f))
         Text("${g.remaining.sum()}  ${if(expanded==g.id)"▴" else "▾"}",color=Color.Black)
        }
        if(expanded==g.id){
         Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
          Box(Modifier.pointerInput(g.id){awaitEachGesture {
            awaitFirstDown(requireUnconsumed=false)
            val released=withTimeoutOrNull(3000L){waitForUpOrCancellation()}
            if(released==null){
             try {
              val vibrator=getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
              if(vibrator.hasVibrator()) vibrator.vibrate(VibrationEffect.createOneShot(35L,VibrationEffect.DEFAULT_AMPLITUDE))
             } catch (_:Exception){}
             open("rename",g.id)
             waitForUpOrCancellation()
            }
           }}.padding(10.dp)){Text("İsmi Düzenle",color=Color.Black,fontSize=14.sp)}
         }
         prayers.forEachIndexed{j,p->
          PrayerRow(p,g.remaining[j]){open("nafileDone",g.id,j)}
         }
        }
        HorizontalDivider(color=Color(0xFFE5E7EB))
       }
      }
      item {
       Button(onClick={open("add")},shape=RoundedCornerShape(24.dp),
        colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFC62828),contentColor=Color.White),
        contentPadding=PaddingValues(horizontal=9.dp,vertical=0.dp),
        modifier=Modifier.height(28.dp)){
        Text("Nafile Ekle",fontSize=13.sp)
       }
      }
      item {Spacer(Modifier.height(28.dp));Text("Kaza Namazı",modifier=Modifier.fillMaxWidth(),textAlign=TextAlign.Center,fontSize=20.sp,fontWeight=FontWeight.Bold,color=Color(0xFF1976D2))}
      item {
       Column {
        prayers.forEachIndexed{i,p->PrayerRow(p,debts[i]){open("kazaDone",null,i)}}
        Box(Modifier.padding(top=5.dp).background(Color(0xFF1976D2),RoundedCornerShape(18.dp))
         .pointerInput(Unit){awaitEachGesture {
          awaitFirstDown(requireUnconsumed=false)
          val released=withTimeoutOrNull(3000L){waitForUpOrCancellation()}
          if(released==null){
           try {
            val vibrator=getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if(vibrator.hasVibrator()) vibrator.vibrate(VibrationEffect.createOneShot(35L,VibrationEffect.DEFAULT_AMPLITUDE))
           } catch (_:Exception){}
           open("kazaSet")
           waitForUpOrCancellation()
          }
         }}.padding(horizontal=10.dp,vertical=5.dp)){
         Text("Borç Gir",fontSize=12.sp,color=Color.White)
        }
        Spacer(Modifier.height(12.dp))
        Text("Muhammed Yusuf OLGUN",modifier=Modifier.fillMaxWidth(),textAlign=TextAlign.Center,fontSize=11.sp,color=Color(0xFFD6D9DC))
       }
      }
     }

    }
    if(dialog.isNotEmpty()){
     val kind=dialog
     AlertDialog(onDismissRequest={dialog="";confirm=0},
      title={Text(when(kind){"add"->"Nafile Ekle";"rename"->"Başlığı Düzenle";"delete"->"Başlığı Sil";"setGoal","kazaSet"->"Borç Gir";else->"Kılınan Namaz"})},
      text={
       Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
        if(kind=="add"||kind=="rename"){
         OutlinedTextField(title,{title=it},label={Text("Başlık")},singleLine=true)
        }
        if(kind=="add"||kind=="rename"||kind=="setGoal"||kind=="kazaSet"||kind=="nafileDone"||kind=="kazaDone"){
         OutlinedTextField(amount,{amount=it.filter(Char::isDigit)},label={Text(if(kind.endsWith("Done"))"Kılınan adet" else "Borç")},singleLine=true,
          keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
        }
        if(kind=="delete") Text("Bu başlık ve tüm borç kayıtları silinecek.")
        if(confirm==1) Text("İşlemi ikinci kez onaylayın.",color=green,fontWeight=FontWeight.Bold)
       }
      },
      confirmButton={
       TextButton(onClick={
        val n=amount.toIntOrNull()
        val valid=when(kind){"add"->title.isNotBlank() && n!=null && n>=0;"rename"->title.isNotBlank() && n!=null && n>=0;"delete"->true;else->n!=null && n>=0}
        if(valid){
         if(confirm==0){confirm=1}
         else {
          when(kind){
           "add"->{val id=System.currentTimeMillis();persist(g=goals+Goal(id,title.trim(),List(6){n!!}));expanded=id}
           "rename"->persist(g=goals.map{if(it.id==target)it.copy(title=title.trim(),remaining=List(6){n!!}) else it})
           "delete"->{persist(g=goals.filterNot{it.id==target});expanded=null}
           "setGoal"->persist(g=goals.map{if(it.id==target)it.copy(remaining=List(6){n!!}) else it})
           "kazaSet"->persist(d=List(6){n!!})
           "nafileDone"->persist(g=goals.map{g->if(g.id==target)g.copy(remaining=g.remaining.toMutableList().also{it[prayer]=(it[prayer]-n!!).coerceAtLeast(0)}) else g})
           "kazaDone"->persist(d=debts.toMutableList().also{it[prayer]=(it[prayer]-n!!).coerceAtLeast(0)})
          }
          dialog="";confirm=0
         }
        }
       }){Text(if(confirm==0)"Onayla" else "İkinci Onay")}
      },
      dismissButton={TextButton(onClick={dialog="";confirm=0}){Text("İptal")}}
     )
    }
   }
  }
 }
}
@Composable private fun PrayerRow(name:String,count:Int,onClick:()->Unit){
 Row(Modifier.fillMaxWidth().clickable(onClick=onClick).padding(horizontal=10.dp,vertical=6.dp),
  horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
  Text(name,color=Color.Black)
  Text(count.toString(),fontWeight=FontWeight.Bold,color=Color.Black)
 }
 HorizontalDivider(color=Color(0xFFF0F0F0))
}
