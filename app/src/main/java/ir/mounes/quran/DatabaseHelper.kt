package ir.mounes.quran

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.FileOutputStream

 
object DatabaseHelper {
    const val CONTENT_DB = "quran_master.db"
    const val QURAN20_DB = CONTENT_DB
    const val ALMIZAN_DB = CONTENT_DB
    const val WORDS_DB = CONTENT_DB

    private val lock = Any()

    fun getDatabase(context: Context, name: String = CONTENT_DB): SQLiteDatabase {
        require(name == CONTENT_DB) { "Only the unified Quran database is supported" }
        val dbFile = context.getDatabasePath(CONTENT_DB)
        if (!dbFile.exists()) synchronized(lock) {
            if (!dbFile.exists()) copyFromAssets(context, CONTENT_DB, dbFile)
        }
        removeLegacyFizelal(context, dbFile)
        return SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
    }

    private fun removeLegacyFizelal(context: Context, dbFile: File) {
        val prefs = context.getSharedPreferences("content_db_migrations", Context.MODE_PRIVATE)
        if (prefs.getBoolean("fizelal_removed_v1", false)) return
        synchronized(lock) {
            if (prefs.getBoolean("fizelal_removed_v1", false)) return
            SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
                db.beginTransaction()
                try {
                    db.execSQL("DELETE FROM TafsirVerse WHERE TafsirId IN (SELECT Id FROM TafsirContent WHERE SourceId = 4)")
                    db.execSQL("DELETE FROM TafsirContent WHERE SourceId = 4")
                    db.execSQL("DELETE FROM TafsirSource WHERE Id = 4")
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
            prefs.edit().putBoolean("fizelal_removed_v1", true).apply()
        }
    }

    private fun copyFromAssets(context: Context, name: String, destination: File) {
        destination.parentFile?.mkdirs()
        val tmp = File(destination.absolutePath + ".tmp")
        context.assets.open(name).use { input ->
            FileOutputStream(tmp).use { output -> input.copyTo(output) }
        }
        if (!tmp.renameTo(destination)) {
            tmp.delete()
            throw IllegalStateException("copy of $name failed")
        }
        
        
        listOf("quran_content.db", "quran20.db", "Quran-tarjome-almizan.db", "quran_words7.db")
            .filter { it != CONTENT_DB }
            .forEach { context.deleteDatabase(it) }
    }
}
