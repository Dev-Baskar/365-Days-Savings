package com.baskar.daysavings

import android.os.Bundle
import androidx.compose.foundation.isSystemInDarkTheme
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDateTime
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
    LaunchedEffect(start) { while (true) { clockNow = LocalDateTime.now(); delay(1000) } }
    val elapsed = start?.let { ChronoUnit.DAYS.between(it, today).toInt() + 1 } ?: 0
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

    val colorScheme = if (dark) {
        darkColorScheme(
            primary = BlueSoft,
            surface = DarkSurface,
            background = DarkBg,
            onSurface = Color(0xFFF1F5F9),
            onBackground = Color(0xFFF1F5F9)
        )
    } else {
        lightColorScheme(
            primary = Blue,
            surface = LightSurface,
            background = LightBg,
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
                    val chosen = it
                    start = chosen
                    entries = emptyMap()
                    prefs.edit().putString("start", chosen.toString()).putString("entries", "").apply()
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
                    start = today; entries = emptyMap(); withdrawn = 0L; partialBreakCount = 0
                    prefs.edit().putString("start", today.toString()).putString("entries", "").putLong("emergencyWithdrawn", 0L).putInt("partialBreakCount", 0).apply()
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
 
