package com.blnotes.app.data
import android.content.*
import android.graphics.*
import android.net.Uri
import com.blnotes.app.html.HtmlCodec
import com.blnotes.app.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.io.File

class NotesRepository(private val ctx: Context) {
    private val dbHelper = NotesDbHelper(ctx)
    private fun db() = dbHelper.writableDatabase
    private fun rdb() = dbHelper.readableDatabase

    suspend fun getUiPrefs(): UiPrefs = withContext(Dispatchers.IO) {
        getKv("ui_prefs")?.let { runCatching { HtmlCodec.json.decodeFromString<UiPrefs>(it) }.getOrNull() } ?: UiPrefs()
    }
    suspend fun saveUiPrefs(p: UiPrefs) = withContext(Dispatchers.IO) { putKv("ui_prefs", HtmlCodec.json.encodeToString(p)) }
    suspend fun getSyncCfg(): SyncConfig = withContext(Dispatchers.IO) {
        val cfg = getKv("sync_cfg")?.let { runCatching { HtmlCodec.json.decodeFromString<SyncConfig>(it) }.getOrNull() } ?: SyncConfig()
        if (cfg.url.isBlank()) cfg.copy(url = "https://blik.lol/notes_sync.php") else cfg
    }
    suspend fun saveSyncCfg(c: SyncConfig) = withContext(Dispatchers.IO) { putKv("sync_cfg", HtmlCodec.json.encodeToString(c)) }
    private fun getKv(k: String): String? = rdb().rawQuery("SELECT v FROM kv_store WHERE k=?", arrayOf(k)).use {
        if (it.moveToFirst()) it.getString(0) else null
    }
    private fun putKv(k: String, v: String) {
        db().insertWithOnConflict("kv_store", null, ContentValues().apply { put("k", k); put("v", v) }, 5)
    }
    suspend fun loadFolders(): List<Folder> = withContext(Dispatchers.IO) {
        val counts = mutableMapOf<String, Int>()
        rdb().rawQuery("SELECT folder_id, COUNT(*) FROM notes WHERE trashed_at IS NULL AND folder_id IS NOT NULL GROUP BY folder_id", null).use { c ->
            while (c.moveToNext()) counts[c.getString(0)] = c.getInt(1)
        }
        val list = mutableListOf<Folder>()
        rdb().rawQuery("SELECT id,name,color,updated_at,pin_hash FROM folders ORDER BY name COLLATE NOCASE", null).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                list.add(Folder(id, c.getString(1), c.getString(2), c.getLong(3), c.getString(4), counts[id] ?: 0))
            }
        }
        list
    }
    suspend fun loadNoteMetas(): List<NoteMeta> = withContext(Dispatchers.IO) {
        val list = mutableListOf<NoteMeta>()
        val sql = """SELECT id,preview_title,preview_body,check_done,check_total,table_badges,updated_at,
            favorite,pinned,trashed_at,bg,folder_id,base_font_size,base_font_family,pin_hash,char_count
            FROM notes ORDER BY pinned DESC, updated_at DESC"""
        rdb().rawQuery(sql, null).use { c ->
            while (c.moveToNext()) {
                val bStr = c.getString(5)
                val badges = if (bStr.isBlank()) emptyList() else bStr.split("|")
                list.add(NoteMeta(
                    c.getString(0), c.getString(1), c.getString(2), c.getInt(3), c.getInt(4), badges,
                    c.getLong(6), c.getInt(7) == 1, c.getInt(8) == 1,
                    if (c.isNull(9)) null else c.getLong(9), c.getString(10), c.getString(11),
                    c.getInt(12), c.getString(13), c.getString(14), c.getInt(15)
                ))
            }
        }
        list
    }
    suspend fun getNoteHtml(id: String): String = withContext(Dispatchers.IO) {
        rdb().rawQuery("SELECT html FROM notes WHERE id=?", arrayOf(id)).use { if (it.moveToFirst()) it.getString(0) else "" }
    }
    suspend fun saveNoteFull(n: BackupNote) = withContext(Dispatchers.IO) {
        val p = HtmlCodec.extractPreview(n.html)
        val cv = ContentValues().apply {
            put("id", n.id); put("html", n.html); put("updated_at", n.updatedAt)
            put("favorite", if (n.favorite) 1 else 0); put("pinned", if (n.pinned) 1 else 0)
            if (n.trashedAt != null) put("trashed_at", n.trashedAt) else putNull("trashed_at")
            put("bg", n.bg); if (n.folderId != null) put("folder_id", n.folderId) else putNull("folder_id")
            put("base_font_size", n.baseFontSize); put("base_font_family", n.baseFontFamily)
            put("pin_hash", n.pinHash); put("preview_title", p.title); put("preview_body", p.body)
            put("check_done", p.checkDone); put("check_total", p.checkTotal)
            put("table_badges", p.tableBadges.joinToString("|")); put("char_count", p.charCount); put("search_text", p.searchText)
        }
        db().insertWithOnConflict("notes", null, cv, 5)
        db().delete("deleted_notes", "id=?", arrayOf(n.id))
    }
    suspend fun updateNoteMetaOnly(m: NoteMeta) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("updated_at", m.updatedAt); put("favorite", if (m.favorite) 1 else 0)
            put("pinned", if (m.pinned) 1 else 0)
            if (m.trashedAt != null) put("trashed_at", m.trashedAt) else putNull("trashed_at")
            put("bg", m.bg); if (m.folderId != null) put("folder_id", m.folderId) else putNull("folder_id")
            put("base_font_size", m.baseFontSize); put("base_font_family", m.baseFontFamily); put("pin_hash", m.pinHash)
        }
        db().update("notes", cv, "id=?", arrayOf(m.id))
    }
    suspend fun deleteNoteForever(id: String) = withContext(Dispatchers.IO) {
        db().delete("notes", "id=?", arrayOf(id))
        db().insertWithOnConflict("deleted_notes", null, ContentValues().apply {
            put("id", id); put("deleted_at", System.currentTimeMillis())
        }, 5)
    }
    suspend fun emptyTrash(lockedFolders: Set<String>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis(); val ids = mutableListOf<String>()
        rdb().rawQuery("SELECT id, folder_id FROM notes WHERE trashed_at IS NOT NULL", null).use { c ->
            while (c.moveToNext()) { val fid = c.getString(1); if (fid == null || fid !in lockedFolders) ids.add(c.getString(0)) }
        }
        db().beginTransactionNonExclusive()
        try {
            ids.forEach { id ->
                db().delete("notes", "id=?", arrayOf(id))
                db().insertWithOnConflict("deleted_notes", null, ContentValues().apply { put("id", id); put("deleted_at", now) }, 5)
            }
            db().setTransactionSuccessful()
        } finally { db().endTransaction() }
    }
    suspend fun purgeExpiredTrash() = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
        val ids = mutableListOf<String>()
        rdb().rawQuery("SELECT id FROM notes WHERE trashed_at IS NOT NULL AND trashed_at < ?", arrayOf(cutoff.toString())).use { c ->
            while (c.moveToNext()) ids.add(c.getString(0))
        }
        ids.forEach { deleteNoteForever(it) }
    }
    suspend fun searchNoteIds(q: String, lockedFolders: Set<String>): Set<String> = withContext(Dispatchers.IO) {
        val needle = q.trim().lowercase(); val out = mutableSetOf<String>()
        if (needle.isEmpty()) return@withContext out
        rdb().rawQuery("SELECT id,folder_id,pin_hash,search_text FROM notes", null).use { c ->
            while (c.moveToNext()) {
                val fid = c.getString(1); val pin = c.getString(2)
                if (pin.isNotEmpty() || (fid != null && fid in lockedFolders)) continue
                if (c.getString(3).contains(needle)) out.add(c.getString(0))
            }
        }
        out
    }
    suspend fun saveFolder(f: Folder) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("id", f.id); put("name", f.name); put("color", f.color)
            put("updated_at", f.updatedAt); put("pin_hash", f.pinHash)
        }
        db().insertWithOnConflict("folders", null, cv, 5)
        db().delete("deleted_folders", "id=?", arrayOf(f.id))
    }
    suspend fun deleteFolder(id: String) = withContext(Dispatchers.IO) {
        db().execSQL("UPDATE notes SET folder_id = NULL WHERE folder_id = ?", arrayOf(id))
        db().delete("folders", "id=?", arrayOf(id))
        db().insertWithOnConflict("deleted_folders", null, ContentValues().apply {
            put("id", id); put("deleted_at", System.currentTimeMillis())
        }, 5)
    }
    suspend fun saveTableImage(uri: Uri): String? = withContext(Dispatchers.IO) { runCatching {
        val dir = File(ctx.filesDir, "media").apply { mkdirs() }
        val bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return@withContext null
        val out = File(dir, "tbl_${System.currentTimeMillis()}.jpg")
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 82, it) }; out.absolutePath
    }.getOrNull() }
    suspend fun buildBackupV2(): BackupV2 = withContext(Dispatchers.IO) {
        val notes = mutableListOf<BackupNote>(); val folders = mutableListOf<BackupFolder>()
        val delN = mutableMapOf<String, Long>(); val delF = mutableMapOf<String, Long>()
        rdb().rawQuery("SELECT id,html,updated_at,favorite,pinned,trashed_at,bg,folder_id,base_font_size,base_font_family,pin_hash FROM notes", null).use { c ->
            while (c.moveToNext()) notes.add(BackupNote(
                c.getString(0), c.getString(1), c.getLong(2), c.getInt(3) == 1, c.getInt(4) == 1,
                if (c.isNull(5)) null else c.getLong(5), c.getString(6), c.getString(7), c.getInt(8), c.getString(9), c.getString(10)
            ))
        }
        rdb().rawQuery("SELECT id,name,color,updated_at,pin_hash FROM folders", null).use { c ->
            while (c.moveToNext()) folders.add(BackupFolder(c.getString(0), c.getString(1), c.getString(2), c.getLong(3), c.getString(4)))
        }
        rdb().rawQuery("SELECT id,deleted_at FROM deleted_notes", null).use { c -> while (c.moveToNext()) delN[c.getString(0)] = c.getLong(1) }
        rdb().rawQuery("SELECT id,deleted_at FROM deleted_folders", null).use { c -> while (c.moveToNext()) delF[c.getString(0)] = c.getLong(1) }
        BackupV2(2, notes, folders, delN, delF)
    }
    suspend fun applyRemoteData(
        notes: List<BackupNote>, folders: List<BackupFolder>,
        delNotes: Map<String, Long>, delFolders: Map<String, Long>
    ): Int = withContext(Dispatchers.IO) {
        var changed = 0
        val curN = mutableMapOf<String, Long>(); val curF = mutableMapOf<String, Long>()
        rdb().rawQuery("SELECT id, updated_at FROM notes", null).use { c -> while (c.moveToNext()) curN[c.getString(0)] = c.getLong(1) }
        rdb().rawQuery("SELECT id, updated_at FROM folders", null).use { c -> while (c.moveToNext()) curF[c.getString(0)] = c.getLong(1) }
        delNotes.forEach { (id, ts) -> if ((curN[id] ?: 0L) < ts) { deleteNoteForever(id); changed++ } }
        delFolders.forEach { (id, ts) -> if ((curF[id] ?: 0L) < ts) { deleteFolder(id); changed++ } }
        folders.forEach { f ->
            val dTs = delFolders[f.id] ?: 0L
            if (f.updatedAt > dTs && f.updatedAt > (curF[f.id] ?: -1L)) { saveFolder(Folder(f.id, f.name, f.color, f.updatedAt, f.pinHash)); changed++ }
        }
        notes.forEach { n ->
            val dTs = delNotes[n.id] ?: 0L
            if (n.updatedAt > dTs && n.updatedAt > (curN[n.id] ?: -1L)) { saveNoteFull(n); changed++ }
        }
        changed
    }
}
