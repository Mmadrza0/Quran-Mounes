package ir.mounes.quran.ui

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.mounes.quran.AppSettings
import ir.mounes.quran.AppViewModel
import ir.mounes.quran.AudioRecordingStore
import ir.mounes.quran.CardVerse
import ir.mounes.quran.FontProvider
import ir.mounes.quran.R
import ir.mounes.quran.TafsirLoad
import ir.mounes.quran.UserDatabaseHelper
import ir.mounes.quran.WordsLoad
import ir.mounes.quran.VerseImageRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

 
@Composable
fun VerseCard(
    vm: AppViewModel,
    verse: CardVerse,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
    headerExtra: String? = null,
    note: String? = null,
    onEdit: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
    onCollapse: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val settings = vm.settings
    val quranFamily = FontProvider.fontFamily(context, settings.quranFont)
    val transFamily = FontProvider.fontFamily(context, settings.translationFont)
    val sourceInfo = vm.translationSources().firstOrNull { it.key == verse.translationKey }
    val transRtl = sourceInfo?.isRtl ?: true
    var translationOpen by remember(verse.verseId) { mutableStateOf(true) }
    val showArabic = settings.verseDisplayMode != AppSettings.DISPLAY_TRANSLATION
    val showTranslation = settings.verseDisplayMode != AppSettings.DISPLAY_AYAH && translationOpen

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = if (highlight) BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)) else null
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "سوره ${verse.surahName} • آیه ${persian(verse.verseNumber)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                if (headerExtra != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            headerExtra,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                if (onCollapse != null) {
                    IconButton(onClick = onCollapse, modifier = Modifier.size(34.dp)) {
                        Icon(
                            painterResource(R.drawable.ic_close), "جمع کردن آیه امروز",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (onEdit != null) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                        Icon(
                            painterResource(R.drawable.ic_edit), "ویرایش",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (onRemove != null) {
                    IconButton(onClick = onRemove, modifier = Modifier.size(34.dp)) {
                        Icon(
                            painterResource(R.drawable.ic_delete), "حذف",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            VerseActions(vm, verse, showOpenInQuran = true, onToggleTranslation = { translationOpen = !translationOpen }, translationOpen = translationOpen, showTextControls = false)
            Spacer(Modifier.height(6.dp))
            if (showArabic) SelectionContainer { Text(
                verse.arabic,
                fontFamily = quranFamily,
                fontSize = settings.arabicSp.sp,
                lineHeight = (settings.arabicSp * 1.9f).sp,
                textAlign = TextAlign.Right,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth()
            ) }
            if (showTranslation) {
                Spacer(Modifier.height(8.dp))
                CompositionLocalProviderTransDirection(transRtl) {
                    SelectionContainer { Text(
                        verse.translation,
                        fontFamily = transFamily,
                        fontSize = (if (transRtl) settings.faSp else settings.enSp).sp,
                        lineHeight = ((if (transRtl) settings.faSp else settings.enSp) * 1.75f).sp,
                        textAlign = if (transRtl) TextAlign.Right else TextAlign.Left,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) }
                }
            }
            VerseTextControls(vm, verse, onToggleTranslation = { translationOpen = !translationOpen }, translationOpen = translationOpen)
            if (!note.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        "یادداشت: $note",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(10.dp)
                    )
                }
            }
            VerseExpansions(vm, verse.verseId, verse.surahId, verse.verseNumber)
        }
    }
}

@Composable
fun CompositionLocalProviderTransDirection(rtl: Boolean, content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(
        LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
        content = content
    )
}

 
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VerseActions(
    vm: AppViewModel,
    verse: CardVerse,
    showOpenInQuran: Boolean,
    onToggleTranslation: (() -> Unit)? = null,
    translationOpen: Boolean = true,
    showTextControls: Boolean = true
) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val coroutineScope = rememberCoroutineScope()
    fun copyText(text: String, confirmation: String) {
        coroutineScope.launch {
            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(null, text)))
            toast(context, confirmation)
        }
    }
    var showSave by remember { mutableStateOf(false) }
    var copyMenu by remember { mutableStateOf(false) }
    var shareDialog by remember { mutableStateOf(false) }
    var showRecordChoice by remember { mutableStateOf(false) }
    var pendingRecordingKind by remember { mutableStateOf<String?>(null) }
    val audioPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val kind = pendingRecordingKind
        pendingRecordingKind = null
        if (granted && kind != null) vm.startRecording(verse.verseId, kind) { ok ->
            if (!ok) toast(context, "ضبط صدا آغاز نشد؛ دسترسی میکروفون را بررسی کنید.")
        } else if (!granted) toast(context, "برای ضبط صدا، اجازه استفاده از میکروفون لازم است.")
    }
    val isSaved = vm.savedIds.contains(verse.verseId)
    val wordsOpen = vm.wordsExpanded[verse.verseId] == true

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        IconButton(onClick = {
            vm.wordsExpanded[verse.verseId] = !wordsOpen
            if (!wordsOpen) vm.ensureWords(verse.verseId, verse.surahId, verse.verseNumber)
            toast(context, if (wordsOpen) "واژه‌به‌واژه بسته شد." else "واژه‌به‌واژه باز شد.")
        }, modifier = Modifier.size(36.dp)) {
            Icon(painterResource(R.drawable.ic_words), "واژه‌به‌واژه", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
        }
        if (vm.activeRecordingVerseId == verse.verseId) {
            IconButton(onClick = { vm.stopRecording(); toast(context, "ضبط پایان یافت.") }, modifier = Modifier.size(36.dp)) {
                Icon(painterResource(R.drawable.ic_mic), "پایان ضبط", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(19.dp))
            }
        } else {
            IconButton(onClick = { showRecordChoice = true; toast(context, "انتخاب نوع ضبط") }, enabled = vm.activeRecordingVerseId == null, modifier = Modifier.size(36.dp)) {
                Icon(painterResource(R.drawable.ic_mic), "ضبط صدا", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
            }
        }
        vm.recordingsFor(verse.verseId).forEach { recording ->
            IconButton(onClick = { vm.playRecording(recording) }, modifier = Modifier.size(36.dp)) {
                Icon(painterResource(R.drawable.ic_play), "پخش ${recording.label}", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
            }
        }
        IconButton(onClick = { showSave = true; toast(context, if (isSaved) "ویرایش ذخیره آیه" else "ذخیره آیه") }, modifier = Modifier.size(36.dp)) {
            Icon(painterResource(if (isSaved) R.drawable.ic_bookmark else R.drawable.ic_bookmark_border), if (isSaved) "ذخیره‌شده" else "ذخیره آیه", tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
        }
        if (showOpenInQuran) {
            IconButton(onClick = { vm.goToVerse(verse.verseId); toast(context, "رفتن به جایگاه آیه در قرآن") }, modifier = Modifier.size(36.dp)) {
                Icon(painterResource(R.drawable.ic_book), "نمایش در قرآن", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
            }
        }
        Box {
            IconButton(onClick = { copyMenu = true }, modifier = Modifier.size(36.dp)) {
                Icon(
                    painterResource(R.drawable.ic_copy), "کپی",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }
            DropdownMenu(expanded = copyMenu, onDismissRequest = { copyMenu = false }) {
                DropdownMenuItem(
                    text = { Text("کپی متن عربی") },
                    onClick = {
                        copyMenu = false
                        copyText(verse.arabic, "متن عربی کپی شد.")
                    }
                )
                DropdownMenuItem(
                    text = { Text("کپی ترجمه") },
                    onClick = {
                        copyMenu = false
                        copyText(verse.translation, "ترجمه کپی شد.")
                    }
                )
                DropdownMenuItem(
                    text = { Text("کپی تفسیر") },
                    onClick = {
                        copyMenu = false
                        vm.getTafsirForCopy(verse.verseId) { text ->
                            if (text != null) {
                                copyText(text, "تفسیر کپی شد.")
                            } else {
                                toast(context, "تفسیری برای این آیه یافت نشد.")
                            }
                        }
                    }
                )
            }
        }
        IconButton(
            onClick = { shareDialog = true },
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                painterResource(R.drawable.ic_share), "اشتراک‌گذاری",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp)
            )
        }
        IconButton(onClick = { vm.openCompare(verse) }, modifier = Modifier.size(36.dp)) {
            Icon(
                painterResource(R.drawable.ic_translate), "مقایسه ترجمه‌ها",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp)
            )
        }
        if (showTextControls) VerseTextControls(vm, verse, onToggleTranslation, translationOpen)
    }
    if (showSave) {
        SaveVerseDialog(vm, verse) { showSave = false }
    }
    if (shareDialog) VerseShareDialog(verse, onDismiss = { shareDialog = false })
    if (showRecordChoice) {
        AlertDialog(
            onDismissRequest = { showRecordChoice = false },
            title = { Text("ضبط صدای آیه") },
            text = { Text("قصد تلاوت آیه یا خواندن ترجمه را دارید؟") },
            confirmButton = {
                Column {
                    TextButton(onClick = {
                        showRecordChoice = false
                        val kind = AudioRecordingStore.KIND_RECITATION
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            vm.startRecording(verse.verseId, kind)
                        } else { pendingRecordingKind = kind; audioPermission.launch(Manifest.permission.RECORD_AUDIO) }
                    }) { Text("تلاوت آیه") }
                    TextButton(onClick = {
                        showRecordChoice = false
                        val kind = AudioRecordingStore.KIND_TRANSLATION
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            vm.startRecording(verse.verseId, kind)
                        } else { pendingRecordingKind = kind; audioPermission.launch(Manifest.permission.RECORD_AUDIO) }
                    }) { Text("خواندن ترجمه") }
                }
            },
            dismissButton = { TextButton(onClick = { showRecordChoice = false }) { Text("انصراف") } }
        )
    }
}

