package io.github.ahmedkirak.rasayel

import android.Manifest
import android.content.Intent
import android.graphics.Color as AColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ahmedkirak.rasayel.core.Bag
import io.github.ahmedkirak.rasayel.core.Catalog
import io.github.ahmedkirak.rasayel.core.Merge
import io.github.ahmedkirak.rasayel.core.QuranText
import io.github.ahmedkirak.rasayel.core.Schedule
import io.github.ahmedkirak.rasayel.core.ScheduleSettings
import io.github.ahmedkirak.rasayel.core.Snooze
import io.github.ahmedkirak.rasayel.core.VerseRef
import io.github.ahmedkirak.rasayel.ui.LocalExtra
import io.github.ahmedkirak.rasayel.ui.QuranFont
import io.github.ahmedkirak.rasayel.ui.QuranStyle
import io.github.ahmedkirak.rasayel.ui.RasayelTheme
import io.github.ahmedkirak.rasayel.ui.isDark
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt
import java.time.LocalDateTime

private sealed interface Screen {
    data object Home : Screen
    data object Add : Screen
    data object Settings : Screen
    data class Pick(val surah: Int, val ayah: Int) : Screen
    data class View(val id: String) : Screen
}

/** Keeps the open screen across rotation, dark-mode switches and the process being restored. */
private val ScreenSaver = Saver<Screen, String>(
    save = {
        when (it) {
            Screen.Home -> "home"
            Screen.Add -> "add"
            Screen.Settings -> "settings"
            is Screen.Pick -> "pick:${it.surah}:${it.ayah}"
            is Screen.View -> "view:${it.id}"
        }
    },
    restore = { v ->
        val p = v.split(":", limit = 3)
        when (p[0]) {
            "add" -> Screen.Add
            "settings" -> Screen.Settings
            "pick" -> Screen.Pick(p[1].toInt(), p[2].toInt())
            "view" -> Screen.View(v.removePrefix("view:"))
            else -> Screen.Home
        }
    },
)

class MainActivity : ComponentActivity() {
    private val openVerse = mutableStateOf<String?>(null)
    private val resumeTick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Notifier.ensureChannels(this)
        // Build the search index off the main thread, before the first search needs it.
        val app = applicationContext
        Thread { runCatching { Quran.get(app).warmSearch() } }.start()
        // Only a fresh start opens the verse from the intent. After rotation, a dark-mode switch
        // or the process being restored, the saved screen is shown instead: the same intent is
        // still attached, and opening it again would pull the user back to that verse every time.
        if (savedInstanceState == null) handle(intent)
        val store = Store(this)
        setContent { App(this, store, openVerse.value, resumeTick.intValue) { openVerse.value = null } }
    }

    override fun onResume() {
        super.onResume()
        resumeTick.intValue++ // permissions may have changed in system settings
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** The activity is exported: any app can start it with any extra, so check it's a real verse. */
    private fun handle(intent: Intent?) {
        val id = runCatching { intent?.getStringExtra(Notifier.EXTRA_VERSE) }.getOrNull() ?: return
        if (Quran.get(this).isValid(id)) openVerse.value = id
    }
}

// ------------------------------------------------------------------ helpers

/** "23:05" -> "11:05 م" */
internal fun fmt12(hm: String): String {
    val m = Schedule.hm(hm)
    val h = m / 60
    val h12 = if (h % 12 == 0) 12 else h % 12
    return "$h12:${"%02d".format(m % 60)} ${if (h < 12) "ص" else "م"}"
}

private fun fmtWhen(t: LocalDateTime): String {
    val day = when (t.toLocalDate()) {
        LocalDate.now() -> "النهارده"
        LocalDate.now().plusDays(1) -> "بكرة"
        else -> "${t.dayOfMonth}/${t.monthValue}"
    }
    return "$day ${fmt12("%02d:%02d".format(t.hour, t.minute))}"
}

private fun ayatCount(n: Int) = when {
    n == 1 -> "آية واحدة"
    n == 2 -> "آيتين"
    n in 3..10 -> "$n آيات"
    else -> "$n آية"
}

// ------------------------------------------------------------------ app

