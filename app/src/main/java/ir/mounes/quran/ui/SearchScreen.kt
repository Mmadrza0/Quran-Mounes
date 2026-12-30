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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import ir.mounes.quran.AppSettings
import ir.mounes.quran.AppViewModel
import ir.mounes.quran.IndexState
import ir.mounes.quran.R
import ir.mounes.quran.SearchRepository
import ir.mounes.quran.SearchResult

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(vm: AppViewModel) {
    var queryTruncated by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = vm.searchQuery,
            onValueChange = {
                queryTruncated = it.length > SearchRepository.MAX_QUERY_CHARS
                vm.onSearchQueryChanged(it.take(SearchRepository.MAX_QUERY_CHARS))
            },
            placeholder = { Text("جست‌وجو در قرآن، ترجمه و تفسیر…") },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            trailingIcon = {
                if (vm.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { vm.onSearchQueryChanged("") }) {
                        Icon(painterResource(R.drawable.ic_close), "پاک کردن", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        if (queryTruncated) {
            Text(
                "حداکثر ${persian(SearchRepository.MAX_QUERY_CHARS)} نویسه پذیرفته می‌شود؛ ادامهٔ ورودی حذف شد.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = vm.searchAuto,
                onClick = { vm.enableAutoSearch() },
                label = { Text("جست‌وجوی هوشمند • همه منابع", style = MaterialTheme.typography.labelMedium) }
            )
            FilterChip(
                selected = !vm.searchAuto && vm.searchKind == SearchRepository.KIND_VERSE,
                onClick = { vm.selectSearchSource(SearchRepository.KIND_VERSE, null) },
                label = { Text("آیات قرآن", style = MaterialTheme.typography.labelMedium) }
            )
            FilterChip(
                selected = !vm.searchAuto && vm.searchKind == SearchRepository.KIND_TRANSLATION,
                onClick = {
                    vm.selectSearchSource(
                        SearchRepository.KIND_TRANSLATION,
                        if (vm.searchTranslationKey in listOf(AppSettings.TRANS_MAKAREM, AppSettings.TRANS_ANSARIAN, AppSettings.TRANS_QARAI_EN)) vm.searchTranslationKey else AppSettings.TRANS_MAKAREM
                    )
                },
                label = { Text("ترجمه", style = MaterialTheme.typography.labelMedium) }
            )
            FilterChip(
                selected = !vm.searchAuto && vm.searchKind == SearchRepository.KIND_TAFSIR,
                onClick = { vm.setTafsirSearchSource() },
                label = { Text("تفسیر", style = MaterialTheme.typography.labelMedium) }
            )
        }
        if (!vm.searchAuto && vm.searchKind == SearchRepository.KIND_TRANSLATION) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                vm.translationSources().forEach { info ->
                    FilterChip(
                        selected = vm.searchTranslationKey == info.key,
                        onClick = { vm.selectSearchSource(SearchRepository.KIND_TRANSLATION, info.key) },
                        label = { Text(info.title, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        when (val idx = vm.indexState) {
            is IndexState.NotBuilt -> IndexCard(
                text = "برای جست‌وجوی سریع و آفلاین، یک‌بار ایندکس متن قرآن، ترجمه‌ها و تفسیرها ساخته می‌شود (حدود یک دقیقه، فقط بار اول).",
                buttonText = "ساخت ایندکس جست‌وجو",
                onClick = { vm.ensureSearchIndex() }
            )
            is IndexState.Building -> Column {
                LinearProgressIndicator(
                    progress = { if (idx.total > 0) idx.done.toFloat() / idx.total else 0f },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "در حال ساخت ایندکس… ${persian(idx.done)} از ${persian(idx.total)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            is IndexState.Failed -> IndexCard(
                text = idx.message,
                buttonText = "تلاش دوباره",
                onClick = { vm.ensureSearchIndex() }
            )
            is IndexState.Ready -> {}
        }

        vm.searchCorrected?.let { corrected ->
            Text(
                "نتایج برای «$corrected»:",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }
        if (vm.searchResults.isEmpty() && vm.searchSuggestions.isNotEmpty()) {
            Text(
                "آیا منظورتان این بود؟",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                vm.searchSuggestions.forEach { suggestion ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.clickable { vm.applySuggestion(suggestion) }
                    ) {
                        Text(
                            suggestion,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        if (vm.searchQuery.isNotBlank() && vm.indexState is IndexState.Ready) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                Text(
                    if (vm.searchResults.isEmpty() && !vm.searchLoading) "نتیجه‌ای یافت نشد."
                    else "${persian(vm.searchTotal)} نتیجه",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (vm.searchLoading) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                }
            }
        }

        val results = vm.searchResults
        LaunchedEffect(results.size, vm.searchTotal) {
            snapshotFlow { vm.searchListState.firstVisibleItemIndex + vm.searchListState.layoutInfo.visibleItemsInfo.size }
                .collect { lastVisible ->
                    if (results.isNotEmpty() && lastVisible >= results.size - 3) {
                        vm.loadMoreSearch()
                    }
                }
        }

        LazyColumn(
            state = vm.searchListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(results, key = { "${it.verseId}:${it.sourceType}:${it.snippet.hashCode()}" }) { result ->
                SearchResultCard(vm, result)
            }
            if (results.isNotEmpty() && results.size < vm.searchTotal) {
                item {
                    Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                        OutlinedButton(onClick = { vm.loadMoreSearch() }, enabled = !vm.searchLoading) {
                            Text("نتایج بیشتر")
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun IndexCard(text: String, buttonText: String, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Button(onClick = onClick) { Text(buttonText) }
        }
    }
}

@Composable
private fun SearchResultCard(vm: AppViewModel, result: SearchResult) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                result.snippet,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "سوره ${result.surahName} • آیه ${persian(result.verseNumber)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        result.sourceType,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = { vm.goToVerse(result.verseId) }) {
                    Text("رفتن به آیه", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