@Composable
fun VerseTextControls(vm: AppViewModel, verse: CardVerse, onToggleTranslation: (() -> Unit)?, translationOpen: Boolean) {
    val context = LocalContext.current
    val tafsirOpen = vm.tafsirExpanded[verse.verseId] == true
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton(onClick = {
            vm.tafsirExpanded[verse.verseId] = !tafsirOpen
            if (!tafsirOpen) vm.ensureTafsir(verse.verseId)
        }) { Text("تفسیر", style = MaterialTheme.typography.labelMedium) }
        if (onToggleTranslation != null) TextButton(onClick = {
            onToggleTranslation()
            toast(context, if (translationOpen) "ترجمه پنهان شد." else "ترجمه نمایش داده شد.")
        }) { Text("ترجمه", style = MaterialTheme.typography.labelMedium) }
    }
    if (tafsirOpen) {
        val orderedSources = listOf(vm.settings.defaultTafsir, AppSettings.TAFSIR_NEMOONEH, AppSettings.TAFSIR_ALMIZAN, AppSettings.TAFSIR_MAJMA).distinct()
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            orderedSources.forEach { source ->
                FilterChip(selected = vm.tafsirSourceFor(verse.verseId) == source,
                    onClick = { vm.selectTafsirForVerse(verse.verseId, source) },
                    label = { Text(vm.tafsirTitle(source), style = MaterialTheme.typography.labelSmall) })
            }
        }
    }
}

 
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VerseExpansions(vm: AppViewModel, verseId: Int, surahId: Int, ayah: Int) {
    val context = LocalContext.current
    val settings = vm.settings
    val transFamily = FontProvider.fontFamily(context, settings.translationFont)
    val wordFamily = FontProvider.fontFamily(context, AppSettings.FONT_AMIRI)
    var fullScreenTafsir by remember(verseId) { mutableStateOf(false) }

    if (vm.tafsirExpanded[verseId] == true) {
        val tafsirSource = vm.tafsirSourceFor(verseId)
        val tafsirStateKey = vm.tafsirStateKey(verseId, tafsirSource)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f), modifier = Modifier.size(30.dp)) {
                IconButton(onClick = { vm.tafsirExpanded[verseId] = false }) {
                    Icon(painterResource(R.drawable.ic_close), "جمع‌کردن تفسیر", tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f), modifier = Modifier.size(16.dp))
                }
            }
            IconButton(onClick = { fullScreenTafsir = true }, modifier = Modifier.size(34.dp)) {
                Icon(painterResource(R.drawable.ic_book), "خواندن تفسیر در صفحه کامل", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            vm.tafsirTitle(tafsirSource),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(6.dp))
        when (val state = vm.tafsirStates[tafsirStateKey]) {
            is TafsirLoad.Loaded -> {
                val text = state.text
                val isParagraphFormatted = tafsirSource == AppSettings.TAFSIR_MAJMA || tafsirSource == AppSettings.TAFSIR_ALMIZAN
                LaunchedEffect(verseId, tafsirSource, text) {
                    kotlinx.coroutines.delay((text.length * 12L).coerceIn(4_000L, 15_000L))
                    if (vm.tafsirExpanded[verseId] == true) vm.recordTafsirRead(verseId, tafsirSource)
                }
                val paragraphs = remember(text, tafsirSource) {
                    if (isParagraphFormatted) ir.mounes.quran.TafsirTextFormatter.paragraphs(text)
                    else text.split(Regex("\\n\\s*\\n")).filter { it.isNotEmpty() }
                }
                if (text.length > 8000) {
                    
                    
                    SelectionContainer { LazyColumn(
                        modifier = Modifier.fillMaxWidth().height(440.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(paragraphs) { p ->
                            Text(
                                p,
                                fontFamily = transFamily,
                                fontSize = settings.tafsirSp.sp,
                                lineHeight = (settings.tafsirSp * 1.8f).sp,
                                textAlign = TextAlign.Right,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } }
                } else if (isParagraphFormatted) {
                    SelectionContainer {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            paragraphs.forEach { paragraph ->
                                Text(
                                    paragraph,
                                    fontFamily = transFamily,
                                    fontSize = settings.tafsirSp.sp,
                                    lineHeight = (settings.tafsirSp * 1.8f).sp,
                                    textAlign = TextAlign.Justify,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                } else {
                    SelectionContainer { Text(
                        text,
                        fontFamily = transFamily,
                        fontSize = settings.tafsirSp.sp,
                        lineHeight = (settings.tafsirSp * 1.8f).sp,
                        textAlign = TextAlign.Right,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) }
                }
            }
            is TafsirLoad.Loading -> SmallLoading()
            is TafsirLoad.Missing -> Text(
                "تفسیری برای این آیه یافت نشد.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            null -> {
                LaunchedEffect(verseId, tafsirSource) { vm.ensureTafsir(verseId, tafsirSource) }
                SmallLoading()
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    if (vm.wordsExpanded[verseId] == true) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(8.dp))
        Text(
            "واژه‌به‌واژه (برای دیدن همه کاربردها، روی واژه بزنید)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        when (val state = vm.wordsStates[verseId]) {
            is WordsLoad.Loaded -> FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.words.forEach { word ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable { vm.showOccurrences(word.arabic) }
                    ) {
                        Column(
                            Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(word.arabic, fontFamily = wordFamily, fontSize = 19.sp, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                word.fa ?: "—",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (word.en != null) {
                                CompositionLocalProviderTransDirection(false) {
                                    Text(
                                        word.en,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }
            is WordsLoad.Loading -> SmallLoading()
            is WordsLoad.Missing -> Text(
                "واژه‌ای برای این آیه یافت نشد.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            null -> {
                LaunchedEffect(verseId) { vm.ensureWords(verseId, surahId, ayah) }
                SmallLoading()
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    if (fullScreenTafsir) {
        val fullKey = vm.tafsirStateKey(verseId, vm.tafsirSourceFor(verseId))
        androidx.compose.ui.window.Dialog(onDismissRequest = { fullScreenTafsir = false }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(vm.tafsirTitle(vm.tafsirSourceFor(verseId)), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                            Text("سوره ${persian(surahId)} • آیه ${persian(ayah)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { fullScreenTafsir = false }) { Icon(painterResource(R.drawable.ic_close), "بستن مطالعه تفسیر") }
                    }
                        HorizontalDivider()
                        Spacer(Modifier.height(10.dp))
                        when (val fullState = vm.tafsirStates[fullKey]) {
                            is TafsirLoad.Loaded -> SelectionContainer {
                                val paragraphs = remember(fullState.text, vm.tafsirSourceFor(verseId)) {
                                    if (vm.tafsirSourceFor(verseId) == AppSettings.TAFSIR_MAJMA ||
                                        vm.tafsirSourceFor(verseId) == AppSettings.TAFSIR_ALMIZAN
                                    ) ir.mounes.quran.TafsirTextFormatter.paragraphs(fullState.text)
                                    else fullState.text.split(Regex("\\n\\s*\\n")).filter { it.isNotEmpty() }
                                }
                                LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    items(paragraphs) { paragraph ->
                                        Text(paragraph, fontFamily = transFamily, fontSize = settings.tafsirSp.sp,
                                        lineHeight = (settings.tafsirSp * 1.9f).sp, textAlign = TextAlign.Justify,
                                        color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }
                        is TafsirLoad.Loading, null -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { SmallLoading() }
                        is TafsirLoad.Missing -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { Text("تفسیری برای این آیه یافت نشد.") }
                    }
                }
            }
        }
    }
}

@Composable
fun SmallLoading() {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.Center) {
        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
    }
}

 
@Composable
fun SaveVerseDialog(vm: AppViewModel, verse: CardVerse, onDismiss: () -> Unit) {
    val existing = vm.savedMeta(verse.verseId)
    val cats = vm.categories
    var selectedCat by remember { mutableStateOf(existing?.categoryId ?: UserDatabaseHelper.DEFAULT_CATEGORY_ID) }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var showCatPicker by remember { mutableStateOf(false) }
    var newCatMode by remember { mutableStateOf(false) }
    var newCatName by remember { mutableStateOf("") }
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing != null) "ویرایش آیه ذخیره‌شده" else "ذخیره آیه", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column {
                Text(
                    "سوره ${verse.surahName} • آیه ${persian(verse.verseNumber)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Box {
                    OutlinedTextField(
                        value = cats.firstOrNull { it.id == selectedCat }?.name ?: UserDatabaseHelper.DEFAULT_CATEGORY_NAME,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("دسته‌بندی") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Box(Modifier.matchParentSize().clickable { showCatPicker = true })
                }
                if (newCatMode) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newCatName,
                            onValueChange = { newCatName = it },
                            label = { Text("نام دسته جدید") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(6.dp))
                        TextButton(onClick = {
                            vm.addCategory(newCatName) { cat ->
                                if (cat == null) {
                                    toast(context, "نام دسته معتبر نیست.")
                                } else {
                                    selectedCat = cat.id
                                    newCatMode = false
                                    newCatName = ""
                                }
                            }
                        }) { Text("افزودن") }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("یادداشت شخصی") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.saveVerse(verse.verseId, selectedCat, note.trim())
                toast(context, if (existing != null) "آیه به‌روزرسانی شد." else "آیه ذخیره شد.")
                onDismiss()
            }) { Text("ذخیره") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
    if (showCatPicker) {
        val items = cats.map { PickerItem(it.name) } + PickerItem("+ افزودن دسته جدید")
        val selected = cats.indexOfFirst { it.id == selectedCat }
        PickerDialog(
            title = "انتخاب دسته‌بندی",
            items = items,
            selectedIndex = selected,
            onSelect = { index ->
                showCatPicker = false
                if (index < cats.size) {
                    selectedCat = cats[index].id
                } else {
                    newCatMode = true
                }
            },
            onDismiss = { showCatPicker = false }
        )
    }
}

 
@Composable
fun OccurrenceDialogView(vm: AppViewModel) {
    val dialog = vm.occurrenceDialog ?: return
    val context = LocalContext.current
    val wordFamily = FontProvider.fontFamily(context, AppSettings.FONT_AMIRI)
    val surahNames = remember(vm.surahInfos) { vm.surahInfos.associate { it.surahId to it.name } }
    AlertDialog(
        onDismissRequest = { vm.dismissOccurrences() },
        title = { Text("کاربردهای «${dialog.word}»", style = MaterialTheme.typography.titleMedium) },
        text = {
            when {
                dialog.loading -> SmallLoading()
                dialog.occurrences.isEmpty() -> Text(
                    "موردی یافت نشد.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                else -> LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(dialog.occurrences) { occ ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.dismissOccurrences()
                                    vm.openSurahAyah(occ.surahId, occ.ayah)
                                }
                                .padding(vertical = 8.dp)
                        ) {
                            Text(
                                "سوره ${surahNames[occ.surahId] ?: occ.surahId.toString()} • آیه ${persian(occ.ayah)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(occ.arabic, fontFamily = wordFamily, fontSize = 19.sp)
                            if (occ.fa != null) {
                                Text(occ.fa, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            HorizontalDivider(Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { vm.dismissOccurrences() }) { Text("بستن") } }
    )
}

 
@Composable
fun CompareDialogView(vm: AppViewModel) {
    val dialog = vm.compareDialog ?: return
    val context = LocalContext.current
    val transFamily = FontProvider.fontFamily(context, vm.settings.translationFont)
    AlertDialog(
        onDismissRequest = { vm.dismissCompare() },
        title = {
            Text(
                "مقایسه ترجمه‌ها • سوره ${dialog.verse.surahName} آیه ${persian(dialog.verse.verseNumber)}",
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            if (dialog.loading) {
                SmallLoading()
            } else {
                LazyColumn(Modifier.heightIn(max = 440.dp)) {
                    items(dialog.items) { (info, text) ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                            Text(
                                info.title + (info.author?.let { " — $it" } ?: ""),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(4.dp))
                            CompositionLocalProviderTransDirection(info.isRtl) {
                                Text(
                                    text,
                                    fontFamily = transFamily,
                                    fontSize = (if (info.isRtl) vm.settings.faSp else vm.settings.enSp).sp,
                                    lineHeight = ((if (info.isRtl) vm.settings.faSp else vm.settings.enSp) * 1.7f).sp,
                                    textAlign = if (info.isRtl) TextAlign.Right else TextAlign.Left,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { vm.dismissCompare() }) { Text("بستن") } }
    )
}

@Composable
fun VerseShareDialog(verse: CardVerse, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(VerseImageRenderer.ARABIC_AND_TRANSLATION) }
    var working by remember { mutableStateOf(false) }
    val saveImage = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        if (uri != null) scope.launch {
            working = true
            try {
                val file = withContext(Dispatchers.IO) { VerseImageRenderer.render(context, listOf(verse), mode) }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { output -> file.inputStream().use { it.copyTo(output) } }
                        ?: error("فایل مقصد باز نشد.")
                }
                toast(context, "تصویر آیه ذخیره شد.")
                onDismiss()
            } catch (e: Exception) { toast(context, e.message ?: "ساخت تصویر ناموفق بود.") }
            finally { working = false }
        }
    }
    fun selectedText(): String = buildList {
        add("سوره ${verse.surahName} • آیه ${persian(verse.verseNumber)}")
        if (mode != VerseImageRenderer.TRANSLATION_ONLY) add(verse.arabic)
        if (mode != VerseImageRenderer.ARABIC_ONLY && verse.translation.isNotBlank()) add(verse.translation)
    }.joinToString("\n\n") + "\n\n— مونس"

    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        title = { Text("اشتراک‌گذاری آیه") },
        text = {
            Column {
                Text("محتوای خروجی را انتخاب کنید. تصویر فقط برای ذخیره روی دستگاه ساخته می‌شود.", style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        VerseImageRenderer.ARABIC_ONLY to "فقط آیه",
                        VerseImageRenderer.TRANSLATION_ONLY to "فقط ترجمه",
                        VerseImageRenderer.ARABIC_AND_TRANSLATION to "آیه و ترجمه"
                    ).forEach { (key, label) ->
                        FilterChip(selected = mode == key, onClick = { mode = key }, label = { Text(label) })
                    }
                }
                if (working) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).size(28.dp))
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(enabled = !working, onClick = {
                    try {
                        val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, selectedText()) }
                        context.startActivity(Intent.createChooser(send, "ارسال متن آیه"))
                        onDismiss()
                    } catch (_: Exception) { toast(context, "ارسال متن آغاز نشد.") }
                }) { Text("ارسال به‌صورت متن") }
                TextButton(enabled = !working, onClick = {
                    saveImage.launch("Ayah-${verse.verseNumber}-${System.currentTimeMillis()}.png")
                }) { Text("ذخیرهٔ تصویر…") }
            }
        },
        dismissButton = { TextButton(enabled = !working, onClick = onDismiss) { Text("انصراف") } }
    )
}
