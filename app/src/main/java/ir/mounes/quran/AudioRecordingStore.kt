package ir.mounes.quran

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.os.Build
import java.io.File
import java.io.InputStream

 
class AudioRecordingStore(context: Context) {
    data class Recording(
        val verseId: Int,
        val kind: String,
        val file: File,
        val bytes: Long,
        val recordedAt: Long,
        val title: String,
        val categoryId: String
    ) {
        val label: String get() = title.ifBlank { if (kind == KIND_RECITATION) "تلاوت آیه" else "خواندن ترجمه" }
    }

    private val appContext = context.applicationContext
    private val directory = File(appContext.filesDir, "verse_recordings").apply { mkdirs() }
    private val metadata = appContext.getSharedPreferences("verse_recording_metadata", Context.MODE_PRIVATE)
    private var recorder: MediaRecorder? = null
    private var currentTemp: File? = null
    private var currentFinal: File? = null
    private var player: MediaPlayer? = null
    private var recorderPaused = false

    @Synchronized
    fun start(verseId: Int, kind: String) {
        check(recorder == null) { "A recording is already active" }
        require(verseId > 0 && (kind == KIND_RECITATION || kind == KIND_TRANSLATION))
        val target = File(directory, "${verseId}_$kind.m4a")
        val temp = File(directory, "${verseId}_$kind.m4a.tmp")
        temp.delete()
        val next = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(appContext) else @Suppress("DEPRECATION") MediaRecorder()
        try {
            next.setAudioSource(MediaRecorder.AudioSource.MIC)
            next.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            next.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            next.setAudioEncodingBitRate(64_000)
            next.setAudioSamplingRate(22_050)
            next.setOutputFile(temp.absolutePath)
            next.prepare()
            next.start()
            recorder = next
            recorderPaused = false
            currentTemp = temp
            currentFinal = target
        } catch (e: Exception) {
            next.release()
            temp.delete()
            throw e
        }
    }

    @Synchronized
    fun stop(): Recording? {
        val active = recorder ?: return null
        val temp = currentTemp
        val target = currentFinal
        recorder = null
        recorderPaused = false
        currentTemp = null
        currentFinal = null
        try { active.stop() } catch (_: RuntimeException) { temp?.delete(); return null }
        finally { active.reset(); active.release() }
        if (temp == null || target == null || temp.length() < 256L) {
            temp?.delete()
            return null
        }
        val backup = File(target.absolutePath + ".bak")
        backup.delete()
        if (target.exists() && !target.renameTo(backup)) {
            temp.delete()
            return null
        }
        if (!temp.renameTo(target)) {
            try { temp.copyTo(target, overwrite = true); temp.delete() }
            catch (_: Exception) {
                target.delete()
                if (backup.exists()) backup.renameTo(target)
                temp.delete()
                return null
            }
        }
        backup.delete()
        val name = target.name
        val recordedAt = System.currentTimeMillis()
        if (!metadata.contains("$name.title")) metadata.edit().putString("$name.title", "").apply()
        metadata.edit().putLong("$name.time", recordedAt).apply()
        return recordingFrom(target)
    }

    @Synchronized
    fun cancel() {
        val active = recorder ?: return
        recorder = null
        recorderPaused = false
        try { active.stop() } catch (_: RuntimeException) { }
        active.reset(); active.release()
        currentTemp?.delete()
        currentTemp = null
        currentFinal = null
    }

    @Synchronized
    fun pauseRecording(): Boolean {
        val active = recorder ?: return false
        if (recorderPaused) return true
        return try { active.pause(); recorderPaused = true; true } catch (_: Exception) { false }
    }

    @Synchronized
    fun resumeRecording(): Boolean {
        val active = recorder ?: return false
        if (!recorderPaused) return true
        return try { active.resume(); recorderPaused = false; true } catch (_: Exception) { false }
    }

    @Synchronized
    fun isRecordingPaused(): Boolean = recorderPaused

    @Synchronized
    fun recordingAmplitude(): Int = try {
        if (recorderPaused) 0 else recorder?.maxAmplitude ?: 0
    } catch (_: Exception) { 0 }

