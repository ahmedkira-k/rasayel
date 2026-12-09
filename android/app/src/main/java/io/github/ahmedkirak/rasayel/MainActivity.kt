package io.github.ahmedkirak.rasayel

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ahmedkirak.rasayel.core.Merge
import io.github.ahmedkirak.rasayel.core.ScheduleSettings
import io.github.ahmedkirak.rasayel.core.VerseRef
import java.time.format.DateTimeFormatter

private sealed interface Screen {
    data object Home : Screen
    data object Add : Screen
    data object Settings : Screen
    data class Pick(val surah: Int, val ayah: Int) : Screen
    data class View(val id: String) : Screen
}

class MainActivity : ComponentActivity() {
    private val openVerse = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Notifier.ensureChannels(this)
        handle(intent)
        val store = Store(this)
        setContent {
            val dark = isSystemInDarkTheme()
            val colors = if (dark) darkColorScheme(primary = Color(0xFF7FC8A9)) else lightColorScheme(primary = Color(0xFF1F6F54))
            MaterialTheme(colorScheme = colors) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    App(store, openVerse.value) { openVerse.value = null }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        intent?.getStringExtra(Notifier.EXTRA_VERSE)?.let { openVerse.value = it }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun App(store: Store, verseFromNotification: String?, consumed: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val quran = remember { Quran.get(ctx) }
    val cat = store.catalog
    var st by remember { mutableStateOf(store.load()) }
    var rev by remember { mutableIntStateOf(0) } // bump to recompose after in-place edits
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    // Verses that arrived with the last update; captured once, then marked as seen.
    val freshIds = remember { Merge.new(cat, st.user).toSet() }

    fun commit() {
        store.save(st)
        Alarms.scheduleNext(ctx, st)
        rev++
    }

    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        if (st.user.seenCatalogVersion != cat.version) {
            Merge.markSeen(cat, st.user)
        }
        commit()
    }
    LaunchedEffect(verseFromNotification) {
        verseFromNotification?.let { screen = Screen.View(it); consumed() }
    }
    BackHandler(enabled = screen != Screen.Home) {
        screen = if (screen is Screen.Pick) Screen.Add else Screen.Home
    }

    val title = when (screen) {
        Screen.Home -> "رسايل"
        Screen.Add, is Screen.Pick -> "إضافة آية"
        Screen.Settings -> "الإعدادات"
        is Screen.View -> "الآية"
    }
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(title, fontWeight = FontWeight.Bold) },
            navigationIcon = {
                if (screen != Screen.Home) IconButton(onClick = { screen = Screen.Home }) { Icon(Icons.Filled.Close, "رجوع") }
            },
            actions = {
                if (screen == Screen.Home) {
                    IconButton(onClick = { screen = Screen.Add }) { Icon(Icons.Filled.Add, "إضافة") }
                    IconButton(onClick = { screen = Screen.Settings }) { Icon(Icons.Filled.Settings, "الإعدادات") }
                }
            },
        )
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            rev // read so edits recompose
            when (val s = screen) {
                Screen.Home -> HomeScreen(quran, Merge.active(cat, st.user), freshIds) { id ->
                    Merge.remove(cat, st.user, id); commit()
                }
                Screen.Add -> AddScreen(quran) { su, a -> screen = Screen.Pick(su, a) }
                is Screen.Pick -> PickScreen(quran, s.surah, s.ayah) { id ->
                    Merge.add(cat, st.user, id); commit(); screen = Screen.Home
                }
                Screen.Settings -> SettingsScreen(st.settings, st, onSave = { st.settings = it; commit() }, onRestore = {
                    Merge.restoreDefaults(st.user); commit()
                }, onTest = { store.pickNext(st)?.let { Notifier.showVerse(ctx, it) }; store.save(st) })
                is Screen.View -> ViewScreen(quran, s.id)
            }
        }
    }
}