@Composable
private fun App(activity: ComponentActivity, store: Store, fromNotification: String?, resumeTick: Int, consumed: () -> Unit) {
    val ctx = LocalContext.current
    val quran = remember { Quran.get(ctx) }
    val cat = store.catalog
    val st by remember { mutableStateOf(store.load()) }
    var rev by remember { mutableIntStateOf(0) }
    var screen by rememberSaveable(stateSaver = ScreenSaver) { mutableStateOf<Screen>(Screen.Home) }
    // worked out before the first save marks them seen, and kept across rotation
    val fresh = rememberSaveable { ArrayList(Merge.new(cat, st.user)) }.toSet()

    fun commit() {
        store.saveFromUi(st)
        Alarms.scheduleNext(ctx, st)
        VerseWidget.refreshAsync(ctx) // the verse on it may have been removed
        rev++
    }
    // the alarm may have fired while we were away: pick up its last-fire / log
    LaunchedEffect(resumeTick) {
        while (true) { // also refresh every few seconds while the app is open
            val disk = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { store.load() }
            if (disk.lastFire != st.lastFire || disk.log != st.log) {
                st.lastFire = disk.lastFire
                st.snoozeUntil = disk.snoozeUntil // a snooze always writes a log line
                st.log.clear(); st.log.addAll(disk.log)
                rev++
            }
            kotlinx.coroutines.delay(4000)
        }
    }

    /** The switch, or «شغّلها دلوقتي»: messages run again, a snooze is over. */
    fun resumeNow(change: (AppState) -> Unit = {}) {
        val d = store.update { it.snoozeUntil = null; change(it) }
        st.snoozeUntil = null
        st.lastFire = d.lastFire
        Alarms.scheduleNext(ctx, d)
        rev++
    }

    /** «دي لمستني»: the mark is the screen's, the bag is the alarm's, so the bag changes on disk. */
    fun toggleLoved(id: String) {
        val on = id !in st.loved
        if (on) st.loved.add(id) else st.loved.remove(id)
        commit()
        store.update { if (on) Bag.love(it.bag, id, it.lastVerse) else Bag.unlove(it.bag, id) }
    }

    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { rev++ }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
        if (st.user.seenCatalogVersion != cat.version) Merge.markSeen(cat, st.user)
        commit()
    }
    LaunchedEffect(fromNotification) {
        fromNotification?.let { if (quran.isValid(it)) screen = Screen.View(it); consumed() }
    }
    BackHandler(enabled = screen != Screen.Home) { screen = if (screen is Screen.Pick) Screen.Add else Screen.Home }

    // read so in-place edits (and returning from system settings) recompose
    val tick = rev + resumeTick
    val dark = isDark(st.theme, isSystemInDarkTheme())
    LaunchedEffect(dark) {
        val bars = if (dark) SystemBarStyle.dark(AColor.TRANSPARENT)
        else SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT)
        activity.enableEdgeToEdge(bars, bars)
    }

    RasayelTheme(st.theme) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                AnimatedContent(
                    targetState = screen,
                    transitionSpec = {
                        (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 12 }) togetherWith fadeOut(tween(140))
                    },
                    label = "screens",
                ) { s ->
                    when (s) {
                        Screen.Home -> HomeScreen(
                            quran, st, tick, store.active(st), fresh,
                            onRemove = { id -> Merge.remove(cat, st.user, id); commit() },
                            onUndo = { id -> Merge.add(cat, st.user, id); commit() },
                            onToggle = { on ->
                                st.active = on
                                commit()
                                // count the interval from now, not from before it was off
                                if (on) resumeNow { it.lastFire = LocalDateTime.now() }
                            },
                            onLove = ::toggleLoved,
                            onEndSnooze = { resumeNow() },
                            go = { screen = it },
                        )
                        Screen.Add -> AddScreen(quran, back = { screen = Screen.Home }) { su, a -> screen = Screen.Pick(su, a) }
                        is Screen.Pick -> PickScreen(quran, s.surah, s.ayah, back = { screen = Screen.Add }) { id ->
                            Merge.add(cat, st.user, id); commit(); screen = Screen.Home
                        }
                        Screen.Settings -> SettingsScreen(
                            st, tick, back = { screen = Screen.Home },
                            onChange = { block -> block(st); commit() },
                            onRestore = { Merge.restoreDefaults(st.user); commit() },
                            onTest = {
                                store.saveFromUi(st)
                                val d = Alarms.fireOne(ctx, store, prefix = "تجربة: ", setLastFire = false)
                                st.log.clear(); st.log.addAll(d.log); rev++
                            },
                            onExport = if (BuildConfig.DEBUG) ({
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "verses.json")
                                    putExtra(Intent.EXTRA_TEXT, versesJson(cat, store.active(st)))
                                }
                                ctx.startActivity(Intent.createChooser(send, "تصدير الآيات"))
                            }) else null,
                        )
                        is Screen.View -> ViewScreen(
                            quran, s.id,
                            // no heart on a verse that isn't in the list any more: it wouldn't come
                            loved = remember(tick, s.id) { if (s.id in store.active(st)) s.id in st.loved else null },
                            onLove = { toggleLoved(s.id) },
                            back = { screen = Screen.Home },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Debug-only tool: the verses that are on right now, written exactly in the shape of
 * data/verses.json, so a list edited on the phone can replace the shipped catalog.
 * Shipped verses keep their added_in; the user's own get the current catalog version.
 */
private fun versesJson(cat: Catalog, ids: List<String>): String {
    val addedIn = cat.verses.associate { it.id to it.addedIn }
    val lines = ids.joinToString(",\n") { id ->
        "    {\"id\": \"$id\", \"added_in\": ${addedIn[id] ?: cat.version}}"
    }
    return "{\n  \"catalog_version\": ${cat.version},\n  \"verses\": [\n$lines\n  ]\n}\n"
}

// ------------------------------------------------------------------ building blocks

@Composable
private fun Pill(text: String, bg: Color, fg: Color) {
    Text(
        text, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(CircleShape).background(bg).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun TopBar(title: String, back: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "رجوع") }
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        actions()
    }
}

@Composable
private fun SectionCard(title: String? = null, content: @Composable () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, LocalExtra.current.hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) {
            if (title != null) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
            }
            content()
        }
    }
}

@Composable
private fun Muted(text: String, modifier: Modifier = Modifier, align: TextAlign? = null) {
    Text(text, color = LocalExtra.current.muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = modifier, textAlign = align)
}

// ------------------------------------------------------------------ home