    @Synchronized
    fun play(recording: Recording) {
        stopPlayback()
        val next = MediaPlayer()
        player = next
        try {
            next.setOnCompletionListener { it.release(); if (player === it) player = null }
            next.setOnErrorListener { mp, _, _ -> mp.release(); if (player === mp) player = null; true }
            next.setOnPreparedListener { if (player === it) it.start() }
            next.setDataSource(recording.file.absolutePath)
            next.prepareAsync()
        } catch (e: Exception) {
            if (player === next) player = null
            try { next.reset() } catch (_: Exception) { }
            try { next.release() } catch (_: Exception) { }
            throw e
        }
    }

    @Synchronized
    fun stopPlayback() {
        val old = player ?: return
        player = null
        try { if (old.isPlaying) old.stop() } catch (_: Exception) { }
        old.release()
    }

    @Synchronized
    fun pausePlayback() { try { player?.let { if (it.isPlaying) it.pause() } } catch (_: Exception) { } }

    @Synchronized
    fun resumePlayback() { try { player?.let { if (!it.isPlaying) it.start() } } catch (_: Exception) { } }

    @Synchronized
    fun playbackIsPlaying(): Boolean = try { player?.isPlaying == true } catch (_: Exception) { false }

    @Synchronized
    fun playbackPosition(): Int = try { player?.currentPosition ?: 0 } catch (_: Exception) { 0 }

    @Synchronized
    fun playbackDuration(): Int = try { player?.duration ?: 0 } catch (_: Exception) { 0 }

    @Synchronized
    fun seekPlayback(positionMs: Int) { try { player?.seekTo(positionMs.coerceAtLeast(0)) } catch (_: Exception) { } }

    fun recordings(): List<Recording> = directory.listFiles().orEmpty()
        .filter { it.isFile && it.extension == "m4a" }
        .mapNotNull(::recordingFrom)
        .sortedWith(compareByDescending<Recording> { it.recordedAt }.thenBy { it.verseId }.thenBy { it.kind })

    fun updateTitle(recording: Recording, rawTitle: String) {
        val title = rawTitle.trim().take(MAX_TITLE_LENGTH)
        metadata.edit().putString("${recording.file.name}.title", title).apply()
    }

    fun audioCategories(): List<AudioCategory> {
        val custom = metadata.getStringSet(CUSTOM_AUDIO_CATEGORIES, emptySet()).orEmpty().toList().sorted()
        return listOf(AudioCategory(ALL_AUDIO_CATEGORY, "همه", true), AudioCategory(DEFAULT_AUDIO_CATEGORY, "پیش‌فرض", true)) +
            custom.map { encoded -> AudioCategory(encoded.substringBefore('|'), encoded.substringAfter('|', encoded)) }
    }

    fun addAudioCategory(rawName: String): AudioCategory? {
        val name = rawName.trim().take(24)
        if (name.isBlank() || name in audioCategories().map { it.name }) return null
        val id = "user_${System.currentTimeMillis()}"
        val values = metadata.getStringSet(CUSTOM_AUDIO_CATEGORIES, emptySet()).orEmpty().toMutableSet()
        values.add("$id|$name")
        metadata.edit().putStringSet(CUSTOM_AUDIO_CATEGORIES, values).apply()
        return AudioCategory(id, name)
    }

    fun deleteAudioCategory(categoryId: String) {
        if (categoryId == DEFAULT_AUDIO_CATEGORY || categoryId == ALL_AUDIO_CATEGORY) return
        val values = metadata.getStringSet(CUSTOM_AUDIO_CATEGORIES, emptySet()).orEmpty().filterNot { it.substringBefore('|') == categoryId }.toSet()
        metadata.edit().putStringSet(CUSTOM_AUDIO_CATEGORIES, values).apply()
        recordings().filter { it.categoryId == categoryId }.forEach { setAudioCategory(it, DEFAULT_AUDIO_CATEGORY) }
    }

    fun setAudioCategory(recording: Recording, categoryId: String) {
        val valid = audioCategories().any { it.id == categoryId && it.id != ALL_AUDIO_CATEGORY }
        if (valid) metadata.edit().putString("${recording.file.name}.category", categoryId).apply()
    }

    fun delete(recording: Recording) {
        recording.file.delete()
        metadata.edit().remove("${recording.file.name}.title").remove("${recording.file.name}.time").remove("${recording.file.name}.category").apply()
    }

