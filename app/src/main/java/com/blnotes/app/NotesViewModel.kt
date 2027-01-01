package com.blnotes.app
import android.app.Application
import android.net.Uri
import androidx.lifecycle.*
import com.blnotes.app.data.*
import com.blnotes.app.html.HtmlCodec
import com.blnotes.app.model.*
import com.blnotes.app.security.SecurityManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.encodeToString

class NotesViewModel(app: Application) : AndroidViewModel(app) {
    val repo = NotesRepository(app)
    val uiPrefs = MutableStateFlow(UiPrefs()); val syncCfg = MutableStateFlow(SyncConfig())
    val folders = MutableStateFlow<List<Folder>>(emptyList())
    val notes = MutableStateFlow<List<NoteMeta>>(emptyList())
    val filter = MutableStateFlow<FilterMode>(FilterMode.Unfiled)
    val searchQuery = MutableStateFlow(""); val searchMatches = MutableStateFlow<Set<String>>(emptySet())
    val unlockedFolders = MutableStateFlow<Set<String>>(emptySet())
    val unlockedNotes = MutableStateFlow<Set<String>>(emptySet())
    val selectedIds = MutableStateFlow<Set<String>>(emptySet())
    val activeNoteId = MutableStateFlow<String?>(null)
    val activeBlocks = MutableStateFlow<List<NoteBlock>>(emptyList())
    val activeEditMode = MutableStateFlow(false)
    val syncing = MutableStateFlow(false); val toastMsg = MutableStateFlow<String?>(null)
    val undoCount = MutableStateFlow(0); val redoCount = MutableStateFlow(0)
    private val undoStack = mutableListOf<List<NoteBlock>>(); private val redoStack = mutableListOf<List<NoteBlock>>()
    private var saveJob: Job? = null; private var searchJob: Job? = null
    init {
        viewModelScope.launch {
            repo.purgeExpiredTrash(); uiPrefs.value = repo.getUiPrefs(); syncCfg.value = repo.getSyncCfg()
            refreshAll()
            if (syncCfg.value.autoSync && syncCfg.value.url.isNotBlank()) syncNow(silent = true)
        }
    }
    suspend fun refreshAll() { folders.value = repo.loadFolders(); notes.value = repo.loadNoteMetas() }
    fun lockedFolderIds(): Set<String> =
        folders.value.filter { it.pinHash.isNotEmpty() && it.id !in unlockedFolders.value }.map { it.id }.toSet()
    fun visibleNotes(): List<NoteMeta> {
        val lockedF = lockedFolderIds(); val q = searchQuery.value.trim(); val matches = searchMatches.value
        val base = notes.value.filter { n ->
            if (n.folderId != null && n.folderId in lockedF) return@filter false
            if (q.isNotEmpty()) return@filter n.trashedAt == null && n.id in matches
            when (val f = filter.value) {
                FilterMode.All -> n.trashedAt == null
                FilterMode.Unfiled -> n.trashedAt == null && n.folderId == null
                FilterMode.Favorites -> n.trashedAt == null && n.favorite
                FilterMode.Trash -> n.trashedAt != null
                is FilterMode.ByFolder -> n.trashedAt == null && n.folderId == f.folderId
            }
        }
        return if (uiPrefs.value.sortBy == "alpha") base.sortedWith(compareByDescending<NoteMeta> { it.pinned }.thenBy { it.previewTitle.lowercase() })
        else base.sortedWith(compareByDescending<NoteMeta> { it.pinned }.thenByDescending { it.updatedAt })
    }
    fun setSearch(q: String) {
        searchQuery.value = q; searchJob?.cancel()
        if (q.isBlank()) { searchMatches.value = emptySet(); return }
        searchJob = viewModelScope.launch { delay(120); searchMatches.value = repo.searchNoteIds(q, lockedFolderIds()) }
    }
    fun setFilter(f: FilterMode) { filter.value = f; selectedIds.value = emptySet() }
    fun updatePrefs(block: (UiPrefs) -> UiPrefs) {
        val next = block(uiPrefs.value); uiPrefs.value = next; viewModelScope.launch { repo.saveUiPrefs(next) }
    }
    fun isFolderLocked(f: Folder) = f.pinHash.isNotEmpty() && f.id !in unlockedFolders.value
    fun isNoteLocked(n: NoteMeta) = n.pinHash.isNotEmpty() && n.id !in unlockedNotes.value
    fun unlockFolderWithPin(f: Folder, pin: String): Boolean {
        val ok = SecurityManager.verifyPin(pin, f.pinHash)
        if (ok) unlockedFolders.value = unlockedFolders.value + f.id
        return ok
    }
    fun unlockFolderDirect(id: String) { unlockedFolders.value = unlockedFolders.value + id }
    fun lockFolder(id: String) {
        unlockedFolders.value = unlockedFolders.value - id
        if (notes.value.find { it.id == activeNoteId.value }?.folderId == id) activeNoteId.value = null
    }
    fun unlockNoteWithPin(n: NoteMeta, pin: String): Boolean {
        val ok = SecurityManager.verifyPin(pin, n.pinHash)
        if (ok) unlockedNotes.value = unlockedNotes.value + n.id
        return ok
    }
    fun unlockNoteDirect(id: String) { unlockedNotes.value = unlockedNotes.value + id }
    fun lockAllOnBackground() {
        val cur = notes.value.find { it.id == activeNoteId.value }
        if (cur != null && (cur.pinHash.isNotEmpty() || folders.value.any { it.id == cur.folderId && it.pinHash.isNotEmpty() })) {
            activeNoteId.value = null
        }
        unlockedFolders.value = emptySet(); unlockedNotes.value = emptySet()
        if (syncCfg.value.autoSync && syncCfg.value.hasUnsynced) syncNow(silent = true)
    }
    fun saveFolder(id: String?, name: String, color: String, pin: String?, removePin: Boolean) = viewModelScope.launch {
        val old = folders.value.find { it.id == id }
        val pinHash = when { removePin -> ""; !pin.isNullOrEmpty() -> SecurityManager.hashPin(pin); else -> old?.pinHash ?: "" }
        val f = Folder(id ?: HtmlCodec.newId(), name.trim().ifEmpty { "Папка" }, color, System.currentTimeMillis(), pinHash)
        repo.saveFolder(f); if (pinHash.isNotEmpty()) unlockedFolders.value = unlockedFolders.value + f.id
        markUnsynced(); refreshAll()
    }
    fun deleteFolder(id: String) = viewModelScope.launch {
        repo.deleteFolder(id)
        if ((filter.value as? FilterMode.ByFolder)?.folderId == id) filter.value = FilterMode.All
        markUnsynced(); refreshAll()
    }
    fun setNotePin(noteId: String, pin: String?) = viewModelScope.launch {
        val m = notes.value.find { it.id == noteId } ?: return@launch
        val h = if (pin.isNullOrEmpty()) "" else SecurityManager.hashPin(pin)
        repo.updateNoteMetaOnly(m.copy(pinHash = h, updatedAt = System.currentTimeMillis()))
        if (h.isNotEmpty()) unlockedNotes.value = unlockedNotes.value + noteId
        markUnsynced(); refreshAll()
    }
    fun toggleSelect(id: String) { selectedIds.value = if (id in selectedIds.value) selectedIds.value - id else selectedIds.value + id }
    fun selectAllVisible() { selectedIds.value = visibleNotes().map { it.id }.toSet() }
    fun clearSelection() { selectedIds.value = emptySet() }
    fun batchUpdate(transform: (NoteMeta) -> NoteMeta) = viewModelScope.launch {
        val ids = selectedIds.value; val now = System.currentTimeMillis()
        notes.value.filter { it.id in ids }.forEach { repo.updateNoteMetaOnly(transform(it).copy(updatedAt = now)) }
        selectedIds.value = emptySet(); markUnsynced(); refreshAll()
    }
    fun batchDeleteForever() = viewModelScope.launch {
        selectedIds.value.forEach { repo.deleteNoteForever(it) }; selectedIds.value = emptySet(); markUnsynced(); refreshAll()
    }
    fun emptyTrash() = viewModelScope.launch { repo.emptyTrash(lockedFolderIds()); markUnsynced(); refreshAll() }
    fun createNote() = viewModelScope.launch {
        val fid = (filter.value as? FilterMode.ByFolder)?.folderId
        val fav = filter.value == FilterMode.Favorites; val id = HtmlCodec.newId()
        repo.saveNoteFull(BackupNote(id, "<p><br></p>", System.currentTimeMillis(), favorite = fav, folderId = fid))
        markUnsynced(); refreshAll()
        undoStack.clear(); redoStack.clear(); undoCount.value = 0; redoCount.value = 0
        activeBlocks.value = listOf(TextBlock(HtmlCodec.newId(), "")); activeEditMode.value = true; activeNoteId.value = id
    }
    fun openNote(id: String, edit: Boolean = false) = viewModelScope.launch {
        val html = repo.getNoteHtml(id)
        undoStack.clear(); redoStack.clear(); undoCount.value = 0; redoCount.value = 0
        activeBlocks.value = HtmlCodec.parseBlocks(html); activeEditMode.value = edit; activeNoteId.value = id
    }
    fun closeNote() { saveJob?.cancel(); persistActiveNow(); activeNoteId.value = null }
    fun setEditMode(edit: Boolean) { if (!edit) persistActiveNow(); activeEditMode.value = edit }
    fun updateBlocks(blocks: List<NoteBlock>, recordUndo: Boolean = true) {
        if (recordUndo) {
            undoStack.add(activeBlocks.value); if (undoStack.size > 40) undoStack.removeAt(0)
            redoStack.clear(); undoCount.value = undoStack.size; redoCount.value = 0
        }
        activeBlocks.value = blocks; saveJob?.cancel()
        saveJob = viewModelScope.launch { delay(350); persistActiveNow() }
    }
    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.add(activeBlocks.value); val prev = undoStack.removeAt(undoStack.lastIndex)
        undoCount.value = undoStack.size; redoCount.value = redoStack.size; updateBlocks(prev, false)
    }
    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.add(activeBlocks.value); val next = redoStack.removeAt(redoStack.lastIndex)
        undoCount.value = undoStack.size; redoCount.value = redoStack.size; updateBlocks(next, false)
    }
    private fun persistActiveNow() {
        val id = activeNoteId.value ?: return
        val m = notes.value.find { it.id == id } ?: return
        val html = HtmlCodec.blocksToHtml(activeBlocks.value)
        val now = System.currentTimeMillis(); val pr = HtmlCodec.extractPreview(html)
        notes.value = notes.value.map { if (it.id == id) it.copy(updatedAt = now, previewTitle = pr.title, previewBody = pr.body,
            checkDone = pr.checkDone, checkTotal = pr.checkTotal, tableBadges = pr.tableBadges, charCount = pr.charCount) else it }
        val n = BackupNote(id, html, now, m.favorite, m.pinned, m.trashedAt, m.bg, m.folderId, m.baseFontSize, m.baseFontFamily, m.pinHash)
        viewModelScope.launch { repo.saveNoteFull(n); markUnsynced() }
    }
    fun updateActiveMeta(transform: (NoteMeta) -> NoteMeta) = viewModelScope.launch {
        val m = notes.value.find { it.id == activeNoteId.value } ?: return@launch
        repo.updateNoteMetaOnly(transform(m).copy(updatedAt = System.currentTimeMillis()))
        markUnsynced(); refreshAll()
    }
    fun copyActiveToFolder(folderId: String?) = viewModelScope.launch {
        val m = notes.value.find { it.id == activeNoteId.value } ?: return@launch
        val html = HtmlCodec.blocksToHtml(activeBlocks.value)
        repo.saveNoteFull(BackupNote(HtmlCodec.newId(), html, System.currentTimeMillis(),
            m.favorite, false, null, m.bg, folderId, m.baseFontSize, m.baseFontFamily, m.pinHash))
        markUnsynced(); refreshAll(); toastMsg.value = "Копия заметки создана"
    }
    fun clearActiveFormatting() {
        val cleaned = activeBlocks.value.map { b ->
            if (b is TextBlock) b.copy(spans = emptyList(), align = "left", listType = "none") else b
        }
        updateBlocks(cleaned)
    }
    fun trashActiveNote() = viewModelScope.launch {
        val m = notes.value.find { it.id == activeNoteId.value } ?: return@launch
        repo.updateNoteMetaOnly(m.copy(trashedAt = System.currentTimeMillis(), pinned = false, updatedAt = System.currentTimeMillis()))
        activeNoteId.value = null; markUnsynced(); refreshAll()
    }
    fun activePlainText(): String = HtmlCodec.blocksToPlainText(activeBlocks.value)
    private fun markUnsynced() {
        val c = syncCfg.value.copy(hasUnsynced = true); syncCfg.value = c
        viewModelScope.launch { repo.saveSyncCfg(c) }
    }
    fun updateSyncCfg(c: SyncConfig) { syncCfg.value = c; viewModelScope.launch { repo.saveSyncCfg(c) } }
    fun syncNow(silent: Boolean = false) {
        if (syncing.value) return
        viewModelScope.launch {
            syncing.value = true
            val res = SyncManager.sync(repo, syncCfg.value)
            syncCfg.value = repo.getSyncCfg(); refreshAll(); syncing.value = false
            res.onSuccess { if (!silent) toastMsg.value = "Синхронизация ОК (обновлено: $it)" }
                .onFailure { if (!silent) toastMsg.value = "Ошибка синхронизации: ${it.message}" }
        }
    }
    suspend fun exportBackupJson(): String = HtmlCodec.json.encodeToString(repo.buildBackupV2())
    fun importBackupJson(raw: String) = viewModelScope.launch {
        val res = withContext(Dispatchers.IO) {
            runCatching {
                val b = HtmlCodec.json.decodeFromString<BackupV2>(raw)
                repo.applyRemoteData(b.notes, b.folders, b.deletedNotes, b.deletedFolders)
            }
        }
        refreshAll()
        res.onSuccess { toastMsg.value = "Импортировано объектов: $it" }
            .onFailure { toastMsg.value = "Ошибка импорта: ${it.message}" }
    }
    fun pickTableBgImage(uri: Uri, onDone: (String) -> Unit) = viewModelScope.launch {
        repo.saveTableImage(uri)?.let(onDone) ?: run { toastMsg.value = "Не удалось загрузить фото" }
    }
    fun clearToast() { toastMsg.value = null }
}