@Composable
private fun HomeScreen(
    q: Quran, st: AppState, tick: Int, ids: List<String>, fresh: Set<String>,
    onRemove: (String) -> Unit, onUndo: (String) -> Unit, onToggle: (Boolean) -> Unit,
    onLove: (String) -> Unit, onEndSnooze: () -> Unit, go: (Screen) -> Unit,
) {
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val exactOk = remember(tick) { Alarms.canExact(ctx) }
    val notifOk = remember(tick) { Notifier.enabled(ctx) }
    val overlayOk = remember(tick) { Popup.allowed(ctx) }
    val overlay = rememberOverlayAsk(tick, overlayOk)
    val next = remember(tick) { Snooze.nextFire(LocalDateTime.now(), st.settings, st.lastFire, st.snoozeUntil) }
    var hero by remember(ids) { mutableStateOf(st.lastVerse?.takeIf { it in ids } ?: ids.firstOrNull()) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snack) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { go(Screen.Add) },
                icon = { Icon(Icons.Filled.Add, null) },
                text = { Text("أضف آية") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { pad ->
        LazyColumn(
            // room for the button and the phone's own navigation bar
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding() + 8.dp, bottom = pad.calculateBottomPadding() + 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("رسايل", style = MaterialTheme.typography.headlineLarge)
                        Text("لعلّها رسالة ليك", color = LocalExtra.current.gold, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                    FilledTonalIconButton(onClick = { go(Screen.Settings) }) { Icon(Icons.Filled.Settings, "الإعدادات") }
                }
            }
            item {
                // master on/off: the first thing on the main page
                val on = st.active
                val c = MaterialTheme.colorScheme
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
                        .background(if (on) c.primaryContainer else c.surfaceVariant)
                        .clickable { onToggle(!on) }
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(if (on) "الرسايل شغّالة" else "الرسايل موقوفة", style = MaterialTheme.typography.titleMedium,
                            color = if (on) c.onPrimaryContainer else c.onSurface)
                        Muted(if (on) "الجاية ${fmtWhen(next)}" else "مفيش أي رسايل لحد ما تشغّلها تاني")
                    }
                    Switch(on, { onToggle(it) })
                }
            }
            if (st.active && Snooze.active(LocalDateTime.now(), st.snoozeUntil)) item {
                val until = st.snoozeUntil!!
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(start = 14.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("ساكتة لحد ${fmt12("%02d:%02d".format(until.hour, until.minute))}", fontSize = 14.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = onEndSnooze) { Text("شغّلها دلوقتي") }
                }
            }
            // What's still missing, right under the switch, so a new install never needs Settings.
            // Each row goes away by itself once the permission is on (checked again on resume).
            val askNotif = st.active && needsNotifications(st, overlayOk) && !notifOk
            val askExact = !exactOk // Android 12+ only: older versions always allow exact alarms
            val askOverlay = st.display == "popup" && !overlayOk
            if (askNotif || askExact || askOverlay) item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (askNotif) NotificationsWarning()
                    if (askExact) ExactWarning()
                    if (askOverlay) PermissionRow("عشان الكارت يظهر على الشاشة", "اسمح بـ «الظهور فوق التطبيقات». من غيره هيوصلك إشعار.", overlay.ask)
                }
            }
            hero?.let { h ->
                item {
                    HeroCard(q, h, if (st.active) next else null, onOpen = { go(Screen.View(h)) }, onShuffle = {
                        hero = ids.filter { it != h }.randomOrNull() ?: h
                    })
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)) {
                    Text("آياتي", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.width(8.dp))
                    Muted(ayatCount(ids.size), Modifier.weight(1f))
                    if (fresh.any { it in ids }) Pill("فيه آيات جديدة", LocalExtra.current.goldSoft, LocalExtra.current.gold)
                }
            }
            if (ids.isEmpty()) item {
                SectionCard { Muted("مفيش آيات شغالة. دوس «أضف آية»، أو رجّع الآيات الافتراضية من الإعدادات.") }
            }
            items(ids, key = { it }) { id ->
                VerseCard(q, id, id in fresh, remember(tick, id) { id in st.loved }, onOpen = { go(Screen.View(id)) }, onLove = {
                    val on = id !in st.loved
                    onLove(id)
                    scope.launch {
                        snack.currentSnackbarData?.dismiss()
                        if (on) snack.showSnackbar("هتظهرلك أكتر", withDismissAction = true)
                    }
                }) {
                    onRemove(id)
                    scope.launch {
                        snack.currentSnackbarData?.dismiss()
                        val r = snack.showSnackbar("اتشالت الآية", actionLabel = "تراجع", withDismissAction = true)
                        if (r == SnackbarResult.ActionPerformed) onUndo(id)
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroCard(q: Quran, id: String, next: LocalDateTime?, onOpen: () -> Unit, onShuffle: () -> Unit) {
    val x = LocalExtra.current
    val ref = VerseRef.parse(id)
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(x.heroStart, x.heroEnd)))
            .clickable(onClick = onOpen)
            .padding(22.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(x.gold))
                Spacer(Modifier.width(8.dp))
                Text(if (next != null) "الرسالة الجاية ${fmtWhen(next)}" else "الرسايل موقوفة", color = Color.White.copy(alpha = .85f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(14.dp))
            Text(q.text(ref), style = QuranStyle.copy(fontSize = 25.sp, lineHeight = 50.sp), color = Color.White, maxLines = 6)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(q.label(ref), color = x.gold, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = onShuffle) {
                    Icon(Icons.Filled.Refresh, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("آية تانية", color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun VerseCard(
    q: Quran, id: String, isNew: Boolean, loved: Boolean,
    onOpen: () -> Unit, onLove: () -> Unit, onRemove: () -> Unit,
) {
    val ref = VerseRef.parse(id)
    val x = LocalExtra.current
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, x.hairline),
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).clickable(onClick = onOpen),
    ) {
        Column(Modifier.padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill(q.label(ref), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                if (ref.isPartial) { Spacer(Modifier.width(6.dp)); Pill("جزء", MaterialTheme.colorScheme.surfaceVariant, x.muted) }
                if (isNew) { Spacer(Modifier.width(6.dp)); Pill("جديد", x.goldSoft, x.gold) }
                Spacer(Modifier.weight(1f))
                LoveButton(loved, onLove, 20.dp)
                IconButton(onClick = onRemove) { Icon(Icons.Filled.Close, "شيل", tint = x.muted, modifier = Modifier.size(18.dp)) }
            }
            Text(q.text(ref), style = QuranStyle, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(end = 12.dp))
        }
    }
}

/** «دي لمستني»: a marked verse comes more often. */
@Composable
private fun LoveButton(loved: Boolean, onClick: () -> Unit, size: androidx.compose.ui.unit.Dp = 24.dp) {
    IconToggleButton(checked = loved, onCheckedChange = { onClick() }) {
        Icon(
            if (loved) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "دي لمستني",
            tint = if (loved) LocalExtra.current.gold else LocalExtra.current.muted, modifier = Modifier.size(size),
        )
    }
}

// ------------------------------------------------------------------ add

@Composable
private fun AddScreen(q: Quran, back: () -> Unit, onPick: (Int, Int) -> Unit) {
    var query by remember { mutableStateOf("") }
    var surah by remember { mutableStateOf<Surah?>(null) }
    BackHandler(enabled = surah != null) { surah = null }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
        Column(Modifier.background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
            TopBar(surah?.let { "سورة ${it.name}" } ?: "أضف آية", back = { if (surah != null) surah = null else back() })
            if (surah == null) TextField(
                value = query, onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                placeholder = { Text("ابحث بكلمة من الآية أو اسم السورة") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "مسح") } },
                singleLine = true,
                shape = CircleShape,
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
            )
        }
    }) { pad ->
        val sur = surah
        // fast once the search index is built; MainActivity builds it in the background at start
        val hits = remember(query) { q.search(query) }
        val surahHits = remember(query) {
            val t = query.trim()
            if (t.isEmpty()) q.surahs else q.surahs.filter { it.name.contains(t) || it.n.toString() == t }
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding() + 8.dp, bottom = pad.calculateBottomPadding() + 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (sur != null) {
                item { Muted("اختار الآية اللي عايزها") }
                items((1..sur.ayat).toList()) { a ->
                    ResultCard("آية $a", QuranText.display(q.ayah(sur.n, a))) { onPick(sur.n, a) }
                }
            } else {
                if (hits.isNotEmpty()) item { SectionLabel("آيات فيها «${query.trim()}»") }
                items(hits) { (s, a) -> ResultCard("${q.surahs[s - 1].name} · $a", QuranText.display(q.ayah(s, a))) { onPick(s, a) } }
                if (query.isNotBlank() && hits.isEmpty() && surahHits.isEmpty()) item {
                    Muted("مفيش نتايج. جرّب كلمة تانية من الآية.", Modifier.padding(8.dp))
                }
                if (surahHits.isNotEmpty()) item { SectionLabel(if (query.isBlank()) "أو اختار من السور" else "سور") }
                items(surahHits) { su -> SurahRow(su) { surah = su } }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp, start = 4.dp))
}

