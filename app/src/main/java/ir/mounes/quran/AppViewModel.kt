package ir.mounes.quran

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext





class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val quranRepo = QuranRepository(app)
    private val mushaf = MushafRepository(app)
    private val translationRepo = TranslationRepository(app, mushaf)
    private val tafsirRepo = TafsirRepository(app)
    private val wordRepo = WordRepository(app)
    private val searchRepo = SearchRepository(app, mushaf, quranRepo)
    private val storage = StorageManager(app, quranRepo)
    private val dailyManager = DailyVerseManager(app, storage, quranRepo)
    private val audioStore = AudioRecordingStore(app)

    var settings by mutableStateOf(AppSettings())
        private set

    var notificationPermissionGranted by mutableStateOf(hasNotificationPermission(app))
        private set

    var selectedTab by mutableStateOf(0)
    var audioRecords by mutableStateOf<List<AudioRecordingStore.Recording>>(emptyList())
        private set
    var audioCategories by mutableStateOf<List<AudioCategory>>(emptyList())
        private set
    var audioCategoryFilter by mutableStateOf(AudioRecordingStore.ALL_AUDIO_CATEGORY)
    private val savedSectionsPrefs = app.getSharedPreferences("saved_sections", Application.MODE_PRIVATE)
    var savedVersesExpanded by mutableStateOf(savedSectionsPrefs.getBoolean("verses_expanded", true))
        private set
    var savedVersesPinned by mutableStateOf(savedSectionsPrefs.getBoolean("verses_pinned", false))
        private set
    var savedAudioExpanded by mutableStateOf(savedSectionsPrefs.getBoolean("audio_expanded", true))
        private set
    var savedAudioPinned by mutableStateOf(savedSectionsPrefs.getBoolean("audio_pinned", false))
        private set
    var activeRecordingVerseId by mutableStateOf<Int?>(null)
        private set
    var activeRecordingKind by mutableStateOf<String?>(null)
        private set
    var recordingPaused by mutableStateOf(false)
        private set
    var recordingElapsedMillis by mutableStateOf(0L)
        private set
    var recordingLevels by mutableStateOf(List(24) { 0.04f })
        private set
    var activePlayback by mutableStateOf<AudioRecordingStore.Recording?>(null)
        private set
    var playbackPaused by mutableStateOf(false)
        private set
    var playbackPositionMillis by mutableStateOf(0)
        private set
    var playbackDurationMillis by mutableStateOf(0)
        private set
    private var recordingElapsedBase = 0L
    private var recordingSegmentStarted = 0L
    private var audioMonitorJob: Job? = null
    var showStorageManager by mutableStateOf(false)
    var developerNoticePending by mutableStateOf(false)
        private set
    var developerNoticeDialog by mutableStateOf(false)
        private set
    var migrationReport by mutableStateOf<MigrationReport?>(null)
    var readingSummary by mutableStateOf(ReadingSummary())
        private set
    var surahInfos by mutableStateOf<List<SurahInfo>>(emptyList())
        private set
    private val surahNames get() = surahInfos.associate { it.surahId to it.name }

    
    var dailyVerse by mutableStateOf<CardVerse?>(null)
        private set
    var dailyHidden by mutableStateOf(false)
        private set
    var randomVerse by mutableStateOf<CardVerse?>(null)
        private set
    var isDrawing by mutableStateOf(false)
        private set
    var canPrev by mutableStateOf(false)
        private set
    var canNext by mutableStateOf(false)
        private set
    var recentVerses by mutableStateOf<List<CardVerse>>(emptyList())
        private set
    var readingPosition by mutableStateOf<ReadingPosition?>(null)
        private set
    var homeMessage by mutableStateOf<String?>(null)

    private val navHistory = mutableListOf<CardVerse>()
    private var navIndex = -1
    private var activeSessionStart: Long? = null

    
    var navTarget by mutableStateOf<NavTarget>(NavTarget.Surah(1))
        private set
    var readerVerses by mutableStateOf<List<ReaderVerse>>(emptyList())
        private set
    var readerLoading by mutableStateOf(false)
        private set
    var readerLoadingMore by mutableStateOf(false)
        private set
    var readerScrollTarget by mutableStateOf<Int?>(null)
    val quranListState = LazyListState(0, 0)
    private var readerJob: Job? = null
    private var readerMoreJob: Job? = null
    private var readerGeneration = 0
    private var readerStartIndex = 0
    private var readerBaseEndIndex = 0
    private var readerEndIndex = 0
    private var loadedTarget: NavTarget = NavTarget.Surah(1)

    
    var searchQuery by mutableStateOf("")
    var searchKind by mutableStateOf(SearchRepository.KIND_VERSE)
    var searchTranslationKey by mutableStateOf(AppSettings.TRANS_MAKAREM)
    var searchAuto by mutableStateOf(true)
    var searchResults by mutableStateOf<List<SearchResult>>(emptyList())
        private set
    var searchTotal by mutableStateOf(0)
        private set
    var searchLoading by mutableStateOf(false)
        private set
    var searchSuggestions by mutableStateOf<List<String>>(emptyList())
        private set
    var searchCorrected by mutableStateOf<String?>(null)
        private set
    var indexState by mutableStateOf<IndexState>(IndexState.NotBuilt)
        private set
    val searchListState = LazyListState(0, 0)
    private var searchJob: Job? = null
    private var searchResultJob: Job? = null
    private var searchPage = 0
    private var searchGeneration = 0L

    fun showDeveloperNotice() {
        val app = getApplication<Application>()
        val version = currentVersionCode(app)
        app.getSharedPreferences("developer_notice", Application.MODE_PRIVATE).edit().putLong("shown_version", version).apply()
        developerNoticePending = false
        developerNoticeDialog = true
    }

    fun dismissDeveloperNotice() { developerNoticeDialog = false }

    fun refreshAudio() {
        viewModelScope.launch {
            val data = withContext(Dispatchers.IO) { audioStore.recordings() to audioStore.audioCategories() }
            audioRecords = data.first; audioCategories = data.second
        }
    }

    fun toggleSavedSectionExpanded(audio: Boolean) {
        if (audio) {
            if (savedAudioPinned) return
            savedAudioExpanded = !savedAudioExpanded
            savedSectionsPrefs.edit().putBoolean("audio_expanded", savedAudioExpanded).apply()
        } else {
            if (savedVersesPinned) return
            savedVersesExpanded = !savedVersesExpanded
            savedSectionsPrefs.edit().putBoolean("verses_expanded", savedVersesExpanded).apply()
        }
    }

    fun toggleSavedSectionPin(audio: Boolean) {
        if (audio) {
            savedAudioPinned = !savedAudioPinned
            if (savedAudioPinned) savedAudioExpanded = true
            savedSectionsPrefs.edit().putBoolean("audio_pinned", savedAudioPinned).putBoolean("audio_expanded", savedAudioExpanded).apply()
        } else {
            savedVersesPinned = !savedVersesPinned
            if (savedVersesPinned) savedVersesExpanded = true
            savedSectionsPrefs.edit().putBoolean("verses_pinned", savedVersesPinned).putBoolean("verses_expanded", savedVersesExpanded).apply()
        }
    }

    fun addAudioCategory(name: String, onResult: (AudioCategory?) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val category = audioStore.addAudioCategory(name)
            withContext(Dispatchers.Main) { refreshAudio(); onResult(category) }
        }
    }

    fun deleteAudioCategory(id: String) {
        if (id == AudioRecordingStore.ALL_AUDIO_CATEGORY || id == AudioRecordingStore.DEFAULT_AUDIO_CATEGORY) return
        viewModelScope.launch(Dispatchers.IO) {
            audioStore.deleteAudioCategory(id)
            withContext(Dispatchers.Main) { if (audioCategoryFilter == id) audioCategoryFilter = AudioRecordingStore.DEFAULT_AUDIO_CATEGORY; refreshAudio() }
        }
    }

    fun assignAudioCategory(recording: AudioRecordingStore.Recording, id: String) {
        viewModelScope.launch(Dispatchers.IO) { audioStore.setAudioCategory(recording, id); withContext(Dispatchers.Main) { refreshAudio() } }
    }

    fun recordingsFor(verseId: Int): List<AudioRecordingStore.Recording> = audioRecords.filter { it.verseId == verseId }

    fun startRecording(verseId: Int, kind: String, onResult: (Boolean) -> Unit = {}) {
        if (activeRecordingVerseId != null) { onResult(false); return }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { try { audioStore.stopPlayback(); audioStore.start(verseId, kind); true } catch (_: Exception) { false } }
            if (ok) {
                activeRecordingVerseId = verseId; activeRecordingKind = kind
                activePlayback = null; recordingPaused = false; recordingElapsedBase = 0L
                recordingElapsedMillis = 0L; recordingSegmentStarted = SystemClock.elapsedRealtime()
                recordingLevels = List(24) { 0.04f }; startAudioMonitor()
            }
            onResult(ok)
        }
    }

    fun pauseRecording() {
        if (activeRecordingVerseId == null || recordingPaused) return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { audioStore.pauseRecording() }
            if (ok) {
                recordingElapsedBase += (SystemClock.elapsedRealtime() - recordingSegmentStarted).coerceAtLeast(0L)
                recordingElapsedMillis = recordingElapsedBase
                recordingPaused = true
            }
        }
    }

    fun resumeRecording() {
        if (activeRecordingVerseId == null || !recordingPaused) return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { audioStore.resumeRecording() }
            if (ok) { recordingPaused = false; recordingSegmentStarted = SystemClock.elapsedRealtime() }
        }
    }

    fun stopRecording() {
        if (activeRecordingVerseId == null) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { audioStore.stop() }
            activeRecordingVerseId = null
            activeRecordingKind = null
            recordingPaused = false; recordingElapsedBase = 0L; recordingElapsedMillis = 0L
            recordingLevels = List(24) { 0.04f }; stopAudioMonitorIfIdle()
            refreshAudio()
            refreshSaved()
        }
    }

    fun playRecording(recording: AudioRecordingStore.Recording) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { try { audioStore.play(recording); true } catch (_: Exception) { false } }
            if (ok) {
                activePlayback = recording; playbackPaused = false
                playbackPositionMillis = 0; playbackDurationMillis = 0; startAudioMonitor()
            }
        }
    }

    fun pausePlayback() {
        if (activePlayback == null || playbackPaused) return
        viewModelScope.launch(Dispatchers.IO) { audioStore.pausePlayback(); withContext(Dispatchers.Main) { playbackPaused = true } }
    }

    fun resumePlayback() {
        if (activePlayback == null || !playbackPaused) return
        viewModelScope.launch(Dispatchers.IO) { audioStore.resumePlayback(); withContext(Dispatchers.Main) { playbackPaused = false } }
    }

    fun seekPlayback(positionMillis: Int) {
        val bounded = positionMillis.coerceIn(0, playbackDurationMillis.coerceAtLeast(0))
        playbackPositionMillis = bounded
        viewModelScope.launch(Dispatchers.IO) { audioStore.seekPlayback(bounded) }
    }

    fun stopPlayback() {
        viewModelScope.launch(Dispatchers.IO) {
            audioStore.stopPlayback()
            withContext(Dispatchers.Main) {
                activePlayback = null; playbackPaused = false
                playbackPositionMillis = 0; playbackDurationMillis = 0
                stopAudioMonitorIfIdle()
            }
        }
    }

    private fun startAudioMonitor() {
        if (audioMonitorJob?.isActive == true) return
        audioMonitorJob = viewModelScope.launch {
            while (activeRecordingVerseId != null || activePlayback != null) {
                val sample = withContext(Dispatchers.IO) {
                    Triple(audioStore.recordingAmplitude(), audioStore.playbackPosition(), audioStore.playbackDuration())
                }
                if (activeRecordingVerseId != null) {
                    if (!recordingPaused) recordingElapsedMillis = recordingElapsedBase + (SystemClock.elapsedRealtime() - recordingSegmentStarted).coerceAtLeast(0L)
                    val level = (kotlin.math.ln(1.0 + sample.first.coerceAtLeast(0) / 500.0) / kotlin.math.ln(1.0 + 32767.0 / 500.0)).toFloat().coerceIn(0.04f, 1f)
                    recordingLevels = (recordingLevels.drop(1) + level)
                }
                if (activePlayback != null) {
                    playbackPositionMillis = sample.second
                    playbackDurationMillis = sample.third
                    if (sample.third > 0 && sample.second >= sample.third && !audioStore.playbackIsPlaying()) {
                        activePlayback = null; playbackPaused = false
                        playbackPositionMillis = 0; playbackDurationMillis = 0
                    }
                }
                delay(120)
            }
            audioMonitorJob = null
        }
    }

    private fun stopAudioMonitorIfIdle() {
        if (activeRecordingVerseId == null && activePlayback == null) audioMonitorJob?.cancel()
    }

    fun updateRecordingTitle(recording: AudioRecordingStore.Recording, title: String) {
        viewModelScope.launch(Dispatchers.IO) {
            audioStore.updateTitle(recording, title)
            withContext(Dispatchers.Main) { refreshAudio(); refreshSaved() }
        }
    }

    fun deleteRecording(recording: AudioRecordingStore.Recording) {
        viewModelScope.launch(Dispatchers.IO) { audioStore.delete(recording); withContext(Dispatchers.Main) { refreshAudio(); refreshSaved() } }
    }

    fun deleteAllRecordings() {
        viewModelScope.launch(Dispatchers.IO) { audioStore.deleteAll(); withContext(Dispatchers.Main) { refreshAudio(); refreshSaved() } }
    }

    fun requestStorageManager() { selectedTab = 3; showStorageManager = true }
    fun recordingBytes(): Long = audioRecords.sumOf { it.bytes }

    fun startActiveSession() {
        if (activeSessionStart == null) activeSessionStart = SystemClock.elapsedRealtime()
    }

    fun endActiveSession() {
        val started = activeSessionStart ?: return
        activeSessionStart = null
        val elapsed = (SystemClock.elapsedRealtime() - started).coerceAtLeast(0L)
        viewModelScope.launch(Dispatchers.IO) {
            storage.addActiveMillis(elapsed)
            withContext(Dispatchers.Main) { refreshReadingSummary() }
        }
    }

    fun refreshReadingSummary() {
        viewModelScope.launch {
            readingSummary = withContext(Dispatchers.IO) { storage.readingSummary() }
        }
    }

    fun recordVerseRead(verseId: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            storage.recordVerseRead(verseId, localDayKey())
            withContext(Dispatchers.Main) { refreshReadingSummary() }
        }
    }

    fun recordTafsirRead(verseId: Int, sourceKey: String) {
        viewModelScope.launch(Dispatchers.IO) {
            storage.recordTafsirRead(verseId, sourceKey, localDayKey())
            withContext(Dispatchers.Main) { refreshReadingSummary() }
        }
    }

     
    private fun localDayKey(): String =
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date())

    
    var categories by mutableStateOf<List<Category>>(emptyList())
        private set
    var savedFilter by mutableStateOf<Long?>(null)
    var savedCards by mutableStateOf<List<SavedCard>>(emptyList())
        private set
    var savedIds by mutableStateOf<Set<Int>>(emptySet())
        private set
    var savedMetas by mutableStateOf<Map<Int, SavedVerseMeta>>(emptyMap())
        private set
    val savedListState = LazyListState(0, 0)

    
    val tafsirStates = mutableStateMapOf<Int, TafsirLoad>()
    val tafsirSourceByVerse = mutableStateMapOf<Int, String>()

    fun tafsirSourceFor(verseId: Int): String = tafsirSourceByVerse[verseId] ?: settings.defaultTafsir
    fun tafsirTitle(source: String): String = tafsirRepo.title(source)
    fun selectTafsirForVerse(verseId: Int, source: String) {
        tafsirSourceByVerse[verseId] = source
        tafsirExpanded[verseId] = true
        ensureTafsir(verseId, source)
    }
    fun tafsirStateKey(verseId: Int, source: String = tafsirSourceFor(verseId)): Int = verseId * 10 + when (source) {
        AppSettings.TAFSIR_MAJMA -> 2
        AppSettings.TAFSIR_ALMIZAN -> 3
        else -> 1
    }
    val wordsStates = mutableStateMapOf<Int, WordsLoad>()
    val tafsirExpanded = mutableStateMapOf<Int, Boolean>()
    val wordsExpanded = mutableStateMapOf<Int, Boolean>()
    var occurrenceDialog by mutableStateOf<OccurrenceDialog?>(null)
    var compareDialog by mutableStateOf<CompareDialog?>(null)
    var auditReport by mutableStateOf<AuditReport?>(null)
        private set
    var bismillah by mutableStateOf("")
        private set
    var navInfo by mutableStateOf(NavInfo(30, 120, 604))
        private set
    var juzStarts by mutableStateOf<List<MushafRepository.NavStart>>(emptyList())
        private set
    var hizbStarts by mutableStateOf<List<MushafRepository.NavStart>>(emptyList())
        private set
    var pageStarts by mutableStateOf<List<MushafRepository.NavStart>>(emptyList())
        private set

    data class NavInfo(val juzCount: Int, val hizbCount: Int, val pageCount: Int)

    data class OccurrenceDialog(
        val word: String,
        val loading: Boolean,
        val occurrences: List<WordRepository.WordOccurrence>
    )

    data class CompareDialog(
        val verse: CardVerse,
        val loading: Boolean,
        val items: List<Pair<TranslationSourceInfo, String>>
    )

    init {
        val noticePrefs = app.getSharedPreferences("developer_notice", Application.MODE_PRIVATE)
        val versionCode = currentVersionCode(app)
        developerNoticePending = noticePrefs.getLong("shown_version", -1L) != versionCode
        viewModelScope.launch {
            val startup = withContext(Dispatchers.IO) {
                val r = storage.migrateLegacyDataIfNeeded()
                val loadedSettings = storage.loadSettings()
                storage.trimRecentToLimit(loadedSettings.recentLimit)
                Triple(r, loadedSettings, quranRepo.getSurahInfos())
            }
            val report = startup.first
            settings = startup.second
            surahInfos = startup.third
            withContext(Dispatchers.IO) {
                NotificationScheduler.scheduleAll(
                    getApplication(),
                    settings.notificationTimes,
                    settings.notificationsEnabled && settings.dailyVerseEnabled
                )
            }
            migrationReport = report
            refreshReadingSummary()
            bismillah = withContext(Dispatchers.IO) { quranRepo.getArabicText(1) ?: "" }
            val idx = withContext(Dispatchers.IO) { mushaf.index() }
            navInfo = NavInfo(idx.juzStarts.size, idx.hizbStarts.size, idx.pageStarts.size)
            juzStarts = idx.juzStarts
            hizbStarts = idx.hizbStarts
            pageStarts = idx.pageStarts
            refreshSaved()
            refreshAudio()
            refreshRecent()
            val savedPosition = withContext(Dispatchers.IO) { storage.getReadingPosition() }
            readingPosition = savedPosition
            checkDailyVerse()
            if (savedPosition != null) openReadingPosition(savedPosition) else openTarget(NavTarget.Surah(1))
            val searchReady = withContext(Dispatchers.IO) { searchRepo.isIndexReady() }
            if (searchReady) indexState = IndexState.Ready
        }
    }

    

    private var persistJob: Job? = null

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val old = settings
        val new = transform(old)
        settings = new
        persistJob?.cancel()
        persistJob = viewModelScope.launch {
            delay(250)
            withContext(Dispatchers.IO) {
                storage.saveSetting(StorageManager.KEY_ARABIC_SP, new.arabicSp.toString())
                storage.saveSetting(StorageManager.KEY_FA_SP, new.faSp.toString())
                storage.saveSetting(StorageManager.KEY_EN_SP, new.enSp.toString())
                storage.saveSetting(StorageManager.KEY_TAFSIR_SP, new.tafsirSp.toString())
                storage.saveSetting(StorageManager.KEY_UI_SP, new.uiSp.toString())
                storage.saveSetting(StorageManager.KEY_QURAN_FONT, new.quranFont)
                storage.saveSetting(StorageManager.KEY_TRANSLATION_FONT, new.translationFont)
                storage.saveSetting(StorageManager.KEY_UI_FONT, new.uiFont)
                storage.saveSetting(StorageManager.KEY_THEME, new.themeMode)
                storage.saveSetting(StorageManager.KEY_TRANSLATION, new.translationKey)
                storage.saveSetting(StorageManager.KEY_DEFAULT_TAFSIR, new.defaultTafsir)
                storage.saveSetting(StorageManager.KEY_RECENT_LIMIT, new.recentLimit.toString())
                storage.saveSetting(StorageManager.KEY_RECENT_SHOW_ARABIC, if (new.recentShowArabic) "1" else "0")
                storage.saveSetting(StorageManager.KEY_VERSE_DISPLAY_MODE, new.verseDisplayMode)
                storage.saveSetting(StorageManager.KEY_DAILY_ENABLED, if (new.dailyVerseEnabled) "1" else "0")
                storage.saveSetting(StorageManager.KEY_NOTIF_ENABLED, if (new.notificationsEnabled) "1" else "0")
                storage.saveNotificationTimes(new.notificationTimes)
                if (old.recentLimit != new.recentLimit) storage.trimRecentToLimit(new.recentLimit)
                NotificationScheduler.scheduleAll(
                    getApplication(),
                    new.notificationTimes,
                    new.notificationsEnabled && new.dailyVerseEnabled
                )
            }
            if (old.recentLimit != new.recentLimit) refreshRecent()
        }
        if (old.translationKey != new.translationKey) {
            reloadTranslations()
        }
        if (old.dailyVerseEnabled != new.dailyVerseEnabled) {
            if (!new.dailyVerseEnabled) dailyVerse = null
            checkDailyVerse()
        }
    }

     
    fun resetSettings() {
        updateSettings { AppSettings() }
    }

    private fun reloadTranslations() {
        viewModelScope.launch {
            val key = settings.translationKey
            val ids = (listOfNotNull(dailyVerse?.verseId, randomVerse?.verseId) +
                    recentVerses.map { it.verseId } + savedCards.map { it.verse.verseId }).distinct()
            val map = withContext(Dispatchers.IO) { translationRepo.getTranslations(ids, key) }
            dailyVerse = dailyVerse?.let { it.copy(translation = map[it.verseId] ?: "", translationKey = key) }
            randomVerse = randomVerse?.let { it.copy(translation = map[it.verseId] ?: "", translationKey = key) }
            recentVerses = recentVerses.map { it.copy(translation = map[it.verseId] ?: "", translationKey = key) }
            savedCards = savedCards.map { it.copy(verse = it.verse.copy(translation = map[it.verse.verseId] ?: "", translationKey = key)) }
            for (i in navHistory.indices) {
                navHistory[i] = navHistory[i].copy(translation = map[navHistory[i].verseId] ?: navHistory[i].translation, translationKey = key)
            }
            reloadReaderTranslations()
        }
    }

     
    private fun reloadReaderTranslations() {
        val current = readerVerses
        if (current.isEmpty()) return
        val key = settings.translationKey
        viewModelScope.launch {
            val ids = current.map { it.verseId }
            val map = withContext(Dispatchers.IO) { translationRepo.getTranslations(ids, key) }
            if (readerVerses === current) {
                readerVerses = current.map { it.copy(translation = map[it.verseId]?.trim(), translationKey = key) }
            }
        }
    }

     
    fun rescheduleNotifications() {
        val current = settings
        viewModelScope.launch(Dispatchers.IO) {
            NotificationScheduler.scheduleAll(
                getApplication(),
                current.notificationTimes,
                current.notificationsEnabled && current.dailyVerseEnabled
            )
        }
    }

    fun refreshNotificationPermission() {
        notificationPermissionGranted = hasNotificationPermission(getApplication())
    }

    private fun hasNotificationPermission(app: Application): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED

    

    private var dailyDateKey: String? = null

     
    fun checkDailyVerse() {
        viewModelScope.launch {
            val today = withContext(Dispatchers.IO) { dailyManager.todayKey() }
            val hiddenDate = withContext(Dispatchers.IO) { storage.getDailyHiddenDate() }
            dailyHidden = hiddenDate == today
            if (!settings.dailyVerseEnabled) {
                dailyVerse = null
                return@launch
            }
            if (today == dailyDateKey && dailyVerse != null) return@launch
            val card = withContext(Dispatchers.IO) {
                val id = dailyManager.getOrCreateTodayVerse() ?: return@withContext null
                buildCard(id)
            }
            if (card != null) {
                dailyVerse = card
                dailyDateKey = today
            }
        }
    }

     
    fun hideDailyVerse() {
        val today = dailyDateKey ?: return
        dailyHidden = true
        viewModelScope.launch(Dispatchers.IO) { storage.saveDailyHiddenDate(today) }
    }

    fun showDailyVerse() {
        dailyHidden = false
        viewModelScope.launch(Dispatchers.IO) { storage.saveDailyHiddenDate(null) }
    }

    fun drawRandom() {
        if (isDrawing) return
        isDrawing = true
        viewModelScope.launch {
            val card = withContext(Dispatchers.IO) {
                val recent = storage.getRecentVerseIds()
                val id = quranRepo.drawRandomVerseId(recent)
                if (id != null) {
                    try {
                        storage.addRecentVerse(id)
                    } catch (_: Exception) {
                    }
                }
                id?.let { buildCard(it) }
            }
            if (card != null) {
                while (navHistory.size > navIndex + 1) navHistory.removeAt(navHistory.size - 1)
                navHistory.add(card)
                navIndex = navHistory.size - 1
                randomVerse = card
                refreshRecent()
            } else {
                homeMessage = "هیچ آیه‌ای خارج از فهرست اخیر یافت نشد."
            }
            updateNavState()
            isDrawing = false
        }
    }

    fun goPrev() {
        if (navIndex > 0) {
            navIndex--
            randomVerse = navHistory[navIndex]
            updateNavState()
        }
    }

    fun goNext() {
        if (navIndex < navHistory.size - 1) {
            navIndex++
            randomVerse = navHistory[navIndex]
            updateNavState()
        }
    }

    private fun updateNavState() {
        canPrev = navIndex > 0
        canNext = navIndex in 0 until (navHistory.size - 1)
    }

    fun refreshRecent() {
        viewModelScope.launch {
            recentVerses = withContext(Dispatchers.IO) {
                val ids = storage.getRecentVerseIds()
                ids.mapNotNull { buildCard(it) }
            }
        }
    }

    private fun buildCard(verseId: Int): CardVerse? {
        val v = quranRepo.getVersesByIds(listOf(verseId))[verseId] ?: return null
        val key = settings.translationKey
        val translation = translationRepo.getTranslation(verseId, key) ?: v.translation
        return CardVerse(v.verseId, v.surahId, v.surahName, v.verseNumber, v.arabicText.trim(), translation.trim(), key)
    }

    

    private suspend fun buildReaderVerses(
        refs: List<VerseRef>,
        index: MushafRepository.MushafIndex
    ): List<ReaderVerse> {
        if (refs.isEmpty()) return emptyList()
        val ids = refs.map { it.verseId }
        val arabic = quranRepo.getArabicTexts(ids)
        val key = settings.translationKey
        val trans = translationRepo.getTranslations(ids, key)
        val names = surahNames
        return refs.map { ref ->
            val m = index.metadata(ref.surahId, ref.verseNumber)
            ReaderVerse(
                verseId = ref.verseId,
                surahId = ref.surahId,
                surahName = names[ref.surahId] ?: "",
                verseNumber = ref.verseNumber,
                arabic = arabic[ref.verseId] ?: "",
                translation = trans[ref.verseId]?.trim(),
                translationKey = key,
                pageNumber = ref.pageNumber,
                juzNumber = ref.juzNumber,
                hizbNumber = m?.hizbNumber ?: 0,
                badges = m?.let { mushaf.badgeDetails(it) } ?: emptyList()
            )
        }
    }

    private data class ReaderLoad(val verses: List<ReaderVerse>, val start: Int, val end: Int)

    private suspend fun loadReaderData(target: NavTarget): ReaderLoad = withContext(Dispatchers.IO) {
        try {
            val index = mushaf.index()
            val refs = when (target) {
                is NavTarget.Surah -> index.ordered.filter { it.surahId == target.surahId }
                is NavTarget.Juz -> index.rangeForJuz(target.number)
                is NavTarget.Hizb -> index.rangeForHizb(target.number)
                is NavTarget.Page -> index.rangeForPage(target.number)
            }
            val built = buildReaderVerses(refs, index)
            val start = refs.firstOrNull()?.let { index.positions[it.verseId] } ?: 0
            val end = refs.lastOrNull()?.let { index.positions[it.verseId] }?.plus(1) ?: 0
            ReaderLoad(built, start, end)
        } catch (e: Exception) {
            ReaderLoad(emptyList(), 0, 0)
        }
    }

    



    private suspend fun openLoaded(target: NavTarget, scrollToVerseId: Int?, goToTab: Boolean) {
        readerMoreJob?.cancel()
        navTarget = target
        readerLoading = true
        readerLoadingMore = false
        val generation = ++readerGeneration
        val load = loadReaderData(target)
        if (generation != readerGeneration) return
        loadedTarget = target
        readerVerses = load.verses
        readerStartIndex = load.start
        readerBaseEndIndex = load.end
        readerEndIndex = load.end
        val scrollId = scrollToVerseId ?: (target as? NavTarget.Surah)?.ayah?.let { ayah ->
            load.verses.firstOrNull { it.verseNumber == ayah }?.verseId
        }
        readerScrollTarget = scrollId ?: SCROLL_TO_TOP
        readerLoading = false
        if (goToTab) selectedTab = 1
    }

    fun openTarget(target: NavTarget, scrollToVerseId: Int? = null) {
        readerJob?.cancel()
        readerJob = viewModelScope.launch {
            openLoaded(target, scrollToVerseId, goToTab = false)
        }
    }

     
    fun loadMoreReader() {
        if (readerLoading || readerLoadingMore) return
        if (readerEndIndex <= 0) return
        val generation = readerGeneration
        readerLoadingMore = true
        readerMoreJob = viewModelScope.launch {
            val (more, end) = withContext(Dispatchers.IO) {
                try {
                    val index = mushaf.index()
                    if (readerEndIndex >= index.ordered.size) {
                        return@withContext emptyList<ReaderVerse>() to index.ordered.size
                    }
                    val first = index.ordered[readerEndIndex]
                    var last = readerEndIndex
                    while (last < index.ordered.size && index.ordered[last].surahId == first.surahId) last++
                    val built = buildReaderVerses(index.ordered.subList(readerEndIndex, last), index)
                    built to last
                } catch (e: Exception) {
                    emptyList<ReaderVerse>() to Int.MAX_VALUE
                }
            }
            if (generation != readerGeneration) return@launch
            if (more.isNotEmpty()) readerVerses = readerVerses + more
            readerEndIndex = end
            readerLoadingMore = false
        }
    }

    fun goToVerse(verseId: Int) {
        readerJob?.cancel()
        readerJob = viewModelScope.launch {
            val ref = withContext(Dispatchers.IO) { mushaf.index().byId[verseId] } ?: return@launch
            openLoaded(NavTarget.Surah(ref.surahId, ref.verseNumber), verseId, goToTab = true)
        }
    }

    private var pendingPosition: ReadingPosition? = null
    private var positionJob: Job? = null

    fun saveReadingPosition(verse: ReaderVerse) {
        
        val pos = mushaf.index().positions[verse.verseId]
        val inBaseRange = pos != null && pos >= readerStartIndex && pos < readerBaseEndIndex
        val (kind, number) = if (inBaseRange) {
            when (val t = loadedTarget) {
                is NavTarget.Surah -> ReadingPosition.TARGET_KIND_SURAH to verse.surahId
                is NavTarget.Juz -> ReadingPosition.TARGET_KIND_JUZ to t.number
                is NavTarget.Hizb -> ReadingPosition.TARGET_KIND_HIZB to t.number
                is NavTarget.Page -> ReadingPosition.TARGET_KIND_PAGE to t.number
            }
        } else {
            ReadingPosition.TARGET_KIND_SURAH to verse.surahId
        }
        val next = ReadingPosition(
            verse.surahId, verse.verseNumber, verse.pageNumber,
            System.currentTimeMillis(), kind, number
        )
        readingPosition = next
        pendingPosition = next
        if (positionJob?.isActive == true) return
        positionJob = viewModelScope.launch {
            while (true) {
                val p = pendingPosition ?: break
                pendingPosition = null
                withContext(Dispatchers.IO) {
                    storage.saveReadingPosition(p.surahId, p.verseNumber, p.pageNumber, p.targetKind, p.targetNumber)
                }
            }
        }
    }

    fun continueReading() {
        val pos = readingPosition
        if (pos == null) {
            selectedTab = 1
            return
        }
        openReadingPosition(pos, goToTab = true)
    }

     
    private fun openReadingPosition(pos: ReadingPosition, goToTab: Boolean = false) {
        readerJob?.cancel()
        readerJob = viewModelScope.launch {
            val resolved = withContext(Dispatchers.IO) {
                val idx = mushaf.index()
                val ref = idx.ordered.firstOrNull { it.surahId == pos.surahId && it.verseNumber == pos.verseNumber }
                val target = when (pos.targetKind) {
                    ReadingPosition.TARGET_KIND_JUZ ->
                        idx.juzStarts.firstOrNull { it.number == pos.targetNumber }?.let { NavTarget.Juz(it.number) }
                    ReadingPosition.TARGET_KIND_HIZB ->
                        idx.hizbStarts.firstOrNull { it.number == pos.targetNumber }?.let { NavTarget.Hizb(it.number) }
                    ReadingPosition.TARGET_KIND_PAGE ->
                        idx.pageStarts.firstOrNull { it.number == pos.targetNumber }?.let { NavTarget.Page(it.number) }
                    else -> null
                } ?: if (ref != null) NavTarget.Surah(pos.surahId, pos.verseNumber) else NavTarget.Surah(1)
                target to ref?.verseId
            }
            openLoaded(resolved.first, resolved.second, goToTab = goToTab)
        }
    }

    fun consumeReaderScrollTarget() {
        readerScrollTarget = null
    }

    fun openSurahAyah(surahId: Int, ayah: Int) {
        readerJob?.cancel()
        readerJob = viewModelScope.launch {
            val target = NavTarget.Surah(surahId, ayah)
            val ref = withContext(Dispatchers.IO) {
                mushaf.index().ordered.firstOrNull { it.surahId == surahId && it.verseNumber == ayah }
            }
            openLoaded(target, ref?.verseId, goToTab = true)
        }
    }

    fun clearHomeMessage() {
        homeMessage = null
    }

    

    fun ensureTafsir(verseId: Int, source: String = tafsirSourceFor(verseId)) {
        val key = tafsirStateKey(verseId, source)
        if (tafsirStates[key] is TafsirLoad.Loaded || tafsirStates[key] is TafsirLoad.Missing) return
        tafsirStates[key] = TafsirLoad.Loading
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                try { tafsirRepo.getTafsir(verseId, source) } catch (_: Exception) { null }
            }
            tafsirStates[key] = if (text.isNullOrBlank()) TafsirLoad.Missing else TafsirLoad.Loaded(text)
        }
    }

    fun ensureWords(verseId: Int, surahId: Int, ayah: Int) {
        if (wordsStates[verseId] is WordsLoad.Loaded || wordsStates[verseId] is WordsLoad.Missing) return
        wordsStates[verseId] = WordsLoad.Loading
        viewModelScope.launch {
            val words = withContext(Dispatchers.IO) {
                try {
                    wordRepo.getWords(surahId, ayah)
                } catch (e: Exception) {
                    emptyList()
                }
            }
            wordsStates[verseId] = if (words.isEmpty()) WordsLoad.Missing else WordsLoad.Loaded(words)
        }
    }

    fun showOccurrences(word: String) {
        occurrenceDialog = OccurrenceDialog(word, true, emptyList())
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) {
                try {
                    wordRepo.findOccurrences(word)
                } catch (e: Exception) {
                    emptyList()
                }
            }
            occurrenceDialog = OccurrenceDialog(word, false, list)
        }
    }

    fun dismissOccurrences() {
        occurrenceDialog = null
    }

     
    fun openCompare(verse: CardVerse) {
        compareDialog = CompareDialog(verse, true, emptyList())
        viewModelScope.launch {
            val items = withContext(Dispatchers.IO) {
                translationRepo.sources().map { info ->
                    info to (translationRepo.getTranslation(verse.verseId, info.key)?.trim() ?: "—")
                }
            }
            compareDialog = CompareDialog(verse, false, items)
        }
    }

    fun dismissCompare() {
        compareDialog = null
    }

     
    fun getTafsirForCopy(verseId: Int, onResult: (String?) -> Unit) {
        val source = tafsirSourceFor(verseId)
        val key = tafsirStateKey(verseId, source)
        (tafsirStates[key] as? TafsirLoad.Loaded)?.let { onResult(it.text); return }
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                try { tafsirRepo.getTafsir(verseId, source) } catch (_: Exception) { null }
            }
            tafsirStates[key] = if (text.isNullOrBlank()) TafsirLoad.Missing else TafsirLoad.Loaded(text)
            onResult(text)
        }
    }

    

    fun ensureSearchIndex() {
        if (indexState is IndexState.Ready || indexState is IndexState.Building) return
        viewModelScope.launch {
            val ready = withContext(Dispatchers.IO) { searchRepo.isIndexReady() }
            if (ready) {
                indexState = IndexState.Ready
                return@launch
            }
            indexState = IndexState.Building(0, 1)
            try {
                withContext(Dispatchers.IO) {
                    searchRepo.buildIndex { done, total ->
                        viewModelScope.launch { indexState = IndexState.Building(done, total) }
                    }
                }
                indexState = IndexState.Ready
                runSearch(reset = true)
            } catch (e: Exception) {
                indexState = IndexState.Failed("ساخت ایندکس جست‌وجو ناموفق بود: ${e.javaClass.simpleName}")
            }
        }
    }

    fun onSearchQueryChanged(q: String) {
        searchQuery = q
        searchGeneration++
        searchResultJob?.cancel()
        searchLoading = false
        if (searchAuto) {
            searchKind = SearchRepository.KIND_ALL
        }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(350)
            runSearch(reset = true)
        }
    }

    fun selectSearchSource(kind: String, translationKey: String?) {
        searchAuto = false
        searchGeneration++
        searchKind = kind
        if (translationKey != null) searchTranslationKey = translationKey
        searchJob?.cancel()
        runSearch(reset = true)
    }

    fun enableAutoSearch() {
        searchAuto = true
        onSearchQueryChanged(searchQuery)
    }

    fun applySuggestion(word: String) {
        val tokens = TextNormalizer.normalize(searchQuery).split(' ').filter { it.isNotEmpty() }.toMutableList()
        if (tokens.isEmpty()) return
        val target = tokens.indices
            .filter { tokens[it].length >= 3 && tokens[it] != word }
            .minByOrNull { FuzzySearch.editDistance(tokens[it], word, 2) }
            ?: tokens.lastIndex
        tokens[target] = word
        searchAuto = false
        onSearchQueryChanged(tokens.joinToString(" "))
    }

    fun runSearch(reset: Boolean) {
        searchResultJob?.cancel()
        searchResultJob = null
        if (searchQuery.isBlank()) {
            searchResults = emptyList()
            searchTotal = 0
            searchSuggestions = emptyList()
            searchCorrected = null
            searchLoading = false
            return
        }
        if (indexState !is IndexState.Ready) {
            ensureSearchIndex()
            return
        }
        if (reset) { searchPage = 0; searchGeneration++ }
        searchLoading = true
        val page = searchPage
        val generation = searchGeneration
        val kind = searchKind
        val source = when (kind) {
            SearchRepository.KIND_TRANSLATION -> searchTranslationKey
            SearchRepository.KIND_TAFSIR -> null
            else -> null
        }
        val query = searchQuery
        searchResultJob = viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                try {
                    searchRepo.search(query, kind, source, page)
                } catch (e: Exception) {
                    SearchRepository.SearchOutcome(emptyList(), 0, emptyList(), null)
                }
            }
            if (generation != searchGeneration || query != searchQuery) return@launch
            searchResults = if (reset) outcome.results else searchResults + outcome.results
            searchTotal = outcome.total
            searchSuggestions = outcome.suggestions
            searchCorrected = outcome.correctedQuery
            searchLoading = false
            if (reset) searchListState.scrollToItem(0)
        }
    }

    fun loadMoreSearch() {
        if (searchLoading || searchResults.size >= searchTotal) return
        searchPage++
        runSearch(reset = false)
    }

    fun setTafsirSearchSource() {
        searchAuto = false
        searchKind = SearchRepository.KIND_TAFSIR
        searchGeneration++
        searchJob?.cancel()
        runSearch(reset = true)
    }

    

    fun refreshSaved() {
        viewModelScope.launch {
            val snapshot = withContext(Dispatchers.IO) {
                val cats = storage.getCategories()
                val allMetas = storage.getSavedVerses(null)
                val metas = if (savedFilter == null) allMetas else allMetas.filter { it.categoryId == savedFilter }
                val ids = allMetas.map { it.verseId }.toHashSet()
                val recordings = audioStore.recordings()
                val savedMetaById = allMetas.associateBy { it.verseId }
                val displayIds = (metas.map { it.verseId } + recordings.map { it.verseId }).distinct()
                val key = settings.translationKey
                val trans = translationRepo.getTranslations(displayIds, key)
                val verses = quranRepo.getVersesByIds(displayIds)
                val catNames = cats.associate { it.id to it.name }
                val cards = displayIds.mapNotNull { verseId ->
                    val v = verses[verseId] ?: return@mapNotNull null
                    val meta = savedMetaById[verseId] ?: SavedVerseMeta(verseId, UserDatabaseHelper.DEFAULT_CATEGORY_ID, "", 0L, 0L)
                    SavedCard(
                        meta = meta,
                        verse = CardVerse(
                            v.verseId, v.surahId, v.surahName, v.verseNumber, v.arabicText.trim(),
                            (trans[v.verseId] ?: v.translation).trim(), key
                        ),
                        categoryName = catNames[meta.categoryId] ?: if (verseId in ids) UserDatabaseHelper.DEFAULT_CATEGORY_NAME else "ضبط‌شده"
                    )
                }
                SavedSnapshot(
                    cards = cards,
                    categories = cats,
                    ids = ids,
                    metasById = allMetas.associateBy { it.verseId }
                )
            }
            savedCards = snapshot.cards
            categories = snapshot.categories
            savedIds = snapshot.ids
            savedMetas = snapshot.metasById
        }
    }

    private data class SavedSnapshot(
        val cards: List<SavedCard>,
        val categories: List<Category>,
        val ids: Set<Int>,
        val metasById: Map<Int, SavedVerseMeta>
    )

    fun selectSavedFilter(categoryId: Long?) {
        savedFilter = categoryId
        refreshSaved()
    }

    fun saveVerse(verseId: Int, categoryId: Long, note: String) {
        viewModelScope.launch(Dispatchers.IO) {
            storage.saveOrUpdateVerse(verseId, categoryId, note)
            withContext(Dispatchers.Main) { refreshSaved() }
        }
    }

    fun removeSaved(verseId: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            storage.removeSavedVerse(verseId)
            withContext(Dispatchers.Main) { refreshSaved() }
        }
    }

    fun clearSavedCategory(categoryId: Long? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            storage.clearSavedVerses(categoryId)
            withContext(Dispatchers.Main) { refreshSaved() }
        }
    }

    fun clearRecentHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            storage.clearRecentVerses()
            withContext(Dispatchers.Main) { refreshRecent() }
        }
    }

    fun addCategory(name: String, onDone: (Category?) -> Unit = {}) {
        viewModelScope.launch {
            val cat = withContext(Dispatchers.IO) { storage.addCategory(name) }
            refreshSaved()
            onDone(cat)
        }
    }

    fun renameCategory(id: Long, name: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { storage.renameCategory(id, name) }
            refreshSaved()
            onDone(ok)
        }
    }

    fun deleteCategory(id: Long, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { storage.deleteCategory(id) }
            if (ok && savedFilter == id) savedFilter = null
            refreshSaved()
            onDone(ok)
        }
    }

    fun savedMeta(verseId: Int): SavedVerseMeta? = savedMetas[verseId]

    

    fun runAudit() {
        viewModelScope.launch {
            val report = withContext(Dispatchers.IO) {
                val checks = mutableListOf<String>()
                val problems = mutableListOf<String>()
                try {
                    val index = mushaf.index()
                    checks.add("آیات دیتابیس اصلی: ${index.ordered.size}")
                    val mapped = index.ordered.count { index.metadata(it.surahId, it.verseNumber) != null }
                    checks.add("تطبیق (سوره،آیه) با quran20: $mapped از ${index.ordered.size}")
                    if (mapped != index.ordered.size) problems.add("${index.ordered.size - mapped} آیه بدون متادیتای مصحف")
                    val sample = listOf(1, 100, 1000, 3000, 6236)
                    for (key in listOf(AppSettings.TRANS_MAKAREM, AppSettings.TRANS_ANSARIAN, AppSettings.TRANS_QARAI_EN)) {
                        val found = translationRepo.getTranslations(sample, key).size
                        checks.add("ترجمه $key در نمونه ۵ آیه: $found/5")
                        if (found < sample.size) problems.add("ترجمه $key برای ${sample.size - found} آیه نمونه نبود")
                    }
                    val words = wordRepo.getWords(2, 255).size
                    checks.add("واژگان آیه ۲:۲۵۵: $words واژه")
                    val nem = tafsirRepo.getTafsir(1, AppSettings.TAFSIR_NEMOONEH)
                    checks.add("تفسیر نمونه ۱:۱: ${if (nem != null) "موجود" else "ناموجود"}")
                    val sajda = index.metaByKey.values.count { it.hasProstration }
                    checks.add("نشانه‌های سجده: $sajda (واجب: ${index.metaByKey.values.count { it.hasProstration && it.prostrationType == 1 }})")
                    checks.add("صفحه‌ها: ${index.pageStarts.size}، جزءها: ${index.juzStarts.size}، حزب‌ها: ${index.hizbStarts.size}")
                    checks.add("ایندکس جست‌وجو: ${if (searchRepo.isIndexReady()) "آماده" else "ساخته نشده"}")
                } catch (e: Exception) {
                    problems.add("خطا در حسابرسی: ${e.javaClass.simpleName}")
                }
                AuditReport(System.currentTimeMillis(), checks, problems)
            }
            auditReport = report
        }
    }

    fun dismissAudit() {
        auditReport = null
    }

    fun translationSources(): List<TranslationSourceInfo> = translationRepo.sources()

    override fun onCleared() {
        audioStore.cancel()
        audioStore.stopPlayback()
        super.onCleared()
    }

    companion object {
         
        const val SCROLL_TO_TOP = -1
    }
}

@Suppress("DEPRECATION")
private fun currentVersionCode(app: Application): Long = try {
    val info = app.packageManager.getPackageInfo(app.packageName, 0)
    if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
} catch (_: Exception) { 0L }
