package ir.mounes.quran.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.mounes.quran.AppSettings
import ir.mounes.quran.AppViewModel
import ir.mounes.quran.FontProvider
import ir.mounes.quran.NotificationScheduler
import ir.mounes.quran.R
import ir.mounes.quran.AudioRecordingStore
import ir.mounes.quran.PortableBackup
import ir.mounes.quran.QuranRepository
import ir.mounes.quran.StorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SettingsDrawer(vm: AppViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val settings = vm.settings
    val scope = rememberCoroutineScope()
    var confirmReset by remember { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<Uri?>(null) }
    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    PortableBackup.export(context.contentResolver, uri, StorageManager(context, QuranRepository(context)), AudioRecordingStore(context))
                }
                toast(context, "فایل پشتیبان ساخته شد؛ داده‌ها و صوت‌ها داخل آن قرار دارند.")
            } catch (e: Exception) { toast(context, "ساخت پشتیبان ناموفق بود: ${e.message ?: "خطای فایل"}") }
        }
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingImport = uri
    }
    val quranFamily = FontProvider.fontFamily(context, settings.quranFont)
    val transFamily = FontProvider.fontFamily(context, settings.translationFont)
    val uiFamily = FontProvider.fontFamily(context, settings.uiFont)

    var fontPickerTarget by remember { mutableStateOf<String?>(null) }
    var showTimePicker by remember { mutableStateOf(false) }
    var editingTime by remember { mutableStateOf<String?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.refreshNotificationPermission()
        if (!granted) {
            
            vm.updateSettings { it.copy(notificationsEnabled = false) }
            toast(context, "بدون اجازه اعلان، اعلان‌ها نمایش داده نمی‌شوند؛ اعلان روزانه خاموش شد.")
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "تنظیمات",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onClose) {
                Icon(painterResource(R.drawable.ic_close), "بستن تنظیمات", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(10.dp))

        DrawerSection("اندازه متن")
        FontSizeSlider(
            label = "متن عربی قرآن",
            value = settings.arabicSp,
            range = 18f..44f,
            onChange = { v -> vm.updateSettings { it.copy(arabicSp = v) } },
            preview = { v ->
                Text(
                    "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ",
                    fontFamily = quranFamily,
                    fontSize = v.sp,
                    lineHeight = (v * 1.8f).sp,
                    textAlign = TextAlign.Right,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        )
        FontSizeSlider(
            label = "ترجمه فارسی",
            value = settings.faSp,
            range = 12f..28f,
            onChange = { v -> vm.updateSettings { it.copy(faSp = v) } },
            preview = { v ->
                Text("به نام خداوند بخشنده مهربان", fontFamily = transFamily, fontSize = v.sp, textAlign = TextAlign.Right, modifier = Modifier.fillMaxWidth())
            }
        )
        FontSizeSlider(
            label = "ترجمه انگلیسی",
            value = settings.enSp,
            range = 12f..28f,
            onChange = { v -> vm.updateSettings { it.copy(enSp = v) } },
            preview = { v ->
                CompositionLocalProviderTransDirection(false) {
                    Text("In the name of Allah, the Most Gracious", fontFamily = transFamily, fontSize = v.sp, modifier = Modifier.fillMaxWidth())
                }
            }
        )
        FontSizeSlider(
            label = "متن تفسیر",
            value = settings.tafsirSp,
            range = 12f..28f,
            onChange = { v -> vm.updateSettings { it.copy(tafsirSp = v) } },
            preview = { v ->
                Text("نمونه متن تفسیر برای پیش‌نمایش اندازه.", fontFamily = transFamily, fontSize = v.sp, textAlign = TextAlign.Right, modifier = Modifier.fillMaxWidth())
            }
        )
        FontSizeSlider(
            label = "نوشته‌های رابط کاربری",
            value = settings.uiSp,
            range = 12f..22f,
            onChange = { v -> vm.updateSettings { it.copy(uiSp = v) } },
            preview = { v ->
                Text("نمونه متن رابط کاربری", fontFamily = uiFamily, fontSize = v.sp, modifier = Modifier.fillMaxWidth())
            }
        )

        DrawerSection("فونت‌ها")
        FontPickerRow("فونت متن قرآن", FontProvider.quranFontOptions().firstOrNull { it.first == settings.quranFont }?.second ?: settings.quranFont) {
            fontPickerTarget = "quran"
        }
        FontPickerRow("فونت ترجمه و تفسیر", FontProvider.textFontOptions().firstOrNull { it.first == settings.translationFont }?.second ?: settings.translationFont) {
            fontPickerTarget = "translation"
        }
        FontPickerRow("فونت رابط کاربری", FontProvider.textFontOptions().firstOrNull { it.first == settings.uiFont }?.second ?: settings.uiFont) {
            fontPickerTarget = "ui"
        }

        DrawerSection("تم")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                AppSettings.THEME_SYSTEM to "مطابق سیستم",
                AppSettings.THEME_LIGHT to "روشن",
                AppSettings.THEME_DARK to "تاریک"
            ).forEach { (key, label) ->
                FilterChip(
                    selected = settings.themeMode == key,
                    onClick = { vm.updateSettings { it.copy(themeMode = key) } },
                    label = { Text(label, style = MaterialTheme.typography.labelMedium) }
                )
            }
        }

        DrawerSection("ترجمه پیش‌فرض")
        vm.translationSources().forEach { info ->
            SelectableRow(
                title = info.title,
                subtitle = info.author ?: "",
                selected = settings.translationKey == info.key,
                selectedTag = "پیش‌فرض",
                onClick = { vm.updateSettings { it.copy(translationKey = info.key) } }
            )
        }

        DrawerSection("تفسیر پیش‌فرض")
        listOf(
            AppSettings.TAFSIR_NEMOONEH to "تفسیر نمونه",
            AppSettings.TAFSIR_MAJMA to "ترجمه مجمع‌البیان",
            AppSettings.TAFSIR_ALMIZAN to "ترجمه فارسی المیزان"
        ).forEach { (key, title) ->
            SelectableRow(
                title = title,
                subtitle = "هنگام بازکردن تفسیر این منبع نمایش داده شود",
                selected = settings.defaultTafsir == key,
                selectedTag = "پیش‌فرض",
                onClick = { vm.updateSettings { it.copy(defaultTafsir = key) } }
            )
        }
        OutlinedButton(onClick = { vm.requestStorageManager(); onClose() }, modifier = Modifier.fillMaxWidth()) {
            Text("مدیریت حافظه و اطلاعات ذخیره‌شده")
        }

        DrawerSection("نمایش متن آیه در برنامه")
        Text("حالت نمایش پیش‌فرض برای کارت آیه و صفحهٔ قرآن", style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(AppSettings.DISPLAY_AYAH to "فقط آیه", AppSettings.DISPLAY_TRANSLATION to "فقط ترجمه", AppSettings.DISPLAY_BOTH to "آیه و ترجمه").forEach { (key, title) ->
                FilterChip(selected = settings.verseDisplayMode == key,
                    onClick = { vm.updateSettings { it.copy(verseDisplayMode = key) } }, label = { Text(title) })
            }
        }

        DrawerSection("نمایش آیه‌های اخیر")
        Text("متن پیش‌نمایش هر آیه", style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = settings.recentShowArabic,
                onClick = { vm.updateSettings { it.copy(recentShowArabic = true) } },
                label = { Text("متن عربی آیه") }
            )
            FilterChip(
                selected = !settings.recentShowArabic,
                onClick = { vm.updateSettings { it.copy(recentShowArabic = false) } },
                label = { Text("ترجمه پیش‌فرض برنامه") }
            )
        }
        DrawerSection("فهرست آیات اخیر")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "حداکثر ${persian(settings.recentLimit)} آیه اخیر نگه داشته می‌شود.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
        }
        Slider(
            value = settings.recentLimit.toFloat(),
            onValueChange = { v -> vm.updateSettings { it.copy(recentLimit = v.toInt()) } },
            valueRange = 3f..100f,
            steps = 96
        )

        DrawerSection("آیه روز")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("نمایش آیه روز در صفحه اصلی", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(
                checked = settings.dailyVerseEnabled,
                onCheckedChange = { checked ->
                    vm.updateSettings { it.copy(dailyVerseEnabled = checked) }
                }
            )
        }
        Text(
            "با غیرفعال‌کردن آیه روز، اعلان‌های روزانه آن نیز متوقف می‌شوند.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        DrawerSection("اعلان آیه روز")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("اعلان روزانه آیه", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(
                checked = settings.notificationsEnabled,
                enabled = settings.dailyVerseEnabled,
                onCheckedChange = { checked ->
                    vm.updateSettings { it.copy(notificationsEnabled = checked) }
                    if (checked && Build.VERSION.SDK_INT >= 33 && !vm.notificationPermissionGranted) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            )
        }
        if (!settings.dailyVerseEnabled) {
            Spacer(Modifier.height(6.dp))
            Text(
                "برای دریافت اعلان، ابتدا آیه روز را فعال کنید.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        if (settings.notificationsEnabled && settings.dailyVerseEnabled) {
            if (Build.VERSION.SDK_INT >= 33 && !vm.notificationPermissionGranted) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "برای نمایش اعلان‌ها، اجازه اعلان اندروید لازم است.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
                OutlinedButton(onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                    Text("درخواست اجازه اعلان")
                }
            }
            if (Build.VERSION.SDK_INT >= 31 && !NotificationScheduler.canScheduleExact(context)) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "زمان‌بندی دقیق غیرفعال است؛ اعلان‌ها ممکن است با تأخیر برسند. برای دقت بیشتر، آن را در تنظیمات سیستم فعال کنید.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(onClick = {
                    try {
                        context.startActivity(
                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                        )
                    } catch (e: Exception) {
                        toast(context, "تنظیمات زمان‌بندی در این دستگاه در دسترس نیست.")
                    }
                }) { Text("فعال‌سازی زمان‌بندی دقیق") }
            }
            Spacer(Modifier.height(8.dp))
            settings.notificationTimes.forEach { time ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(persian(time), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = { editingTime = time }, modifier = Modifier.size(34.dp)) {
                        Icon(painterResource(R.drawable.ic_time), "ویرایش ساعت", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
                    }
                    IconButton(
                        onClick = { vm.updateSettings { it.copy(notificationTimes = it.notificationTimes - time) } },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(painterResource(R.drawable.ic_delete), "حذف ساعت", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
                    }
                }
            }
            TextButton(onClick = {
                if (settings.notificationTimes.size >= 24) toast(context, "حداکثر ۲۴ ساعت در روز.")
                else showTimePicker = true
            }) {
                Icon(painterResource(R.drawable.ic_add), null, Modifier.size(17.dp))
                Spacer(Modifier.width(4.dp))
                Text("افزودن ساعت")
            }
            Text(
                "روزانه ${persian(settings.notificationTimes.size)} اعلان در ساعت‌های " +
                        settings.notificationTimes.joinToString("، ") { persian(it) } +
                        "؛ همه اعلان‌های یک روز با آیه همان روز.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        DrawerSection("داده‌ها و گزارش")
        Text("پشتیبان قابل‌انتقال شامل تنظیمات، آیات ذخیره‌شده، دسته‌ها، فهرست اخیر و ضبط‌های صوتی است. ورود پشتیبان داده‌های فعلی را پاک نمی‌کند و آیه‌ها را با شماره سوره و آیه تطبیق می‌دهد.",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = { createBackup.launch("Mounes-backup-${System.currentTimeMillis()}.mounes.zip") }, modifier = Modifier.fillMaxWidth()) {
            Text("خروجی گرفتن از داده‌ها و صوت‌ها")
        }
        OutlinedButton(onClick = { openBackup.launch(arrayOf("application/zip", "application/octet-stream")) }, modifier = Modifier.fillMaxWidth()) {
            Text("ورود از فایل پشتیبان")
        }
        val stats = vm.readingSummary
        Text(
            "مطالعه ثبت‌شده: ${persian(stats.uniqueVerses)} آیه یکتا، " +
                    "${persian(stats.totalVerseDays)} نوبتِ روزانه، " +
                    "${persian(stats.uniqueTafsirPassages)} بخش تفسیر.\n" +
                    "زمان فعال در برنامه: ${persian((stats.activeMillis / 3_600_000).toInt())} ساعت و " +
                    "${persian(((stats.activeMillis % 3_600_000) / 60_000).toInt())} دقیقه.\n" +
                    "آیه پس از مکث متناسب با طول متن ثبت می‌شود؛ آمار فقط روی این دستگاه نگه‌داری می‌شود.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(onClick = { vm.runAudit() }, modifier = Modifier.fillMaxWidth()) {
            Text("حسابرسی صحت داده‌ها")
        }
        vm.migrationReport?.takeIf { it.performed }?.let { report ->
            Spacer(Modifier.height(8.dp))
            Text(
                "انتقال از نسخه قبل: ${persian(report.savedImported)} آیه ذخیره‌شده و ${persian(report.recentImported)} آیه اخیر.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (report.problems.isNotEmpty()) {
                Text(
                    report.problems.joinToString("\n"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
        OutlinedButton(onClick = { confirmReset = true }, modifier = Modifier.fillMaxWidth()) {
            Text("بازنشانی تنظیمات به پیش‌فرض")
        }
        DrawerSection("ارتباط با من")
        OutlinedButton(
            onClick = {
                val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.fromParts("mailto", "khm70439@gmail.com", null)
                }
                try {
                    context.startActivity(emailIntent)
                } catch (_: ActivityNotFoundException) {
                    toast(context, "آدرس ایمیل: khm70439@gmail.com")
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("ارسال ایمیل به توسعه‌دهنده")
        }
        Spacer(Modifier.height(30.dp))
    }

    fontPickerTarget?.let { target ->
        val options = if (target == "quran") FontProvider.quranFontOptions() else FontProvider.textFontOptions()
        val current = when (target) {
            "quran" -> settings.quranFont
            "translation" -> settings.translationFont
            else -> settings.uiFont
        }
        PickerDialog(
            title = "انتخاب فونت",
            items = options.map { (key, label) -> PickerItem(label, fontKey = key) },
            selectedIndex = options.indexOfFirst { it.first == current }.coerceAtLeast(0),
            onSelect = { index ->
                val key = options[index].first
                vm.updateSettings {
                    when (target) {
                        "quran" -> it.copy(quranFont = key)
                        "translation" -> it.copy(translationFont = key)
                        else -> it.copy(uiFont = key)
                    }
                }
                fontPickerTarget = null
            },
            onDismiss = { fontPickerTarget = null }
        )
    }

    if (showTimePicker || editingTime != null) {
        TimePickerDialog(
            initial = editingTime,
            onConfirm = { time ->
                vm.updateSettings {
                    val times = if (editingTime != null) it.notificationTimes - editingTime!! else it.notificationTimes
                    it.copy(notificationTimes = (times + time).distinct().sorted())
                }
                showTimePicker = false
                editingTime = null
            },
            onDismiss = { showTimePicker = false; editingTime = null }
        )
    }
    if (confirmReset) {
        AlertDialog(onDismissRequest = { confirmReset = false }, title = { Text("بازنشانی تنظیمات؟") },
            text = { Text("فونت‌ها، اندازه‌ها، ترجمه و گزینه‌های نمایشی به پیش‌فرض برمی‌گردند. آیه‌های ذخیره‌شده، یادداشت‌ها و صوت‌ها حذف نمی‌شوند.") },
            confirmButton = { TextButton(onClick = { vm.resetSettings(); confirmReset = false; toast(context, "تنظیمات به پیش‌فرض بازگشت.") }) { Text("بازنشانی") } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("انصراف") } })
    }
    pendingImport?.let { uri ->
        AlertDialog(onDismissRequest = { pendingImport = null }, title = { Text("واردکردن فایل پشتیبان؟") },
            text = { Text("داده‌های فایل با داده‌های فعلی ادغام می‌شوند؛ صوت هم‌نام ممکن است جایگزین شود. ادامه می‌دهید؟") },
            confirmButton = { TextButton(onClick = {
                pendingImport = null
                scope.launch {
                    try {
                        val store = StorageManager(context, QuranRepository(context))
                        val result = withContext(Dispatchers.IO) { PortableBackup.import(context.contentResolver, uri, store, AudioRecordingStore(context)) }
                        val importedSettings = withContext(Dispatchers.IO) { store.loadSettings() }
                        vm.updateSettings { importedSettings }
                        vm.refreshSaved(); vm.refreshAudio(); vm.refreshRecent(); vm.refreshReadingSummary()
                        toast(context, "پشتیبان ادغام شد؛ ${persian(result.first)} آیه و ${persian(result.second)} صوت وارد شد.")
                    } catch (e: Exception) { toast(context, "واردکردن انجام نشد: ${e.message ?: "فایل نامعتبر"}") }
                }
            }) { Text("واردکردن") } },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("انصراف") } })
    }
}

@Composable
private fun DrawerSection(title: String) {
    Spacer(Modifier.height(14.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Spacer(Modifier.height(10.dp))
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary
    )
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun FontSizeSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    preview: @Composable (Float) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Text(persian(value.toInt()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            steps = (range.endInclusive - range.start).toInt() - 1
        )
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) { preview(value) }
        }
    }
}

@Composable
private fun FontPickerRow(label: String, currentLabel: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Text(currentLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun SelectableRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    selectedTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (selected) {
                    Text(selectedTag, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                }
            }
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerDialog(initial: String?, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    val parts = initial?.split(":")
    val state = rememberTimePickerState(
        initialHour = parts?.getOrNull(0)?.toIntOrNull() ?: 8,
        initialMinute = parts?.getOrNull(1)?.toIntOrNull() ?: 0,
        is24Hour = true
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ساعت اعلان", style = MaterialTheme.typography.titleMedium) },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = { onConfirm("%02d:%02d".format(state.hour, state.minute)) }) { Text("تأیید") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}
