package ir.mounes.quran

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper








class UserDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE Categories (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "name TEXT NOT NULL UNIQUE, " +
                    "createdAt INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE SavedVerses (" +
                    "verseId INTEGER PRIMARY KEY, " +
                    "categoryId INTEGER NOT NULL DEFAULT $DEFAULT_CATEGORY_ID, " +
                    "note TEXT NOT NULL DEFAULT '', " +
                    "createdAt INTEGER NOT NULL, " +
                    "updatedAt INTEGER NOT NULL, " +
                    "FOREIGN KEY (categoryId) REFERENCES Categories(id) " +
                    "ON DELETE RESTRICT ON UPDATE CASCADE)"
        )
        db.execSQL(
            "CREATE TABLE RecentVerses (" +
                    "verseId INTEGER PRIMARY KEY, " +
                    "position INTEGER NOT NULL, " +
                    "addedAt INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE UserSettings (" +
                    "key TEXT PRIMARY KEY, " +
                    "value TEXT NOT NULL)"
        )
        db.execSQL("CREATE INDEX idx_saved_category ON SavedVerses(categoryId)")
        db.execSQL(
            "INSERT INTO Categories (id, name, createdAt) " +
                    "VALUES ($DEFAULT_CATEGORY_ID, '$DEFAULT_CATEGORY_NAME', ${System.currentTimeMillis()})"
        )
        createV2Tables(db)
        addReadingTargetColumns(db)
        createV4Tables(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createV2Tables(db)
        if (oldVersion < 3) addReadingTargetColumns(db)
        if (oldVersion < 4) createV4Tables(db)
    }

    private fun createV2Tables(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS DailyVerses (" +
                    "dateKey TEXT PRIMARY KEY, " +
                    "verseId INTEGER NOT NULL, " +
                    "createdAt INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS ReadingPosition (" +
                    "id INTEGER PRIMARY KEY CHECK (id = 1), " +
                    "surahId INTEGER NOT NULL, " +
                    "verseNumber INTEGER NOT NULL, " +
                    "pageNumber INTEGER NOT NULL, " +
                    "updatedAt INTEGER NOT NULL)"
        )
    }

    private fun addReadingTargetColumns(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE ReadingPosition ADD COLUMN targetKind TEXT NOT NULL DEFAULT 'surah'")
        db.execSQL("ALTER TABLE ReadingPosition ADD COLUMN targetNumber INTEGER NOT NULL DEFAULT 0")
    }

    private fun createV4Tables(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS VerseReadDays (dayKey TEXT NOT NULL, verseId INTEGER NOT NULL, PRIMARY KEY(dayKey, verseId))")
        db.execSQL("CREATE TABLE IF NOT EXISTS TafsirReadDays (dayKey TEXT NOT NULL, verseId INTEGER NOT NULL, sourceKey TEXT NOT NULL, PRIMARY KEY(dayKey, verseId, sourceKey))")
        db.execSQL("CREATE TABLE IF NOT EXISTS UsageTotals (id INTEGER PRIMARY KEY CHECK(id = 1), activeMillis INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("INSERT OR IGNORE INTO UsageTotals(id, activeMillis) VALUES (1, 0)")
    }

    companion object {
        const val DB_NAME = "mounes_user.db"
        const val DB_VERSION = 4
        const val DEFAULT_CATEGORY_ID = 1L
        const val DEFAULT_CATEGORY_NAME = "پیش‌فرض"
        const val DEFAULT_MAX_RECENT = 14
    }
}
