package ir.mounes.quran

import android.content.ContentResolver
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.FilterInputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

 
object PortableBackup {
    private const val DATA_ENTRY = "mounes-backup.json"
    private const val MAX_JSON_BYTES = 16 * 1024 * 1024L
    private const val MAX_AUDIO_BYTES = 30 * 1024 * 1024L
    private const val MAX_AUDIO_FILES = 500
    private const val MAX_TOTAL_AUDIO_BYTES = 200L * 1024 * 1024

    fun export(resolver: ContentResolver, uri: Uri, storage: StorageManager, audio: AudioRecordingStore) {
        val root = storage.exportPortableData()
        val records = JSONArray()
        var totalAudio = 0L
        val categoryNames = audio.audioCategories().associate { it.id to it.name }
        val sourceRecords = mutableListOf<AudioRecordingStore.Recording>()
        for (recording in audio.recordings()) {
            val bytes = if (recording.file.isFile) recording.file.length() else 0L
            if (bytes !in 256..MAX_AUDIO_BYTES) continue
            if (totalAudio + bytes > MAX_TOTAL_AUDIO_BYTES) continue
            val ref = storage.portableVerseReference(recording.verseId) ?: continue
            val index = sourceRecords.size
            val entry = "audio/$index.m4a"
            records.put(ref.put("kind", recording.kind).put("title", recording.title)
                .put("recordedAt", recording.recordedAt).put("audioCategoryName", categoryNames[recording.categoryId] ?: "پیش‌فرض")
                .put("entry", entry))
            sourceRecords += recording
            totalAudio += bytes
            if (sourceRecords.size == MAX_AUDIO_FILES) break
        }
        root.put("audioRecordings", records)
        val bytes = root.toString().toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_JSON_BYTES) { "اطلاعات برنامه از حد مجاز فایل پشتیبان بیشتر است." }
        resolver.openOutputStream(uri, "wt")?.use { raw ->
            ZipOutputStream(raw).use { zip ->
                zip.putNextEntry(ZipEntry(DATA_ENTRY))
                zip.write(bytes)
                zip.closeEntry()
                sourceRecords.forEachIndexed { index, recording ->
                    val name = "audio/$index.m4a"
                    zip.putNextEntry(ZipEntry(name))
                    recording.file.inputStream().use { it.copyTo(zip, 16 * 1024) }
                    zip.closeEntry()
                }
            }
        } ?: error("امکان نوشتن فایل مقصد وجود ندارد.")
    }

     
    fun import(resolver: ContentResolver, uri: Uri, storage: StorageManager, audio: AudioRecordingStore): Pair<Int, Int> {
        val input = resolver.openInputStream(uri) ?: error("فایل انتخاب‌شده باز نشد.")
        input.use { raw ->
            ZipInputStream(raw).use { zip ->
                val first = zip.nextEntry ?: error("فایل پشتیبان خالی است.")
                require(first.name == DATA_ENTRY) { "قالب فایل پشتیبان معتبر نیست." }
                val dataBytes = zip.readBounded(MAX_JSON_BYTES)
                zip.closeEntry()
                val root = JSONObject(String(dataBytes, Charsets.UTF_8))
                require(root.optString("format") == "mounes-portable" && root.optInt("formatVersion") == 1) {
                    "نسخه یا قالب فایل پشتیبان پشتیبانی نمی‌شود."
                }
                val metadata = mutableMapOf<String, JSONObject>()
                val audioArray = root.optJSONArray("audioRecordings") ?: JSONArray()
                for (i in 0 until audioArray.length()) {
                    val record = audioArray.optJSONObject(i) ?: error("اطلاعات ضبط صوت در پشتیبان معتبر نیست.")
                    val name = record.optString("entry")
                    require(name.matches(Regex("audio/[0-9]+\\.m4a")) && metadata.put(name, record) == null) {
                        "فهرست ضبط‌های صوتی پشتیبان نامعتبر یا تکراری است."
                    }
                }
                validateArchive(resolver, uri, metadata.keys)
                val dataCount = storage.importPortableData(root)
                var importedAudio = 0
                var seenBytes = 0L
                val seenEntries = mutableSetOf<String>()
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val record = metadata[entry.name]
                    require(!entry.isDirectory && record != null && seenEntries.add(entry.name)) { "فایل پشتیبان دارای بخش ناشناخته یا تکراری است." }
                    val verseId = storage.resolvePortableVerse(record!!.optInt("surahId"), record.optInt("ayah"))
                    val kind = record.optString("kind")
                    val bytes = zip.readBounded(MAX_AUDIO_BYTES)
                    seenBytes += bytes.size
                    require(seenBytes <= MAX_TOTAL_AUDIO_BYTES) { "حجم صوت‌های پشتیبان از حد مجاز بیشتر است." }
                    if (verseId != null && bytes.size >= 256 && kind in listOf(AudioRecordingStore.KIND_RECITATION, AudioRecordingStore.KIND_TRANSLATION)) {
                        val ok = audio.importRecording(verseId, kind, record.optString("title"), record.optLong("recordedAt"),
                            record.optString("audioCategoryName", "پیش‌فرض"), NonClosingInputStream(bytes.inputStream()))
                        if (ok) importedAudio++
                    }
                    zip.closeEntry()
                }
                return dataCount to importedAudio
            }
        }
    }

     
    private fun validateArchive(resolver: ContentResolver, uri: Uri, expectedEntries: Set<String>) {
        val input = resolver.openInputStream(uri) ?: error("فایل انتخاب‌شده دوباره باز نشد.")
        input.use { raw -> ZipInputStream(raw).use { zip ->
            val first = zip.nextEntry ?: error("فایل پشتیبان خالی است.")
            require(first.name == DATA_ENTRY) { "قالب فایل پشتیبان معتبر نیست." }
            zip.readBounded(MAX_JSON_BYTES)
            zip.closeEntry()
            val seen = mutableSetOf<String>()
            var total = 0L
            while (true) {
                val entry = zip.nextEntry ?: break
                require(!entry.isDirectory && entry.name in expectedEntries && seen.add(entry.name)) {
                    "فایل پشتیبان دارای بخش ناشناخته یا تکراری است."
                }
                val bytes = zip.readBounded(MAX_AUDIO_BYTES)
                total += bytes.size
                require(total <= MAX_TOTAL_AUDIO_BYTES) { "حجم صوت‌های پشتیبان از حد مجاز بیشتر است." }
                zip.closeEntry()
            }
            require(seen == expectedEntries) { "یکی از فایل‌های صوتی پشتیبان موجود نیست." }
        } }
    }

    private fun InputStream.readBounded(maxBytes: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            total += count
            require(total <= maxBytes) { "یکی از بخش‌های فایل پشتیبان بزرگ‌تر از حد مجاز است." }
            out.write(buffer, 0, count)
        }
        return out.toByteArray()
    }

    private class NonClosingInputStream(input: InputStream) : FilterInputStream(input) {
        override fun close() = Unit
    }
}
