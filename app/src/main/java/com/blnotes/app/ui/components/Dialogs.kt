package com.blnotes.app.ui.components
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.*
import com.blnotes.app.model.*
import com.blnotes.app.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun PinPromptDialog(title: String, canBio: Boolean, onBio: () -> Unit, onVerify: (String) -> Boolean, onDismiss: () -> Unit, debugHash: String = "") {
    val c = LocalBlColors.current; var pin by remember { mutableStateOf("") }; var err by remember { mutableStateOf(false) }; var show by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, containerColor = c.surface, titleContentColor = c.text, title = { Text(title) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(pin, { pin = it; err = false }, label = { Text("PIN / пароль") }, singleLine = true,
                visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(), trailingIcon = { TextButton({ show = !show }) { Text(if (show) "Скр." else "Пок.", fontSize = 11.sp) } }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            if (err) Text("Неверный пароль", color = c.danger, fontSize = 12.sp)
            if (canBio) OutlinedButton(onBio, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Fingerprint, null); Spacer(Modifier.width(6.dp)); Text("Биометрия")
            }
        } },
        confirmButton = { Button({ if (!onVerify(pin)) err = true }) { Text("Открыть") } },
        dismissButton = { TextButton(onDismiss) { Text("Отмена") } })
    if (pickCol) ColorPickerDialog("Цвет папки", color, false, onPick = { color = it; pickCol = false }, onDismiss = { pickCol = false })
}
@Composable
fun SetPinDialog(title: String, hasPin: Boolean, onSave: (String) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    val c = LocalBlColors.current; var pin by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, containerColor = c.surface, titleContentColor = c.text, title = { Text(title) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(pin, { pin = it }, label = { Text("Новый PIN / пароль") }, singleLine = true)
            if (hasPin) TextButton(onRemove) { Text("Убрать защиту", color = c.danger) }
        } },
        confirmButton = { Button({ if (pin.isNotEmpty()) onSave(pin) }) { Text("Сохранить") } },
        dismissButton = { TextButton(onDismiss) { Text("Отмена") } })
    if (pickCol) ColorPickerDialog("Цвет папки", color, false, onPick = { color = it; pickCol = false }, onDismiss = { pickCol = false })
}
@Composable
fun FolderEditDialog(folder: Folder?, onSave: (String, String, String, Boolean) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    val c = LocalBlColors.current; var name by remember { mutableStateOf(folder?.name ?: "") }
    var color by remember { mutableStateOf(folder?.color ?: FolderColorPresets.first()) }
    var pin by remember { mutableStateOf("") }; var removePin by remember { mutableStateOf(false) }; var pickCol by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, containerColor = c.surface, titleContentColor = c.text,
        title = { Text(if (folder == null) "Новая папка" else "Папка") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Название") }, singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { FolderColorPresets.forEach { hex ->
                Box(Modifier.size(26.dp).clip(CircleShape).background(parseHexColor(hex))
                    .border(if (color == hex) 2.dp else 0.dp, c.text, CircleShape).clickable { color = hex })
                TextButton({ pickCol = true }) { Text("Свой", fontSize = 11.sp) }
            } }
            OutlinedTextField(pin, { pin = it; removePin = false }, label = { Text("PIN-защита (необяз.)") }, singleLine = true)
            if (folder?.pinHash?.isNotEmpty() == true) Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(removePin, { removePin = it }); Text("Убрать защиту", color = c.danger, fontSize = 13.sp)
            }
            if (onDelete != null) TextButton(onDelete) { Text("Удалить папку", color = c.danger) }
        } },
        confirmButton = { Button({ onSave(name, color, pin, removePin) }) { Text("Сохранить") } },
        dismissButton = { TextButton(onDismiss) { Text("Отмена") } })
    if (pickCol) ColorPickerDialog("Цвет папки", color, false, onPick = { color = it; pickCol = false }, onDismiss = { pickCol = false })
}
@Composable
fun FolderPickerDialog(folders: List<Folder>, title: String, onPick: (String?) -> Unit, onDismiss: () -> Unit) {
    val c = LocalBlColors.current
    AlertDialog(onDismissRequest = onDismiss, containerColor = c.surface, titleContentColor = c.text, title = { Text(title) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton({ onPick(null) }, Modifier.fillMaxWidth()) { Text("Без папки", color = c.text) }
            folders.forEach { f -> TextButton({ onPick(f.id) }, Modifier.fillMaxWidth()) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(parseHexColor(f.color))); Spacer(Modifier.width(8.dp))
                Text(f.name, color = c.text, modifier = Modifier.weight(1f))
            } }
        } }, dismissButton = { TextButton(onDismiss) { Text("Отмена") } }, confirmButton = {})
}
@Composable
fun SyncDialog(cfg: SyncConfig, syncing: Boolean, onSave: (SyncConfig) -> Unit, onSyncNow: () -> Unit, onDismiss: () -> Unit) {
    val c = LocalBlColors.current; var url by remember(cfg.url) { mutableStateOf(cfg.url.ifBlank { "https://blik.lol/notes_sync.php" }) }; var showKey by remember { mutableStateOf(false) }
    var key by remember(cfg.key) { mutableStateOf(cfg.key) }; var auto by remember { mutableStateOf(cfg.autoSync) }
    val fmt = remember { SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()) }
    AlertDialog(onDismissRequest = onDismiss, containerColor = c.surface, titleContentColor = c.text, title = { Text("Облачная синхронизация") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(url, { url = it }, label = { Text("URL (notes_sync.php)") }, singleLine = true)
            OutlinedTextField(key, { key = it }, label = { Text("Ключ синхронизации") }, singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(), trailingIcon = { TextButton({ showKey = !showKey }) { Text(if (showKey) "Скрыть" else "Показать", fontSize = 11.sp) } })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Автосинхронизация", modifier = Modifier.weight(1f), color = c.text); Switch(auto, { auto = it })
            }
            if (cfg.lastSyncAt > 0) Text("Последняя: ${fmt.format(Date(cfg.lastSyncAt))}", color = c.textMuted, fontSize = 12.sp)
            Button({ onSave(cfg.copy(url = url, key = key, autoSync = auto)); onSyncNow() }, enabled = !syncing, modifier = Modifier.fillMaxWidth()) {
                Text(if (syncing) "Синхронизация..." else "Синхронизировать сейчас")
            }
        } },
        confirmButton = { Button({ onSave(cfg.copy(url = url, key = key, autoSync = auto)); onDismiss() }) { Text("Сохранить") } },
        dismissButton = { TextButton(onDismiss) { Text("Закрыть") } })
}
@Composable
fun BackupDialog(
    pickedInfo: Pair<String, String>?, onExportJson: () -> Unit,
    onPickJson: () -> Unit, onConfirmImport: () -> Unit, onDismiss: () -> Unit
) {
    val c = LocalBlColors.current
    AlertDialog(onDismissRequest = onDismiss, containerColor = c.surface, titleContentColor = c.text,
        title = { Text("Бэкап (.json v2)") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onExportJson, modifier = Modifier.fillMaxWidth()) { Text("Экспортировать все заметки (.json)") }
            OutlinedButton(onPickJson, modifier = Modifier.fillMaxWidth()) { Text("Выбрать файл .json для импорта") }
            if (pickedInfo != null) {
                Surface(color = c.surfaceAlt, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Файл: ${pickedInfo.first}", color = c.text, fontSize = 13.sp)
                        Text("Размер: ${pickedInfo.second}", color = c.textMuted, fontSize = 12.sp)
                        Button(onConfirmImport, modifier = Modifier.fillMaxWidth()) { Text("Импортировать") }
                    }
                }
            }
        } },
        confirmButton = { TextButton(onDismiss) { Text("Закрыть") } })
}