@Composable
private fun ResultCard(label: String, text: String, onClick: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, LocalExtra.current.hairline),
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(label, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(text, style = QuranStyle.copy(fontSize = 19.sp, lineHeight = 36.sp), maxLines = 3)
        }
    }
}

@Composable
private fun SurahRow(su: Surah, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onClick)
            .background(MaterialTheme.colorScheme.surface).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Text("${su.n}", color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(su.name, style = MaterialTheme.typography.titleMedium)
            Muted(ayatCount(su.ayat))
        }
        Icon(Icons.Filled.KeyboardArrowLeft, null, tint = LocalExtra.current.muted)
    }
}

// ------------------------------------------------------------------ pick

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PickScreen(q: Quran, surah: Int, ayah: Int, back: () -> Unit, onAdd: (String) -> Unit) {
    val words = remember(surah, ayah) { q.words(surah, ayah) }
    val max = q.surahs[surah - 1].ayat
    var from by remember { mutableStateOf<Int?>(null) }
    var to by remember { mutableStateOf<Int?>(null) }
    var endAyah by remember { mutableIntStateOf(ayah) }
    val lo = from?.let { minOf(it, to ?: it) }
    val hi = from?.let { maxOf(it, to ?: it) }
    val ref = when {
        lo != null -> VerseRef(surah, ayah, ayah, lo, hi)
        endAyah > ayah -> VerseRef(surah, ayah, endAyah)
        else -> VerseRef(surah, ayah, ayah)
    }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
        Column(Modifier.statusBarsPadding()) { TopBar("اختار اللي يوصلك", back) }
    }, bottomBar = {
        Box(Modifier.background(MaterialTheme.colorScheme.background).navigationBarsPadding().padding(16.dp)) {
            Button(onClick = { onAdd(ref.toId()) }, modifier = Modifier.fillMaxWidth().height(56.dp), shape = CircleShape) {
                Icon(Icons.Filled.Check, null); Spacer(Modifier.width(8.dp)); Text("أضف للآيات", fontSize = 16.sp)
            }
        }
    }) { pad ->
        Column(
            Modifier.padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionCard {
                Pill(q.label(VerseRef(surah, ayah, ayah)), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Info, null, tint = LocalExtra.current.muted, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Muted("عايز جزء بس؟ دوس على أول كلمة وبعدين آخر كلمة.")
                }
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    words.forEachIndexed { i, w ->
                        // The rub el hizb sign isn't shown (QuranText.display); its number is kept.
                        if (w == QuranText.RUB_MARK) return@forEachIndexed
                        val n = i + 1
                        val on = lo != null && hi != null && n in lo..hi
                        // A waqf mark stands alone in the text but isn't a word: it can't start or
                        // end a part (word numbers still count it, so saved ids stay the same).
                        val mark = QuranText.isMark(w)
                        Text(
                            w, fontFamily = QuranFont, fontSize = 23.sp,
                            color = when {
                                on -> MaterialTheme.colorScheme.onPrimaryContainer
                                mark -> LocalExtra.current.muted
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.clip(RoundedCornerShape(10.dp))
                                .background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                .then(if (mark) Modifier else Modifier.clickable {
                                    endAyah = ayah
                                    if (from == null || to != null) { from = n; to = null } else to = n
                                })
                                .padding(horizontal = if (mark) 2.dp else 6.dp, vertical = 2.dp),
                        )
                    }
                }
                AnimatedVisibility(from != null) {
                    TextButton(onClick = { from = null; to = null }) { Text("ارجع للآية كاملة") }
                }
                AnimatedVisibility(from == null && ayah < max) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("كمّل لحد آية $endAyah", style = MaterialTheme.typography.titleMedium)
                            Muted("لو المعنى محتاج الآيات اللي بعدها")
                        }
                        FilledTonalIconButton(onClick = { if (endAyah > ayah) endAyah-- }) { Text("−", fontSize = 20.sp) }
                        FilledTonalIconButton(onClick = { if (endAyah < minOf(max, ayah + 5)) endAyah++ }) { Icon(Icons.Filled.Add, "زوّد") }
                    }
                }
            }
            Text("كده هتوصلك", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 4.dp))
            NotificationMock(q.label(ref), q.text(ref))
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun NotificationMock(label: String, text: String) {
    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp)) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Notifications, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("رسايل · $label", fontSize = 12.sp, color = LocalExtra.current.muted, fontWeight = FontWeight.SemiBold)
                Text(text, style = QuranStyle.copy(fontSize = 19.sp, lineHeight = 36.sp))
            }
        }
    }
}

