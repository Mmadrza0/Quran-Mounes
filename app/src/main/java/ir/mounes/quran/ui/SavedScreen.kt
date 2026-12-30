package ir.mounes.quran.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.FilterChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import ir.mounes.quran.AppViewModel
import ir.mounes.quran.AudioRecordingStore
import ir.mounes.quran.Category
import ir.mounes.quran.R
import ir.mounes.quran.SavedCard
import ir.mounes.quran.UserDatabaseHelper

private val PERSIAN_IRAN_LOCALE: Locale = Locale.Builder().setLanguage("fa").setRegion("IR").build()

@Composable
fun SavedScreen(vm: AppViewModel) {
    var editing by remember { mutableStateOf<SavedCard?>(null) }
    var removing by remember { mutableStateOf<SavedCard?>(null) }
    var removingAudioVerseId by remember { mutableStateOf<Int?>(null) }
    var showAudioStorage by remember { mutableStateOf(false) }
    var pendingReplace by remember { mutableStateOf<AudioRecordingStore.Recording?>(null) }
    var editingRecording by remember { mutableStateOf<AudioRecordingStore.Recording?>(null) }
    var categoryRecording by remember { mutableStateOf<AudioRecordingStore.Recording?>(null) }
    var showAudioCategories by remember { mutableStateOf(false) }
    var showSavedCategories by remember { mutableStateOf(false) }
    var newAudioCategory by remember { mutableStateOf("") }
    var audioFilterMenuExpanded by remember { mutableStateOf(false) }
    var deletingRecording by remember { mutableStateOf<AudioRecordingStore.Recording?>(null) }
    val context = LocalContext.current
    val replacePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pendingReplace?.let { vm.startRecording(it.verseId, it.kind) }
        else toast(context, "برای ضبط جایگزین، اجازه میکروفون لازم است.")
        pendingReplace = null
    }
    LaunchedEffect(vm.showStorageManager) { if (vm.showStorageManager) showAudioStorage = true }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { showAudioStorage = true }) {
                Text("مدیریت حافظه و اطلاعات ذخیره‌شده • ${vm.audioRecords.size} فایل • ${formatBytes(vm.recordingBytes())}", style = MaterialTheme.typography.labelSmall)
            }
        }

        val savedVerseCards = vm.savedCards.filter { it.verse.verseId in vm.savedIds }
        val shownAudioRecords = if (vm.audioCategoryFilter == AudioRecordingStore.ALL_AUDIO_CATEGORY) vm.audioRecords else vm.audioRecords.filter { it.categoryId == vm.audioCategoryFilter }
        if (savedVerseCards.isEmpty() && vm.audioRecords.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(painterResource(R.drawable.ic_bookmark_border), null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("هنوز آیه یا صوتی ذخیره نشده است.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("از دکمه‌های ذخیره و میکروفون روی آیه استفاده کنید.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            LazyColumn(
                state = vm.savedListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (vm.audioRecords.isNotEmpty()) {
                    item {
                        AudioSectionHeader(vm, audioFilterMenuExpanded, { audioFilterMenuExpanded = it }, { showAudioCategories = true })
                    }
                    if (vm.savedAudioExpanded && shownAudioRecords.isEmpty()) {
                        item { Text("در این دسته صوتی وجود ندارد.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    if (vm.savedAudioExpanded) items(shownAudioRecords, key = { "audio_${it.file.name}" }) { recording ->
                        val verse = vm.savedCards.firstOrNull { it.verse.verseId == recording.verseId }?.verse
                        AudioRecordingRow(
                            recording = recording,
                            categoryName = vm.audioCategories.firstOrNull { it.id == recording.categoryId }?.name ?: "پیش‌فرض",
                            verseLabel = verse?.let { "سوره ${it.surahName} • آیه ${persian(it.verseNumber)}" } ?: "آیه ${persian(recording.verseId)}",
                            onPlay = { vm.playRecording(recording) },
                            onShare = { shareRecording(context, recording) },
                            onEdit = { editingRecording = recording },
                            onGo = { vm.goToVerse(recording.verseId) },
                            onReplace = { pendingReplace = recording },
                            onDelete = { deletingRecording = recording },
                            onCategory = { categoryRecording = recording }
                        )
                    }
                }
                if (savedVerseCards.isNotEmpty()) {
                    item { SavedSectionHeader("آیات ذخیره‌شده", savedVerseCards.size, vm.savedVersesExpanded, vm.savedVersesPinned, { vm.toggleSavedSectionExpanded(false) }, { vm.toggleSavedSectionPin(false) }, { showSavedCategories = true }) }
                    if (vm.savedVersesExpanded) items(savedVerseCards, key = { "saved_${it.verse.verseId}" }) { card ->
                        VerseCard(
                            vm,
                            card.verse,
                            headerExtra = card.categoryName,
                            note = card.meta.note.takeIf { it.isNotBlank() },
                            onEdit = { editing = card },
                            onRemove = { removing = card }
                        )
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }

    pendingReplace?.let { recording ->
        val verse = vm.savedCards.firstOrNull { it.verse.verseId == recording.verseId }?.verse
        AlertDialog(
            onDismissRequest = { pendingReplace = null },
            title = { Text("جایگزینی صوت") },
            text = { Text("ضبط تازه برای ${verse?.let { "سوره ${it.surahName}، آیه ${persian(it.verseNumber)}" } ?: "آیه ${persian(recording.verseId)}"} آغاز می‌شود. فایل قبلی فقط پس از پایان موفق ضبط جایگزین خواهد شد.") },
            confirmButton = { TextButton(onClick = {
                pendingReplace = null
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) vm.startRecording(recording.verseId, recording.kind)
                else { pendingReplace = recording; replacePermission.launch(Manifest.permission.RECORD_AUDIO) }
            }) { Text("شروع ضبط") } },
            dismissButton = { TextButton(onClick = { pendingReplace = null }) { Text("انصراف") } }
        )
    }
    editingRecording?.let { recording ->
        RecordingTitleDialog(recording) { title -> vm.updateRecordingTitle(recording, title); editingRecording = null }
    }
    categoryRecording?.let { recording ->
        AlertDialog(onDismissRequest = { categoryRecording = null }, title = { Text("دسته صوت") },
            text = { Column {
                vm.audioCategories.forEach { cat -> TextButton(onClick = {
                    if (cat.id == AudioRecordingStore.ALL_AUDIO_CATEGORY) vm.audioCategoryFilter = cat.id
                    else vm.assignAudioCategory(recording, cat.id)
                    categoryRecording = null
                }) { Text(cat.name) } }
                TextButton(onClick = { categoryRecording = null; showAudioCategories = true }) { Text("ویرایش دسته‌بندی‌ها") }
            } },
            confirmButton = { TextButton(onClick = { categoryRecording = null }) { Text("بستن") } })
    }
    if (showAudioCategories) {
        AlertDialog(onDismissRequest = { showAudioCategories = false }, title = { Text("دسته‌بندی صوت‌ها") },
            text = { Column {
                vm.audioCategories.filter { it.id != AudioRecordingStore.ALL_AUDIO_CATEGORY }.forEach { cat ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(cat.name, Modifier.weight(1f))
                        if (!cat.fixed) IconButton(onClick = { vm.deleteAudioCategory(cat.id) }) { Icon(painterResource(R.drawable.ic_delete), "حذف دسته ${cat.name}", tint = MaterialTheme.colorScheme.error) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = newAudioCategory, onValueChange = { newAudioCategory = it.take(24) }, singleLine = true, label = { Text("دسته جدید") }, modifier = Modifier.weight(1f))
                    TextButton(onClick = { vm.addAudioCategory(newAudioCategory) { if (it != null) newAudioCategory = "" } }) { Text("افزودن") }
                }
            } }, confirmButton = { TextButton(onClick = { showAudioCategories = false }) { Text("بستن") } })
    }
    if (showSavedCategories) CategoryManageDialog(vm) { showSavedCategories = false }
    deletingRecording?.let { recording ->
        AlertDialog(
            onDismissRequest = { deletingRecording = null },
            title = { Text("حذف صوت ذخیره‌شده") },
            text = { Text("${recording.label}، ${formatBytes(recording.bytes)} حذف شود؟ این کار فقط پس از تأیید انجام می‌شود.") },
            confirmButton = { TextButton(onClick = { vm.deleteRecording(recording); deletingRecording = null }) { Text("حذف") } },
            dismissButton = { TextButton(onClick = { deletingRecording = null }) { Text("انصراف") } }
        )
    }
    if (showAudioStorage) {
        AudioStorageDialog(vm) {
            showAudioStorage = false
            vm.showStorageManager = false
        }
    }
    editing?.let { card ->
        SaveVerseDialog(vm, card.verse) { editing = null }
    }
    removing?.let { card ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("حذف آیه ذخیره‌شده", style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    "سوره ${card.verse.surahName} • آیه ${persian(card.verse.verseNumber)} از ذخیره‌شده‌ها حذف شود؟ یادداشت آن نیز حذف می‌شود.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.removeSaved(card.verse.verseId)
                    toast(context, "آیه حذف شد.")
                    removing = null
                }) { Text("حذف") }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("انصراف") } }
        )
    }
    removingAudioVerseId?.let { verseId ->
        val recordings = vm.recordingsFor(verseId)
        AlertDialog(
            onDismissRequest = { removingAudioVerseId = null },
            title = { Text("حذف ضبط‌های آیه") },
            text = { Text("${recordings.size} فایل ضبط‌شده (${formatBytes(recordings.sumOf { it.bytes })}) حذف شود؟") },
            confirmButton = {
                TextButton(onClick = {
                    recordings.forEach { vm.deleteRecording(it) }
                    removingAudioVerseId = null
                }) { Text("حذف") }
            },
            dismissButton = { TextButton(onClick = { removingAudioVerseId = null }) { Text("انصراف") } }
        )
    }
}

@Composable
private fun AudioSectionHeader(
    vm: AppViewModel,
    menuExpanded: Boolean,
    onMenuExpanded: (Boolean) -> Unit,
    onManage: () -> Unit
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("صوت‌های ذخیره‌شده • ${persian(vm.audioRecords.size)}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
        Box {
            IconButton(onClick = { onMenuExpanded(true) }, modifier = Modifier.size(38.dp)) { Icon(painterResource(R.drawable.ic_more), "فیلتر و دسته‌های صوت", modifier = Modifier.size(19.dp)) }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { onMenuExpanded(false) }) {
                vm.audioCategories.forEach { cat ->
                    DropdownMenuItem(text = { Text(cat.name) }, onClick = { vm.audioCategoryFilter = cat.id; onMenuExpanded(false) })
                }
                DropdownMenuItem(text = { Text("ویرایش دسته‌بندی‌ها") }, leadingIcon = { Icon(painterResource(R.drawable.ic_edit), null) }, onClick = { onMenuExpanded(false); onManage() })
            }
        }
        IconButton(onClick = { vm.toggleSavedSectionPin(true) }, modifier = Modifier.size(38.dp)) {
            Icon(painterResource(R.drawable.ic_pin), if (vm.savedAudioPinned) "برداشتن سنجاق صوت‌ها" else "سنجاق صوت‌ها", tint = if (vm.savedAudioPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
        }
        IconButton(onClick = { vm.toggleSavedSectionExpanded(true) }, enabled = !vm.savedAudioPinned, modifier = Modifier.size(38.dp)) {
            Icon(painterResource(if (vm.savedAudioExpanded) R.drawable.ic_expand_up else R.drawable.ic_expand_down), if (vm.savedAudioExpanded) "جمع کردن صوت‌ها" else "باز کردن صوت‌ها", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun SavedSectionHeader(title: String, count: Int, expanded: Boolean, pinned: Boolean, onToggle: () -> Unit, onPin: () -> Unit, onManageCategories: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$title • ${persian(count)}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
        IconButton(onClick = onManageCategories, modifier = Modifier.size(38.dp)) {
            Icon(painterResource(R.drawable.ic_edit), "مدیریت دسته‌بندی آیات", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
        }
        IconButton(onClick = onPin, modifier = Modifier.size(38.dp)) {
            Icon(painterResource(R.drawable.ic_pin), if (pinned) "برداشتن سنجاق آیات" else "سنجاق آیات", tint = if (pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
        }
        IconButton(onClick = onToggle, enabled = !pinned, modifier = Modifier.size(38.dp)) {
            Icon(painterResource(if (expanded) R.drawable.ic_expand_up else R.drawable.ic_expand_down), if (expanded) "جمع کردن آیات" else "باز کردن آیات", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun AudioRecordingRow(
    recording: AudioRecordingStore.Recording,
    categoryName: String,
    verseLabel: String,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onEdit: () -> Unit,
    onGo: () -> Unit,
    onReplace: () -> Unit,
    onDelete: () -> Unit,
    onCategory: () -> Unit
) {
    Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(verseLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(recording.label, style = MaterialTheme.typography.bodyMedium)
            Text(categoryName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, PERSIAN_IRAN_LOCALE).format(Date(recording.recordedAt))} • ${formatBytes(recording.bytes)}",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPlay, modifier = Modifier.size(36.dp)) { Icon(painterResource(R.drawable.ic_play), "پخش صوت", modifier = Modifier.size(18.dp)) }
                IconButton(onClick = onShare, modifier = Modifier.size(36.dp)) { Icon(painterResource(R.drawable.ic_share), "ارسال فایل صوت", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) }
                IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) { Icon(painterResource(R.drawable.ic_edit), "ویرایش عنوان صوت", modifier = Modifier.size(18.dp)) }
                IconButton(onClick = onCategory, modifier = Modifier.size(36.dp)) { Icon(painterResource(R.drawable.ic_more), "انتقال به دسته صوتی", modifier = Modifier.size(18.dp)) }
                IconButton(onClick = onGo, modifier = Modifier.size(36.dp)) { Icon(painterResource(R.drawable.ic_book), "رفتن به آیه در قرآن", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) }
                IconButton(onClick = onReplace, modifier = Modifier.size(36.dp)) { Icon(painterResource(R.drawable.ic_refresh), "جایگزینی صوت", modifier = Modifier.size(18.dp)) }
                IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) { Icon(painterResource(R.drawable.ic_delete), "حذف صوت", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) }
            }
        }
    }
}

private fun shareRecording(context: android.content.Context, recording: AudioRecordingStore.Recording) {
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", recording.file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "audio/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, recording.label)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "ارسال صوت آیه"))
    } catch (_: Exception) {
        toast(context, "ارسال صوت آغاز نشد؛ لطفاً دوباره تلاش کنید.")
    }
}

@Composable
private fun RecordingTitleDialog(recording: AudioRecordingStore.Recording, onSave: (String) -> Unit) {
    var title by remember(recording.file.name) { mutableStateOf(recording.title) }
    AlertDialog(
        onDismissRequest = { onSave(recording.title) },
        title = { Text("عنوان صوت") },
        text = {
            Column {
                OutlinedTextField(value = title, onValueChange = { title = it.take(AudioRecordingStore.MAX_TITLE_LENGTH) },
                    singleLine = true, label = { Text("حداکثر ${AudioRecordingStore.MAX_TITLE_LENGTH} نویسه") }, modifier = Modifier.fillMaxWidth())
                Text("${title.length}/${AudioRecordingStore.MAX_TITLE_LENGTH}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(title.trim()) }) { Text("ذخیره") } },
        dismissButton = { TextButton(onClick = { onSave(recording.title) }) { Text("انصراف") } }
    )
}

@Composable
private fun CategoryManageDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    var newName by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf<Category?>(null) }
    var deleting by remember { mutableStateOf<Category?>(null) }
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("مدیریت دسته‌بندی‌ها", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column {
                LazyColumn(Modifier.heightIn(max = 280.dp)) {
                    items(vm.categories, key = { it.id }) { cat ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                cat.name,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { renaming = cat }, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    painterResource(R.drawable.ic_edit), "تغییر نام",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            if (cat.id != UserDatabaseHelper.DEFAULT_CATEGORY_ID) {
                                IconButton(onClick = { deleting = cat }, modifier = Modifier.size(34.dp)) {
                                    Icon(
                                        painterResource(R.drawable.ic_delete), "حذف دسته",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("دسته جدید") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    TextButton(onClick = {
                        vm.addCategory(newName) { cat ->
                            if (cat == null) toast(context, "نام دسته معتبر نیست.")
                            else newName = ""
                        }
                    }) { Text("افزودن") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("بستن") } }
    )

    renaming?.let { cat ->
        var name by remember(cat.id) { mutableStateOf(cat.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("تغییر نام دسته", style = MaterialTheme.typography.titleMedium) },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.renameCategory(cat.id, name) { ok ->
                        if (ok) {
                            toast(context, "نام دسته تغییر کرد.")
                            renaming = null
                        } else {
                            toast(context, "نام معتبر نیست یا تکراری است.")
                        }
                    }
                }) { Text("ذخیره") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("انصراف") } }
        )
    }
    deleting?.let { cat ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("حذف دسته‌بندی", style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    "دسته «${cat.name}» حذف شود؟ آیات آن (با حفظ یادداشت) به دسته «پیش‌فرض» منتقل می‌شوند.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteCategory(cat.id) { ok ->
                        if (ok) toast(context, "دسته حذف شد.")
                        deleting = null
                    }
                }) { Text("حذف") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("انصراف") } }
        )
    }
}

@Composable
private fun AudioStorageDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val selected = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    var confirmSelected by remember { mutableStateOf(false) }
    var pendingAudioDelete by remember { mutableStateOf<AudioRecordingStore.Recording?>(null) }
    var pendingSavedCategory by remember { mutableStateOf<Pair<Long?, String>?>(null) }
    var confirmRecentClear by remember { mutableStateOf(false) }
    val saved = vm.savedCards.filter { it.verse.verseId in vm.savedIds }
    val estimatedSavedBytes = saved.sumOf { it.meta.note.toByteArray(Charsets.UTF_8).size.toLong() + 64L }
    val estimatedRecentBytes = vm.recentVerses.size * 16L

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("مدیریت حافظه و اطلاعات ذخیره‌شده", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(painterResource(R.drawable.ic_close), "بستن مدیریت حافظه") }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Text("حجم صوت دقیق است؛ حجم یادداشت‌ها و رکوردهای کوچک تخمینی است. دیتابیس قرآن و تفسیرهای همراه برنامه فقط‌خواندنی‌اند.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    Text("صوت‌های ضبط‌شده • ${vm.audioRecords.size} فایل • ${formatBytes(vm.recordingBytes())}", style = MaterialTheme.typography.titleSmall)
                    if (vm.audioRecords.isEmpty()) Text("فایلی برای صوت وجود ندارد.", style = MaterialTheme.typography.bodySmall)
                    vm.audioRecords.forEach { rec ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = selected[rec.file.absolutePath] == true, onCheckedChange = { selected[rec.file.absolutePath] = it })
                            Column(Modifier.weight(1f)) {
                                Text("آیه ${persian(rec.verseId)} • ${rec.label}", style = MaterialTheme.typography.bodySmall)
                                Text("${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, PERSIAN_IRAN_LOCALE).format(Date(rec.recordedAt))} • ${formatBytes(rec.bytes)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { vm.playRecording(rec) }) { Text("پخش") }
                            TextButton(onClick = { pendingAudioDelete = rec }) { Text("حذف") }
                        }
                    }
                    TextButton(onClick = { confirmSelected = true }, enabled = selected.values.any { it }) { Text("حذف صوت‌های انتخاب‌شده") }
                    TextButton(onClick = { confirmDeleteAll = true }, enabled = vm.audioRecords.isNotEmpty()) { Text("حذف همه صوت‌ها") }

                    Spacer(Modifier.height(8.dp))
                    androidx.compose.material3.HorizontalDivider()
                    Text("آیات ذخیره‌شده و یادداشت‌ها • ${saved.size} آیه • حدود ${formatBytes(estimatedSavedBytes)}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                    vm.categories.forEach { category ->
                        val count = saved.count { it.meta.categoryId == category.id }
                        if (count > 0) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("${category.name}: ${persian(count)} آیه", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { pendingSavedCategory = category.id to category.name }) { Text("پاک‌کردن") }
                        }
                    }
                    TextButton(onClick = { pendingSavedCategory = null to "همه آیات ذخیره‌شده" }, enabled = saved.isNotEmpty()) { Text("پاک‌کردن همه آیات ذخیره‌شده") }

                    androidx.compose.material3.HorizontalDivider()
                    Text("فهرست اخیر • ${vm.recentVerses.size} آیه • حدود ${formatBytes(estimatedRecentBytes)}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                    TextButton(onClick = { confirmRecentClear = true }, enabled = vm.recentVerses.isNotEmpty()) { Text("پاک‌کردن فهرست اخیر") }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("بستن") }
            }
        }
    }
    if (confirmDeleteAll) AlertDialog(
        onDismissRequest = { confirmDeleteAll = false }, title = { Text("حذف همه ضبط‌ها؟") },
        text = { Text("${vm.audioRecords.size} فایل صوتی (${formatBytes(vm.recordingBytes())}) برای همیشه حذف می‌شود.") },
        confirmButton = { TextButton(onClick = { vm.deleteAllRecordings(); selected.clear(); confirmDeleteAll = false }) { Text("حذف همه") } },
        dismissButton = { TextButton(onClick = { confirmDeleteAll = false }) { Text("انصراف") } }
    )
    if (confirmSelected) AlertDialog(
        onDismissRequest = { confirmSelected = false }, title = { Text("حذف صوت‌های انتخاب‌شده؟") },
        text = { Text("${selected.values.count { it }} فایل صوتی، با حجم ${formatBytes(vm.audioRecords.filter { selected[it.file.absolutePath] == true }.sumOf { it.bytes })} حذف می‌شود.") },
        confirmButton = { TextButton(onClick = { vm.audioRecords.filter { selected[it.file.absolutePath] == true }.forEach { vm.deleteRecording(it) }; selected.clear(); confirmSelected = false }) { Text("حذف") } },
        dismissButton = { TextButton(onClick = { confirmSelected = false }) { Text("انصراف") } }
    )
    pendingAudioDelete?.let { rec -> AlertDialog(
        onDismissRequest = { pendingAudioDelete = null }, title = { Text("حذف صوت") },
        text = { Text("${rec.label} • ${formatBytes(rec.bytes)} حذف شود؟") },
        confirmButton = { TextButton(onClick = { vm.deleteRecording(rec); selected.remove(rec.file.absolutePath); pendingAudioDelete = null }) { Text("حذف") } },
        dismissButton = { TextButton(onClick = { pendingAudioDelete = null }) { Text("انصراف") } }
    ) }
    pendingSavedCategory?.let { (id, title) -> AlertDialog(
        onDismissRequest = { pendingSavedCategory = null }, title = { Text("پاک‌کردن داده‌ها") },
        text = { Text("آیات ذخیره‌شده در «$title» و یادداشت‌هایشان حذف می‌شوند. این تغییر پس از تأیید اعمال خواهد شد.") },
        confirmButton = { TextButton(onClick = { vm.clearSavedCategory(id); pendingSavedCategory = null }) { Text("پاک‌کردن") } },
        dismissButton = { TextButton(onClick = { pendingSavedCategory = null }) { Text("انصراف") } }
    ) }
    if (confirmRecentClear) AlertDialog(
        onDismissRequest = { confirmRecentClear = false }, title = { Text("پاک‌کردن فهرست اخیر؟") },
        text = { Text("فقط تاریخچه آیات اخیر پاک می‌شود؛ آیات ذخیره‌شده و صوت‌ها باقی می‌مانند.") },
        confirmButton = { TextButton(onClick = { vm.clearRecentHistory(); confirmRecentClear = false }) { Text("پاک‌کردن") } },
        dismissButton = { TextButton(onClick = { confirmRecentClear = false }) { Text("انصراف") } }
    )
}

private fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes بایت"
    bytes < 1024L * 1024 -> "%.1f کیلوبایت".format(bytes / 1024.0)
    else -> "%.2f مگابایت".format(bytes / (1024.0 * 1024.0))
}