@Composable
private fun HomeScreen(q: Quran, ids: List<String>, fresh: Set<String>, onRemove: (String) -> Unit) {
    var confirm by remember { mutableStateOf<String?>(null) }
    if (ids.isEmpty()) {
        Text("مفيش آيات. دوس + عشان تضيف، أو رجّع الآيات الافتراضية من الإعدادات.", Modifier.padding(24.dp))
        return
    }
    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(ids, key = { it }) { id ->
            val ref = VerseRef.parse(id)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(q.label(ref), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        if (id in fresh) {
                            Spacer(Modifier.width(8.dp))
                            Text("جديد", Modifier
                                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                                color = MaterialTheme.colorScheme.onPrimary, fontSize = 11.sp)
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { confirm = id }) { Icon(Icons.Filled.Close, "شيل") }
                    }
                    Text(q.text(ref), fontSize = 19.sp, lineHeight = 34.sp)
                }
            }
        }
    }
    confirm?.let { id ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("تشيل الآية دي؟") },
            text = { Text("تقدر ترجّعها بعدين من «إضافة آية» أو «استرجاع الآيات الافتراضية».") },
            confirmButton = { TextButton(onClick = { onRemove(id); confirm = null }) { Text("شيل") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("لأ") } },
        )
    }
}

@Composable
private fun AddScreen(q: Quran, onPick: (Int, Int) -> Unit) {
    var query by remember { mutableStateOf("") }
    var surah by remember { mutableStateOf<Surah?>(null) }
    Column(Modifier.padding(12.dp)) {
        OutlinedTextField(query, { query = it; surah = null }, Modifier.fillMaxWidth(),
            label = { Text("ابحث بكلام الآية أو باسم السورة") }, singleLine = true)
        Spacer(Modifier.padding(4.dp))
        val surahHits = if (query.isBlank()) q.surahs else q.surahs.filter {
            it.name.contains(query.trim()) || it.n.toString() == query.trim()
        }
        val ayahHits = remember(query) { if (surah == null) q.search(query) else emptyList() }
        LazyColumn {
            val sur = surah
            if (sur != null) {
                item { Text("سورة ${sur.name} — اختار رقم الآية", Modifier.padding(8.dp), fontWeight = FontWeight.Bold) }
                items((1..sur.ayat).toList()) { a ->
                    Text("$a  ${q.ayah(sur.n, a)}", Modifier.fillMaxWidth().clickable { onPick(sur.n, a) }.padding(10.dp), maxLines = 2)
                    HorizontalDivider()
                }
            } else {
                if (ayahHits.isNotEmpty()) item { Text("آيات فيها الكلام ده", Modifier.padding(8.dp), fontWeight = FontWeight.Bold) }
                items(ayahHits) { (s, a) ->
                    Column(Modifier.fillMaxWidth().clickable { onPick(s, a) }.padding(10.dp)) {
                        Text("${q.surahs[s - 1].name} · $a", color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
                        Text(q.ayah(s, a), maxLines = 3)
                    }
                    HorizontalDivider()
                }
                item { Text("السور", Modifier.padding(8.dp), fontWeight = FontWeight.Bold) }
                items(surahHits) { su ->
                    Text("${su.n}. ${su.name}  (${su.ayat} آية)", Modifier.fillMaxWidth().clickable { surah = su }.padding(12.dp))
                    HorizontalDivider()
                }
            }
        }
    }
}

/** Choose the whole ayah, a run of ayat, or some words of it (tap first word, then last word). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PickScreen(q: Quran, surah: Int, ayah: Int, onAdd: (String) -> Unit) {
    val words = remember(surah, ayah) { q.words(surah, ayah) }
    val max = q.surahs[surah - 1].ayat
    var from by remember { mutableStateOf<Int?>(null) }
    var to by remember { mutableStateOf<Int?>(null) }
    var endAyah by remember { mutableIntStateOf(ayah) }
    val id = when {
        from != null -> VerseRef(surah, ayah, ayah, minOf(from!!, to ?: from!!), maxOf(from!!, to ?: from!!)).toId()
        endAyah > ayah -> VerseRef(surah, ayah, endAyah).toId()
        else -> VerseRef(surah, ayah, ayah).toId()
    }
    Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState())) {
        Text(q.label(VerseRef.parse(id)), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        Text("عايز جزء بس؟ دوس على أول كلمة وبعدين آخر كلمة.", fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            words.forEachIndexed { i, w ->
                val n = i + 1
                val lo = from?.let { minOf(it, to ?: it) }
                val hi = from?.let { maxOf(it, to ?: it) }
                val on = lo != null && n in lo..hi!!
                Text(w, fontSize = 20.sp, modifier = Modifier
                    .background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, RoundedCornerShape(6.dp))
                    .clickable {
                        endAyah = ayah
                        when {
                            from == null || to != null -> { from = n; to = null }
                            else -> to = n
                        }
                    }
                    .padding(horizontal = 4.dp, vertical = 2.dp))
            }
        }
        if (from != null) TextButton(onClick = { from = null; to = null }) { Text("الآية كاملة") }
        if (from == null && ayah < max) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                Text("لحد آية: $endAyah")
                Spacer(Modifier.weight(1f))
                OutlinedButton(onClick = { if (endAyah > ayah) endAyah-- }) { Text("−") }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = { if (endAyah < minOf(max, ayah + 5)) endAyah++ }) { Text("+") }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 12.dp))
        Text("هيظهر في النوتفكيشن:", fontSize = 13.sp)
        Text(q.text(VerseRef.parse(id)), fontSize = 19.sp, lineHeight = 34.sp, modifier = Modifier.padding(vertical = 8.dp))
        Button(onClick = { onAdd(id) }, Modifier.fillMaxWidth()) { Text("أضف") }
    }
}

/** Opened from a notification: the whole ayah, with the chosen part highlighted. */
@Composable
private fun ViewScreen(q: Quran, id: String) {
    val ref = VerseRef.parse(id)
    Column(Modifier.padding(20.dp).verticalScroll(rememberScrollState())) {
        Text(q.label(ref), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        Spacer(Modifier.padding(6.dp))
        if (ref.isPartial) {
            val words = q.words(ref.surah, ref.start)
            val hl = MaterialTheme.colorScheme.primary
            val text = androidx.compose.ui.text.buildAnnotatedString {
                words.forEachIndexed { i, w ->
                    val on = i + 1 in ref.wordFrom!!..ref.wordTo!!
                    if (on) pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold, color = hl))
                    append(w)
                    if (on) pop()
                    append(" ")
                }
            }
            Text(text, fontSize = 22.sp, lineHeight = 40.sp)
        } else {
            Text(q.text(ref), fontSize = 22.sp, lineHeight = 40.sp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsScreen(
    current: ScheduleSettings,
    st: AppState,
    onSave: (ScheduleSettings) -> Unit,
    onRestore: () -> Unit,
    onTest: () -> Unit,
) {
    var s by remember { mutableStateOf(current) }
    var fixed by remember { mutableStateOf(current.fixedTimes.joinToString("، ")) }
    val timeRx = Regex("""^([01]?\d|2[0-3]):[0-5]\d$""")
    fun ok(t: String) = timeRx.matches(t.trim())
    val fixedList = fixed.split("،", ",", " ").map { it.trim() }.filter { it.isNotEmpty() }
    val valid = ok(s.quietStart) && ok(s.quietEnd) && ok(s.randomStart) && ok(s.randomEnd) &&
        (s.mode != "fixed" || (fixedList.isNotEmpty() && fixedList.all(::ok)))

    Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState())) {
        Text("النوتفكيشن تطلع إمتى؟", fontWeight = FontWeight.Bold)
        listOf("interval" to "كل فترة ثابتة", "fixed" to "مواعيد ثابتة في اليوم", "random" to "عشوائي جوه وقت معين").forEach { (k, label) ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { s = s.copy(mode = k) }) {
                RadioButton(s.mode == k, { s = s.copy(mode = k) }); Text(label)
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 10.dp))
        when (s.mode) {
            "interval" -> {
                Text("كل قد إيه؟")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(30 to "نص ساعة", 60 to "ساعة", 120 to "ساعتين", 180 to "3 ساعات", 240 to "4 ساعات", 360 to "6 ساعات", 720 to "12 ساعة").forEach { (m, l) ->
                        FilterChip(s.intervalMinutes == m, { s = s.copy(intervalMinutes = m) }, label = { Text(l) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("ساعات هدوء (مفيش نوتفكيشن)", Modifier.weight(1f))
                    Switch(s.quietEnabled, { s = s.copy(quietEnabled = it) })
                }
                if (s.quietEnabled) Row {
                    TimeField("من", s.quietStart, Modifier.weight(1f)) { s = s.copy(quietStart = it) }
                    Spacer(Modifier.width(8.dp))
                    TimeField("لحد", s.quietEnd, Modifier.weight(1f)) { s = s.copy(quietEnd = it) }
                }
            }
            "fixed" -> OutlinedTextField(fixed, { fixed = it }, Modifier.fillMaxWidth(),
                label = { Text("المواعيد (24 ساعة)، مثلاً: 09:00، 15:00، 21:00") })
            "random" -> {
                Row {
                    TimeField("من", s.randomStart, Modifier.weight(1f)) { s = s.copy(randomStart = it) }
                    Spacer(Modifier.width(8.dp))
                    TimeField("لحد", s.randomEnd, Modifier.weight(1f)) { s = s.copy(randomEnd = it) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("كام مرة في اليوم: ${s.randomCount}", Modifier.weight(1f))
                    OutlinedButton(onClick = { if (s.randomCount > 1) s = s.copy(randomCount = s.randomCount - 1) }) { Text("−") }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = { if (s.randomCount < 12) s = s.copy(randomCount = s.randomCount + 1) }) { Text("+") }
                }
            }
        }
        Spacer(Modifier.padding(8.dp))
        Button(enabled = valid, onClick = {
            onSave(s.copy(
                fixedTimes = fixedList.map { it.padStart(5, '0') },
                quietStart = s.quietStart.trim().padStart(5, '0'), quietEnd = s.quietEnd.trim().padStart(5, '0'),
                randomStart = s.randomStart.trim().padStart(5, '0'), randomEnd = s.randomEnd.trim().padStart(5, '0'),
            ))
        }, modifier = Modifier.fillMaxWidth()) { Text("احفظ") }
        st.lastFire?.let {
            Text("آخر نوتفكيشن: ${it.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))}", fontSize = 12.sp,
                modifier = Modifier.padding(top = 6.dp))
        }
        HorizontalDivider(Modifier.padding(vertical = 14.dp))
        OutlinedButton(onClick = onTest, Modifier.fillMaxWidth()) { Text("جرّب نوتفكيشن دلوقتي") }
        Spacer(Modifier.padding(4.dp))
        OutlinedButton(onClick = onRestore, Modifier.fillMaxWidth()) { Text("استرجاع الآيات الافتراضية") }
        Text("الآيات اللي إنت ضفتها هتفضل زي ما هي.", fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.padding(8.dp))
        Text("لو النوتفكيشن بتتأخر أو مش بتظهر، شيل «رسايل» من توفير البطارية في إعدادات الموبايل.", fontSize = 12.sp)
        Spacer(Modifier.padding(8.dp))
        Text("نص القرآن من مشروع تنزيل (tanzil.net) كما هو بدون تعديل.", fontSize = 12.sp)
    }
}

@Composable
private fun TimeField(label: String, value: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, modifier, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), placeholder = { Text("23:00") })
}
