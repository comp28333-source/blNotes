package com.blnotes.app
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.runtime.*
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.*
import com.blnotes.app.security.SecurityManager
import com.blnotes.app.ui.screens.*
import com.blnotes.app.ui.theme.BlNotesTheme
import kotlinx.coroutines.*

class MainActivity : FragmentActivity() {
    private lateinit var vm: NotesViewModel
    private var pendingText = ""; private var pendingImgCb: ((String) -> Unit)? = null
    private var pendingBackupUri: Uri? = null
    private val pickedBackupState = mutableStateOf<Pair<String, String>?>(null)

    private val expJson = registerForActivityResult(CreateDocument("application/json")) { uri ->
        uri ?: return@registerForActivityResult
        lifecycleScope.launch(Dispatchers.IO) {
            val data = vm.exportBackupJson()
            contentResolver.openOutputStream(uri)?.use { it.write(data.toByteArray()) }
            withContext(Dispatchers.Main) { Toast.makeText(this@MainActivity, "Бэкап сохранён", Toast.LENGTH_SHORT).show() }
        }
    }
    private val expTxt = registerForActivityResult(CreateDocument("text/plain")) { uri ->
        uri ?: return@registerForActivityResult
        lifecycleScope.launch(Dispatchers.IO) { contentResolver.openOutputStream(uri)?.use { it.write(pendingText.toByteArray()) } }
    }
    private val pickBackup = registerForActivityResult(OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult; pendingBackupUri = uri
        var name = "backup.json"; var sz = "—"
        contentResolver.query(uri, null, null, null, null)?.use { c -> if (c.moveToFirst()) {
            c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = c.getString(it) }
            c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 }?.let { sz = "${c.getLong(it) / 1024} КБ" }
        } }
        pickedBackupState.value = name to sz
    }
    private val pickImg = registerForActivityResult(GetContent()) { uri ->
        uri ?: return@registerForActivityResult; vm.pickTableBgImage(uri) { p -> pendingImgCb?.invoke(p) }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        vm = ViewModelProvider(this)[NotesViewModel::class.java]
        val canBio = SecurityManager.canUseBiometrics(this)
        lifecycle.addObserver(LifecycleEventObserver { _, ev -> if (ev == Lifecycle.Event.ON_STOP) vm.lockAllOnBackground() })
        setContent {
            val prefs by vm.uiPrefs.collectAsState(); val activeId by vm.activeNoteId.collectAsState()
            val toast by vm.toastMsg.collectAsState(); val picked by pickedBackupState
            LaunchedEffect(toast) { toast?.let { Toast.makeText(this@MainActivity, it, Toast.LENGTH_SHORT).show(); vm.clearToast() } }
            BackHandler(enabled = activeId != null) { vm.closeNote() }
            BlNotesTheme(prefs.theme) {
                if (activeId == null) MainScreen(vm, canBio, { t, ok -> SecurityManager.authenticate(this, t, ok) { Toast.makeText(this, it, Toast.LENGTH_SHORT).show() } },
                    { expJson.launch("blNotes_backup.json") }, { pickBackup.launch(arrayOf("application/json", "*/*")) }, picked,
                    { val u = pendingBackupUri; if (u != null) lifecycleScope.launch(Dispatchers.IO) {
                        val raw = contentResolver.openInputStream(u)?.bufferedReader()?.use { it.readText() } ?: ""
                        vm.importBackupJson(raw); pendingBackupUri = null; pickedBackupState.value = null
                    } }, { pendingBackupUri = null; pickedBackupState.value = null })
                else EditorScreen(vm, { t, s -> pendingText = s; expTxt.launch("$t.txt") },
                    { t, s -> pendingText = s; expTxt.launch("$t.csv") },
                    { txt -> startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, txt) }, "Поделиться")) },
                    { cb -> pendingImgCb = cb; pickImg.launch("image/*") })
            }
        }
    }
}
