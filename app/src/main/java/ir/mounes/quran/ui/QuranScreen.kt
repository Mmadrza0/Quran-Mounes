package ir.mounes.quran.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.mounes.quran.AppViewModel
import ir.mounes.quran.AppSettings
import ir.mounes.quran.CardVerse
import ir.mounes.quran.FontProvider
import ir.mounes.quran.NavTarget
import ir.mounes.quran.R
import ir.mounes.quran.ReaderVerse
import ir.mounes.quran.SurahInfo
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

private sealed class ReaderItem {
    abstract val key: String

    data class SurahHeader(val surahId: Int, val name: String, val info: SurahInfo?) : ReaderItem() {
        override val key = "s$surahId"
    }

    data class PageHeader(val page: Int) : ReaderItem() {
        override val key = "p$page"
    }

    data class Verse(val v: ReaderVerse) : ReaderItem() {
        override val key = "v${v.verseId}"
    }
}

private fun buildReaderItems(verses: List<ReaderVerse>, infos: Map<Int, SurahInfo>): List<ReaderItem> {
    val out = ArrayList<ReaderItem>(verses.size + 40)
    var lastSurah = -1
    var lastPage = -1
    for (v in verses) {
        if (v.surahId != lastSurah) {
            out.add(ReaderItem.SurahHeader(v.surahId, v.surahName, infos[v.surahId]))
            lastSurah = v.surahId
            lastPage = -1
        }
        if (v.pageNumber > 0 && v.pageNumber != lastPage) {
            out.add(ReaderItem.PageHeader(v.pageNumber))
            lastPage = v.pageNumber
        }
        out.add(ReaderItem.Verse(v))
    }
    return out
}

