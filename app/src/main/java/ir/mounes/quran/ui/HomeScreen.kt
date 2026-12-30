package ir.mounes.quran.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.mounes.quran.AppViewModel
import ir.mounes.quran.CardVerse
import ir.mounes.quran.R

@Composable
fun HomeScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val homePrefs = remember { context.getSharedPreferences("home_display", 0) }
    var recentExpanded by remember { mutableStateOf(homePrefs.getBoolean("recent_expanded", false)) }
    var recentPinned by remember { mutableStateOf(homePrefs.getBoolean("recent_pinned", false)) }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        vm.readingPosition?.let { pos ->
            val surahName = vm.surahInfos.firstOrNull { it.surahId == pos.surahId }?.name ?: ""
            Card(
                onClick = { vm.continueReading() },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painterResource(R.drawable.ic_book), null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            "ادامه مطالعه",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            "سوره $surahName • آیه ${persian(pos.verseNumber)} • صفحه ${persian(pos.pageNumber)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        }

        SectionTitle("آیه تصادفی")
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(onClick = { vm.goPrev() }, enabled = vm.canPrev) {
                        Icon(painterResource(R.drawable.ic_arrow_back), "آیه قبلی")
                    }
                    Spacer(Modifier.width(12.dp))
                    Button(onClick = { vm.drawRandom() }, enabled = !vm.isDrawing) {
                        if (vm.isDrawing) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(8.dp))
                        } else {
                            Icon(painterResource(R.drawable.ic_shuffle), null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("آیه جدید")
                    }
                    Spacer(Modifier.width(12.dp))
                    FilledTonalIconButton(onClick = { vm.goNext() }, enabled = vm.canNext) {
                        Icon(painterResource(R.drawable.ic_arrow_forward), "آیه بعدی")
                    }
                }
            }
        }
        val random = vm.randomVerse
        if (random != null) {
            VerseCard(vm, random)
        } else {
            PlaceholderCard("دکمه «آیه جدید» را بزنید تا آیه‌ای تصادفی همراه ترجمه و تفسیر نمایش داده شود.")
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("آیات اخیر", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Text("${persian(vm.recentVerses.size)} آیه", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = {
                recentPinned = !recentPinned
                homePrefs.edit().putBoolean("recent_pinned", recentPinned).apply()
                if (recentPinned) { recentExpanded = true; homePrefs.edit().putBoolean("recent_expanded", true).apply() }
                toast(context, if (recentPinned) "آیات اخیر همیشه باز می‌ماند." else "سنجاق آیات اخیر برداشته شد.")
            }) { Icon(painterResource(R.drawable.ic_pin), if (recentPinned) "برداشتن سنجاق آیات اخیر" else "سنجاق آیات اخیر", tint = if (recentPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) }
            IconButton(onClick = {
                if (!recentPinned) {
                    recentExpanded = !recentExpanded
                    homePrefs.edit().putBoolean("recent_expanded", recentExpanded).apply()
                } else toast(context, "برای جمع‌کردن، ابتدا سنجاق را بردارید.")
            }) { Icon(painterResource(if (recentExpanded) R.drawable.ic_expand_up else R.drawable.ic_expand_down), if (recentExpanded) "پنهان‌کردن آیات اخیر" else "نمایش آیات اخیر", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (vm.recentVerses.isEmpty()) {
            Text("هنوز آیه تصادفی‌ای دریافت نشده است.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else if (recentExpanded || recentPinned) {
            vm.recentVerses.forEach { verse -> RecentVerseRow(vm, verse) }
        }
        if (vm.settings.dailyVerseEnabled) {
            SectionTitle("آیه امروز", persianTodayDate())
            val daily = vm.dailyVerse
            when {
                vm.dailyHidden -> CollapsedDailyCard(onShow = { vm.showDailyVerse() })
                daily != null -> VerseCard(vm, daily, highlight = true, onCollapse = { vm.hideDailyVerse() })
                else -> PlaceholderCard("در حال آماده‌سازی آیه امروز…")
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun RecentVerseRow(vm: AppViewModel, verse: CardVerse) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { vm.goToVerse(verse.verseId) }
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
                "سوره ${verse.surahName} • آیه ${persian(verse.verseNumber)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(2.dp))
            Text(
                if (vm.settings.recentShowArabic) verse.arabic else verse.translation,                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CollapsedDailyCard(onShow: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "آیه امروز تا فردا پنهان شده است.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onShow) {
                Text("نمایش", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun PlaceholderCard(text: String) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
    }
}