// ------------------------------------------------------------------ reader

@Composable
private fun ViewScreen(q: Quran, id: String, loved: Boolean?, onLove: () -> Unit, back: () -> Unit) {
    if (!q.isValid(id)) { // never expected: ids are checked before they get here
        LaunchedEffect(id) { back() }
        return
    }
    val ref = VerseRef.parse(id)
    val x = LocalExtra.current
    var sharing by remember { mutableStateOf(false) }
    if (sharing) ShareSheet(q.text(ref), q.label(ref)) { sharing = false }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
        Column(Modifier.statusBarsPadding()) {
            TopBar("", back) {
                if (loved != null) LoveButton(loved, onLove)
                IconButton(onClick = { sharing = true }) { Icon(Icons.Filled.Share, "شارك") }
            }
        }
    }) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Filled.Star, null, tint = x.gold, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(14.dp))
            Pill(q.label(ref), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
            if (loved == true) {
                Spacer(Modifier.height(10.dp))
                Muted("دي لمستني: بتظهرلك أكتر من غيرها", align = TextAlign.Center)
            }
            Spacer(Modifier.height(26.dp))
            val big = QuranStyle.copy(fontSize = 28.sp, lineHeight = 58.sp, textAlign = TextAlign.Center)
            if (ref.isPartial) {
                val hl = MaterialTheme.colorScheme.primary
                val dim = x.muted
                val words = q.words(ref.surah, ref.start)
                val wf = ref.wordFrom ?: 1
                val wt = ref.wordTo ?: words.size
                Text(buildAnnotatedString {
                    words.forEachIndexed { i, w ->
                        if (w == QuranText.RUB_MARK) return@forEachIndexed
                        withStyle(SpanStyle(color = if (i + 1 in wf..wt) hl else dim)) { append(w) }
                        append(" ")
                    }
                }, style = big)
                Spacer(Modifier.height(18.dp))
                Muted("الجزء الملوّن هو اللي اخترته، ومعروض في سياق الآية كاملة.", align = TextAlign.Center)
            } else {
                Text(q.text(ref), style = big, color = MaterialTheme.colorScheme.onBackground)
            }
        }
    }
}