@OptIn(ExperimentalLayoutApi::class, FlowPreview::class)
@Composable
fun QuranScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val settings = vm.settings
    val quranFamily = FontProvider.fontFamily(context, settings.quranFont)
    val transFamily = FontProvider.fontFamily(context, settings.translationFont)

    var pickerExpanded by rememberSaveable { mutableStateOf(true) }
    var mode by rememberSaveable { mutableStateOf(0) }
    var selSurah by rememberSaveable { mutableStateOf(1) }
    var selAyah by rememberSaveable { mutableStateOf(1) }
    var selJuz by rememberSaveable { mutableStateOf(1) }
    var selHizb by rememberSaveable { mutableStateOf(1) }
    var selPage by rememberSaveable { mutableStateOf(1) }
    var showSurahPicker by remember { mutableStateOf(false) }
    var showAyahPicker by remember { mutableStateOf(false) }
    var showJuzPicker by remember { mutableStateOf(false) }
    var showHizbPicker by remember { mutableStateOf(false) }
    var showPagePicker by remember { mutableStateOf(false) }
    var badgeText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(vm.navTarget) {
        when (val t = vm.navTarget) {
            is NavTarget.Surah -> {
                mode = 0
                selSurah = t.surahId
                selAyah = t.ayah ?: 1
            }
            is NavTarget.Juz -> { mode = 1; selJuz = t.number }
            is NavTarget.Hizb -> { mode = 2; selHizb = t.number }
            is NavTarget.Page -> { mode = 3; selPage = t.number }
        }
    }

    val surahInfos = vm.surahInfos
    val surahNames = remember(surahInfos) { surahInfos.associate { it.surahId to it.name } }
    val items = remember(vm.readerVerses, surahInfos) { buildReaderItems(vm.readerVerses, surahInfos.associateBy { it.surahId }) }

    LaunchedEffect(vm.readerScrollTarget, items) {
        val target = vm.readerScrollTarget ?: return@LaunchedEffect
        if (items.isEmpty()) {
            vm.consumeReaderScrollTarget()
            return@LaunchedEffect
        }
        val index = if (target == AppViewModel.SCROLL_TO_TOP) 0
        else items.indexOfFirst { it is ReaderItem.Verse && it.v.verseId == target }
        if (index < 0) {
            vm.consumeReaderScrollTarget()
            return@LaunchedEffect
        }
        withTimeoutOrNull(3000) {
            snapshotFlow { vm.quranListState.layoutInfo.totalItemsCount }.first { it == items.size }
        }
        vm.quranListState.scrollToItem(index)
        withTimeoutOrNull(1000) {
            snapshotFlow { vm.quranListState.firstVisibleItemIndex }.first { it == index }
        }
        if (vm.readerScrollTarget == target) vm.consumeReaderScrollTarget()
    }

    LaunchedEffect(Unit) {
        snapshotFlow {
            val info = vm.quranListState.layoutInfo
            Triple(
                info.visibleItemsInfo.lastOrNull()?.index ?: -1,
                info.totalItemsCount,
                vm.readerScrollTarget
            )
        }.collect { (last, total, scrollTarget) ->
            if (total > 0 && last >= total - 4 && scrollTarget == null) {
                vm.loadMoreReader()
            }
        }
    }

    LaunchedEffect(items) {
        snapshotFlow { vm.quranListState.firstVisibleItemIndex }
            .debounce(700)
            .collect { index ->
                if (vm.readerLoading || vm.readerScrollTarget != null) return@collect
                val verse = firstVerseFrom(items, index) ?: return@collect
                vm.saveReadingPosition(verse)
            }
    }

    val latestItems by rememberUpdatedState(items)
    DisposableEffect(Unit) {
        onDispose {
            if (!vm.readerLoading && vm.readerScrollTarget == null) {
                val verse = firstVerseFrom(latestItems, vm.quranListState.firstVisibleItemIndex)
                if (verse != null) vm.saveReadingPosition(verse)
            }
        }
    }

    LaunchedEffect(items) {
        snapshotFlow {
            if (!vm.readerLoading && vm.readerScrollTarget == null)
                firstVerseFrom(items, vm.quranListState.firstVisibleItemIndex)
            else null
        }.distinctUntilChanged { old, new -> old?.verseId == new?.verseId }
            .collectLatest { verse ->
                if (verse != null) {
                    
                    
                    val threshold = (verse.arabic.length * 45L).coerceIn(2_500L, 12_000L)
                    delay(threshold)
                    val stillVisible = !vm.readerLoading && vm.readerScrollTarget == null &&
                        firstVerseFrom(items, vm.quranListState.firstVisibleItemIndex)?.verseId == verse.verseId
                    if (stillVisible) vm.recordVerseRead(verse.verseId)
                }
            }
    }

    Column(Modifier.fillMaxSize()) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(
                    Modifier.fillMaxWidth().clickable { pickerExpanded = !pickerExpanded }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "انتخاب مقصد مطالعه",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        painterResource(if (pickerExpanded) R.drawable.ic_close else R.drawable.ic_more),
                        null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (pickerExpanded) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("سوره و آیه", "جزء", "حزب", "صفحه").forEachIndexed { i, label ->
                            FilterChip(selected = mode == i, onClick = { mode = i }, label = { Text(label, style = MaterialTheme.typography.labelMedium) })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    when (mode) {
                        0 -> {
                            Row(Modifier.fillMaxWidth()) {
                                Box(Modifier.weight(1.5f)) {
                                    OutlinedButton(onClick = { showSurahPicker = true }, modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            "سوره ${surahNames[selSurah] ?: persian(selSurah)}",
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Box(Modifier.weight(1f)) {
                                    OutlinedButton(onClick = { showAyahPicker = true }, modifier = Modifier.fillMaxWidth()) {
                                        Text("آیه ${persian(selAyah)}")
                                    }
                                }
                            }
                        }
                        1 -> OutlinedButton(onClick = { showJuzPicker = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("جزء ${persian(selJuz)}" + startSuffix(vm.juzStarts.firstOrNull { it.number == selJuz }, surahNames))
                        }
                        2 -> OutlinedButton(onClick = { showHizbPicker = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("حزب ${persian(selHizb)}" + startSuffix(vm.hizbStarts.firstOrNull { it.number == selHizb }, surahNames))
                        }
                        3 -> OutlinedButton(onClick = { showPagePicker = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("صفحه ${persian(selPage)}" + startSuffix(vm.pageStarts.firstOrNull { it.number == selPage }, surahNames))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            val target = when (mode) {
                                0 -> NavTarget.Surah(selSurah, selAyah)
                                1 -> NavTarget.Juz(selJuz)
                                2 -> NavTarget.Hizb(selHizb)
                                else -> NavTarget.Page(selPage)
                            }
                            vm.openTarget(target)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("برو") }
                }
            }
        }

        if (vm.readerLoading || vm.readerLoadingMore) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 12.dp))
        }

        if (items.isEmpty() && !vm.readerLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "آیه‌ای برای نمایش نیست.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Box(Modifier.fillMaxSize()) {
                LazyColumn(
                    state = vm.quranListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    items(items, key = { it.key }) { item ->
                        when (item) {
                            is ReaderItem.SurahHeader -> SurahHeaderView(vm, item)
                            is ReaderItem.PageHeader -> PageHeaderView(item.page)
                            is ReaderItem.Verse -> ReaderVerseView(vm, item.v, quranFamily, transFamily) { badgeText = it }
                        }
                    }
                }
                if (vm.tafsirExpanded.values.any { it }) {
                    Surface(
                        modifier = Modifier.align(Alignment.TopStart).padding(8.dp).size(38.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.58f),
                        shadowElevation = 2.dp
                    ) {
                        IconButton(onClick = { vm.tafsirExpanded.keys.toList().forEach { vm.tafsirExpanded[it] = false } }) {
                            Icon(painterResource(R.drawable.ic_close), "بستن تفسیر باز", tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    if (showSurahPicker) {
        PickerDialog(
            title = "انتخاب سوره",
            items = surahInfos.map {
                PickerItem(
                    "${persian(it.surahId)}. ${it.name}",
                    (if (it.revelationType == 1) "مکی" else "مدنی") + " • ${persian(it.verseCount)} آیه"
                )
            },
            selectedIndex = selSurah - 1,
            onSelect = {
                selSurah = it + 1
                selAyah = 1
                showSurahPicker = false
            },
            onDismiss = { showSurahPicker = false }
        )
    }
    if (showAyahPicker) {
        val count = surahInfos.firstOrNull { it.surahId == selSurah }?.verseCount ?: 7
        PickerDialog(
            title = "آیه‌های سوره ${surahNames[selSurah] ?: ""}",
            items = (1..count).map { PickerItem(persian(it)) },
            selectedIndex = (selAyah - 1).coerceIn(0, count - 1),
            onSelect = { selAyah = it + 1; showAyahPicker = false },
            onDismiss = { showAyahPicker = false }
        )
    }
    if (showJuzPicker) {
        PickerDialog(
            title = "انتخاب جزء",
            items = vm.juzStarts.map { PickerItem("جزء ${persian(it.number)}", startSuffix(it, surahNames).removePrefix(" • ")) },
            selectedIndex = selJuz - 1,
            onSelect = { selJuz = it + 1; showJuzPicker = false },
            onDismiss = { showJuzPicker = false }
        )
    }
    if (showHizbPicker) {
        PickerDialog(
            title = "انتخاب حزب",
            items = vm.hizbStarts.map { PickerItem("حزب ${persian(it.number)}", startSuffix(it, surahNames).removePrefix(" • ")) },
            selectedIndex = selHizb - 1,
            onSelect = { selHizb = it + 1; showHizbPicker = false },
            onDismiss = { showHizbPicker = false }
        )
    }
    if (showPagePicker) {
        PickerDialog(
            title = "انتخاب صفحه مصحف",
            items = vm.pageStarts.map { PickerItem("صفحه ${persian(it.number)}", startSuffix(it, surahNames).removePrefix(" • ")) },
            selectedIndex = selPage - 1,
            onSelect = { selPage = it + 1; showPagePicker = false },
            onDismiss = { showPagePicker = false }
        )
    }
    badgeText?.let { text ->
        AlertDialog(
            onDismissRequest = { badgeText = null },
            title = { Text("نشانه آیه", style = MaterialTheme.typography.titleMedium) },
            text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = { TextButton(onClick = { badgeText = null }) { Text("متوجه شدم") } }
        )
    }
}

 
private fun firstVerseFrom(items: List<ReaderItem>, index: Int): ReaderVerse? {
    val start = index.coerceAtLeast(0)
    for (i in start until items.size) {
        val item = items[i]
        if (item is ReaderItem.Verse) return item.v
    }
    for (i in minOf(start, items.size) - 1 downTo 0) {
        val item = items[i]
        if (item is ReaderItem.Verse) return item.v
    }
    return null
}

private fun startSuffix(start: ir.mounes.quran.MushafRepository.NavStart?, names: Map<Int, String>): String {
    if (start == null) return ""
    val name = names[start.surahId] ?: start.surahId.toString()
    return " • از $name آیه ${persian(start.ayahNumber)}"
}

@Composable
private fun SurahHeaderView(vm: AppViewModel, header: ReaderItem.SurahHeader) {
    val context = LocalContext.current
    val quranFamily = FontProvider.fontFamily(context, vm.settings.quranFont)
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "سوره ${header.name}",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            header.info?.let { info ->
                Text(
                    (if (info.revelationType == 1) "مکی" else "مدنی") + " • ${persian(info.verseCount)} آیه",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
            }
            if (header.surahId != 1 && header.surahId != 9 && vm.bismillah.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    vm.bismillah,
                    fontFamily = quranFamily,
                    fontSize = 21.sp,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun PageHeaderView(page: Int) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            "صفحه ${persian(page)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReaderVerseView(
    vm: AppViewModel,
    v: ReaderVerse,
    quranFamily: androidx.compose.ui.text.font.FontFamily,
    transFamily: androidx.compose.ui.text.font.FontFamily,
    onBadge: (String) -> Unit
) {
    val settings = vm.settings
    var translationOpen by rememberSaveable(v.verseId) { mutableStateOf(true) }
    val showArabic = settings.verseDisplayMode != ir.mounes.quran.AppSettings.DISPLAY_TRANSLATION
    val showTranslation = settings.verseDisplayMode != ir.mounes.quran.AppSettings.DISPLAY_AYAH && translationOpen
    val sourceInfo = vm.translationSources().firstOrNull { it.key == v.translationKey }
    val transRtl = sourceInfo?.isRtl ?: true
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        if (v.badges.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                v.badges.forEach { badge ->
                    AssistChip(
                        onClick = { onBadge(badge.explanation) },
                        label = { Text(badge.label, style = MaterialTheme.typography.labelSmall) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            labelColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        border = null
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        VerseActions(
            vm,
            CardVerse(v.verseId, v.surahId, v.surahName, v.verseNumber, v.arabic.trim(), v.translation?.trim() ?: "", v.translationKey),
            showOpenInQuran = false,
            onToggleTranslation = { translationOpen = !translationOpen },
            translationOpen = translationOpen,
            showTextControls = false
        )
        if (showArabic) SelectionContainer { Text(
            buildAnnotatedString {
                append(v.arabic.trim())
                withStyle(SpanStyle(color = MaterialTheme.colorScheme.tertiary, fontSize = (settings.arabicSp * 1.1f).sp)) {
                    append(" ﴿${arabicDigits(v.verseNumber)}﴾")
                }
            },
            fontFamily = quranFamily,
            fontSize = settings.arabicSp.sp,
            lineHeight = (settings.arabicSp * 1.95f).sp,
            textAlign = TextAlign.Right,
            modifier = Modifier.fillMaxWidth()
        ) }
        if (showTranslation && !v.translation.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            CompositionLocalProviderTransDirection(transRtl) {
                SelectionContainer { Text(
                    v.translation,
                    fontFamily = transFamily,
                    fontSize = (if (transRtl) settings.faSp else settings.enSp).sp,
                    lineHeight = ((if (transRtl) settings.faSp else settings.enSp) * 1.75f).sp,
                    textAlign = if (transRtl) TextAlign.Right else TextAlign.Left,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) }
            }
        }
        VerseTextControls(vm, CardVerse(v.verseId, v.surahId, v.surahName, v.verseNumber, v.arabic.trim(), v.translation?.trim() ?: "", v.translationKey),
            onToggleTranslation = { translationOpen = !translationOpen }, translationOpen = translationOpen)
        VerseExpansions(vm, v.verseId, v.surahId, v.verseNumber)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    }
}
