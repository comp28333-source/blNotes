package com.blnotes.app.model
import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
data class NoteMeta(
    val id: String, val previewTitle: String, val previewBody: String,
    val checkDone: Int, val checkTotal: Int, val tableBadges: List<String>,
    val updatedAt: Long, val favorite: Boolean, val pinned: Boolean,
    val trashedAt: Long?, val bg: String, val folderId: String?,
    val baseFontSize: Int, val baseFontFamily: String,
    val pinHash: String, val charCount: Int
)
@Immutable
data class Folder(
    val id: String, val name: String, val color: String,
    val updatedAt: Long, val pinHash: String, val noteCount: Int = 0
)
@Immutable @Serializable
data class CheckItem(val id: String, val text: String, val checked: Boolean = false)
@Immutable @Serializable
data class TextSpanInfo(
    val start: Int, val end: Int, val bold: Boolean = false, val italic: Boolean = false,
    val underline: Boolean = false, val strike: Boolean = false, val code: Boolean = false,
    val color: String? = null, val bgColor: String? = null,
    val fontSize: Int? = null, val fontFamily: String? = null
)
sealed interface NoteBlock { val id: String }
@Immutable
data class TextBlock(
    override val id: String, val text: String = "",
    val spans: List<TextSpanInfo> = emptyList(),
    val align: String = "left", val listType: String = "none"
) : NoteBlock
@Immutable
data class ChecklistBlock(
    override val id: String, val items: List<CheckItem>
) : NoteBlock
@Immutable
data class TableBlock(
    override val id: String, val data: TableData
) : NoteBlock
@Immutable @Serializable
data class TableColors(
    val bg: String = "#1E2430", val card: String = "#252C3A",
    val headBg: String = "#2F394C", val headText: String = "#FFFFFF",
    val col1Bg: String = "#2B3445", val col1Text: String = "#E5E7EB",
    val cellBg: String = "#222936", val cellText: String = "#F3F4F6",
    val cellAlt: String = "#283040", val border: String = "#3B465C"
)
@Immutable @Serializable
data class TableStyle(
    val volume: String = "flat", val depth: Int = 4, val radius: Int = 10,
    val pad: Int = 8, val borderWidth: Int = 1, val cardOpacity: Int = 100,
    val cellsOpacity: Int = 100, val bgOpacity: Int = 100, val bgImage: String = "",
    val headFontSize: Int = 14, val headAlign: String = "left",
    val headBold: Boolean = true, val headCaps: Boolean = false,
    val col1Styled: Boolean = false, val col1FontSize: Int = 13,
    val col1Align: String = "left", val col1Bold: Boolean = true, val col1Caps: Boolean = false,
    val cellFontSize: Int = 13, val align: String = "left", val zebra: Boolean = false,
    val useMenuColors: Boolean = true, val colors: TableColors = TableColors()
)
@Immutable @Serializable
data class CellStyle(val bg: String? = null, val text: String? = null, val bold: Boolean? = null, val italic: Boolean? = null, val fontSize: Int? = null, val align: String? = null)
@Immutable @Serializable
data class TableData(
    val title: String = "Таблица", val headers: List<String> = listOf("Столбец 1", "Столбец 2"),
    val rows: List<List<String>> = listOf(listOf("", ""), listOf("", "")),
    val colWidths: List<Int> = listOf(120, 120), val style: TableStyle = TableStyle(), val cellStyles: Map<String, CellStyle> = emptyMap()
)
@Immutable @Serializable
data class SyncConfig(
    val url: String = "https://blik.lol/notes_sync.php", val key: String = "", val autoSync: Boolean = false,
    val lastSyncAt: Long = 0L, val hasUnsynced: Boolean = false
)
@Immutable @Serializable
data class UiPrefs(
    val viewMode: String = "list", val sortBy: String = "updated",
    val theme: String = "system", val biometricEnabled: Boolean = false, val toolbarPos: String = "bottom"
)
sealed interface FilterMode {
    data object All : FilterMode
    data object Unfiled : FilterMode
    data object Favorites : FilterMode
    data object Trash : FilterMode
    data class ByFolder(val folderId: String) : FilterMode
}
@Serializable
data class BackupNote(
    val id: String, val html: String, val updatedAt: Long,
    val favorite: Boolean = false, val pinned: Boolean = false, val trashedAt: Long? = null,
    val bg: String = "theme", val folderId: String? = null,
    val baseFontSize: Int = 17, val baseFontFamily: String = "inherit", val pinHash: String = ""
)
@Serializable
data class BackupFolder(
    val id: String, val name: String, val color: String = "#4F8EF7",
    val updatedAt: Long = 0L, val pinHash: String = ""
)
@Serializable
data class BackupV2(
    val version: Int = 2, val notes: List<BackupNote> = emptyList(),
    val folders: List<BackupFolder> = emptyList(),
    val deletedNotes: Map<String, Long> = emptyMap(),
    val deletedFolders: Map<String, Long> = emptyMap()
)
@Serializable
data class SyncPayload(
    val sync_key: String, val notes: List<BackupNote>, val folders: List<BackupFolder>,
    val deleted_notes: Map<String, Long>, val deleted_folders: Map<String, Long>
)
@Serializable
data class SyncResponse(
    val ok: Boolean = false, val error: String? = null,
    val notes: List<BackupNote> = emptyList(), val folders: List<BackupFolder> = emptyList(),
    val deleted_notes: Map<String, Long> = emptyMap(),
    val deleted_folders: Map<String, Long> = emptyMap()
)