// ------------------------------------------------------------------ settings

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SettingsScreen(
    st: AppState,
    tick: Int,
    back: () -> Unit,
    onChange: ((AppState) -> Unit) -> Unit,
    onRestore: () -> Unit,
    onTest: () -> Unit,
    onExport: (() -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val x = LocalExtra.current
    val s = st.settings
    var picking by remember { mutableStateOf<Pair<String, (String) -> Unit>?>(null) }
    fun set(f: (ScheduleSettings) -> ScheduleSettings) = onChange { it.settings = f(it.settings) }
    val next = remember(tick, s) { Snooze.nextFire(LocalDateTime.now(), s, st.lastFire, st.snoozeUntil) }
    val exactOk = remember(tick) { Alarms.canExact(ctx) }
    val overlayOk = remember(tick) { Popup.allowed(ctx) }
    val notifOk = remember(tick) { Notifier.enabled(ctx) }
    val overlay = rememberOverlayAsk(tick, overlayOk)

    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
        Column(Modifier.statusBarsPadding()) { TopBar("الإعدادات", back) }
    }) { pad ->
        Column(
            Modifier.padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()).padding(bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ---- timing
            SectionCard("الرسايل توصل إمتى؟") {
                val modes = listOf("interval" to "كل فترة", "fixed" to "مواعيد", "random" to "عشوائي")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    modes.forEachIndexed { i, (k, l) ->
                        SegmentedButton(
                            selected = s.mode == k, onClick = { set { it.copy(mode = k) } },
                            shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                        ) { Text(l) }
                    }
                }
                Spacer(Modifier.height(16.dp))
                when (s.mode) {
                    "interval" -> {
                        Muted("كل قد إيه؟")
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            // "every minute" is a developer test, debug builds only
                            ((if (BuildConfig.DEBUG) listOf(1 to "دقيقة (تجربة)") else emptyList()) + listOf(5 to "5 دقايق", 10 to "10 دقايق", 15 to "ربع ساعة", 30 to "نص ساعة", 60 to "ساعة",
                                120 to "ساعتين", 180 to "3 ساعات", 240 to "4 ساعات", 360 to "6 ساعات", 720 to "12 ساعة")).forEach { (m, l) ->
                                FilterChip(
                                    selected = s.intervalMinutes == m, onClick = { set { it.copy(intervalMinutes = m) } },
                                    label = { Text(l) }, shape = CircleShape,
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("ساعات هدوء", style = MaterialTheme.typography.titleSmall)
                                Muted("مفيش رسايل في الوقت ده")
                            }
                            Switch(s.quietEnabled, { v -> set { it.copy(quietEnabled = v) } })
                        }
                        AnimatedVisibility(s.quietEnabled) {
                            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                TimeTile("من", s.quietStart, Modifier.weight(1f)) { picking = s.quietStart to { v -> set { it.copy(quietStart = v) } } }
                                TimeTile("لحد", s.quietEnd, Modifier.weight(1f)) { picking = s.quietEnd to { v -> set { it.copy(quietEnd = v) } } }
                            }
                        }
                    }
                    "fixed" -> {
                        Muted("كل يوم في المواعيد دي")
                        Spacer(Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            s.fixedTimes.sorted().forEach { t ->
                                Row(
                                    Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer).padding(start = 14.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(fmt12(t), color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.SemiBold)
                                    IconButton(
                                        onClick = { if (s.fixedTimes.size > 1) set { it.copy(fixedTimes = it.fixedTimes - t) } },
                                        modifier = Modifier.size(36.dp),
                                    ) { Icon(Icons.Filled.Close, "شيل", modifier = Modifier.size(16.dp)) }
                                }
                            }
                            OutlinedButton(
                                onClick = { picking = "12:00" to { v -> set { it.copy(fixedTimes = (it.fixedTimes + v).distinct()) } } },
                                shape = CircleShape,
                            ) { Icon(Icons.Filled.Add, null, Modifier.size(18.dp)); Text(" موعد") }
                        }
                    }
                    "random" -> {
                        Muted("هتوصلك في أوقات مختلفة كل يوم، جوه الوقت ده")
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TimeTile("من", s.randomStart, Modifier.weight(1f)) {
                                picking = s.randomStart to { v -> set { it.copy(randomStart = v, randomCount = it.randomCount.coerceAtMost(Schedule.maxRandomCount(v, it.randomEnd))) } }
                            }
                            TimeTile("لحد", s.randomEnd, Modifier.weight(1f)) {
                                picking = s.randomEnd to { v -> set { it.copy(randomEnd = v, randomCount = it.randomCount.coerceAtMost(Schedule.maxRandomCount(it.randomStart, v))) } }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        val maxCount = Schedule.maxRandomCount(s.randomStart, s.randomEnd)
                        val current = s.randomCount.coerceIn(1, maxCount)
                        var drag by remember(current, maxCount) { mutableStateOf(current.toFloat()) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("كام مرة في اليوم", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            Text("${drag.roundToInt()}", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = MaterialTheme.colorScheme.primary)
                        }
                        if (maxCount > 1) {
                            Slider(
                                value = drag, onValueChange = { drag = it },
                                valueRange = 1f..maxCount.toFloat(), steps = (maxCount - 2).coerceAtLeast(0),
                                onValueChangeFinished = { set { it.copy(randomCount = drag.roundToInt()) } },
                            )
                        }
                        Muted("أقصى عدد $maxCount: رسالة كل ربع ساعة من الوقت اللي اخترته.")
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(x.gold))
                    Spacer(Modifier.width(10.dp))
                    Text(if (st.active) "الرسالة الجاية: ${fmtWhen(next)}" else "الرسايل موقوفة من الصفحة الرئيسية", fontSize = 14.sp)
                }
                if (!exactOk) {
                    Spacer(Modifier.height(10.dp))
                    PermissionRow("المواعيد ممكن تتأخر شوية", "اسمح بـ «المنبّهات والتذكيرات» عشان توصل في معادها بالظبط (مهم للفترات القصيرة).") {
                        openExactAlarmSettings(ctx)
                    }
                }
            }

            // ---- display
            SectionCard("شكل الرسالة") {
                if (needsNotifications(st, overlayOk) && !notifOk) {
                    NotificationsWarning()
                    Spacer(Modifier.height(12.dp))
                }
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OptionCard("إشعار", "فوق، زي الرسايل", Icons.Filled.Notifications, st.display == "notification", Modifier.weight(1f).fillMaxHeight()) {
                        onChange { it.display = "notification" }
                    }
                    OptionCard("كارت", "بيدخل من الجنب على الشاشة", Icons.Filled.Star, st.display == "popup", Modifier.weight(1f).fillMaxHeight()) {
                        onChange { it.display = "popup" }
                    }
                }
                if (st.display == "popup") {
                    Spacer(Modifier.height(10.dp))
                    if (!overlayOk) {
                        PermissionRow("محتاج إذن «الظهور فوق التطبيقات»", "من غيره هيوصلك إشعار عادي.", overlay.ask)
                        if (Build.VERSION.SDK_INT >= 33) TextButton(onClick = overlay.help) {
                            Text("الإذن مش راضي يتفعّل؟")
                        }
                    } else {
                        Muted("بيختفي لوحده بعد المدة دي، أو لما تدوس عليه أو تسحبه للجنب.")
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("يفضل ظاهر قد إيه؟", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2, 3, 5, 8, 10, 15, 20).forEach { sec ->
                            FilterChip(
                                selected = st.popupSeconds == sec, onClick = { onChange { it.popupSeconds = sec } },
                                label = { Text("$sec ث") }, shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("لو الموبايل مقفول", style = MaterialTheme.typography.titleSmall)
                            Muted("هيستنى لحد ما تفتحه (لحد 20 دقيقة) ويظهر الكارت. لو فضل مقفول: " +
                                if (st.popupFallback) "هيوصلك إشعار بداله" else "مفيش حاجة، والآية تستنى المرة الجاية")
                        }
                        Switch(st.popupFallback, { v -> onChange { it.popupFallback = v } })
                    }
                }
            }

            // ---- theme
            SectionCard("المظهر") {
                val themes = listOf("system" to "تلقائي", "light" to "فاتح", "dark" to "غامق")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    themes.forEachIndexed { i, (k, l) ->
                        SegmentedButton(
                            selected = st.theme == k, onClick = { onChange { it.theme = k } },
                            shape = SegmentedButtonDefaults.itemShape(i, themes.size),
                        ) { Text(l) }
                    }
                }
            }

            // ---- tools
            SectionCard("أدوات") {
                FilledTonalButton(onClick = onTest, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Icon(Icons.Filled.Notifications, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("جرّب رسالة دلوقتي")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onRestore, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Icon(Icons.Filled.Refresh, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("رجّع الآيات الافتراضية")
                }
                Spacer(Modifier.height(6.dp))
                Muted("الآيات اللي إنت ضفتها هتفضل زي ما هي.")
                if (onExport != null) { // debug builds only
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = onExport, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Icon(Icons.Filled.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("تصدير الآيات (verses.json)")
                    }
                    Spacer(Modifier.height(6.dp))
                    Muted("نسخة المطوّر بس: بتطلّع الآيات الشغالة دلوقتي بنفس شكل ملف الآيات الأساسي.")
                }
            }

            // the delivery log is for the developer: debug builds only
            if (BuildConfig.DEBUG && st.log.isNotEmpty()) SectionCard("آخر اللي حصل") {
                st.log.take(12).forEach { line ->
                    Text(line, fontSize = 12.sp, lineHeight = 18.sp, color = x.muted,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                }
            }

            Muted("لو الرسايل بتتأخر، شيل «رسايل» من توفير البطارية في إعدادات الموبايل.", Modifier.padding(horizontal = 6.dp))
            io.github.ahmedkirak.rasayel.ui.TanzilCredit(Modifier.padding(horizontal = 6.dp))
            io.github.ahmedkirak.rasayel.ui.AboutLinks(BuildConfig.VERSION_NAME, Modifier.padding(horizontal = 6.dp))
        }
    }

    picking?.let { (initial, apply) ->
        val m = Schedule.hm(initial)
        val state = rememberTimePickerState(initialHour = m / 60, initialMinute = m % 60, is24Hour = false)
        AlertDialog(
            onDismissRequest = { picking = null },
            confirmButton = { TextButton(onClick = { apply("%02d:%02d".format(state.hour, state.minute)); picking = null }) { Text("تمام") } },
            dismissButton = { TextButton(onClick = { picking = null }) { Text("إلغاء") } },
            text = { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { TimePicker(state = state) } },
        )
    }
}

@Composable
private fun TimeTile(label: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(MaterialTheme.shapes.medium).border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Muted(label)
        Text(fmt12(value), style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun OptionCard(title: String, desc: String, icon: ImageVector, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier.clip(MaterialTheme.shapes.medium)
            .background(if (selected) c.primaryContainer else c.surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.primary else c.outlineVariant, MaterialTheme.shapes.medium)
            .clickable(onClick = onClick).padding(14.dp),
    ) {
        // icon beside the title, not on a line of its own: keeps the card short
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(20.dp), tint = if (selected) c.primary else LocalExtra.current.muted)
            Spacer(Modifier.width(8.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (selected) c.onPrimaryContainer else c.onSurface)
        }
        Spacer(Modifier.height(4.dp))
        Text(desc, fontSize = 12.sp, lineHeight = 17.sp, color = if (selected) c.onPrimaryContainer.copy(alpha = .8f) else LocalExtra.current.muted)
    }
}

/** Notifications carry the verse, or catch it when a pop-up can't show (no permission, or locked with the fallback on). */
private fun needsNotifications(st: AppState, overlayOk: Boolean) =
    st.display == "notification" || st.popupFallback || !overlayOk

/** Notifications are off (permission refused, or turned off for the app): nothing would arrive. */
@Composable
private fun NotificationsWarning() {
    val ctx = LocalContext.current
    PermissionRow("الإشعارات مقفولة، فالآيات مش هتوصلك", "افتحها لـ «رسايل» من إعدادات الموبايل.") {
        ctx.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName),
        )
    }
}

