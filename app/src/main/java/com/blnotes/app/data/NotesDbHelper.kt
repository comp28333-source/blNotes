package com.blnotes.app.data
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class NotesDbHelper(ctx: Context) : SQLiteOpenHelper(ctx, "blnotes.db", null, 1) {
    init { setWriteAheadLoggingEnabled(true) }
    override fun onConfigure(db: SQLiteDatabase) { super.onConfigure(db); db.enableWriteAheadLogging(); db.execSQL("PRAGMA synchronous=NORMAL"); db.execSQL("PRAGMA temp_store=MEMORY"); db.execSQL("PRAGMA cache_size=-8000") }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS notes(
            id TEXT PRIMARY KEY, html TEXT NOT NULL, updated_at INTEGER NOT NULL,
            favorite INTEGER NOT NULL DEFAULT 0, pinned INTEGER NOT NULL DEFAULT 0,
            trashed_at INTEGER, bg TEXT NOT NULL DEFAULT 'theme', folder_id TEXT,
            base_font_size INTEGER NOT NULL DEFAULT 17, base_font_family TEXT NOT NULL DEFAULT 'inherit',
            pin_hash TEXT NOT NULL DEFAULT '', preview_title TEXT NOT NULL DEFAULT '',
            preview_body TEXT NOT NULL DEFAULT '', check_done INTEGER NOT NULL DEFAULT 0,
            check_total INTEGER NOT NULL DEFAULT 0, table_badges TEXT NOT NULL DEFAULT '',
            char_count INTEGER NOT NULL DEFAULT 0, search_text TEXT NOT NULL DEFAULT ''
        )""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS folders(
            id TEXT PRIMARY KEY, name TEXT NOT NULL, color TEXT NOT NULL DEFAULT '#4F8EF7',
            updated_at INTEGER NOT NULL DEFAULT 0, pin_hash TEXT NOT NULL DEFAULT ''
        )""")
        db.execSQL("CREATE TABLE IF NOT EXISTS deleted_notes(id TEXT PRIMARY KEY, deleted_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS deleted_folders(id TEXT PRIMARY KEY, deleted_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS kv_store(k TEXT PRIMARY KEY, v TEXT NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_notes_upd ON notes(updated_at DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_notes_fld ON notes(folder_id)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldV: Int, newV: Int) {}
}
