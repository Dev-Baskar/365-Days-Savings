package com.baskar.daysavings

import android.app.DatePickerDialog
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private val Blue = Color(0xFF1769E0)
private val Green = Color(0xFF159B69)
private val Red = Color(0xFFD94A55)
private val Muted = Color(0xFF77849A)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SavingsApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavingsApp() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("savings365", 0) }
    var name by remember { mutableStateOf(prefs.getString("name", "") ?: "") }
    var start by remember { mutableStateOf(prefs.getString("start", null)?.let { LocalDate.parse(it) }) }
    var entries by remember { mutableStateOf(load(prefs)) }
    var introSeen by remember { mutableStateOf(prefs.getBoolean("introSeen", false)) }
    var setupStep by remember { mutableIntStateOf(if (!introSeen) 0 else if (name.isBlank()) 1 else if (start == null) 2 else 3) }
    var nameInput by remember { mutableStateOf(name) }
    var dark by remember { mutableStateOf(false) }
    var hidden by remember { mutableStateOf(true) }
    var showHistory by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    var amountInput by remember { mutableStateOf("") }
    var successAmount by remember { mutableLongStateOf(0L) }
    var showSuccess by remember { mutableStateOf(false) }

    val today = LocalDate.now()
    val elapsed = start?.let { ChronoUnit.DAYS.between(it, today).toInt() + 1 } ?: 0
    val currentDay = elapsed.coerceIn(1, 365)
    val through = if (elapsed < 1) 0 else elapsed.coerceAtMost(365)
    val closedThrough = (elapsed - 1).coerceIn(0, 365)
    val total = entries.values.sum()
    val balance = total - (1..through).sumOf { it.toLong() }
    val completed = entries.count { it.key <= through && it.value >= it.key.toLong() }
    val partial = (1..closedThrough).count { (entries[it] ?: 0L) in 1 until it.toLong() }
    val missed = (1..closedThrough).count { (entries[it] ?: 0L) < it.toLong() }
    val streak = remember(entries, elapsed) {
        var d = minOf(elapsed, 365); var count = 0
        while (d >= 1 && (entries[d] ?: 0L) >= d.toLong()) { count++; d-- }
        count
    }
    val progress by animateFloatAsState(completed / 365f, spring(dampingRatio = .82f), label = "progress")

    MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = Color(0xFF78A8FF), surface = Color(0xFF1B2638), background = Color(0xFF101827)) else lightColorScheme(primary = Blue, surface = Color.White, background = Color(0xFFF4F7FC))) {
        if (setupStep < 3) {
            SetupScreen(
                step = setupStep,
                name = nameInput,
                onNameChange = { nameInput = it },
                onAgree = { introSeen = true; prefs.edit().putBoolean("introSeen", true).apply(); setupStep = 1 },
                onNameNext = {
                    if (nameInput.isNotBlank()) {
                        name = nameInput.trim()
                        prefs.edit().putString("name", name).apply()
                        setupStep = 2
                    }
                },
                onDate = {
                    val chosen = it
                    start = chosen
                    entries = emptyMap()
                    prefs.edit().putString("start", chosen.toString()).putString("entries", "").apply()
                    setupStep = 3
                }
            )
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    TopAppBar(
                        title = { Column {
                            Text("365 Days Savings", fontWeight = FontWeight.Bold)
                            Text("Welcome, $name", fontSize = 12.sp, color = Muted)
                        } },
                        actions = { IconButton(onClick = { dark = !dark }) { Icon(if (dark) Icons.Default.LightMode else Icons.Default.DarkMode, "Theme") } },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                    )
                }
            ) { padding ->
                LazyColumn(
                    Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp)
                ) {
                    item {
                        Card(shape = RoundedCornerShape(24.dp), elevation = CardDefaults.cardElevation(2.dp), modifier = Modifier.animateContentSize(spring(dampingRatio = .72f))) {
                            Column(Modifier.padding(20.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("TOTAL SAVED", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.weight(1f))
                                    IconButton(onClick = { hidden = !hidden }) { Icon(if (hidden) Icons.Default.VisibilityOff else Icons.Default.Visibility, "Show or hide total") }
                                }
                                Text(if (hidden) "₹ ••••••" else "₹ " + "%,d".format(total), fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
                                Spacer(Modifier.height(16.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Metric("SAVINGS BALANCE", (if (balance >= 0) "+" else "−") + "₹ " + "%,d".format(kotlin.math.abs(balance)), if (balance >= 0) Green else Red, Modifier.weight(1f))
                                    Metric("CURRENT STREAK", "🔥 $streak days", Blue, Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    item {
                        Card(shape = RoundedCornerShape(20.dp), modifier = Modifier.animateContentSize(spring(dampingRatio = .72f))) {
                            Column(Modifier.padding(18.dp)) {
                                Row {
                                    Text("Your progress", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                    Spacer(Modifier.weight(1f))
                                    val animatedPercent by animateIntAsState(completed * 100 / 365, tween(700, easing = FastOutSlowInEasing), label = "percent")
                                    Text("$animatedPercent%", color = Blue, fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.height(10.dp))
                                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(10.dp)), trackColor = Blue.copy(alpha = .10f))
                                Spacer(Modifier.height(12.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Stat("Completed", completed, Green); Stat("Partial", partial, Blue); Stat("Missed", missed, Red); Stat("Remaining", 365 - completed, Muted)
                                }
                            }
                        }
                    }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Daily challenge", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = { showHistory = true }) { Icon(Icons.Default.History, "Savings history", tint = Blue) }
                        }
                    }
                    item {
                        if (elapsed < 1) {
                            InfoCard("Your challenge starts on ${start}. Get ready for Day 1!")
                        } else if (elapsed > 365) {
                            InfoCard("Your 365-day savings challenge is complete. Well done, $name!")
                        } else {
                            val saved = entries[currentDay] ?: 0L
                            DayCard(currentDay, saved, today = true, onSave = {
                                if (saved < currentDay) {
                                    val newValue = currentDay.toLong()
                                    entries = entries + (currentDay to newValue); save(prefs, entries)
                                    successAmount = newValue - saved; showSuccess = true
                                }
                            }, onAdd = { amountInput = ""; showAdd = true })
                        }
                    }
                    item {
                        Text("Only today’s challenge is shown here. Open History to review previous days.", color = Muted, fontSize = 12.sp)
                    }
                }
            }
        }

        if (showAdd) {
            AlertDialog(
                onDismissRequest = { showAdd = false },
                title = { Text("Add savings — Day $currentDay", fontWeight = FontWeight.Bold) },
                text = { Column {
                    Text("Enter any amount. It will be added to the amount already saved today.", color = Muted)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(amountInput, { amountInput = it.filter(Char::isDigit) }, label = { Text("Amount to add (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                } },
                confirmButton = {
                    TextButton(onClick = {
                        val value = amountInput.toLongOrNull()
                        val already = entries[currentDay] ?: 0L
                        if (value != null && value > 0) {
                            entries = entries + (currentDay to (already + value)); save(prefs, entries)
                            successAmount = value; showSuccess = true; showAdd = false
                        }
                    }) { Text("Add amount") }
                },
                dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
            )
        }

        if (showHistory) {
            AlertDialog(
                onDismissRequest = { showHistory = false },
                title = { Text("Savings history", fontWeight = FontWeight.Bold) },
                text = {
                    LazyColumn(Modifier.heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items((1..closedThrough).toList().reversed()) { day ->
                            val saved = entries[day] ?: 0L
                            val done = saved >= day.toLong()
                            val color = if (done) Green else Red
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = .08f)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (done) Icons.Default.CheckCircle else Icons.Default.Cancel, null, tint = color)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("Day $day", fontWeight = FontWeight.Bold)
                                    Text("Target ₹$day · Saved ₹$saved", color = Muted, fontSize = 12.sp)
                                }
                                Text(if (done) "Complete" else "Missed", color = color, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                        if (closedThrough == 0) item { Text("No previous days yet.", color = Muted) }
                    }
                },
                confirmButton = { TextButton(onClick = { showHistory = false }) { Text("Close") } }
            )
        }

        if (showSuccess) {
            SavingsSuccessDialog(successAmount) { showSuccess = false }
        }
    }
}

@Composable
private fun SetupScreen(
    step: Int,
    name: String,
    onNameChange: (String) -> Unit,
    onAgree: () -> Unit,
    onNameNext: () -> Unit,
    onDate: (LocalDate) -> Unit
) {
    val ctx = LocalContext.current
    var showDatePicker by remember(step) { mutableStateOf(false) }
    val today = LocalDate.now()
    val pigScale by animateFloatAsState(if (step == 0) 1.08f else 1f, spring(dampingRatio = .45f), label = "piggy")
    Box(Modifier.fillMaxSize().background(Color(0xFFF4F7FC)).padding(24.dp), contentAlignment = Alignment.Center) {
        AnimatedContent(step, transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(180)) }, label = "setup") { page ->
            Card(shape = RoundedCornerShape(28.dp), elevation = CardDefaults.cardElevation(5.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("365 DAYS SAVINGS", color = Blue, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp, fontSize = 12.sp)
                    Spacer(Modifier.height(18.dp))
                    Text(if (page == 0) "🐷" else if (page == 1) "👋" else "📅", fontSize = 76.sp)
                    Spacer(Modifier.height(12.dp))
                    when (page) {
                        0 -> {
                            Text("A little reminder before you begin", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(14.dp))
                            Text(
                                "The savings you enter here are based on your honesty and trust in yourself. I can’t verify the money you save in real life, so please make genuine entries instead of fake ones. This challenge is for you, and honest tracking will help you build a real saving habit.\n\nPlease buy a money box and keep your savings in it. Every small amount counts!",
                                fontSize = 14.sp, lineHeight = 22.sp, color = Color(0xFF536174)
                            )
                            Spacer(Modifier.height(24.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                Button(onClick = onAgree, shape = RoundedCornerShape(14.dp)) { Text("I Agree") }
                            }
                        }
                        1 -> {
                            Text("What should we call you?", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(10.dp))
                            Text("Your name will appear on your savings dashboard.", color = Muted, fontSize = 13.sp)
                            Spacer(Modifier.height(18.dp))
                            OutlinedTextField(name, onNameChange, modifier = Modifier.fillMaxWidth(), label = { Text("Enter your name") }, singleLine = true)
                            Spacer(Modifier.height(18.dp))
                            Button(onClick = onNameNext, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Continue") }
                        }
                        else -> {
                            Text("Choose your start date", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(12.dp))
                            Text("The selected date will be Day 1 of your 365-day challenge.", color = Muted, fontSize = 13.sp, lineHeight = 20.sp)
                            Spacer(Modifier.height(16.dp))
                            Text("Important: You can choose your start date only once. After confirming it, the date cannot be changed. Changing or resetting the start date would erase all your savings entries and restart the challenge from Day 1.", color = Red, fontSize = 13.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(22.dp))
                            Button(onClick = { showDatePicker = true }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.CalendarMonth, null); Spacer(Modifier.width(8.dp)); Text("Select start date") }
                        }
                    }
                }
            }
        }
    }
    if (showDatePicker) {
        DatePickerDialog(ctx, { _, year, month, day ->
            onDate(LocalDate.of(year, month + 1, day))
            showDatePicker = false
        }, today.year, today.monthValue - 1, today.dayOfMonth).apply {
            datePicker.maxDate = Long.MAX_VALUE
            setOnCancelListener { showDatePicker = false }
        }.show()
    }
}

@Composable
private fun SavingsSuccessDialog(amount: Long, onClose: () -> Unit) {
    var visible by remember { mutableStateOf(false) }
    val celebration = rememberInfiniteTransition(label = "celebration")
    val bob by celebration.animateFloat(
        initialValue = -5f, targetValue = 5f,
        animationSpec = infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "piggy-bob"
    )
    val coinTurn by celebration.animateFloat(
        initialValue = -12f, targetValue = 12f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "coin-turn"
    )
    LaunchedEffect(Unit) { visible = true }
    Dialog(onDismissRequest = onClose) {
        Card(shape = RoundedCornerShape(26.dp)) {
            Column(Modifier.padding(24.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                AnimatedVisibility(visible, enter = scaleIn(spring(dampingRatio = .38f, stiffness = 320f)) + fadeIn(tween(350))) {
                    Text("🐷", modifier = Modifier.graphicsLayer { translationY = bob; scaleX = 1f + bob / 100f; scaleY = 1f + bob / 100f }, fontSize = 82.sp)
                }
                Spacer(Modifier.height(8.dp))
                AnimatedVisibility(visible, enter = slideInVertically(initialOffsetY = { -100 }, animationSpec = spring(dampingRatio = .55f)) + fadeIn(tween(500))) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("🪙", modifier = Modifier.graphicsLayer { rotationZ = -coinTurn; translationY = bob }, fontSize = 28.sp)
                        Text("🪙", modifier = Modifier.graphicsLayer { rotationZ = coinTurn; translationY = -bob }, fontSize = 34.sp)
                        Text("🪙", modifier = Modifier.graphicsLayer { rotationZ = -coinTurn; translationY = bob }, fontSize = 28.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                AnimatedVisibility(visible, enter = slideInVertically(initialOffsetY = { 35 }) + fadeIn(tween(650))) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Nice saving!", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Green)
                        Text("₹%,d added to your money box".format(amount), color = Muted, fontSize = 14.sp)
                    }
                }
                Spacer(Modifier.height(20.dp))
                Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Done") }
            }
        }
    }
}

@Composable
private fun Metric(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(color.copy(alpha = .09f)).padding(12.dp)) {
        Text(label, fontSize = 9.sp, color = Muted, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp)); Text(value, fontWeight = FontWeight.Bold, color = color, fontSize = 18.sp)
    }
}
@Composable private fun Stat(label: String, value: Int, color: Color) {
    Column { Text(value.toString(), fontWeight = FontWeight.Bold, color = color, fontSize = 17.sp); Text(label, fontSize = 10.sp, color = Muted) }
}
@Composable private fun InfoCard(message: String) {
    Card(shape = RoundedCornerShape(18.dp)) { Text(message, Modifier.padding(18.dp), color = Muted) }
}
@Composable
private fun DayCard(day: Int, saved: Long, today: Boolean, onSave: () -> Unit, onAdd: () -> Unit) {
    val done = saved >= day.toLong()
    val partial = saved > 0L && !done
    val accent = if (done) Green else if (partial) Blue else Blue
    Card(shape = RoundedCornerShape(20.dp), border = androidx.compose.foundation.BorderStroke(1.5.dp, Blue.copy(alpha = .35f)), modifier = Modifier.animateContentSize(spring(dampingRatio = .68f))) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(accent.copy(alpha = .12f)), contentAlignment = Alignment.Center) {
                    AnimatedContent(done, transitionSpec = { (scaleIn(spring(dampingRatio = .4f)) + fadeIn()) togetherWith (scaleOut(tween(120)) + fadeOut()) }, label = "day-status") { if (it) Icon(Icons.Default.CheckCircle, null, tint = Green, modifier = Modifier.size(28.dp)) else Text(day.toString(), fontWeight = FontWeight.Bold, color = Blue, fontSize = 20.sp) }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) { Text("Today · Day $day", fontWeight = FontWeight.Bold, fontSize = 17.sp); Text("Your daily target", color = Muted, fontSize = 12.sp) }
                Column(horizontalAlignment = Alignment.End) { Text("₹$day", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold); Text(if (done) "Completed" else if (partial) "In progress" else "Target", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            }
            if (saved > 0) {
                Spacer(Modifier.height(14.dp))
                Text("Saved ₹$saved of ₹$day", fontWeight = FontWeight.SemiBold, color = accent)
                LinearProgressIndicator(progress = { (saved.toFloat() / day).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(7.dp).clip(CircleShape), color = accent)
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onSave, enabled = !done, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(vertical = 11.dp)) { Text(if (done) "Target reached" else "Save ₹$day", fontSize = 12.sp) }
                OutlinedButton(onClick = onAdd, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(vertical = 11.dp)) { Text(if (saved == 0L) "Add amount" else "Add more", fontSize = 12.sp) }
            }
            if (partial) Text("₹${day - saved} more to complete today’s target.", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
            if (done) Text("Target reached! You can still add more before today ends.", color = Green, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}

private fun load(p: android.content.SharedPreferences): Map<Int, Long> {
    val raw = p.getString("entries", "") ?: ""
    return raw.split(",").mapNotNull { item ->
        val parts = item.split(":")
        if (parts.size == 2) {
            val day = parts[0].toIntOrNull(); val value = parts[1].toLongOrNull()
            if (day != null && value != null) day to value else null
        } else null
    }.toMap()
}
private fun save(p: android.content.SharedPreferences, e: Map<Int, Long>) {
    val data = e.toSortedMap().entries.joinToString(",") { "${it.key}:${it.value}" }
    p.edit().putString("entries", data).apply()
}
