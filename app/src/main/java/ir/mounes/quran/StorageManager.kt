package ir.mounes.quran

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import org.json.JSONArray
import org.json.JSONObject







class StorageManager(
    context: Context,
    private val quranRepository: QuranRepository
) {

    private val dbHelper = UserDatabaseHelper(context.applicationContext)
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    

    fun getCategories(): List<Category> {
        val list = mutableListOf<Category>()
        dbHelper.readableDatabase.rawQuery(
            "SELECT id, name, createdAt FROM Categories " +
                    "ORDER BY CASE WHEN id = ? THEN 0 ELSE 1 END, createdAt, id",
            arrayOf(UserDatabaseHelper.DEFAULT_CATEGORY_ID.toString())
        ).use { c ->
            while (c.moveToNext()) list.add(Category(c.getLong(0), c.getString(1), c.getLong(2)))
        }
        return list
    }

    fun getCategory(id: Long): Category? {
        dbHelper.readableDatabase.rawQuery(
            "SELECT id, name, createdAt FROM Categories WHERE id = ?",
            arrayOf(id.toString())
        ).use { c ->
            if (c.moveToFirst()) return Category(c.getLong(0), c.getString(1), c.getLong(2))
        }
        return null
    }

    fun findCategoryByName(name: String): Category? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        dbHelper.readableDatabase.rawQuery(
            "SELECT id, name, createdAt FROM Categories WHERE name = ?",
            arrayOf(trimmed)
        ).use { c ->
            if (c.moveToFirst()) return Category(c.getLong(0), c.getString(1), c.getLong(2))
        }
        return null
    }

     
    fun addCategory(rawName: String): Category? {
        val name = rawName.trim()
        if (name.isEmpty()) return null
        findCategoryByName(name)?.let { return it }
        val now = System.currentTimeMillis()
        val id = dbHelper.writableDatabase.insert("Categories", null, ContentValues().apply {
            put("name", name)
            put("createdAt", now)
        })
        if (id == -1L) return findCategoryByName(name)
        return Category(id, name, now)
    }

     
    fun renameCategory(id: Long, rawName: String): Boolean {
        val name = rawName.trim()
        if (name.isEmpty()) return false
        val existing = findCategoryByName(name)
        if (existing != null && existing.id != id) return false
        val rows = dbHelper.writableDatabase.update(
            "Categories",
            ContentValues().apply { put("name", name) },
            "id = ?",
            arrayOf(id.toString())
        )
        return rows > 0
    }

    



    fun deleteCategory(id: Long): Boolean {
        if (id == UserDatabaseHelper.DEFAULT_CATEGORY_ID) return false
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        return try {
            val now = System.currentTimeMillis()
            db.execSQL(
                "UPDATE SavedVerses SET categoryId = ?, updatedAt = ? WHERE categoryId = ?",
                arrayOf(UserDatabaseHelper.DEFAULT_CATEGORY_ID, now, id)
            )
            val deleted = db.delete("Categories", "id = ?", arrayOf(id.toString()))
            db.setTransactionSuccessful()
            deleted > 0
        } finally {
            db.endTransaction()
        }
    }

    

    fun isSaved(verseId: Int): Boolean = savedRowExists(dbHelper.readableDatabase, verseId)

    fun getSavedMeta(verseId: Int): SavedVerseMeta? {
        dbHelper.readableDatabase.rawQuery(
            "SELECT verseId, categoryId, note, createdAt, updatedAt FROM SavedVerses WHERE verseId = ?",
            arrayOf(verseId.toString())
        ).use { c ->
            if (c.moveToFirst()) return readMeta(c)
        }
        return null
    }

     
    fun getSavedVerses(categoryId: Long?): List<SavedVerseMeta> {
        val list = mutableListOf<SavedVerseMeta>()
        val base = "SELECT verseId, categoryId, note, createdAt, updatedAt FROM SavedVerses"
        val sql: String
        val args: Array<String>?
        if (categoryId == null) {
            sql = "$base ORDER BY createdAt DESC, rowid ASC"
            args = null
        } else {
            sql = "$base WHERE categoryId = ? ORDER BY createdAt DESC, rowid ASC"
            args = arrayOf(categoryId.toString())
        }
        dbHelper.readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) list.add(readMeta(c))
        }
        return list
    }

     
    fun saveOrUpdateVerse(verseId: Int, categoryId: Long, note: String) {
        val db = dbHelper.writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            var createdAt = -1L
            db.rawQuery(
                "SELECT createdAt FROM SavedVerses WHERE verseId = ?",
                arrayOf(verseId.toString())
            ).use { c -> if (c.moveToFirst()) createdAt = c.getLong(0) }
            if (createdAt >= 0) {
                db.execSQL(
                    "UPDATE SavedVerses SET categoryId = ?, note = ?, updatedAt = ? WHERE verseId = ?",
                    arrayOf<Any>(categoryId, note, now, verseId)
                )
            } else {
                db.execSQL(
                    "INSERT INTO SavedVerses (verseId, categoryId, note, createdAt, updatedAt) VALUES (?, ?, ?, ?, ?)",
                    arrayOf<Any>(verseId, categoryId, note, now, now)
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun removeSavedVerse(verseId: Int) {
        dbHelper.writableDatabase.delete("SavedVerses", "verseId = ?", arrayOf(verseId.toString()))
    }

    fun countSavedVerses(categoryId: Long? = null): Int {
        val sql = if (categoryId == null) "SELECT COUNT(*) FROM SavedVerses" else "SELECT COUNT(*) FROM SavedVerses WHERE categoryId = ?"
        val args = categoryId?.let { arrayOf(it.toString()) }
        dbHelper.readableDatabase.rawQuery(sql, args).use { c -> return if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    fun clearSavedVerses(categoryId: Long? = null): Int {
        val db = dbHelper.writableDatabase
        return if (categoryId == null) db.delete("SavedVerses", null, null)
        else db.delete("SavedVerses", "categoryId = ?", arrayOf(categoryId.toString()))
    }

    

    



    fun addRecentVerse(verseId: Int) {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            val ids = mutableListOf<Int>()
            db.rawQuery("SELECT verseId FROM RecentVerses ORDER BY position ASC", null).use { c ->
                while (c.moveToNext()) ids.add(c.getInt(0))
            }
            ids.remove(verseId)
            ids.add(0, verseId)
            val limit = getRecentLimit()
            while (ids.size > limit) ids.removeAt(ids.size - 1)
            db.delete("RecentVerses", null, null)
            val now = System.currentTimeMillis()
            ids.forEachIndexed { position, id ->
                db.execSQL(
                    "INSERT INTO RecentVerses (verseId, position, addedAt) VALUES (?, ?, ?)",
                    arrayOf<Any>(id, position, now)
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

     
    fun getRecentVerseIds(): List<Int> {
        val list = mutableListOf<Int>()
        dbHelper.readableDatabase.rawQuery(
            "SELECT verseId FROM RecentVerses ORDER BY position ASC", null
        ).use { c ->
            while (c.moveToNext()) list.add(c.getInt(0))
        }
        return list
    }

    fun clearRecentVerses(): Int = dbHelper.writableDatabase.delete("RecentVerses", null, null)

     
    fun trimRecentToLimit(limit: Int) {
        val safeLimit = limit.coerceIn(3, 100)
        val db = dbHelper.writableDatabase
        val ids = mutableListOf<Int>()
        db.rawQuery("SELECT verseId FROM RecentVerses ORDER BY position ASC", null).use { c ->
            while (c.moveToNext()) ids.add(c.getInt(0))
        }
        if (ids.size <= safeLimit) return
        val kept = ids.take(safeLimit)
        db.beginTransaction()
        try {
            db.delete("RecentVerses", null, null)
            val now = System.currentTimeMillis()
            kept.forEachIndexed { position, id ->
                db.execSQL(
                    "INSERT INTO RecentVerses (verseId, position, addedAt) VALUES (?, ?, ?)",
                    arrayOf<Any>(id, position, now)
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    

     
    fun getFontLevel(): Int =
        getSetting(KEY_FONT_LEVEL)?.toIntOrNull()
            ?: prefs.all[KEY_FONT_LEVEL]?.toString()?.toIntOrNull()
            ?: 0

    fun setFontLevel(level: Int) {
        putSetting(dbHelper.writableDatabase, KEY_FONT_LEVEL, level.toString())
    }

     
    fun loadSettings(): AppSettings {
        val d = AppSettings()
        val legacyLevel = getFontLevel()
        val legacyArabic = (24 + 2 * legacyLevel).toFloat()
        val legacyFa = (16 + legacyLevel).toFloat()
        val legacyTafsir = (15 + legacyLevel).toFloat()
        return AppSettings(
            arabicSp = getSetting(KEY_ARABIC_SP)?.toFloatOrNull() ?: legacyArabic.coerceIn(18f, 44f),
            faSp = getSetting(KEY_FA_SP)?.toFloatOrNull() ?: legacyFa.coerceIn(12f, 28f),
            enSp = getSetting(KEY_EN_SP)?.toFloatOrNull() ?: d.enSp,
            tafsirSp = getSetting(KEY_TAFSIR_SP)?.toFloatOrNull() ?: legacyTafsir.coerceIn(12f, 28f),
            uiSp = getSetting(KEY_UI_SP)?.toFloatOrNull() ?: d.uiSp,
            quranFont = getSetting(KEY_QURAN_FONT) ?: d.quranFont,
            translationFont = getSetting(KEY_TRANSLATION_FONT) ?: d.translationFont,
            uiFont = getSetting(KEY_UI_FONT) ?: d.uiFont,
            themeMode = getSetting(KEY_THEME) ?: d.themeMode,
            translationKey = getSetting(KEY_TRANSLATION) ?: d.translationKey,
            defaultTafsir = getSetting(KEY_DEFAULT_TAFSIR)?.takeIf { it in listOf(AppSettings.TAFSIR_NEMOONEH, AppSettings.TAFSIR_MAJMA, AppSettings.TAFSIR_ALMIZAN) } ?: d.defaultTafsir,
            recentLimit = getRecentLimit(),
            recentShowArabic = getSetting(KEY_RECENT_SHOW_ARABIC)?.let { it != "0" } ?: d.recentShowArabic,
            verseDisplayMode = getSetting(KEY_VERSE_DISPLAY_MODE)
                ?.takeIf { it in setOf(AppSettings.DISPLAY_AYAH, AppSettings.DISPLAY_TRANSLATION, AppSettings.DISPLAY_BOTH) }
                ?: d.verseDisplayMode,
            dailyVerseEnabled = getSetting(KEY_DAILY_ENABLED)?.let { it != "0" } ?: d.dailyVerseEnabled,
            notificationsEnabled = getSetting(KEY_NOTIF_ENABLED) == "1",
            notificationTimes = parseTimes(getSetting(KEY_NOTIF_TIMES))
        )
    }

    fun saveSetting(key: String, value: String) {
        putSetting(dbHelper.writableDatabase, key, value)
    }

    fun getRecentLimit(): Int =
        (getSetting(KEY_RECENT_LIMIT)?.toIntOrNull() ?: UserDatabaseHelper.DEFAULT_MAX_RECENT)
            .coerceIn(3, 100)

    private fun parseTimes(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return listOf("08:00")
        return try {
            val arr = JSONArray(raw)
            val out = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val t = arr.optString(i, "")
                if (TIME_PATTERN.matches(t)) out.add(t)
            }
            out.distinct().sorted()
        } catch (e: Exception) {
            listOf("08:00")
        }
    }

    fun saveNotificationTimes(times: List<String>) {
        val clean = times.filter { TIME_PATTERN.matches(it) }.distinct().sorted()
        putSetting(dbHelper.writableDatabase, KEY_NOTIF_TIMES, JSONArray(clean).toString())
    }

    

    fun getDailyVerse(dateKey: String): DailyVerse? {
        dbHelper.readableDatabase.rawQuery(
            "SELECT dateKey, verseId, createdAt FROM DailyVerses WHERE dateKey = ?",
            arrayOf(dateKey)
        ).use { c ->
            if (c.moveToFirst()) return DailyVerse(c.getString(0), c.getInt(1), c.getLong(2))
        }
        return null
    }

    fun saveDailyVerse(dateKey: String, verseId: Int) {
        dbHelper.writableDatabase.insertWithOnConflict(
            "DailyVerses", null,
            ContentValues().apply {
                put("dateKey", dateKey)
                put("verseId", verseId)
                put("createdAt", System.currentTimeMillis())
            },
            SQLiteDatabase.CONFLICT_IGNORE
        )
    }

     
    fun getDailyHiddenDate(): String? = getSetting(KEY_DAILY_HIDDEN_DATE)

    fun saveDailyHiddenDate(dateKey: String?) {
        val db = dbHelper.writableDatabase
        if (dateKey == null) {
            db.delete("UserSettings", "key = ?", arrayOf(KEY_DAILY_HIDDEN_DATE))
        } else {
            putSetting(db, KEY_DAILY_HIDDEN_DATE, dateKey)
        }
    }

    

    fun getReadingPosition(): ReadingPosition? {
        dbHelper.readableDatabase.rawQuery(
            "SELECT surahId, verseNumber, pageNumber, updatedAt, targetKind, targetNumber " +
                    "FROM ReadingPosition WHERE id = 1",
            null
        ).use { c ->
            if (c.moveToFirst()) {
                val surahId = c.getInt(0)
                val kind = c.getString(4) ?: ReadingPosition.TARGET_KIND_SURAH
                val number = c.getInt(5).let { n ->
                    if (n > 0) n else if (kind == ReadingPosition.TARGET_KIND_SURAH) surahId else 0
                }
                return ReadingPosition(surahId, c.getInt(1), c.getInt(2), c.getLong(3), kind, number)
            }
        }
        return null
    }

    fun saveReadingPosition(
        surahId: Int,
        verseNumber: Int,
        pageNumber: Int,
        targetKind: String = ReadingPosition.TARGET_KIND_SURAH,
        targetNumber: Int = surahId
    ) {
        dbHelper.writableDatabase.insertWithOnConflict(
            "ReadingPosition", null,
            ContentValues().apply {
                put("id", 1)
                put("surahId", surahId)
                put("verseNumber", verseNumber)
                put("pageNumber", pageNumber)
                put("targetKind", targetKind)
                put("targetNumber", targetNumber)
                put("updatedAt", System.currentTimeMillis())
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

     
    fun recordVerseRead(verseId: Int, dayKey: String): Boolean =
        dbHelper.writableDatabase.insertWithOnConflict(
            "VerseReadDays", null,
            ContentValues().apply { put("dayKey", dayKey); put("verseId", verseId) },
            SQLiteDatabase.CONFLICT_IGNORE
        ) != -1L

     
    fun recordTafsirRead(verseId: Int, sourceKey: String, dayKey: String): Boolean =
        dbHelper.writableDatabase.insertWithOnConflict(
            "TafsirReadDays", null,
            ContentValues().apply {
                put("dayKey", dayKey); put("verseId", verseId); put("sourceKey", sourceKey)
            },
            SQLiteDatabase.CONFLICT_IGNORE
        ) != -1L

    fun addActiveMillis(millis: Long) {
        if (millis <= 0L) return
        dbHelper.writableDatabase.execSQL(
            "UPDATE UsageTotals SET activeMillis = activeMillis + ? WHERE id = 1",
            arrayOf(millis.coerceAtMost(12L * 60 * 60 * 1000))
        )
    }

    fun readingSummary(): ReadingSummary {
        val db = dbHelper.readableDatabase
        fun count(sql: String): Int = db.rawQuery(sql, null).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        val active = db.rawQuery("SELECT activeMillis FROM UsageTotals WHERE id = 1", null).use {
            if (it.moveToFirst()) it.getLong(0) else 0L
        }
        return ReadingSummary(
            uniqueVerses = count("SELECT COUNT(DISTINCT verseId) FROM VerseReadDays"),
            totalVerseDays = count("SELECT COUNT(*) FROM VerseReadDays"),
            uniqueTafsirPassages = count("SELECT COUNT(DISTINCT verseId || ':' || sourceKey) FROM TafsirReadDays"),
            activeMillis = active
        )
    }

     
    fun exportPortableData(): JSONObject {
        val root = JSONObject().put("format", "mounes-portable").put("formatVersion", 1)
            .put("exportedAt", System.currentTimeMillis())
        val db = dbHelper.readableDatabase
        val categoryNames = mutableMapOf<Long, String>()
        val categories = JSONArray()
        db.rawQuery("SELECT id, name, createdAt FROM Categories ORDER BY id", null).use { c ->
            while (c.moveToNext()) {
                categoryNames[c.getLong(0)] = c.getString(1)
                if (c.getLong(0) != UserDatabaseHelper.DEFAULT_CATEGORY_ID) {
                    categories.put(JSONObject().put("name", c.getString(1)).put("createdAt", c.getLong(2)))
                }
            }
        }
        root.put("categories", categories)
        val savedRows = mutableListOf<Triple<Int, Long, Pair<String, Long>>>()
        db.rawQuery("SELECT verseId, categoryId, note, createdAt FROM SavedVerses ORDER BY createdAt", null).use { c ->
            while (c.moveToNext()) savedRows.add(Triple(c.getInt(0), c.getLong(1), c.getString(2) to c.getLong(3)))
        }
        val verseData = quranRepository.getVersesByIds(savedRows.map { it.first }).mapValues { it.value }
        val saved = JSONArray()
        savedRows.forEach { (id, categoryId, noteAndDate) ->
            val v = verseData[id] ?: return@forEach
            saved.put(JSONObject().put("surahId", v.surahId).put("ayah", v.verseNumber)
                .put("category", categoryNames[categoryId] ?: UserDatabaseHelper.DEFAULT_CATEGORY_NAME)
                .put("note", noteAndDate.first).put("createdAt", noteAndDate.second))
        }
        root.put("savedVerses", saved)
        val recentIds = getRecentVerseIds()
        val recentData = quranRepository.getVersesByIds(recentIds)
        val recent = JSONArray()
        recentIds.forEach { id -> recentData[id]?.let { recent.put(JSONObject().put("surahId", it.surahId).put("ayah", it.verseNumber)) } }
        root.put("recentVerses", recent)
        val verseReadRows = mutableListOf<Pair<String, Int>>()
        db.rawQuery("SELECT dayKey, verseId FROM VerseReadDays ORDER BY dayKey, verseId", null).use { c ->
            while (c.moveToNext()) verseReadRows.add(c.getString(0) to c.getInt(1))
        }
        val readVerseData = quranRepository.getVersesByIds(verseReadRows.map { it.second })
        root.put("verseReadDays", JSONArray().also { rows ->
            verseReadRows.forEach { (dayKey, id) ->
                readVerseData[id]?.let { v -> rows.put(JSONObject().put("dayKey", dayKey).put("surahId", v.surahId).put("ayah", v.verseNumber)) }
            }
        })
        val tafsirReadRows = mutableListOf<Triple<String, Int, String>>()
        db.rawQuery("SELECT dayKey, verseId, sourceKey FROM TafsirReadDays ORDER BY dayKey, verseId, sourceKey", null).use { c ->
            while (c.moveToNext()) tafsirReadRows.add(Triple(c.getString(0), c.getInt(1), c.getString(2)))
        }
        val readTafsirVerseData = quranRepository.getVersesByIds(tafsirReadRows.map { it.second })
        root.put("tafsirReadDays", JSONArray().also { rows ->
            tafsirReadRows.forEach { (dayKey, id, sourceKey) ->
                readTafsirVerseData[id]?.let { v -> rows.put(JSONObject().put("dayKey", dayKey).put("surahId", v.surahId).put("ayah", v.verseNumber).put("sourceKey", sourceKey)) }
            }
        })
        val activeMillis = db.rawQuery("SELECT activeMillis FROM UsageTotals WHERE id = 1", null).use { c ->
            if (c.moveToFirst()) c.getLong(0) else 0L
        }
        root.put("activeMillis", activeMillis)
        val settings = JSONObject()
        val portableKeys = listOf(
            KEY_ARABIC_SP, KEY_FA_SP, KEY_EN_SP, KEY_TAFSIR_SP, KEY_UI_SP, KEY_QURAN_FONT,
            KEY_TRANSLATION_FONT, KEY_UI_FONT, KEY_THEME, KEY_TRANSLATION, KEY_DEFAULT_TAFSIR,
            KEY_RECENT_LIMIT, KEY_RECENT_SHOW_ARABIC, KEY_VERSE_DISPLAY_MODE, KEY_DAILY_ENABLED,
            KEY_NOTIF_ENABLED, KEY_NOTIF_TIMES
        )
        portableKeys.forEach { key -> getSetting(key)?.let { settings.put(key, it) } }
        root.put("settings", settings)
        getReadingPosition()?.let { p ->
            root.put("readingPosition", JSONObject().put("surahId", p.surahId).put("ayah", p.verseNumber)
                .put("page", p.pageNumber).put("targetKind", p.targetKind).put("targetNumber", p.targetNumber))
        }
        return root
    }

     
    fun importPortableData(root: JSONObject): Int {
        require(root.optString("format") == "mounes-portable") { "فایل پشتیبان مونس نیست." }
        require(root.optInt("formatVersion", 0) in 1..1) { "نسخهٔ فایل پشتیبان پشتیبانی نمی‌شود." }
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            var imported = 0
            val categoryMap = mutableMapOf(UserDatabaseHelper.DEFAULT_CATEGORY_NAME to UserDatabaseHelper.DEFAULT_CATEGORY_ID)
            val categoryArray = root.optJSONArray("categories") ?: JSONArray()
            require(categoryArray.length() <= MAX_PORTABLE_ROWS) { "تعداد دسته‌های فایل پشتیبان بیش از حد مجاز است." }
            for (i in 0 until categoryArray.length()) {
                val name = categoryArray.optJSONObject(i)?.optString("name")?.trim().orEmpty().take(60)
                if (name.isNotBlank()) addCategory(name)?.let { categoryMap[name] = it.id }
            }
            val saved = root.optJSONArray("savedVerses") ?: JSONArray()
            require(saved.length() <= MAX_PORTABLE_ROWS) { "تعداد آیات فایل پشتیبان بیش از حد مجاز است." }
            for (i in 0 until saved.length()) {
                val row = saved.optJSONObject(i) ?: continue
                val id = quranRepository.findVerseIdBySurahAndNumber(row.optInt("surahId"), row.optInt("ayah")) ?: continue
                val categoryName = row.optString("category", UserDatabaseHelper.DEFAULT_CATEGORY_NAME).trim()
                val categoryId = categoryMap[categoryName] ?: addCategory(categoryName)?.id ?: UserDatabaseHelper.DEFAULT_CATEGORY_ID
                saveOrUpdateVerse(id, categoryId, row.optString("note").take(4000))
                imported++
            }
            val settings = root.optJSONObject("settings") ?: JSONObject()
            val portableKeys = setOf(KEY_ARABIC_SP, KEY_FA_SP, KEY_EN_SP, KEY_TAFSIR_SP, KEY_UI_SP,
                KEY_QURAN_FONT, KEY_TRANSLATION_FONT, KEY_UI_FONT, KEY_THEME, KEY_TRANSLATION,
                KEY_DEFAULT_TAFSIR, KEY_RECENT_LIMIT, KEY_RECENT_SHOW_ARABIC, KEY_VERSE_DISPLAY_MODE,
                KEY_DAILY_ENABLED, KEY_NOTIF_ENABLED, KEY_NOTIF_TIMES)
            portableKeys.forEach { key -> if (settings.has(key)) saveSetting(key, settings.optString(key)) }
            val recent = root.optJSONArray("recentVerses") ?: JSONArray()
            require(recent.length() <= MAX_PORTABLE_ROWS) { "فهرست آیات اخیر فایل پشتیبان بیش از حد مجاز است." }
            val ids = mutableListOf<Int>()
            for (i in 0 until minOf(recent.length(), 100)) {
                val row = recent.optJSONObject(i) ?: continue
                quranRepository.findVerseIdBySurahAndNumber(row.optInt("surahId"), row.optInt("ayah"))?.let { if (it !in ids) ids.add(it) }
            }
            ids.asReversed().forEach(::addRecentVerse)
            root.optJSONObject("readingPosition")?.let { p ->
                val id = quranRepository.findVerseIdBySurahAndNumber(p.optInt("surahId"), p.optInt("ayah"))
                val v = id?.let { quranRepository.getVersesByIds(listOf(it))[it] }
                if (v != null) saveReadingPosition(v.surahId, v.verseNumber, p.optInt("page", 1),
                    p.optString("targetKind", ReadingPosition.TARGET_KIND_SURAH), p.optInt("targetNumber", v.surahId))
            }
            val verseReadDays = root.optJSONArray("verseReadDays") ?: JSONArray()
            val tafsirReadDays = root.optJSONArray("tafsirReadDays") ?: JSONArray()
            require(verseReadDays.length() <= MAX_PORTABLE_ROWS && tafsirReadDays.length() <= MAX_PORTABLE_ROWS) {
                "تعداد رکوردهای تاریخچهٔ مطالعه در فایل پشتیبان بیش از حد مجاز است."
            }
            for (i in 0 until verseReadDays.length()) {
                val row = verseReadDays.optJSONObject(i) ?: continue
                val dayKey = row.optString("dayKey")
                if (!PORTABLE_DAY_PATTERN.matches(dayKey)) continue
                val id = quranRepository.findVerseIdBySurahAndNumber(row.optInt("surahId"), row.optInt("ayah")) ?: continue
                if (db.insertWithOnConflict("VerseReadDays", null, ContentValues().apply {
                        put("dayKey", dayKey); put("verseId", id)
                    }, SQLiteDatabase.CONFLICT_IGNORE) != -1L) imported++
            }
            for (i in 0 until tafsirReadDays.length()) {
                val row = tafsirReadDays.optJSONObject(i) ?: continue
                val dayKey = row.optString("dayKey")
                val sourceKey = row.optString("sourceKey")
                if (!PORTABLE_DAY_PATTERN.matches(dayKey) || sourceKey !in PORTABLE_TAFSIR_KEYS) continue
                val id = quranRepository.findVerseIdBySurahAndNumber(row.optInt("surahId"), row.optInt("ayah")) ?: continue
                if (db.insertWithOnConflict("TafsirReadDays", null, ContentValues().apply {
                        put("dayKey", dayKey); put("verseId", id); put("sourceKey", sourceKey)
                    }, SQLiteDatabase.CONFLICT_IGNORE) != -1L) imported++
            }
            if (root.has("activeMillis")) {
                val activeMillis = root.optLong("activeMillis", -1L)
                require(activeMillis >= 0L) { "مقدار زمان فعال در فایل پشتیبان نامعتبر است." }
                db.execSQL("UPDATE UsageTotals SET activeMillis = MAX(activeMillis, ?) WHERE id = 1", arrayOf(activeMillis))
            }
            db.setTransactionSuccessful()
            return imported
        } finally {
            db.endTransaction()
        }
    }

    fun portableVerseReference(verseId: Int): JSONObject? =
        quranRepository.getVersesByIds(listOf(verseId))[verseId]?.let {
            JSONObject().put("surahId", it.surahId).put("ayah", it.verseNumber)
        }

    fun resolvePortableVerse(surahId: Int, ayah: Int): Int? =
        quranRepository.findVerseIdBySurahAndNumber(surahId, ayah)

    private fun getSetting(key: String): String? {
        dbHelper.readableDatabase.rawQuery(
            "SELECT value FROM UserSettings WHERE key = ?", arrayOf(key)
        ).use { c ->
            if (c.moveToFirst()) return c.getString(0)
        }
        return null
    }

    private fun putSetting(db: SQLiteDatabase, key: String, value: String) {
        db.insertWithOnConflict("UserSettings", null, ContentValues().apply {
            put("key", key)
            put("value", value)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    

    




    fun migrateLegacyDataIfNeeded(): MigrationReport {
        if (getSetting(KEY_MIGRATION_DONE) == "1") return MigrationReport.NOT_NEEDED
        val hasLegacyData = prefs.contains(KEY_SAVED) || prefs.contains(KEY_RECENT)
        val problems = mutableListOf<String>()
        var savedImported = 0
        var recentImported = 0
        val db = dbHelper.writableDatabase
        try {
            db.beginTransaction()
            try {
                val now = System.currentTimeMillis()
                ensureDefaultCategory(db, now)

                val savedItems = parseLegacyArray(prefs.getString(KEY_SAVED, null), KEY_SAVED, problems)
                val seen = HashSet<Int>()
                for ((index, obj) in savedItems.withIndex()) {
                    val verseId = resolveLegacyVerseId(obj, KEY_SAVED, index, problems) ?: continue
                    if (!seen.add(verseId)) continue
                    if (savedRowExists(db, verseId)) continue
                    val categoryId = resolveLegacyCategory(db, obj, now)
                    val note = obj.optString("note", "")
                    db.execSQL(
                        "INSERT INTO SavedVerses (verseId, categoryId, note, createdAt, updatedAt) VALUES (?, ?, ?, ?, ?)",
                        arrayOf(verseId, categoryId, note, now, now)
                    )
                    savedImported++
                }

                
                val legacyRecentRaw = prefs.getString(KEY_RECENT, null)
                if (legacyRecentRaw != null) {
                    val recentItems = parseLegacyArray(legacyRecentRaw, KEY_RECENT, problems)
                    val recentIds = mutableListOf<Int>()
                    for ((index, obj) in recentItems.withIndex()) {
                        val verseId = resolveLegacyVerseId(obj, KEY_RECENT, index, problems) ?: continue
                        if (recentIds.contains(verseId)) continue
                        recentIds.add(verseId)
                        if (recentIds.size >= UserDatabaseHelper.DEFAULT_MAX_RECENT) break
                    }
                    db.delete("RecentVerses", null, null)
                    recentIds.forEachIndexed { position, id ->
                        db.execSQL(
                            "INSERT INTO RecentVerses (verseId, position, addedAt) VALUES (?, ?, ?)",
                            arrayOf<Any>(id, position, now)
                        )
                    }
                    recentImported = recentIds.size
                }

                putSetting(db, KEY_MIGRATION_DONE, "1")
                if (problems.isNotEmpty()) {
                    putSetting(db, KEY_MIGRATION_REPORT, JSONArray(problems).toString())
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        } catch (e: Exception) {
            problems.add(
                "مهاجرت کامل نشد (${e.javaClass.simpleName})؛ در اجرای بعدی دوباره تلاش می‌شود. داده‌های قبلی پاک نشده‌اند."
            )
            return MigrationReport(hasLegacyData, 0, 0, problems)
        }
        return MigrationReport(hasLegacyData, savedImported, recentImported, problems)
    }

    private fun ensureDefaultCategory(db: SQLiteDatabase, now: Long) {
        db.execSQL(
            "INSERT OR IGNORE INTO Categories (id, name, createdAt) VALUES (?, ?, ?)",
            arrayOf<Any>(UserDatabaseHelper.DEFAULT_CATEGORY_ID, UserDatabaseHelper.DEFAULT_CATEGORY_NAME, now)
        )
    }

    private fun parseLegacyArray(raw: String?, keyName: String, problems: MutableList<String>): List<JSONObject> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = mutableListOf<JSONObject>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i)
                if (obj == null) {
                    problems.add("$keyName: رکورد ${i + 1} قابل خواندن نبود و نادیده گرفته شد.")
                    continue
                }
                out.add(obj)
            }
            out
        } catch (e: Exception) {
            problems.add(
                "$keyName: ساختار JSON خراب است؛ هیچ رکوردی از این کلید منتقل نشد. داده اصلی در SharedPreferences حفظ شده است."
            )
            emptyList()
        }
    }

    private fun resolveLegacyVerseId(
        obj: JSONObject,
        keyName: String,
        index: Int,
        problems: MutableList<String>
    ): Int? {
        val directId = obj.optInt("verseId", 0)
        if (directId > 0 && quranRepository.verseExists(directId)) return directId
        val surahName = obj.optString("surahName", "").trim()
        val verseNumber = obj.optInt("verseNumber", 0)
        if (surahName.isNotEmpty() && verseNumber > 0) {
            val resolved = quranRepository.findVerseIdBySurahNameAndNumber(surahName, verseNumber)
            if (resolved != null) return resolved
        }
        problems.add("$keyName: رکورد ${index + 1} شناسه آیه معتبر نداشت و منتقل نشد.")
        return null
    }

     
    private fun resolveLegacyCategory(db: SQLiteDatabase, obj: JSONObject, now: Long): Long {
        val name = obj.optString("categoryName", "").trim()
        if (name.isEmpty()) return UserDatabaseHelper.DEFAULT_CATEGORY_ID
        db.rawQuery("SELECT id FROM Categories WHERE name = ?", arrayOf(name)).use { c ->
            if (c.moveToFirst()) return c.getLong(0)
        }
        val id = db.insert("Categories", null, ContentValues().apply {
            put("name", name)
            put("createdAt", now)
        })
        return if (id == -1L) UserDatabaseHelper.DEFAULT_CATEGORY_ID else id
    }

    private fun savedRowExists(db: SQLiteDatabase, verseId: Int): Boolean {
        db.rawQuery("SELECT 1 FROM SavedVerses WHERE verseId = ?", arrayOf(verseId.toString())).use { c ->
            return c.moveToFirst()
        }
    }

    private fun readMeta(c: Cursor): SavedVerseMeta =
        SavedVerseMeta(c.getInt(0), c.getLong(1), c.getString(2), c.getLong(3), c.getLong(4))

    companion object {
        private const val PREFS_NAME = "quran_random_prefs"
        private const val KEY_SAVED = "saved_verses"
        private const val KEY_RECENT = "recent_verses"
        private const val KEY_MIGRATION_DONE = "legacy_migration_done"
        private const val KEY_MIGRATION_REPORT = "legacy_migration_report"
        private const val KEY_FONT_LEVEL = "font_level"

        const val KEY_ARABIC_SP = "arabic_sp"
        const val KEY_FA_SP = "fa_sp"
        const val KEY_EN_SP = "en_sp"
        const val KEY_TAFSIR_SP = "tafsir_sp"
        const val KEY_UI_SP = "ui_sp"
        const val KEY_QURAN_FONT = "quran_font"
        const val KEY_TRANSLATION_FONT = "translation_font"
        const val KEY_UI_FONT = "ui_font"
        const val KEY_THEME = "theme_mode"
        const val KEY_TRANSLATION = "translation_key"
        const val KEY_DEFAULT_TAFSIR = "default_tafsir"
        const val KEY_RECENT_LIMIT = "recent_limit"
        const val KEY_RECENT_SHOW_ARABIC = "recent_show_arabic"
        const val KEY_VERSE_DISPLAY_MODE = "verse_display_mode"
        const val KEY_DAILY_ENABLED = "daily_verse_enabled"
        const val KEY_DAILY_HIDDEN_DATE = "daily_verse_hidden_date"
        const val KEY_NOTIF_ENABLED = "notif_enabled"
        const val KEY_NOTIF_TIMES = "notif_times"
        const val KEY_SEARCH_INDEX_VERSION = "search_index_version"

        private const val MAX_PORTABLE_ROWS = 350_000
        private val PORTABLE_DAY_PATTERN = Regex("^(\\d{1,12}|\\d{4}-\\d{2}-\\d{2})$")
        private val PORTABLE_TAFSIR_KEYS = setOf(AppSettings.TAFSIR_NEMOONEH, AppSettings.TAFSIR_MAJMA, AppSettings.TAFSIR_ALMIZAN)
        private val TIME_PATTERN = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")
    }
}
