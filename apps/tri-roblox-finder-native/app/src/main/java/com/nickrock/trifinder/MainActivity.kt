package com.nickrock.trifinder

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Divider
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nickrock.trifinder.data.FinderRepository
import com.nickrock.trifinder.data.UsernameCheck
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Bg = Color(0xFF09090C)
private val Panel = Color(0xFF17161C)
private val PanelSoft = Color(0xFF201D24)
private val Red = Color(0xFFF04452)
private val TextMain = Color(0xFFF5F3F6)
private val Muted = Color(0xFF9A96A0)
private val Green = Color(0xFF62D69B)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(9, 9, 12)
        window.navigationBarColor = android.graphics.Color.rgb(9, 9, 12)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Red,
                secondary = Green,
                background = Bg,
                surface = Panel,
                onPrimary = Color.White,
                onBackground = TextMain,
                onSurface = TextMain
            )) {
                FinderScreen()
            }
        }
    }
}

@Composable
private fun FinderScreen(vm: FinderViewModel = viewModel()) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val state by vm.state.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val candidates by vm.candidates.collectAsStateWithLifecycle()
    val capture by ScreenCaptureState.state.collectAsStateWithLifecycle()

    val projectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val service = Intent(context, ScreenCaptureService::class.java).apply {
                action = ScreenCaptureService.ACTION_START
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
            }
            ContextCompat.startForegroundService(context, service)
        } else {
            Toast.makeText(context, "Screen sharing was not approved.", Toast.LENGTH_SHORT).show()
        }
    }

    fun copyUsername(value: String) {
        if (value.isBlank()) return
        clipboard.setText(AnnotatedString(value))
        Toast.makeText(context, "$value copied", Toast.LENGTH_SHORT).show()
    }

    fun openRoblox() {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.roblox.com/")))
        } catch (_: Exception) {
            Toast.makeText(context, "No browser app was found.", Toast.LENGTH_SHORT).show()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Bg),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 34.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(42.dp).background(
                        Brush.linearGradient(listOf(Red, Color(0xFF9F1E2D))),
                        RoundedCornerShape(13.dp)
                    ),
                    contentAlignment = Alignment.Center
                ) {
                    Text("T", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
                }
                Column(Modifier.padding(start = 11.dp).weight(1f)) {
                    Text("TRI // USERNAME FINDER", color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text("NATIVE ANDROID · 3 LETTERS", color = Muted, fontSize = 9.sp, letterSpacing = 1.1.sp)
                }
                StatusPill(if (state.isSearching) "SEARCHING" else state.status, state.isSearching)
            }
        }

        item {
            Column(Modifier.padding(top = 12.dp, bottom = 2.dp)) {
                Text("THREE LETTERS. ONE NAME.", color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
                Spacer(Modifier.height(13.dp))
                Text("Find your", color = TextMain, fontSize = 38.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 42.sp)
                Text("three-letter identity.", color = Red, fontSize = 35.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 39.sp)
                Spacer(Modifier.height(10.dp))
                Text("A careful A–Z lookup with local history, saved progress and manual Roblox confirmation.", color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(17.dp)) {
                    SectionHeader("01 / CONTROL CENTER", "Search dashboard")
                    Box(
                        Modifier.fillMaxWidth()
                            .background(Brush.linearGradient(listOf(Color(0xFF25151B), Color(0xFF17151B))), RoundedCornerShape(13.dp))
                            .padding(vertical = 22.dp, horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("CURRENT USERNAME", color = Muted, fontSize = 9.sp, letterSpacing = 1.5.sp)
                            Spacer(Modifier.height(7.dp))
                            Text(state.currentUsername.ifBlank { "···" }, color = TextMain, fontSize = 38.sp, fontWeight = FontWeight.Medium, fontFamily = FontFamily.Monospace, letterSpacing = 5.sp)
                            Text(
                                when {
                                    state.isSearching -> "CHECKING WITH ROBLOX"
                                    state.status == "POSSIBLE MATCH" -> "POSSIBLE MATCH — VERIFY MANUALLY"
                                    else -> state.status
                                },
                                color = if (state.status == "POSSIBLE MATCH") Green else Red,
                                fontSize = 9.sp,
                                letterSpacing = 1.sp
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatCard("CHECKED", state.checkedCount.toString(), "saved lookups", Modifier.weight(1f))
                        StatCard("POSSIBLE", state.possibleCount.toString(), "needs confirmation", Modifier.weight(1f))
                        StatCard("REMAINING", state.remaining.toString(), "of 17,576", Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("SEARCH PROGRESS", color = Muted, fontSize = 9.sp, letterSpacing = 1.sp)
                        val percent = String.format(Locale.US, "%.2f", (state.progress * 100).coerceIn(0f, 100f))
                        Text("$percent%", color = TextMain, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { state.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(5.dp),
                        color = Red,
                        trackColor = Color(0xFF38343D)
                    )
                    Spacer(Modifier.height(16.dp))
                    if (state.isSearching) {
                        Button(
                            onClick = { vm.stopSearch() },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4A2028))
                        ) { Text("Ⅱ  STOP SEARCH", fontSize = 11.sp, letterSpacing = 1.sp) }
                    } else {
                        Button(
                            onClick = { vm.startSearch() },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Red)
                        ) { Text(if (state.cursor == 0) "▶  START SEARCH" else "▶  RESUME SEARCH", fontSize = 11.sp, letterSpacing = 1.sp) }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { vm.nextUsername() },
                        enabled = !state.isSearching && state.cursor < FinderRepository.TOTAL_COMBINATIONS,
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("NEXT USERNAME  ↗", fontSize = 10.sp, letterSpacing = 1.sp) }
                    if (state.message.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        InfoBox(state.message, Green)
                    }
                    if (state.error.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        InfoBox(state.error, Red)
                    }
                    Spacer(Modifier.height(11.dp))
                    Text("ONE REQUEST AT A TIME · 2.5s MINIMUM INTERVAL · PAUSES ON API ERRORS · 100 CHECKS PER RUN", color = Muted, fontSize = 8.sp, lineHeight = 13.sp, letterSpacing = .4.sp)
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(17.dp)) {
                    SectionHeader("02 / SCREEN SHARE", "Local screen recognition")
                    Text("Optional Android screen sharing. TRI checks visible text locally and can show a hint when a sign-up form appears. It does not tap, type, or read passwords.", color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).background(if (capture.active) Green else Muted, CircleShape))
                        Text(if (capture.active) "  SCREEN SHARE ACTIVE" else "  SCREEN SHARE OFF", color = if (capture.active) Green else Muted, fontSize = 9.sp, letterSpacing = 1.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(capture.message, color = TextMain, fontSize = 11.sp, lineHeight = 16.sp)
                    if (capture.formDetected) {
                        Spacer(Modifier.height(8.dp))
                        InfoBox("Possible Roblox sign-up form detected. This is only a visual hint; confirm the page yourself.", Green)
                    }
                    if (capture.visibleText.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text("ON-SCREEN TEXT PREVIEW", color = Muted, fontSize = 8.sp, letterSpacing = 1.sp)
                        Text(capture.visibleText.take(420), color = Color(0xFFC9C4CE), fontSize = 10.sp, lineHeight = 15.sp, maxLines = 6, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(12.dp))
                    if (capture.active) {
                        OutlinedButton(
                            onClick = { context.stopService(Intent(context, ScreenCaptureService::class.java)) },
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) { Text("STOP SCREEN SHARE", fontSize = 10.sp) }
                    } else {
                        Button(
                            onClick = {
                                val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                                projectionLauncher.launch(manager.createScreenCaptureIntent())
                            },
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PanelSoft)
                        ) { Text("START SCREEN SHARE", fontSize = 10.sp, letterSpacing = 1.sp) }
                    }
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(17.dp)) {
                    SectionHeader("03 / CANDIDATES", "Possible matches")
                    if (candidates.isEmpty()) {
                        Text("No possible matches yet. Names not returned by the public Roblox account lookup will appear here for manual confirmation.", color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
                    } else {
                        candidates.take(30).forEach { candidate ->
                            CandidateRow(candidate, candidate.username == state.selectedUsername) { vm.selectUsername(candidate.username) }
                        }
                        if (candidates.size > 30) {
                            Text("+ ${candidates.size - 30} more saved matches", color = Muted, fontSize = 10.sp)
                        }
                    }
                    if (state.selectedUsername.isNotBlank()) {
                        Divider(color = Color(0xFF34303A), modifier = Modifier.padding(vertical = 13.dp))
                        Text("SELECTED USERNAME", color = Muted, fontSize = 9.sp, letterSpacing = 1.2.sp)
                        Text(state.selectedUsername.uppercase(), color = Green, fontSize = 26.sp, fontFamily = FontFamily.Monospace, letterSpacing = 3.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { copyUsername(state.selectedUsername) },
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Red)
                        ) { Text("COPY USERNAME", fontSize = 10.sp, letterSpacing = 1.sp) }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { openRoblox() },
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) { Text("OPEN ROBLOX / REGISTER", fontSize = 10.sp, letterSpacing = .6.sp) }
                    }
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(17.dp)) {
                    SectionHeader("04 / HISTORY", "Recent checks")
                    if (history.isEmpty()) {
                        Text("Your lookup history will appear here.", color = Muted, fontSize = 11.sp)
                    } else {
                        history.take(12).forEachIndexed { index, item -> HistoryRow(index + 1, item) }
                    }
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = PanelSoft), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text("ROBLOX REGISTRATION", color = Red, fontSize = 9.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text("You stay in control.", color = TextMain, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("Copy a selected candidate, open Roblox and paste the name yourself. Enter your password and other details on Roblox. TRI never stores passwords or presses Register for you.", color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { openRoblox() },
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Red)
                    ) { Text("REGISTER / OPEN ROBLOX", fontSize = 10.sp, letterSpacing = 1.sp) }
                }
            }
        }

        item {
            Text("TRI NATIVE ANDROID  ·  LOCAL DATABASE  ·  NO PASSWORD STORAGE  ·  NO AUTOMATED SIGN-UP",
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                color = Muted, fontSize = 8.sp, letterSpacing = .5.sp)
        }
    }
}

