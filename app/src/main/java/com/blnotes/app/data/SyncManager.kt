package com.blnotes.app.data
import com.blnotes.app.html.HtmlCodec
import com.blnotes.app.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.net.HttpURLConnection
import java.net.URL

object SyncManager {
    suspend fun sync(repo: NotesRepository, cfg: SyncConfig): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val urlStr = cfg.url.trim(); val keyStr = cfg.key.trim()
            require(urlStr.startsWith("http://") || urlStr.startsWith("https://")) { "Некорректный URL синхронизации" }
            require(keyStr.isNotEmpty()) { "Укажите ключ синхронизации" }
            val local = repo.buildBackupV2()
            val payload = HtmlCodec.json.encodeToString(SyncPayload(keyStr, local.notes, local.folders, local.deletedNotes, local.deletedFolders))
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; connectTimeout = 15000; readTimeout = 20000
                doOutput = true; setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            require(code in 200..299) { "HTTP $code: ${body.take(120)}" }
            val res = HtmlCodec.json.decodeFromString<SyncResponse>(body)
            require(res.ok || res.notes.isNotEmpty() || res.folders.isNotEmpty()) { res.error ?: "Ошибка ответа сервера" }
            val changed = repo.applyRemoteData(res.notes, res.folders, res.deleted_notes, res.deleted_folders)
            repo.saveSyncCfg(cfg.copy(lastSyncAt = System.currentTimeMillis(), hasUnsynced = false))
            changed
        }
    }
}