@Composable
private fun ExactWarning() {
    val ctx = LocalContext.current
    PermissionRow("عشان الرسايل توصل في معادها", "اسمح بـ «المنبّهات والتذكيرات»، من غيره أندرويد ممكن يأخّرها.") {
        openExactAlarmSettings(ctx)
    }
}

/** A system settings page; if this phone doesn't have it, the app's own info page instead. */
private fun openSystemPage(ctx: android.content.Context, intent: Intent) {
    runCatching { ctx.startActivity(intent) }.onFailure {
        runCatching { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))) }
    }
}

private fun openExactAlarmSettings(ctx: android.content.Context) {
    if (Build.VERSION.SDK_INT >= 31) openSystemPage(ctx, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")))
}

/** Installed by Google Play: Android never blocks the overlay permission as a "restricted setting" then. */
private fun fromPlay(ctx: android.content.Context): Boolean = runCatching {
    Build.VERSION.SDK_INT >= 30 &&
        ctx.packageManager.getInstallSourceInfo(ctx.packageName).installingPackageName == "com.android.vending"
}.getOrDefault(false)

private class OverlayAsk(val ask: () -> Unit, val help: () -> Unit)

/**
 * «اسمح» for the overlay: Android has no Allow prompt for it, so this opens the app's own
 * "display over other apps" page. Android 13+ blocks that permission for apps installed outside
 * a store until the user allows "restricted settings" in App info. We can't do it for them, but
 * when they come back without it we walk them through it.
 */
@Composable
private fun rememberOverlayAsk(tick: Int, overlayOk: Boolean): OverlayAsk {
    val ctx = LocalContext.current
    var overlayAsked by remember { mutableStateOf(false) }
    var restrictedHelp by remember { mutableStateOf(false) }
    LaunchedEffect(tick, overlayOk) {
        if (overlayOk) overlayAsked = false
        else if (overlayAsked && Build.VERSION.SDK_INT >= 33 && !fromPlay(ctx)) restrictedHelp = true
    }
    if (restrictedHelp) {
        AlertDialog(
            onDismissRequest = { restrictedHelp = false; overlayAsked = false },
            title = { Text("الموبايل قافل الإذن ده") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("أندرويد بيقفل الإذن ده لأي أبلكيشن متسطّب من برّه المتجر، ولازم تفتحه إنت مرة واحدة:")
                    Text("1. دوس «افتح معلومات التطبيق» تحت")
                    Text("2. دوس ⋮ (التلات نقط) فوق")
                    Text("3. اختار «السماح بالإعدادات المقيدة» (Allow restricted settings) وأكّد")
                    Text("4. ارجع هنا ودوس «اسمح» تاني")
                    Muted("لو مش لاقي التلات نقط، افتح «اسمح» مرة الأول ولما يرفض ارجع جرّب تاني. ده مش هيظهر للي هينزّل الأبلكيشن من Google Play.")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    restrictedHelp = false
                    overlayAsked = true
                    openSystemPage(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
                }) { Text("افتح معلومات التطبيق") }
            },
            dismissButton = { TextButton(onClick = { restrictedHelp = false; overlayAsked = false }) { Text("بعدين") } },
        )
    }

    return remember {
        OverlayAsk(
            ask = {
                overlayAsked = true
                openSystemPage(ctx, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
            },
            help = { restrictedHelp = true },
        )
    }
}

@Composable
private fun PermissionRow(title: String, desc: String, onFix: () -> Unit) {
    val x = LocalExtra.current
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(x.goldSoft).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSecondaryContainer)
            Text(desc, fontSize = 12.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = .8f))
        }
        Spacer(Modifier.width(8.dp))
        Button(onClick = onFix, shape = CircleShape) { Text("اسمح") }
    }
}
