package com.olgun.kazanamazi

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import org.json.JSONArray
import org.json.JSONObject

private val green = Color(0xFF006B45)
private val prayers = listOf("Sabah", "Öğle", "İkindi", "Akşam", "Yatsı", "Vitir")
private data class Goal(val id: Long, val title: String, val days: Int, val daily: List<Int>, val done: List<Int>)
private class Store(private val activity: Activity) {
 private val prefs = activity.getSharedPreferences("prayer_data",0)
 fun read(): Pair<List<Int>,List<Goal>> {
  return try {
   val root=JSONObject(prefs.getString("data","{}") ?: "{}")
   val debts=root.optJSONArray("debts") ?: JSONArray()
   val debt=(0..5).map { debts.optInt(it,0) }
   val arr=root.optJSONArray("goals") ?: JSONArray()
   val goals=(0 until arr.length()).map { i ->
    val g=arr.getJSONObject(i); val d=g.getJSONArray("daily"); val c=g.getJSONArray("done")
    Goal(g.getLong("id"),g.getString("title"),g.getInt("days"),(0..5).map{d.optInt(it)},(0..5).map{c.optInt(it)})
   }
   debt to goals
  } catch (_:Exception) { List(6){0} to emptyList() }
 }
 fun save(debts:List<Int>,goals:List<Goal>) {
  val root=JSONObject();root.put("debts",JSONArray(debts))
  val arr=JSONArray()
  goals.forEach { g -> arr.put(JSONObject().put("id",g.id).put("title",g.title).put("days",g.days).put("daily",JSONArray(g.daily)).put("done",JSONArray(g.done))) }
  root.put("goals",arr)
  prefs.edit().putString("data",root.toString()).apply()
 }
}
class MainActivity: ComponentActivity() {
 override fun onCreate(savedInstanceState:Bundle?) {super.onCreate(savedInstanceState)
  val store=Store(this)
  setContent {
   val initial=remember { store.read() }
   var debts by remember { mutableStateOf(initial.first) }
   var goals by remember { mutableStateOf(initial.second) }
   var page by remember { mutableStateOf("Ana Sayfa") }
   var editing by remember { mutableStateOf<Long?>(null) }
   var title by remember { mutableStateOf("") }
   var days by remember { mutableStateOf("30") }
   var daily by remember { mutableStateOf(List(6){1}) }
   var selected by remember { mutableIntStateOf(0) }
   var amount by remember { mutableStateOf("1") }
   var action by remember { mutableStateOf("Borç Ekle") }
   var confirmDelete by remember { mutableStateOf<Long?>(null) }
   fun persist(d:List<Int> = debts,g:List<Goal> = goals){ debts=d;goals=g;store.save(d,g) }
   MaterialTheme(colorScheme=lightColorScheme(primary=green)) {
    Column(Modifier.fillMaxSize().background(Color(0xFFF4F8F5))) {
     Column(Modifier.fillMaxWidth().background(green).padding(18.dp)) {
      Text("☪ Kaza Namazı",fontSize=24.sp,color=Color.White,fontWeight=FontWeight.Bold)
      Text(page,color=Color.White)
     }
     LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
      when(page) {
       "Ana Sayfa" -> {
        item { Panel("Nafile Hedefleri (Kaza Borcundan Ayrı)") {
         if(goals.isEmpty()) Text("Henüz nafile hedefi yok.")
         goals.forEach { g ->
          val total=g.days*g.daily.sum(); val completed=g.done.sum()
          Text(g.title,fontWeight=FontWeight.Bold)
          Text("$completed / $total tamamlandı")
          if(total>0) LinearProgressIndicator(progress={completed.toFloat()/total},modifier=Modifier.fillMaxWidth())
          Spacer(Modifier.height(8.dp))
         }
         Button(onClick={editing=null;title="";days="30";daily=List(6){1};page="Hedef Düzenle"}){Text("+ Nafile Hedefi Ekle")}
        } }
        item { Panel("Kaza Namazı Borçları") {
         prayers.forEachIndexed { i,p -> Row(Modifier.fillMaxWidth().padding(5.dp),horizontalArrangement=Arrangement.SpaceBetween) { Text(p);Text("${debts[i]}",fontWeight=FontWeight.Bold) } }
         Text("Toplam kalan: ${debts.sum()} namaz",color=green,fontWeight=FontWeight.Bold)
         Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
          Button(onClick={action="Borç Ekle";page="Kaza İşlemi"},modifier=Modifier.weight(1f)){Text("Borç Ekle")}
          Button(onClick={action="Kılınan Ekle";page="Kaza İşlemi"},modifier=Modifier.weight(1f)){Text("Kılınan Ekle")}
         }
        } }
        
       }
       "Kaza İşlemi" -> {
        item { Panel(action) {
         prayers.forEachIndexed { i,p -> Row(verticalAlignment=Alignment.CenterVertically) {
          RadioButton(selected==i,onClick={selected=i});Text(p)
         } }
         OutlinedTextField(value=amount,onValueChange={amount=it.filter(Char::isDigit)},label={Text("Namaz adedi")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
         Button(onClick={
          val n=(amount.toIntOrNull() ?: 0).coerceAtLeast(0)
          if(n>0){persist(debts.toMutableList().also { it[selected]=if(action=="Borç Ekle") it[selected]+n else (it[selected]-n).coerceAtLeast(0) });page="Ana Sayfa"}
         }) { Text("Kaydet") }
        } }
       }
       "Başlıklar" -> {
        items(goals,key={it.id}) { g -> Panel(g.title) {
         Text("${g.days} gün • ${g.done.sum()} / ${g.days*g.daily.sum()} tamamlandı")
         Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
          Button(onClick={editing=g.id;title=g.title;days=g.days.toString();daily=g.daily;page="Hedef Düzenle"}){Text("Düzenle")}
          OutlinedButton(onClick={confirmDelete=g.id}){Text("Sil")}
         }
         if(confirmDelete==g.id) {
          Text("Bu başlık ve tüm ilerleme kayıtları silinsin mi?")
          Button(onClick={persist(g=goals.filterNot{it.id==g.id});confirmDelete=null}){Text("Silmeyi Onayla")}
          TextButton(onClick={confirmDelete=null}){Text("Vazgeç")}
         }
        } }
        item { Button(onClick={editing=null;title="";days="30";daily=List(6){1};page="Hedef Düzenle"}){Text("+ Yeni Başlık")} }
       }
       "Hedef Düzenle" -> {
        item { Panel("Nafile Niyeti / Hedefi") {
         OutlinedTextField(value=title,onValueChange={title=it},label={Text("Başlık (örn. Maaşa Zam Niyeti)")},modifier=Modifier.fillMaxWidth())
         OutlinedTextField(value=days,onValueChange={days=it.filter(Char::isDigit)},label={Text("Gün sayısı")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
         prayers.forEachIndexed { i,p ->
          Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
           Text(p); Row(verticalAlignment=Alignment.CenterVertically) {
            IconButton(onClick={daily=daily.toMutableList().also{it[i]=(it[i]-1).coerceAtLeast(0)}}){Text("−")}
            Text("${daily[i]}")
            IconButton(onClick={daily=daily.toMutableList().also{it[i]++}}){Text("+")}
           }
          }
         }
         Text("Toplam hedef: ${(days.toIntOrNull() ?: 0)*daily.sum()} namaz")
         Button(onClick={
          val n=days.toIntOrNull() ?: 0
          if(title.isNotBlank() && n>0 && daily.sum()>0) {
           val old=goals.find{it.id==editing}
           val goal=Goal(editing ?: System.currentTimeMillis(),title.trim(),n,daily,old?.done?.mapIndexed{i,v->v.coerceAtMost(n*daily[i])} ?: List(6){0})
           persist(g=if(old==null) goals+goal else goals.map{if(it.id==old.id)goal else it});page="Başlıklar"
          }
         }){Text("Kaydet")}
        } }
       }
       "Nafile Kılınan" -> {
        items(goals,key={it.id}) { g -> Panel(g.title) {
         prayers.forEachIndexed { i,p ->
          val limit=g.days*g.daily[i]
          if(limit>0) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
           Text("$p: ${g.done[i]} / $limit")
           Button(onClick={
            val updated=g.copy(done=g.done.toMutableList().also{it[i]=(it[i]+1).coerceAtMost(limit)})
            persist(g=goals.map{if(it.id==g.id)updated else it})
           },enabled=g.done[i]<limit){Text("+1")}
           TextButton(onClick={
            val updated=g.copy(done=g.done.toMutableList().also{it[i]=(it[i]-1).coerceAtLeast(0)})
            persist(g=goals.map{if(it.id==g.id)updated else it})
           }){Text("−1")}
          }
         }
        } }
       }
      }
     }
     Row(Modifier.fillMaxWidth().background(Color.White).horizontalScroll(rememberScrollState()).padding(6.dp),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
      listOf("Ana Sayfa","Nafile Kılınan","Başlıklar").forEach { name ->
       TextButton(onClick={page=name}){Text(name,fontSize=13.sp)}
      }
     }
    }
   }
  }
 }
}
@Composable private fun Panel(title:String,content:@Composable ColumnScope.()->Unit) {
 Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(16.dp),colors=CardDefaults.cardColors(containerColor=Color.White)) {
  Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
   Text(title,color=green,fontSize=19.sp,fontWeight=FontWeight.Bold)
   content()
  }
 }
}