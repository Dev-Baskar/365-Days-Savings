package com.baskar.daysavings
import android.app.DatePickerDialog
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private val Blue=Color(0xFF1769E0); private val Green=Color(0xFF159B69); private val Red=Color(0xFFD94A55); private val Muted=Color(0xFF77849A)
class MainActivity:ComponentActivity(){ override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);setContent{SavingsApp()}} }

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun SavingsApp(){
 val ctx= LocalContext.current; val prefs= remember{ctx.getSharedPreferences("savings365",0)}
 var start by remember{mutableStateOf(prefs.getString("start",null)?.let{LocalDate.parse(it)})}
 var entries by remember{mutableStateOf(load(prefs))}; var hidden by remember{mutableStateOf(true)}; var dark by remember{mutableStateOf(false)}
 var selected by remember{mutableIntStateOf(1)}; var amount by remember{mutableStateOf("")}; var add by remember{mutableStateOf(false)}; var chooseDate by remember{mutableStateOf(start==null)}
 val today=LocalDate.now(); val elapsed=start?.let{ChronoUnit.DAYS.between(it,today).toInt()+1}?:0
 val current=elapsed.coerceIn(1,365); val through=if(elapsed<1)0 else elapsed.coerceAtMost(365)
 val total=entries.values.sum(); val balance=total-(1..through).sumOf{it.toLong()}
 val streak=remember(entries,start,today){var d=minOf(elapsed,365);var n=0;while(d>=1&&(entries[d]?:0L)>=d.toLong()){n++;d--};n}
 val completed=entries.count{it.key<=through&&it.value>=it.key.toLong()}; val missed=(1..through).count{(entries[it]?:0L)==0L}; val partial=(1..through).count{(entries[it]?:0L)>0L&&(entries[it]?:0L)<it.toLong()}; val animatedProgress by animateFloatAsState(targetValue=completed/365f,animationSpec=spring(dampingRatio=.82f,stiffness=220f),label="progress")
 MaterialTheme(colorScheme=if(dark) darkColorScheme(primary=Color(0xFF78A8FF),surface=Color(0xFF1B2638),background=Color(0xFF101827)) else lightColorScheme(primary=Blue,surface=Color.White,background=Color(0xFFF4F7FC))){
 Scaffold(containerColor=MaterialTheme.colorScheme.background,topBar={TopAppBar(title={Column{Text("365 Days Savings",fontWeight=FontWeight.Bold);Text(if(start==null)"Your savings journey" else "Day $current of 365",fontSize=12.sp,color=Muted)}},actions={IconButton(onClick={dark=!dark}){Icon(if(dark)Icons.Default.LightMode else Icons.Default.DarkMode,"Theme")};IconButton(onClick={chooseDate=true}){Icon(Icons.Default.CalendarMonth,"Start date")}},colors=TopAppBarDefaults.topAppBarColors(containerColor=MaterialTheme.colorScheme.background))}){pad->
 LazyColumn(Modifier.fillMaxSize().padding(pad).padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(14.dp),contentPadding=PaddingValues(top=8.dp,bottom=28.dp)){
 item{Card(shape=RoundedCornerShape(24.dp),elevation=CardDefaults.cardElevation(2.dp)){Column(Modifier.padding(20.dp)){
 Row(verticalAlignment=Alignment.CenterVertically){Text("TOTAL SAVED",color=Muted,fontSize=11.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.weight(1f));IconButton(onClick={hidden=!hidden}){Icon(if(hidden)Icons.Default.VisibilityOff else Icons.Default.Visibility,"Show/hide")}}
 Text(if(hidden)"₹ ••••••" else "₹ "+ "%,d".format(total),fontSize=32.sp,fontWeight=FontWeight.ExtraBold)
 Spacer(Modifier.height(16.dp));Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){Metric("SAVINGS BALANCE",(if(balance>=0)"+" else "−")+"₹ "+ "%,d".format(kotlin.math.abs(balance)),if(balance>=0)Green else Red,Modifier.weight(1f));Metric("CURRENT STREAK","🔥 $streak days",Blue,Modifier.weight(1f))}
 }}}
 item{Card(shape=RoundedCornerShape(20.dp)){Column(Modifier.padding(18.dp)){Row{Text("Your progress",fontWeight=FontWeight.Bold,fontSize=17.sp);Spacer(Modifier.weight(1f));Text("${completed*100/365}%",color=Blue,fontWeight=FontWeight.Bold)};Spacer(Modifier.height(10.dp));LinearProgressIndicator(progress={animatedProgress},modifier=Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(10.dp)));Spacer(Modifier.height(12.dp));Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Stat("Completed",completed,Green);Stat("Partial",partial,Blue);Stat("Missed",missed,Red);Stat("Remaining",365-completed,Muted)}}}}
 item{Row(verticalAlignment=Alignment.CenterVertically){Text("Daily challenge",fontSize=19.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.weight(1f));Text("Day 1 – 365",color=Muted,fontSize=12.sp)}}
 if(start==null)item{Button(onClick={chooseDate=true},modifier=Modifier.fillMaxWidth()){Text("Choose challenge start date")}}
 items((1..365).toList(),key={it}){day->
 val saved=entries[day]?:0L;val future=start==null||day>through;val isToday=day==current&&elapsed in 1..365
 DayCard(day,saved,isToday,future,start?.plusDays((day-1).toLong())?.toString()?: "Choose start date",
 onSave={if(!future&&saved==0L){entries=entries+(day to day.toLong());save(prefs,entries)}},
 onAdd={selected=day;amount="";add=true})
 }
 }
 }}
 if(chooseDate){val init=start?:today;DatePickerDialog(ctx,{_,y,m,d->val chosen=LocalDate.of(y,m+1,d);start=chosen;prefs.edit().putString("start",chosen.toString()).apply();chooseDate=false},init.year,init.monthValue-1,init.dayOfMonth).apply{setOnCancelListener{chooseDate=false}}.show()}
 if(add)AlertDialog(onDismissRequest={add=false},title={Text("Add savings — Day $selected",fontWeight=FontWeight.Bold)},text={Column{Text("Enter any amount — even less than the ₹$selected target. You can add more later.",color=Muted);Spacer(Modifier.height(8.dp));OutlinedTextField(value=amount,onValueChange={amount=it.filter(Char::isDigit)},label={Text("Amount to add (₹)")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true)}},confirmButton={TextButton(onClick={val v=amount.toLongOrNull();if(v!=null&&v>0L){entries=entries+(selected to ((entries[selected]?:0L)+v));save(prefs,entries);add=false}}){Text("Add amount")}},dismissButton={TextButton(onClick={add=false}){Text("Cancel")}})
 }
