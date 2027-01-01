package com.blnotes.app.ui.screens
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.blnotes.app.NotesViewModel
import com.blnotes.app.model.*
import com.blnotes.app.ui.components.*
import com.blnotes.app.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

private val cardDateFmt = SimpleDateFormat("dd.MM HH:mm", Locale.getDefault())
private fun filterLabel(f: FilterMode, folders: List<Folder>) = when (f) {
    FilterMode.All -> "Все заметки"; FilterMode.Unfiled -> "Без папки"; FilterMode.Favorites -> "Избранное"
    FilterMode.Trash -> "Корзина"; is FilterMode.ByFolder -> folders.find { it.id == f.folderId }?.name ?: "Папка"
}
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteCard(n: NoteMeta, locked: Boolean, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val c = LocalBlColors.current; val bgC = noteSurfaceColor(n.bg, c); val txtC = noteTextColor(bgC, c)
    val dateStr = remember(n.updatedAt) { cardDateFmt.format(Date(n.updatedAt)) }
    Surface(shape = RoundedCornerShape(12.dp), color = bgC,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) c.accent else c.border),
        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            if (n.bg != "theme" && n.bg != "transparent") Box(Modifier.width(5.dp).fillMaxHeight().background(parseHexColor(n.bg).copy(alpha = 0.9f)))
            Column(Modifier.padding(12.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (locked) "🔒 Заметка защищена паролем" else n.previewTitle, color = txtC,
                        fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (n.pinned) Icon(Icons.Default.PushPin, null, tint = c.accent, modifier = Modifier.size(16.dp))
                    if (n.favorite) Icon(Icons.Default.Star, null, tint = parseHexColor("#F59E0B"), modifier = Modifier.size(16.dp))
                }
                if (!locked && n.previewBody.isNotBlank())
                    Text(n.previewBody, color = txtC.copy(alpha = 0.72f), fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!locked && (n.checkTotal > 0 || n.tableBadges.isNotEmpty())) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (n.checkTotal > 0) Text("☑ ${n.checkDone}/${n.checkTotal}", color = c.accent, fontSize = 11.sp)
                    n.tableBadges.take(2).forEach { b -> Text("⊞ $b", color = c.accent, fontSize = 11.sp) }
                }
                Text(dateStr, color = txtC.copy(alpha = 0.55f), fontSize = 11.sp)
            }
        }
    }
}
@Composable
private fun DrawerContent(
    vm: NotesViewModel, folders: List<Folder>, notes: List<NoteMeta>, filter: FilterMode,
    prefs: UiPrefs, canBio: Boolean, onClose: () -> Unit, onNewFolder: () -> Unit,
    onEditFolder: (Folder) -> Unit, onLockToggle: (Folder) -> Unit, onOpenFolder: (Folder) -> Unit,
    onSyncDlg: () -> Unit, onBackupDlg: () -> Unit
) {
    val c = LocalBlColors.current; val lockedF = vm.lockedFolderIds()
    val navC = NavigationDrawerItemDefaults.colors(selectedContainerColor = c.surfaceAlt, unselectedContainerColor = Color.Transparent, selectedTextColor = c.accent, unselectedTextColor = c.text, selectedIconColor = c.accent, unselectedIconColor = c.textMuted)
    val trashCnt = notes.count { it.trashedAt != null && (it.folderId == null || it.folderId !in lockedF) }
    ModalDrawerSheet(drawerContainerColor = c.surface, drawerContentColor = c.text) {
        Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("blNotes", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.accent, modifier = Modifier.padding(bottom = 6.dp))
            NavigationDrawerItem({ Text("Все заметки") }, filter == FilterMode.All, { vm.setFilter(FilterMode.All); onClose() }, colors = navC)
            NavigationDrawerItem({ Text("Без папки") }, filter == FilterMode.Unfiled, { vm.setFilter(FilterMode.Unfiled); onClose() }, colors = navC)
            NavigationDrawerItem({ Text("Избранное") }, filter == FilterMode.Favorites, { vm.setFilter(FilterMode.Favorites); onClose() }, colors = navC)
            NavigationDrawerItem({ Text("Корзина ($trashCnt)") }, filter == FilterMode.Trash, { vm.setFilter(FilterMode.Trash); onClose() },
                badge = if (trashCnt > 0) ({ TextButton({ vm.emptyTrash() }) { Text("Очистить", color = c.danger, fontSize = 11.sp) } }) else null, colors = navC)
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = c.border)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Папки", color = c.textMuted, fontSize = 12.sp, modifier = Modifier.weight(1f)); TextButton(onNewFolder) { Text("+ Папка") }
            }
            folders.forEach { f ->
                val locked = vm.isFolderLocked(f); val sel = (filter as? FilterMode.ByFolder)?.folderId == f.id
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (sel) c.surfaceAlt else c.surface)
                    .clickable { onOpenFolder(f); onClose() }.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(parseHexColor(f.color))); Spacer(Modifier.width(8.dp))
                    Text("${f.name} (${f.noteCount})", color = c.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    IconButton({ onLockToggle(f) }, Modifier.size(28.dp)) {
                        Icon(if (locked) Icons.Default.Lock else Icons.Default.LockOpen, null, tint = if (f.pinHash.isNotEmpty()) c.accent else c.textMuted, modifier = Modifier.size(16.dp))
                    }
                    IconButton({ onEditFolder(f) }, Modifier.size(28.dp)) { Icon(Icons.Default.Edit, null, tint = c.textMuted, modifier = Modifier.size(16.dp)) }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = c.border)
            NavigationDrawerItem({ Text("Синхронизация") }, false, { onSyncDlg(); onClose() }, icon = { Icon(Icons.Default.CloudSync, null) }, colors = navC)
            NavigationDrawerItem({ Text("Бэкап / Импорт") }, false, { onBackupDlg(); onClose() }, icon = { Icon(Icons.Default.ImportExport, null) }, colors = navC)
            if (canBio) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Fingerprint, null, tint = c.accent); Spacer(Modifier.width(8.dp))
                Text("Биометрия", modifier = Modifier.weight(1f), color = c.text); Switch(prefs.biometricEnabled, { v -> vm.updatePrefs { it.copy(biometricEnabled = v) } })
            }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(vm: NotesViewModel, canBio: Boolean, onBio: (String, () -> Unit) -> Unit,
    onExportJson: () -> Unit, onPickBackup: () -> Unit, pickedBackup: Pair<String, String>?,
    onConfirmImport: () -> Unit, onClearBackup: () -> Unit) {
    val c = LocalBlColors.current; val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val prefs by vm.uiPrefs.collectAsState(); val folders by vm.folders.collectAsState()
    val notes by vm.notes.collectAsState(); val filter by vm.filter.collectAsState()
    val search by vm.searchQuery.collectAsState(); val matches by vm.searchMatches.collectAsState()
    val selected by vm.selectedIds.collectAsState(); val syncing by vm.syncing.collectAsState()
    val syncCfg by vm.syncCfg.collectAsState(); val unlockedF by vm.unlockedFolders.collectAsState()
    val unlockedN by vm.unlockedNotes.collectAsState()
    val visible = remember(notes, folders, filter, search, matches, prefs.sortBy, unlockedF) { vm.visibleNotes() }
    var showSearch by remember { mutableStateOf(false) }; var folderDlg by remember { mutableStateOf<Pair<Boolean, Folder?>>(false to null) }
    var syncDlg by remember { mutableStateOf(false) }; var backupDlg by remember { mutableStateOf(false) }
    var moveDlg by remember { mutableStateOf(false) }; var pinTargetFolder by remember { mutableStateOf<Folder?>(null) }
    var pinTargetNote by remember { mutableStateOf<NoteMeta?>(null) }
    ModalNavigationDrawer(drawerState = drawerState, drawerContent = {
        DrawerContent(vm, folders, notes, filter, prefs, canBio, { scope.launch { drawerState.close() } },
            { folderDlg = true to null }, { folderDlg = true to it },
            { f -> if (f.pinHash.isEmpty()) folderDlg = true to f else if (vm.isFolderLocked(f)) pinTargetFolder = f else vm.lockFolder(f.id) },
            { f -> if (vm.isFolderLocked(f)) pinTargetFolder = f else vm.setFilter(FilterMode.ByFolder(f.id)) },
            { syncDlg = true }, { backupDlg = true })
    }) {
        Scaffold(containerColor = c.bg,
            floatingActionButton = { if (filter != FilterMode.Trash && selected.isEmpty()) FloatingActionButton({ vm.createNote() }, containerColor = c.accent) {
                Icon(Icons.Default.Add, null, tint = c.accentContrast) } },
            topBar = {
                if (selected.isNotEmpty()) TopAppBar(colors = TopAppBarDefaults.topAppBarColors(containerColor = c.surfaceAlt),
                    title = { Text("${selected.size}", color = c.text) },
                    navigationIcon = { IconButton({ vm.clearSelection() }) { Icon(Icons.Default.Close, null, tint = c.text) } },
                    actions = {
                        IconButton({ vm.selectAllVisible() }) { Icon(Icons.Default.SelectAll, null, tint = c.text) }
                        if (filter != FilterMode.Trash) {
                            IconButton({ vm.batchUpdate { it.copy(pinned = !it.pinned) } }) { Icon(Icons.Default.PushPin, null, tint = c.text) }
                            IconButton({ vm.batchUpdate { it.copy(favorite = !it.favorite) } }) { Icon(Icons.Default.Star, null, tint = c.text) }
                            IconButton({ moveDlg = true }) { Icon(Icons.Default.DriveFileMove, null, tint = c.text) }
                            IconButton({ vm.batchUpdate { it.copy(trashedAt = System.currentTimeMillis(), pinned = false) } }) { Icon(Icons.Default.Delete, null, tint = c.danger) }
                        } else {
                            IconButton({ vm.batchUpdate { it.copy(trashedAt = null) } }) { Icon(Icons.Default.RestoreFromTrash, null, tint = c.accent) }
                            IconButton({ vm.batchDeleteForever() }) { Icon(Icons.Default.DeleteForever, null, tint = c.danger) }
                        }
                    })
                else TopAppBar(colors = TopAppBarDefaults.topAppBarColors(containerColor = c.surface),
                    navigationIcon = { IconButton({ scope.launch { drawerState.open() } }) { Icon(Icons.Default.Menu, null, tint = c.text) } },
                    title = { if (showSearch) OutlinedTextField(search, { vm.setSearch(it) }, placeholder = { Text("Поиск...") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        else Text(filterLabel(filter, folders), color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    actions = {
                        IconButton({ showSearch = !showSearch; if (!showSearch) vm.setSearch("") }) { Icon(if (showSearch) Icons.Default.Close else Icons.Default.Search, null, tint = c.text) }
                        IconButton({ vm.syncNow() }) { Icon(Icons.Default.Sync, null, tint = if (syncing || syncCfg.hasUnsynced) c.accent else c.text) }
                        IconButton({ vm.updatePrefs { it.copy(viewMode = if (it.viewMode == "list") "grid" else "list") } }) {
                            Icon(if (prefs.viewMode == "list") Icons.Default.GridView else Icons.Default.ViewList, null, tint = c.text) }
                        IconButton({ vm.updatePrefs { it.copy(sortBy = if (it.sortBy == "updated") "alpha" else "updated") } }) {
                            Icon(if (prefs.sortBy == "updated") Icons.Default.Schedule else Icons.Default.SortByAlpha, null, tint = c.text) }
                        IconButton({ vm.updatePrefs { it.copy(theme = when (it.theme) { "system" -> "dark"; "dark" -> "light"; "light" -> "amoled"; else -> "system" }) } }) {
                            Icon(when (prefs.theme) { "light" -> Icons.Default.LightMode; "dark", "amoled" -> Icons.Default.DarkMode; else -> Icons.Default.BrightnessAuto }, null, tint = c.text) }
                    })
            }) { pad ->
            val openClick = { n: NoteMeta ->
                if (selected.isNotEmpty()) vm.toggleSelect(n.id)
                else if (vm.isNoteLocked(n) && n.id !in unlockedN) pinTargetNote = n
                else vm.openNote(n.id)
            }
            if (visible.isEmpty()) Box(Modifier.fillMaxSize().padding(pad), Alignment.Center) { Text("Заметок пока нет", color = c.textMuted) }
            else if (prefs.viewMode == "grid") LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize().padding(pad).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(visible, key = { it.id }) { n -> NoteCard(n, vm.isNoteLocked(n), n.id in selected, { openClick(n) }, { vm.toggleSelect(n.id) }) }
            } else LazyColumn(Modifier.fillMaxSize().padding(pad).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(visible, key = { it.id }) { n -> NoteCard(n, vm.isNoteLocked(n), n.id in selected, { openClick(n) }, { vm.toggleSelect(n.id) }) }
            }
        }
    }
    if (folderDlg.first) FolderEditDialog(folderDlg.second,
        { nm, cl, pin, rem -> vm.saveFolder(folderDlg.second?.id, nm, cl, pin, rem); folderDlg = false to null },
        folderDlg.second?.let { f -> { vm.deleteFolder(f.id); folderDlg = false to null } }, { folderDlg = false to null })
    if (syncDlg) SyncDialog(syncCfg, syncing, { vm.updateSyncCfg(it) }, { vm.syncNow() }, { syncDlg = false })
    if (backupDlg) BackupDialog(pickedBackup, onExportJson, onPickBackup, { onConfirmImport(); backupDlg = false }, { onClearBackup(); backupDlg = false })
    if (moveDlg) FolderPickerDialog(folders, "Переместить в папку", { fid -> vm.batchUpdate { it.copy(folderId = fid) }; moveDlg = false }, { moveDlg = false })
    pinTargetFolder?.let { f ->
        PinPromptDialog("Папка: ${f.name}", canBio && prefs.biometricEnabled,
            { onBio("Открыть папку") { vm.unlockFolderDirect(f.id); vm.setFilter(FilterMode.ByFolder(f.id)); pinTargetFolder = null } },
            { p -> val ok = vm.unlockFolderWithPin(f, p); if (ok) { vm.setFilter(FilterMode.ByFolder(f.id)); pinTargetFolder = null }; ok },
            { pinTargetFolder = null }, f.pinHash)
    }
    pinTargetNote?.let { n ->
        PinPromptDialog("Заметка защищена", canBio && prefs.biometricEnabled,
            { onBio("Открыть заметку") { vm.unlockNoteDirect(n.id); vm.openNote(n.id); pinTargetNote = null } },
            { p -> val ok = vm.unlockNoteWithPin(n, p); if (ok) { vm.openNote(n.id); pinTargetNote = null }; ok },
            { pinTargetNote = null }, n.pinHash)
    }
}
