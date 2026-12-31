package com.baskar.daysavings

import android.os.Bundle
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.app.TimePickerDialog
import androidx.compose.foundation.isSystemInDarkTheme
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private val Blue = Color(0xFF2563EB)
private val BlueDeep = Color(0xFF1D4ED8)
private val BlueSoft = Color(0xFF60A5FA)
private val Green = Color(0xFF10B981)
private val GreenDeep = Color(0xFF059669)
private val Red = Color(0xFFEF4444)
private val Gold = Color(0xFFF59E0B)
private val Muted = Color(0xFF64748B)
private val LightBg = Color(0xFFF8FAFC)
private val LightSurface = Color(0xFFFFFFFF)
private val LightBorder = Color(0xFFE2E8F0)
private val DarkBg = Color(0xFF0B1120)
private val DarkSurface = Color(0xFF111827)
private val DarkBorder = Color(0xFF1F2937)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
        }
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
    var startTime by remember { mutableStateOf(prefs.getString("startTime", "09:00") ?: "09:00") }
    var entries by remember { mutableStateOf(load(prefs)) }
    var introSeen by remember { mutableStateOf(prefs.getBoolean("introSeen", false)) }
    var setupStep by remember { mutableIntStateOf(if (!introSeen) 0 else if (name.isBlank()) 1 else if (start == null) 2 else 3) }
    var nameInput by remember { mutableStateOf(name) }
    var themeMode by remember { mutableStateOf(prefs.getString("themeMode", "system") ?: "system") }
    val systemDark = isSystemInDarkTheme()
    val dark = when (themeMode) { "dark" -> true; "light" -> false; else -> systemDark }
    var showResetDatePicker by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var clockNow by remember { mutableStateOf(LocalDateTime.now()) }
    var hidden by remember { mutableStateOf(true) }
    var showHistory by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    var amountInput by remember { mutableStateOf("") }
    var successAmount by remember { mutableLongStateOf(0L) }
    var showSuccess by remember { mutableStateOf(false) }
    var showSaveConfirm by remember { mutableStateOf(false) }
    var showEmergency by remember { mutableStateOf(false) }
    var emergencyHistory by remember { mutableStateOf(false) }
    var withdrawn by remember { mutableLongStateOf(prefs.getLong("emergencyWithdrawn", 0L)) }
    var partialBreakCount by remember { mutableIntStateOf(prefs.getInt("partialBreakCount", 0)) }
    var emergencyLogs by remember { mutableStateOf(loadEmergencyLogs(prefs)) }

    val today = LocalDate.now()
    LaunchedEffect(start, startTime) { scheduleSavingsNotifications(ctx, start, startTime) }
    LaunchedEffect(start) { while (true) { clockNow = LocalDateTime.now(); delay(1000) } }
    val scheduledStart = start?.atTime(LocalTime.parse(startTime))
    val elapsed = scheduledStart?.let { if (LocalDateTime.now().isBefore(it)) 0 else ChronoUnit.DAYS.between(it.toLocalDate(), today).toInt() + 1 } ?: 0
    val currentDay = elapsed.coerceIn(1, 365)
    val through = if (elapsed < 1) 0 else elapsed.coerceAtMost(365)
    val closedThrough = (elapsed - 1).coerceIn(0, 365)
    val total = (entries.values.sum() - withdrawn).coerceAtLeast(0L)
    val balance = total - (1..through).sumOf { it.toLong() }
    val completed = entries.count { it.key <= through && it.value >= it.key.toLong() }
    val partial = (1..closedThrough).count { (entries[it] ?: 0L) in 1 until it.toLong() }
    val missed = (1..closedThrough).count { (entries[it] ?: 0L) == 0L }
    val streak = remember(entries, elapsed) {
        var d = minOf(elapsed, 365); var count = 0
        while (d >= 1 && (entries[d] ?: 0L) >= d.toLong()) { count++; d-- }
        count
    }
    val progress by animateFloatAsState(
        targetValue = completed / 365f,
        animationSpec = spring(dampingRatio = .78f, stiffness = Spring.StiffnessLow),
        label = "progress"
    )
    val animatedTotal by animateIntAsState(
        targetValue = total.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
        animationSpec = tween(550, easing = FastOutSlowInEasing),
        label = "total"
    )

    val dialogBg = if (dark) DarkSurface else LightSurface
    val colorScheme = if (dark) {
        darkColorScheme(
            primary = BlueSoft,
            surface = DarkSurface,
            background = DarkBg,
            surfaceContainerHigh = DarkSurface,
            surfaceContainerHighest = DarkSurface,
            onSurface = Color(0xFFF1F5F9),
            onBackground = Color(0xFFF1F5F9)
        )
    } else {
        lightColorScheme(
            primary = Blue,
            surface = LightSurface,
            background = LightBg,
            surfaceContainerHigh = LightSurface,
            surfaceContainerHighest = LightSurface,
            onSurface = Color(0xFF0F172A),
            onBackground = Color(0xFF0F172A)
        )
    }
    val cardBorder = if (dark) DarkBorder else LightBorder
    val subtleText = if (dark) Color(0xFF94A3B8) else Muted

    MaterialTheme(colorScheme = colorScheme) {
        if (setupStep < 3) {
            SetupScreen(
                step = setupStep,
                dark = dark,
                name = nameInput,
                onNameChange = { nameInput = it },
                onAgree = {
                    introSeen = true
                    prefs.edit().putBoolean("introSeen", true).apply()
                    setupStep = 1
                },
                onNameNext = {
                    if (nameInput.isNotBlank()) {
                        name = nameInput.trim()
                        prefs.edit().putString("name", name).apply()
                        setupStep = 2
                    }
                },
                onDate = {
                    val (chosen, chosenTime) = it
                    start = chosen
                    startTime = chosenTime
                    entries = emptyMap()
                    prefs.edit().putString("start", chosen.toString()).putString("startTime", chosenTime).putString("entries", "").apply()
                    setupStep = 3
                }
            )
        } else if (showEmergency) {
            EmergencyBreakScreen(
                dark, total, partialBreakCount, emergencyLogs, emergencyHistory,
                onBack = { showEmergency = false; emergencyHistory = false },
                onHistory = { emergencyHistory = true },
                onCloseHistory = { emergencyHistory = false },
                onPartialBreak = { amount, note ->
                    withdrawn += amount; partialBreakCount += 1
                    prefs.edit().putLong("emergencyWithdrawn", withdrawn).putInt("partialBreakCount", partialBreakCount).apply()
                    emergencyLogs = emergencyLogs + EmergencyLog(LocalDateTime.now().toString(), "Partial break", amount, note)
                    saveEmergencyLogs(prefs, emergencyLogs)
                },
                onCompleteBreak = { note ->
                    emergencyLogs = emergencyLogs + EmergencyLog(LocalDateTime.now().toString(), "Complete break", total, note)
                    saveEmergencyLogs(prefs, emergencyLogs)
                    start = today; startTime = LocalTime.now().toString().take(5); entries = emptyMap(); withdrawn = 0L; partialBreakCount = 0
                    prefs.edit().putString("start", today.toString()).putString("startTime", startTime).putString("entries", "").putLong("emergencyWithdrawn", 0L).putInt("partialBreakCount", 0).apply()
                    showEmergency = false; emergencyHistory = false
                }
            )
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    TopAppBar(
                        title = {
                            Column {
                                Text(
                                    "Welcome Back,",
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.sp,
                                    color = subtleText,
                                    letterSpacing = (-0.2).sp
                                )
                                Text(
                                    name,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 20.sp,
                                    letterSpacing = (-0.4).sp
                                )
                            }
                        },
                        actions = {
                            FilledTonalIconButton(
                                onClick = { showEmergency = true },
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = if (dark) Color(0xFF3B1D26) else Color(0xFFFFE4E6),
                                    contentColor = Red
                                )
                            ) {
                                Icon(
                                    Icons.Default.HealthAndSafety,
                                    contentDescription = "Emergency Break",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            FilledTonalIconButton(
                                onClick = {
                                    themeMode = if (dark) "light" else "dark"
                                    prefs.edit().putString("themeMode", themeMode).apply()
                                },
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = if (dark) DarkSurface else Color(0xFFEFF6FF),
                                    contentColor = if (dark) Gold else Blue
                                )
                            ) {
                                AnimatedContent(
                                    targetState = dark,
                                    transitionSpec = {
                                        (scaleIn(spring(dampingRatio = 0.6f)) + fadeIn()) togetherWith
                                            (scaleOut() + fadeOut())
                                    },
                                    label = "themeIcon"
                                ) { isDark ->
                                    Icon(
                                        if (isDark) Icons.Default.LightMode else Icons.Default.DarkMode,
                                        contentDescription = "Theme",
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                    )
                }
            ) { padding ->
                LazyColumn(
                    Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp)
                ) {
                    // Savings challenge banner (original trophy layout)
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .background(Brush.horizontalGradient(listOf(Color(0xFF8B21F5), Color(0xFF273EDB), Color(0xFF08A9F4))))
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("🏆", fontSize = 40.sp)
                            Spacer(Modifier.width(14.dp))
                            Box(Modifier.width(2.dp).height(48.dp).background(Color.White.copy(alpha = .55f)))
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text("365 Days Savings", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                                Text("Save Daily. Achieve Big!", color = Color.White.copy(alpha = .92f), fontSize = 13.sp)
                            }
                        }
                    }

                    // Hero Balance Card (separate bordered boxes for Balance and Streak)
                    item {
                        val heroBrush = if (dark) {
                            Brush.linearGradient(listOf(Color(0xFF1E3A8A), Color(0xFF0F172A)))
                        } else {
                            Brush.linearGradient(listOf(Blue, BlueDeep))
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(
                                    elevation = 14.dp,
                                    shape = RoundedCornerShape(28.dp),
                                    ambientColor = Blue.copy(alpha = 0.35f),
                                    spotColor = Blue.copy(alpha = 0.35f)
                                )
                                .clip(RoundedCornerShape(28.dp))
                                .background(heroBrush)
                                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(28.dp))
                                .animateContentSize(spring(dampingRatio = .72f))
                                .padding(22.dp)
                        ) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Green)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "TOTAL SAVED",
                                        color = Color.White.copy(alpha = 0.78f),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.4.sp
                                    )
                                    Spacer(Modifier.weight(1f))
                                    IconButton(
                                        onClick = { hidden = !hidden },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.14f))
                                    ) {
                                        Icon(
                                            if (hidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = "Show or hide total",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                AnimatedContent(
                                    targetState = hidden,
                                    transitionSpec = {
                                        (fadeIn(tween(220)) + slideInVertically { it / 3 }) togetherWith
                                            (fadeOut(tween(180)) + slideOutVertically { -it / 3 })
                                    },
                                    label = "totalMask"
                                ) { isHidden ->
                                    Text(
                                        if (isHidden) "₹ ••••••" else "₹ " + "%,d".format(animatedTotal),
                                        fontSize = 36.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        letterSpacing = (-1).sp
                                    )
                                }
                                Spacer(Modifier.height(18.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Metric(
                                        "SAVINGS BALANCE",
                                        (if (balance >= 0) "+" else "−") + "₹ " + "%,d".format(kotlin.math.abs(balance)),
                                        if (balance >= 0) Color(0xFF6EE7B7) else Color(0xFFFCA5A5),
                                        Modifier.weight(1f)
                                    )
                                    Metric(
                                        "CURRENT STREAK",
                                        "$streak days",
                                        Color(0xFFFDE68A),
                                        Modifier.weight(1f),
                                        icon = Icons.Default.LocalFireDepartment
                                    )
                                }
                            }
                        }
                    }

                    // Your Progress Card
                    item {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, cardBorder),
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize(spring(dampingRatio = .72f))
                        ) {
                            Column(Modifier.padding(20.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.InsertChart, null, tint = if (dark) BlueSoft else Blue, modifier = Modifier.size(25.dp))
                                        Spacer(Modifier.width(9.dp))
                                        Text("Your progress", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                    }
                                    Spacer(Modifier.weight(1f))
                                    val animatedPercent by animateIntAsState(
                                        completed * 100 / 365,
                                        tween(700, easing = FastOutSlowInEasing),
                                        label = "percent"
                                    )
                                    Box(
                                        Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Blue.copy(alpha = 0.10f))
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            "$animatedPercent%",
                                            color = if (dark) BlueSoft else Blue,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(11.dp)
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(if (dark) Color(0xFF1E293B) else Color(0xFFE2E8F0))
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(99.dp))
                                            .background(Brush.horizontalGradient(listOf(Blue, Green)))
                                    )
                                }
                                Spacer(Modifier.height(16.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Stat("Completed", completed, Green, dark)
                                    Stat("Partial", partial, if (dark) BlueSoft else Blue, dark)
                                    Stat("Missed", missed, Red, dark)
                                    Stat("Remaining", 365 - completed, subtleText, dark)
                                }
                                Spacer(Modifier.height(16.dp))
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Brush.horizontalGradient(listOf(Color(0xFF08A9F4), Color(0xFF1765F5), Color(0xFF8B21F5))))
                                        .clickable { showResetConfirm = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.EditCalendar, null, tint = Color.White, modifier = Modifier.size(17.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Modify Start Date", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }

                    // Daily Challenge Header
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Bolt, null, tint = Gold, modifier = Modifier.size(29.dp))
                            Spacer(Modifier.width(9.dp))
                            Text("Daily Challenge", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                            Spacer(Modifier.weight(1f))
                            FilledTonalButton(
                                onClick = { showHistory = true },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = Blue.copy(alpha = 0.10f),
                                    contentColor = if (dark) BlueSoft else Blue
                                )
                            ) {
                                Icon(Icons.Default.History, "Savings history", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("History", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // Day Card
                    item {
                        if (elapsed < 1) {
                            val target = scheduledStart
                            val remaining = target?.let { Duration.between(clockNow, it).seconds.coerceAtLeast(0) } ?: 0L
                            val daysLeft = remaining / 86400
                            val hoursLeft = (remaining % 86400) / 3600
                            val minutesLeft = (remaining % 3600) / 60
                            val secondsLeft = remaining % 60
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.5.dp, cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("⚡  Daily Challenge", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                                        Spacer(Modifier.height(12.dp))
                                        Text("%02dd : %02dh : %02dm : %02ds".format(daysLeft, hoursLeft, minutesLeft, secondsLeft), color = Gold, fontWeight = FontWeight.ExtraBold, fontSize = 21.sp)
                                        Spacer(Modifier.height(7.dp))
                                        Text("Challenge starts on $start", color = subtleText, fontSize = 13.sp)
                                    }
                                    Text("🗓️", fontSize = 54.sp)
                                }
                            }
                        } else if (elapsed > 365) {
                            InfoCard("Your 365-day savings challenge is complete. Well done, $name!", cardBorder, subtleText)
                        } else {
                            val saved = entries[currentDay] ?: 0L
                            DayCard(
                                day = currentDay,
                                saved = saved,
                                today = true,
                                dark = dark,
                                borderColor = cardBorder,
                                onSave = { if (saved < currentDay) showSaveConfirm = true },
                                onAdd = { amountInput = ""; showAdd = true }
                            )
                        }
                    }

                    item {
                        Text(
                            "Only today’s challenge is shown here. Open History to review previous days.",
                            color = subtleText,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        if (showSaveConfirm) {
            AlertDialog(
                onDismissRequest = { showSaveConfirm = false },
                shape = RoundedCornerShape(28.dp),
                containerColor = dialogBg,
                titleContentColor = if (dark) Color(0xFFF8FAFC) else Color(0xFF0F172A),
                textContentColor = if (dark) Color(0xFFCBD5E1) else Color(0xFF334155),
                title = { Text("Save this amount?", fontWeight = FontWeight.Bold) },
                text = { Text("I trust you to add this amount to your savings box. Would you like to save ₹$currentDay for Day $currentDay?") },
                confirmButton = {
                    Button(onClick = {
                        showSaveConfirm = false
                        val savedNow = entries[currentDay] ?: 0L
                        if (savedNow < currentDay) {
                            val newValue = currentDay.toLong()
                            entries = entries + (currentDay to newValue)
                            save(prefs, entries)
                            successAmount = newValue - savedNow
                            showSuccess = true
                        }
                    }) { Text("Yes, save it") }
                },
                dismissButton = { TextButton(onClick = { showSaveConfirm = false }) { Text("Cancel") } }
            )
        }

        if (showResetConfirm) {
            AlertDialog(
                onDismissRequest = { showResetConfirm = false },
                shape = RoundedCornerShape(28.dp),
                containerColor = dialogBg,
                titleContentColor = if (dark) Color(0xFFF8FAFC) else Color(0xFF0F172A),
                textContentColor = if (dark) Color(0xFFCBD5E1) else Color(0xFF334155),
                title = { Text("Reset challenge start date?", fontWeight = FontWeight.Bold) },
                text = { Text("Changing the start date will permanently clear all saved entries and restart the challenge from Day 1. Continue?") },
                confirmButton = { Button(onClick = { showResetConfirm = false; showResetDatePicker = true }) { Text("Continue") } },
                dismissButton = { TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") } }
            )
        }

        if (showResetDatePicker) {
            StyledCalendarDialog(
                initialDate = start ?: today,
                today = today,
                dark = dark,
                onDismiss = { showResetDatePicker = false },
                onDateSelected = { chosen ->
                    TimePickerDialog(ctx, { _, hour, minute ->
                        start = chosen
                        startTime = "%02d:%02d".format(hour, minute)
                        entries = emptyMap()
                        prefs.edit().putString("start", chosen.toString()).putString("startTime", startTime).putString("entries", "").apply()
                    }, LocalTime.parse(startTime).hour, LocalTime.parse(startTime).minute, false).show()
                    showResetDatePicker = false
                }
            )
        }

        if (showAdd) {
            AlertDialog(
                onDismissRequest = { showAdd = false },
                shape = RoundedCornerShape(28.dp),
                containerColor = dialogBg,
                titleContentColor = if (dark) Color(0xFFF8FAFC) else Color(0xFF0F172A),
                textContentColor = if (dark) Color(0xFFCBD5E1) else Color(0xFF334155),
                title = { Text("Add savings — Day $currentDay", fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text("Enter any amount. It will be added to the amount already saved today.", color = subtleText, fontSize = 13.sp)
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            amountInput,
                            { amountInput = it.filter(Char::isDigit) },
                            label = { Text("Amount to add (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        shape = RoundedCornerShape(12.dp),
                        onClick = {
                            val value = amountInput.toLongOrNull()
                            val already = entries[currentDay] ?: 0L
                            if (value != null && value > 0) {
                                entries = entries + (currentDay to (already + value)); save(prefs, entries)
                                successAmount = value; showSuccess = true; showAdd = false
                            }
                        }
                    ) { Text("Add amount", fontWeight = FontWeight.Bold) }
                },
                dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
            )
        }

        if (showHistory) {
            AlertDialog(
                onDismissRequest = { showHistory = false },
                shape = RoundedCornerShape(28.dp),
                containerColor = dialogBg,
                titleContentColor = if (dark) Color(0xFFF8FAFC) else Color(0xFF0F172A),
                textContentColor = if (dark) Color(0xFFCBD5E1) else Color(0xFF334155),
                title = { Text("Savings history", fontWeight = FontWeight.Bold) },
                text = {
                    LazyColumn(Modifier.heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items((1..through).toList().reversed()) { day ->
                            val saved = entries[day] ?: 0L
                            val isComplete = saved >= day.toLong()
                            val isPartial = saved in 1 until day.toLong()
                            val isToday = elapsed in 1..365 && day == currentDay
                            val statusText = when {
                                isComplete -> "Completed"
                                isPartial -> "Partial"
                                isToday -> "On progress"
                                else -> "Missed"
                            }
                            val color = when {
                                isComplete -> Green
                                isPartial -> if (dark) BlueSoft else Blue
                                isToday -> Gold
                                else -> Red
                            }
                            val icon = when {
                                isComplete -> Icons.Default.CheckCircle
                                isPartial -> Icons.Default.PendingActions
                                isToday -> Icons.Default.HourglassTop
                                else -> Icons.Default.Cancel
                            }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(color.copy(alpha = .08f))
                                    .border(1.dp, color.copy(alpha = .18f), RoundedCornerShape(14.dp))
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(icon, null, tint = color)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("Day $day", fontWeight = FontWeight.Bold)
                                    Text("Target ₹$day · Saved ₹$saved", color = subtleText, fontSize = 12.sp)
                                }
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(color.copy(alpha = .14f))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(statusText, color = color, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                }
                            }
                        }
                        if (through == 0) item { Text("No challenge days yet.", color = subtleText) }
                    }
                },
                confirmButton = { TextButton(onClick = { showHistory = false }) { Text("Close", fontWeight = FontWeight.Bold) } }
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
    dark: Boolean,
    name: String,
    onNameChange: (String) -> Unit,
    onAgree: () -> Unit,
    onNameNext: () -> Unit,
    onDate: (LocalDate, String) -> Unit
) {
    var showDatePicker by remember(step) { mutableStateOf(false) }
    val context = LocalContext.current
    val today = LocalDate.now()

    val infinite = rememberInfiniteTransition(label = "setup-infinite")
    val iconFloat by infinite.animateFloat(
        initialValue = -7f, targetValue = 7f,
        animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "icon-float"
    )
    val waveRotation by infinite.animateFloat(
        initialValue = -14f, targetValue = 14f,
        animationSpec = infiniteRepeatable(tween(750, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "wave-rot"
    )
    val glowAlpha by infinite.animateFloat(
        initialValue = 0.08f, targetValue = 0.22f,
        animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "glow-alpha"
    )

    val btnInteraction = remember { MutableInteractionSource() }
    val btnPressed by btnInteraction.collectIsPressedAsState()
    val btnScale by animateFloatAsState(
        targetValue = if (btnPressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.55f),
        label = "btn-scale"
    )

    Box(
        Modifier
            .fillMaxSize()
            .background(
                if (dark) Brush.verticalGradient(listOf(DarkBg, Color(0xFF0F172A)))
                else Brush.verticalGradient(listOf(Color(0xFFDBEAFE), Color(0xFFEFF6FF), LightBg))
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                (slideInHorizontally(tween(380, easing = FastOutSlowInEasing)) { it / 2 } + fadeIn(tween(340))) togetherWith
                    (slideOutHorizontally(tween(240)) { -it / 3 } + fadeOut(tween(180)))
            },
            label = "setup-transition"
        ) { page ->
            var entered by remember(page) { mutableStateOf(false) }
            LaunchedEffect(page) { entered = true }

            Surface(
                shape = RoundedCornerShape(30.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, if (dark) DarkBorder else LightBorder),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(spring(dampingRatio = 0.72f))
            ) {
                Column(
                    Modifier.padding(26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(3) { index ->
                            val isActive = index == page
                            val width by animateDpAsState(
                                targetValue = if (isActive) 24.dp else 8.dp,
                                animationSpec = spring(dampingRatio = 0.65f),
                                label = "dot-w-$index"
                            )
                            val dotColor by animateColorAsState(
                                targetValue = if (index <= page) Blue else if (dark) Color(0xFF334155) else Color(0xFFCBD5E1),
                                label = "dot-c-$index"
                            )
                            Box(
                                Modifier
                                    .height(8.dp)
                                    .width(width)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    Box(
                        Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(Blue.copy(alpha = 0.10f))
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            "365 DAYS SAVINGS",
                            color = Blue,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.6.sp,
                            fontSize = 11.sp
                        )
                    }

                    Spacer(Modifier.height(22.dp))

                    AnimatedVisibility(
                        visible = entered,
                        enter = scaleIn(spring(dampingRatio = 0.42f, stiffness = 280f)) + fadeIn(tween(300))
                    ) {
                        Box(
                            modifier = Modifier
                                .size(112.dp)
                                .clip(CircleShape)
                                .background((if (page == 2) Red else Blue).copy(alpha = glowAlpha)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = when (page) {
                                    0 -> "🏦"
                                    1 -> "👋"
                                    else -> "📅"
                                },
                                fontSize = 62.sp,
                                modifier = Modifier.graphicsLayer {
                                    translationY = if (page == 1) 0f else iconFloat
                                    rotationZ = if (page == 1) waveRotation else 0f
                                }
                            )
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    AnimatedVisibility(
                        visible = entered,
                        enter = slideInVertically(
                            initialOffsetY = { 48 },
                            animationSpec = tween(420, delayMillis = 120, easing = FastOutSlowInEasing)
                        ) + fadeIn(tween(380, delayMillis = 120))
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            when (page) {
                                0 -> {
                                    Text(
                                        "A little reminder before you begin",
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        "The savings you enter here are based on your honesty and trust in yourself. I can’t verify the money you save in real life, so please make genuine entries instead of fake ones. This challenge is for you, and honest tracking will help you build a real saving habit.\n\nPlease buy a money box and keep your savings in it. Every small amount counts!",
                                        fontSize = 14.sp,
                                        lineHeight = 22.sp,
                                        color = if (dark) Color(0xFF94A3B8) else Muted,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(24.dp))
                                    Button(
                                        onClick = onAgree,
                                        interactionSource = btnInteraction,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = BlueSoft,
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .graphicsLayer { scaleX = btnScale; scaleY = btnScale }
                                    ) {
                                        Text("I Agree", fontWeight = FontWeight.Bold)
                                    }
                                }

                                1 -> {
                                    Text(
                                        "What should we call you?",
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        "Your name will appear on your savings dashboard.",
                                        color = if (dark) Color(0xFF94A3B8) else Muted,
                                        fontSize = 13.sp,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(20.dp))
                                    OutlinedTextField(
                                        value = name,
                                        onValueChange = onNameChange,
                                        modifier = Modifier.fillMaxWidth(),
                                        label = { Text("Enter your name") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        leadingIcon = { Icon(Icons.Default.Person, null, tint = Blue) }
                                    )
                                    Spacer(Modifier.height(20.dp))
                                    Button(
                                        onClick = onNameNext,
                                        enabled = name.isNotBlank(),
                                        interactionSource = btnInteraction,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .graphicsLayer { scaleX = btnScale; scaleY = btnScale }
                                    ) {
                                        Text("Continue", fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.width(6.dp))
                                        Icon(Icons.Default.ArrowForward, null, modifier = Modifier.size(18.dp))
                                    }
                                }

                                else -> {
                                    Text(
                                        "Choose your start date",
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        "The selected date will be Day 1 of your 365-day challenge.",
                                        color = if (dark) Color(0xFF94A3B8) else Muted,
                                        fontSize = 13.sp,
                                        lineHeight = 20.sp,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Red.copy(alpha = 0.08f))
                                            .border(1.dp, Red.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                                            .padding(12.dp)
                                    ) {
                                        Text(
                                            "You can choose today or any future date. If you modify the start date later, all existing savings entries will be cleared and the challenge will restart from Day 1.",
                                            color = Red,
                                            fontSize = 12.sp,
                                            lineHeight = 19.sp,
                                            fontWeight = FontWeight.Medium,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    Spacer(Modifier.height(22.dp))
                                    Button(
                                        onClick = { showDatePicker = true },
                                        interactionSource = btnInteraction,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .graphicsLayer { scaleX = btnScale; scaleY = btnScale }
                                    ) {
                                        Icon(Icons.Default.CalendarMonth, null)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Select start date", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        StyledCalendarDialog(
            initialDate = today,
            today = today,
            dark = dark,
            onDismiss = { showDatePicker = false },
            onDateSelected = { chosen ->
                showDatePicker = false
                TimePickerDialog(context, { _, hour, minute -> onDate(chosen, "%02d:%02d".format(hour, minute)) }, 9, 0, false).show()
            }
        )
    }
}

@Composable
private fun StyledCalendarDialog(
    initialDate: LocalDate,
    today: LocalDate,
    dark: Boolean,
    onDismiss: () -> Unit,
    onDateSelected: (LocalDate) -> Unit
) {
    var month by remember { mutableStateOf(initialDate.withDayOfMonth(1).let { if (it.isBefore(today.withDayOfMonth(1))) today.withDayOfMonth(1) else it }) }
    val surface = if (dark) Color(0xFF151D31) else Color.White
    val tile = if (dark) Color(0xFF202A40) else Color(0xFFF1F5F9)
    val firstOffset = (month.dayOfWeek.value % 7)
    val cells = buildList<LocalDate?> {
        repeat(firstOffset) { add(null) }
        repeat(month.lengthOfMonth()) { add(month.plusDays(it.toLong())) }
    }.let { it + List((7 - it.size % 7) % 7) { null } }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(24.dp), color = surface, border = BorderStroke(1.dp, if (dark) DarkBorder else LightBorder)) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.EditCalendar, null, tint = if (dark) BlueSoft else Blue)
                    Spacer(Modifier.width(10.dp))
                    Text("Modify Start Date", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = if (dark) Color(0xFFF8FAFC) else Color(0xFF0F172A))
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Close", tint = if (dark) Color(0xFFF8FAFC) else Color(0xFF0F172A)) }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    IconButton(onClick = { if (month.isAfter(today.withDayOfMonth(1))) month = month.minusMonths(1) }, enabled = month.isAfter(today.withDayOfMonth(1))) {
                        Icon(Icons.Default.ChevronLeft, "Previous month", tint = if (dark) Color(0xFFF8FAFC) else Color(0xFF0F172A))
                    }
                    Text(month.month.name.lowercase().replaceFirstChar { it.uppercase() } + " " + month.year, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = if (dark) Color(0xFFF8FAFC) else Color(0xFF0F172A))
                    IconButton(onClick = { month = month.plusMonths(1) }) { Icon(Icons.Default.ChevronRight, "Next month", tint = if (dark) Color(0xFFF8FAFC) else Color(0xFF0F172A)) }
                }
                Row(Modifier.fillMaxWidth()) {
                    listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach {
                        Text(it, Modifier.weight(1f), color = if (dark) Color(0xFFE2E8F0) else Color(0xFF334155), textAlign = TextAlign.Center, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(8.dp))
                cells.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        week.forEach { date ->
                            val enabled = date != null && !date.isBefore(today)
                            val selected = date == initialDate
                            Box(
                                Modifier.weight(1f).aspectRatio(1f).padding(2.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) Color(0xFF079DF2) else if (date != null) tile else Color.Transparent)
                                    .then(if (enabled) Modifier.clickable { onDateSelected(date!!) } else Modifier),
                                contentAlignment = Alignment.Center
                            ) {
                                if (date != null) Text(date.dayOfMonth.toString(), color = if (selected) Color.White else if (enabled) { if (dark) Color(0xFFF8FAFC) else Color(0xFF0F172A) } else { if (dark) Color(0xFF64748B) else Color(0xFF94A3B8) }, fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("Cancel", color = if (dark) BlueSoft else Blue) }
            }
        }
    }
}

@Composable
private fun SavingsSuccessDialog(amount: Long, onClose: () -> Unit) {
    var visible by remember { mutableStateOf(false) }
    val celebration = rememberInfiniteTransition(label = "celebration")
    val bob by celebration.animateFloat(
        initialValue = -5f, targetValue = 5f,
        animationSpec = infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bank-bob"
    )
    val coinTurn by celebration.animateFloat(
        initialValue = -12f, targetValue = 12f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "coin-turn"
    )
    LaunchedEffect(Unit) { visible = true }
    Dialog(onDismissRequest = onClose) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 12.dp) {
            Column(Modifier.padding(26.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                AnimatedVisibility(visible, enter = scaleIn(spring(dampingRatio = .38f, stiffness = 320f)) + fadeIn(tween(350))) {
                    Box(
                        Modifier
                            .size(110.dp)
                            .clip(CircleShape)
                            .background(Green.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "🏦",
                            modifier = Modifier.graphicsLayer { translationY = bob; scaleX = 1f + bob / 100f; scaleY = 1f + bob / 100f },
                            fontSize = 68.sp
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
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
                        Text("Nice saving!", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = GreenDeep)
                        Text("₹%,d added to your money box".format(amount), color = Muted, fontSize = 14.sp)
                    }
                }
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = onClose,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Green),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("Done", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

private data class EmergencyLog(val timestamp: String, val type: String, val amount: Long, val note: String)

private fun loadEmergencyLogs(prefs: android.content.SharedPreferences): List<EmergencyLog> =
    (prefs.getString("emergencyLogs", "") ?: "").lineSequence().mapNotNull { line ->
        val p = line.split("|", limit = 4)
        if (p.size != 4) null else {
            val amount = p[2].toLongOrNull()
            val note = try { String(android.util.Base64.decode(p[3], android.util.Base64.NO_WRAP), Charsets.UTF_8) } catch (_: Exception) { "" }
            if (amount == null) null else EmergencyLog(p[0], p[1], amount, note)
        }
    }.toList()

private fun saveEmergencyLogs(prefs: android.content.SharedPreferences, logs: List<EmergencyLog>) {
    val raw = logs.joinToString("\n") { log ->
        val encoded = android.util.Base64.encodeToString(log.note.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
        "${log.timestamp}|${log.type}|${log.amount}|$encoded"
    }
    prefs.edit().putString("emergencyLogs", raw).apply()
}

@Composable
private fun EmergencyBreakScreen(
    dark: Boolean,
    availableAmount: Long,
    partialBreakCount: Int,
    logs: List<EmergencyLog>,
    showHistory: Boolean,
    onBack: () -> Unit,
    onHistory: () -> Unit,
    onCloseHistory: () -> Unit,
    onPartialBreak: (Long, String) -> Unit,
    onCompleteBreak: (String) -> Unit
) {
    val surface = if (dark) DarkSurface else Color.White
    val bg = if (dark) DarkBg else LightBg
    val border = if (dark) DarkBorder else LightBorder
    val fg = if (dark) Color(0xFFF1F5F9) else Color(0xFF0F172A)
    val muted = if (dark) Color(0xFF94A3B8) else Muted

    var amountText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var partialDialog by remember { mutableStateOf(false) }
    var completeDialog by remember { mutableStateOf(false) }
    var animating by remember { mutableStateOf(false) }
    var kind by remember { mutableStateOf("Partial break") }
    var pendingAmount by remember { mutableLongStateOf(0L) }
    var pendingNote by remember { mutableStateOf("") }
    val shake by animateFloatAsState(if (animating) 1f else 0f, tween(450), label = "emergency-shake")

    LaunchedEffect(animating) {
        if (animating) {
            delay(1450)
            if (kind == "Complete break") onCompleteBreak(pendingNote) else onPartialBreak(pendingAmount, pendingNote)
            animating = false
        }
    }

    BackHandler(enabled = true) {
        if (showHistory) onCloseHistory() else onBack()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Fixed Header shared identically by both Emergency Break and History
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                IconButton(onClick = if (showHistory) onCloseHistory else onBack) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = fg)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    if (showHistory) "Emergency Break History" else "Emergency Break",
                    color = fg,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
                Text(
                    if (showHistory) "Previous emergency withdrawals" else "Access your savings only when truly needed",
                    color = muted,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                if (!showHistory) {
                    FilledTonalIconButton(
                        onClick = onHistory,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Blue.copy(alpha = 0.10f),
                            contentColor = if (dark) BlueSoft else Blue
                        )
                    ) {
                        Icon(Icons.Default.History, contentDescription = "Emergency history", modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        if (showHistory) {
            if (logs.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(if (dark) Color(0xFF1E293B) else Color(0xFFE2E8F0)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.History, null, tint = muted, modifier = Modifier.size(30.dp))
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("No emergency break records yet.", color = muted, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(logs.reversed()) { log ->
                        val isComplete = log.type == "Complete break"
                        val accent = if (isComplete) Red else Gold
                        Surface(
                            color = surface,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, border),
                            shadowElevation = 1.dp
                        ) {
                            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(accent.copy(alpha = 0.12f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            if (isComplete) Icons.Default.LockOpen else Icons.Default.AccountBalanceWallet,
                                            contentDescription = null,
                                            tint = accent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(log.type, color = fg, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text(log.timestamp.replace("T", " · ").take(19), color = muted, fontSize = 11.sp)
                                    }
                                    Text("₹%,d".format(log.amount), color = Red, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                }
                                if (log.note.isNotBlank()) {
                                    Spacer(Modifier.height(10.dp))
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (dark) Color(0xFF0F172A) else Color(0xFFF8FAFC))
                                            .padding(horizontal = 10.dp, vertical = 8.dp)
                                    ) {
                                        Text("Reason: ${log.note}", color = muted, fontSize = 12.sp, lineHeight = 17.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else if (animating) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = surface,
                    border = BorderStroke(1.dp, border),
                    modifier = Modifier.fillMaxWidth().padding(12.dp)
                ) {
                    Column(
                        Modifier.padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier
                                .size(92.dp)
                                .clip(CircleShape)
                                .background(Red.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.LockOpen,
                                contentDescription = null,
                                tint = Red,
                                modifier = Modifier
                                    .size(46.dp)
                                    .graphicsLayer {
                                        rotationZ = 18f * shake
                                        scaleX = 1f + shake * .1f
                                        scaleY = 1f + shake * .1f
                                    }
                            )
                        }
                        Spacer(Modifier.height(20.dp))
                        CircularProgressIndicator(color = Red, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.height(16.dp))
                        Text(
                            if (kind == "Complete break") "Challenge reset in progress…" else "Unlocking your emergency savings…",
                            color = fg,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = surface,
                        border = BorderStroke(1.dp, border),
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(if (dark) Color(0xFF1E293B) else Color(0xFFEFF6FF)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.AccountBalance,
                                    contentDescription = null,
                                    tint = if (dark) BlueSoft else Blue,
                                    modifier = Modifier.size(38.dp)
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(
                                "AVAILABLE EMERGENCY SAVINGS",
                                color = muted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "₹%,d".format(availableAmount),
                                color = fg,
                                fontSize = 36.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-1).sp
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(if (dark) Color(0xFF064E3B) else Color(0xFFDCFCE7))
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Shield, null, tint = if (dark) Color(0xFF6EE7B7) else Color(0xFF047857), modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(7.dp))
                                Text("Your savings are protected", color = if (dark) Color(0xFFD1FAE5) else Color(0xFF065F46), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = surface,
                        border = BorderStroke(1.dp, border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("PARTIAL BREAKS USED", color = muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                Text(
                                    "$partialBreakCount / 6",
                                    color = if (partialBreakCount >= 6) Red else if (dark) BlueSoft else Blue,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                repeat(6) { index ->
                                    val used = index < partialBreakCount
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (used) Red.copy(alpha = 0.14f)
                                                else if (dark) Color(0xFF1E293B) else Color(0xFFF1F5F9)
                                            )
                                            .border(
                                                1.dp,
                                                if (used) Red.copy(alpha = 0.35f) else border,
                                                RoundedCornerShape(12.dp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            if (used) Icons.Default.LockOpen else Icons.Default.Lock,
                                            contentDescription = null,
                                            tint = if (used) Red else muted,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Text(
                                if (partialBreakCount >= 6) "You have used all 6 partial breaks."
                                else "${6 - partialBreakCount} partial breaks remaining",
                                color = if (partialBreakCount >= 6) Red else muted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Red.copy(alpha = if (dark) 0.10f else 0.06f),
                        border = BorderStroke(1.dp, Red.copy(alpha = 0.22f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Default.Warning, null, tint = Red, modifier = Modifier.size(18.dp).padding(top = 1.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "Partial break withdraws a specific amount while keeping your streak. Complete break unlocks everything and resets your challenge to Day 1.",
                                color = if (dark) Color(0xFFFCA5A5) else Color(0xFFB91C1C),
                                fontSize = 12.sp,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { amountText = ""; noteText = ""; partialDialog = true },
                    enabled = partialBreakCount < 6 && availableAmount > 0,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Blue,
                        contentColor = Color.White,
                        disabledContainerColor = if (dark) Color(0xFF334155) else Color(0xFFCBD5E1),
                        disabledContentColor = if (dark) Color(0xFFE2E8F0) else Color(0xFF334155)
                    )
                ) {
                    Icon(Icons.Default.AccountBalanceWallet, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Break partially", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                OutlinedButton(
                    onClick = { noteText = ""; completeDialog = true },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.2.dp, Red)
                ) {
                    Icon(Icons.Default.LockOpen, null, tint = Red, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Break completely", color = Red, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
    }

    if (partialDialog) {
        AlertDialog(
            onDismissRequest = { partialDialog = false },
            modifier = Modifier.fillMaxWidth(0.96f),
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 8.dp,
            containerColor = surface,
            titleContentColor = fg,
            textContentColor = muted,
            title = { Text("Partial emergency break", color = fg, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Enter the amount you need and explain why you are breaking the savings lock.", color = muted, fontSize = 14.sp, lineHeight = 21.sp)
                    Text("Available: ₹%,d".format(availableAmount), color = fg, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    OutlinedTextField(
                        amountText,
                        { amountText = it.filter(Char::isDigit) },
                        label = { Text("Amount to withdraw (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.White,
                            unfocusedBorderColor = Color.White,
                            disabledBorderColor = Color.White,
                            errorBorderColor = Red,
                            focusedLabelColor = if (dark) BlueSoft else Blue,
                            unfocusedLabelColor = muted,
                            focusedTextColor = fg,
                            unfocusedTextColor = fg,
                            cursorColor = if (dark) BlueSoft else Blue
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        noteText,
                        { noteText = it },
                        label = { Text("Reason for emergency break") },
                        minLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.White,
                            unfocusedBorderColor = Color.White,
                            disabledBorderColor = Color.White,
                            errorBorderColor = Red,
                            focusedLabelColor = if (dark) BlueSoft else Blue,
                            unfocusedLabelColor = muted,
                            focusedTextColor = fg,
                            unfocusedTextColor = fg,
                            cursorColor = if (dark) BlueSoft else Blue
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                val value = amountText.toLongOrNull() ?: 0L
                Button(
                    onClick = { pendingAmount = value; pendingNote = noteText.trim(); kind = "Partial break"; partialDialog = false; animating = true },
                    enabled = value > 0 && value <= availableAmount && noteText.isNotBlank(),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Withdraw", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { partialDialog = false }) { Text("Cancel") } }
        )
    }

    if (completeDialog) {
        AlertDialog(
            onDismissRequest = { completeDialog = false },
            modifier = Modifier.fillMaxWidth(0.96f),
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 8.dp,
            containerColor = surface,
            titleContentColor = fg,
            textContentColor = muted,
            title = { Text("Break the challenge completely?", color = fg, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("This will unlock the savings box and reset your challenge.", color = muted, fontSize = 14.sp, lineHeight = 21.sp)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Red.copy(alpha = 0.08f))
                            .border(1.dp, Red.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            "WARNING: Your current challenge will be lost. All saved entries will be cleared and you will start again from Day 1.",
                            color = Red,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                    OutlinedTextField(
                        noteText,
                        { noteText = it },
                        label = { Text("Reason for emergency break") },
                        minLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.White,
                            unfocusedBorderColor = Color.White,
                            disabledBorderColor = Color.White,
                            errorBorderColor = Red,
                            focusedLabelColor = if (dark) BlueSoft else Blue,
                            unfocusedLabelColor = muted,
                            focusedTextColor = fg,
                            unfocusedTextColor = fg,
                            cursorColor = if (dark) BlueSoft else Blue
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { pendingAmount = availableAmount; pendingNote = noteText.trim(); kind = "Complete break"; completeDialog = false; animating = true },
                    enabled = noteText.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Red)
                ) { Text("Confirm break", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { completeDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun Metric(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier,
    icon: ImageVector? = null
) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = .12f))
            .border(1.dp, Color.White.copy(alpha = .16f), RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            label,
            fontSize = 9.sp,
            color = Color.White.copy(alpha = .74f),
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(value, fontWeight = FontWeight.ExtraBold, color = color, fontSize = 16.sp)
        }
    }
}

@Composable
private fun Stat(label: String, value: Int, color: Color, dark: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(color.copy(alpha = if (dark) .16f else .10f))
                .padding(horizontal = 12.dp, vertical = 5.dp)
        ) {
            Text(value.toString(), fontWeight = FontWeight.ExtraBold, color = color, fontSize = 15.sp)
        }
        Spacer(Modifier.height(5.dp))
        Text(label, fontSize = 10.sp, color = if (dark) Color(0xFF94A3B8) else Muted, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun InfoCard(message: String, borderColor: Color, subtleText: Color) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(message, Modifier.padding(20.dp), color = subtleText, fontSize = 14.sp, lineHeight = 20.sp)
    }
}

@Composable
private fun DayCard(
    day: Int,
    saved: Long,
    today: Boolean,
    dark: Boolean,
    borderColor: Color,
    onSave: () -> Unit,
    onAdd: () -> Unit
) {
    val done = saved >= day.toLong()
    val partial = saved > 0L && !done
    val accent = if (done) Green else if (dark) BlueSoft else Blue
    val dayProgress by animateFloatAsState(
        targetValue = (saved.toFloat() / day).coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = .78f),
        label = "day-progress"
    )
    val saveInteraction = remember { MutableInteractionSource() }
    val savePressed by saveInteraction.collectIsPressedAsState()
    val saveScale by animateFloatAsState(
        targetValue = if (savePressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = .55f),
        label = "save-scale"
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, accent.copy(alpha = if (done) .42f else .30f)),
        shadowElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(spring(dampingRatio = .68f))
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(accent.copy(alpha = .12f)),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        done,
                        transitionSpec = { (scaleIn(spring(dampingRatio = .4f)) + fadeIn()) togetherWith (scaleOut(tween(120)) + fadeOut()) },
                        label = "day-status"
                    ) {
                        if (it) Icon(Icons.Default.CheckCircle, null, tint = Green, modifier = Modifier.size(28.dp))
                        else Text(day.toString(), fontWeight = FontWeight.ExtraBold, color = accent, fontSize = 20.sp)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (today) "Today · Day $day" else "Day $day", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text("Your daily target", color = if (dark) Color(0xFF94A3B8) else Muted, fontSize = 12.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("₹$day", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        if (done) "Completed" else if (partial) "In progress" else "Target",
                        color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold
                    )
                }
            }
            if (saved > 0) {
                Spacer(Modifier.height(14.dp))
                Text("Saved ₹$saved of ₹$day", fontWeight = FontWeight.SemiBold, color = accent, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = .14f))
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(dayProgress)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(if (done) Brush.horizontalGradient(listOf(Green, GreenDeep)) else Brush.horizontalGradient(listOf(Blue, BlueSoft)))
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onSave,
                    enabled = !done,
                    interactionSource = saveInteraction,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .graphicsLayer { scaleX = saveScale; scaleY = saveScale },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (done) Color(0xFFDFF7EE) else Blue,
                        contentColor = if (done) GreenDeep else Color.White,
                        disabledContainerColor = if (dark) Color(0xFF0D2E25) else Color(0xFFDFF7EE),
                        disabledContentColor = if (dark) Color(0xFF34D399) else GreenDeep
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp, disabledElevation = 0.dp),
                    contentPadding = PaddingValues(vertical = 11.dp)
                ) { Text(if (done) "Target reached" else "Save ₹$day", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = onAdd,
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, borderColor),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = if (dark) BlueSoft else Blue),
                    contentPadding = PaddingValues(vertical = 11.dp)
                ) { Text(if (saved == 0L) "Add amount" else "Add more", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            }
            if (partial) Text("₹${day - saved} more to complete today’s target.", color = if (dark) Color(0xFF94A3B8) else Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
            if (done) Text("You can still add more before today ends.", color = if (dark) Color(0xFF34D399) else GreenDeep, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 17.sp, modifier = Modifier.padding(top = 10.dp))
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