@Composable
private fun SectionHeader(kicker: String, title: String) {
    Column(Modifier.padding(bottom = 14.dp)) {
        Text(kicker, color = Muted, fontSize = 8.sp, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(5.dp))
        Text(title, color = TextMain, fontSize = 19.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun StatusPill(label: String, active: Boolean) {
    val color = if (active) Red else Muted
    Row(
        modifier = Modifier.background(Color(0xFF262129), RoundedCornerShape(30.dp)).padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(6.dp).background(color, CircleShape))
        Text("  $label", color = color, fontSize = 8.sp, letterSpacing = .5.sp, maxLines = 1)
    }
}

@Composable
private fun StatCard(label: String, value: String, hint: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.background(Color(0xFF201E24), RoundedCornerShape(10.dp)).padding(10.dp)) {
        Text(label, color = Muted, fontSize = 7.sp, letterSpacing = .5.sp)
        Spacer(Modifier.height(5.dp))
        Text(value, color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
        Text(hint, color = Muted, fontSize = 8.sp, lineHeight = 11.sp)
    }
}

@Composable
private fun InfoBox(text: String, color: Color) {
    Text(
        text,
        modifier = Modifier.fillMaxWidth().background(color.copy(alpha = .09f), RoundedCornerShape(9.dp)).padding(11.dp),
        color = color, fontSize = 10.sp, lineHeight = 15.sp
    )
}

@Composable
private fun CandidateRow(candidate: UsernameCheck, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)
            .background(if (selected) Color(0xFF302026) else Color(0xFF201E24), RoundedCornerShape(10.dp))
            .padding(horizontal = 11.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(candidate.username.uppercase(), color = Green, fontFamily = FontFamily.Monospace, fontSize = 17.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Text("NO EXACT ACCOUNT IN LOOKUP · VERIFY ON ROBLOX", color = Muted, fontSize = 7.sp, letterSpacing = .3.sp)
        }
        OutlinedButton(onClick = onSelect, shape = RoundedCornerShape(8.dp)) {
            Text(if (selected) "SELECTED" else "SELECT", fontSize = 8.sp)
        }
    }
}

@Composable
private fun HistoryRow(number: Int, item: UsernameCheck) {
    val format = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(number.toString().padStart(2, '0'), color = Muted, fontSize = 9.sp, modifier = Modifier.size(width = 25.dp, height = 16.dp))
        Text(item.username.uppercase(), color = TextMain, fontSize = 12.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
        Text(if (item.accountExists) "TAKEN" else "POSSIBLE", color = if (item.accountExists) Color(0xFFE98B91) else Green, fontSize = 8.sp)
        Text(format.format(Date(item.checkedAt)), color = Muted, fontSize = 8.sp, modifier = Modifier.padding(start = 8.dp))
    }
}