    fun deleteForVerse(verseId: Int) { recordings().filter { it.verseId == verseId }.forEach(::delete) }
     
    @Synchronized
    fun importRecording(verseId: Int, kind: String, title: String, recordedAt: Long, categoryName: String, input: InputStream): Boolean {
        if (verseId <= 0 || kind !in listOf(KIND_RECITATION, KIND_TRANSLATION)) return false
        val target = File(directory, "${verseId}_$kind.m4a")
        val temp = File(directory, "${verseId}_$kind.m4a.import")
        val backup = File(directory, "${target.name}.${System.currentTimeMillis()}.bak")
        var oldTargetBackedUp = false
        var replacementAttempted = false
        return try {
            input.use { source -> temp.outputStream().use { sink ->
                val buffer = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val count = source.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= 30L * 1024 * 1024) { "فایل صوتی بزرگ‌تر از حد مجاز است." }
                    sink.write(buffer, 0, count)
                }
            } }
            require(temp.length() >= 256L) { "فایل صوتی معتبر نیست." }
            require(isPlayableAudio(temp)) { "فایل صوتی قابل پخش نیست." }
            if (target.exists()) {
                check(target.renameTo(backup)) { "ضبط قبلی قابل پشتیبان‌گیری نبود." }
                oldTargetBackedUp = true
            }
            replacementAttempted = true
            val installed = if (temp.renameTo(target)) true else try {
                temp.copyTo(target, overwrite = false)
                temp.delete()
                true
            } catch (_: Exception) { false }
            check(installed) { "ضبط جدید ذخیره نشد." }
            val categoryId = if (categoryName == "پیش‌فرض") DEFAULT_AUDIO_CATEGORY
                else addAudioCategory(categoryName)?.id
                    ?: audioCategories().firstOrNull { it.name == categoryName }?.id
                    ?: DEFAULT_AUDIO_CATEGORY
            metadata.edit().putString("${target.name}.title", title.trim().take(MAX_TITLE_LENGTH))
                .putLong("${target.name}.time", recordedAt.coerceAtLeast(0L))
                .putString("${target.name}.category", categoryId).apply()
            backup.delete()
            true
        } catch (_: Exception) {
            if (replacementAttempted) target.delete()
            if (oldTargetBackedUp && backup.exists()) backup.renameTo(target)
            temp.delete()
            false
        }
    }
    fun deleteAll() {
        recordings().forEach(::delete)
        directory.listFiles().orEmpty().filter { it.name.endsWith(".tmp") || it.name.endsWith(".bak") }.forEach { it.delete() }
    }
    fun totalBytes(): Long = directory.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    fun isRecording(): Boolean = recorder != null

    private fun recordingFrom(file: File): Recording? {
        val id = parseVerseId(file)
        val kind = parseKind(file)
        if (id <= 0 || kind !in listOf(KIND_RECITATION, KIND_TRANSLATION)) return null
        val name = file.name
        return Recording(
            verseId = id,
            kind = kind,
            file = file,
            bytes = file.length(),
            recordedAt = metadata.getLong("$name.time", file.lastModified()),
            title = metadata.getString("$name.title", "").orEmpty().take(MAX_TITLE_LENGTH),
            categoryId = metadata.getString("$name.category", DEFAULT_AUDIO_CATEGORY) ?: DEFAULT_AUDIO_CATEGORY
        )
    }

    private fun isPlayableAudio(file: File): Boolean {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) > 0L
        } catch (_: Exception) {
            false
        } finally {
            try { retriever.release() } catch (_: Exception) { }
        }
    }

    private fun parseVerseId(file: File): Int = file.nameWithoutExtension.substringBefore('_').toIntOrNull() ?: -1
    private fun parseKind(file: File): String = file.nameWithoutExtension.substringAfter('_', "")

    companion object {
        const val KIND_RECITATION = "recitation"
        const val KIND_TRANSLATION = "translation"
        const val MAX_TITLE_LENGTH = 40
        const val ALL_AUDIO_CATEGORY = "__all__"
        const val DEFAULT_AUDIO_CATEGORY = "__default__"
        private const val CUSTOM_AUDIO_CATEGORIES = "custom_audio_categories"
    }
}

data class AudioCategory(val id: String, val name: String, val fixed: Boolean = false)