@Composable fun Metric(label:String,value:String,color:Color,modifier:Modifier){Column(modifier.clip(RoundedCornerShape(16.dp)).background(color.copy(alpha=.09f)).padding(12.dp)){Text(label,fontSize=9.sp,color=Muted,fontWeight=FontWeight.Bold);Spacer(Modifier.height(6.dp));Text(value,fontWeight=FontWeight.Bold,color=color,fontSize=18.sp)}}
@Composable fun Stat(label:String,value:Int,color:Color){Column{Text(value.toString(),fontWeight=FontWeight.Bold,color=color,fontSize=17.sp);Text(label,fontSize=10.sp,color=Muted)}}
@Composable fun DayCard(day:Int,saved:Long,today:Boolean,future:Boolean,date:String,onSave:()->Unit,onAdd:()->Unit){
 val done=saved>=day.toLong();val partial=saved>0L&&!done;val accent=when{done->Green;partial->Blue;future->Muted;today->Blue;else->Red}
 Card(shape=RoundedCornerShape(18.dp),border=if(today)BorderStroke(1.5.dp,Blue)else null){Column(Modifier.padding(14.dp)){
 Row(verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(accent.copy(alpha=.12f)),contentAlignment=Alignment.Center){AnimatedContent(done,transitionSpec={fadeIn(tween(180)) togetherWith fadeOut(tween(100))},label="done"){if(it)Icon(Icons.Default.Check,"Completed",tint=Green)else Text(day.toString(),fontWeight=FontWeight.Bold,color=accent)}}
 Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)){Text("Day $day",fontWeight=FontWeight.Bold);Text(date,fontSize=11.sp,color=Muted)}
 Column(horizontalAlignment=Alignment.End){Text("Target ₹$day",fontWeight=FontWeight.SemiBold,fontSize=13.sp);Text(if(done)"Target reached · ₹$saved" else if(partial)"Saved ₹$saved / ₹$day" else if(future)"Upcoming" else if(today)"Today" else "Not saved",fontSize=11.sp,color=accent,fontWeight=FontWeight.Bold)}
 }
 if(!future){Spacer(Modifier.height(12.dp));if(saved==0L){Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Button(onClick=onSave,modifier=Modifier.weight(1f),contentPadding=PaddingValues(vertical=9.dp),shape=RoundedCornerShape(12.dp)){Text("Save ₹$day",fontSize=12.sp)};OutlinedButton(onClick=onAdd,modifier=Modifier.weight(1f),contentPadding=PaddingValues(vertical=9.dp),shape=RoundedCornerShape(12.dp)){Text("Add Any Amount",fontSize=12.sp)}}}else{OutlinedButton(onClick=onAdd,modifier=Modifier.fillMaxWidth(),contentPadding=PaddingValues(vertical=9.dp),shape=RoundedCornerShape(12.dp)){Text("Add More Savings",fontSize=12.sp)}};if(partial){Spacer(Modifier.height(6.dp));Text("₹${day.toLong()-saved} more to reach this day’s target",color=Muted,fontSize=11.sp)}}
 }}
}
private fun load(p:android.content.SharedPreferences): Map<Int,Long> {
 val raw=p.getString("entries","") ?: ""
 return raw.split(",").mapNotNull { item ->
  val parts=item.split(":")
  if(parts.size==2) {
   val day=parts[0].toIntOrNull()
   val value=parts[1].toLongOrNull()
   if(day!=null && value!=null) day to value else null
  } else null
 }.toMap()
}
private fun save(p:android.content.SharedPreferences,e:Map<Int,Long>){
 val data=e.toSortedMap().entries.joinToString(",") { "${it.key}:${it.value}" }
 p.edit().putString("entries",data).apply()
}