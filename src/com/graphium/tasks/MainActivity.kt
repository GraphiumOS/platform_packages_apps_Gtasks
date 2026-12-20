package com.graphium.tasks

import android.Manifest
import android.app.KeyguardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.SystemClock
import android.provider.OpenableColumns
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.graphium.tasks.data.Export
import com.graphium.tasks.data.dbFromJson
import com.graphium.tasks.data.toJsonString
import com.graphium.tasks.logic.Filter
import com.graphium.tasks.logic.SmartView
import com.graphium.tasks.model.Attachment
import com.graphium.tasks.model.Db
import com.graphium.tasks.system.Sync
import com.graphium.tasks.ui.AppRoot
import com.graphium.tasks.ui.AppState
import com.graphium.tasks.ui.GraphiumTasksTheme
import com.graphium.tasks.ui.HostActions
import com.graphium.tasks.ui.LockScreen
import com.graphium.tasks.ui.Notice
import com.graphium.tasks.ui.Tab
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_IMPORT = 20 * 1024 * 1024

class MainActivity : ComponentActivity(), HostActions {
    private val app: AppState by viewModels()
    private var locked by mutableStateOf(false)
    private var prompting = false

    private val createJson = registerForActivityResult(CreateDocument("application/json")) { write(it) { db -> db.toJsonString() } }
    private val createCsv = registerForActivityResult(CreateDocument("text/csv")) { write(it, Export::csv) }
    private val createIcs = registerForActivityResult(CreateDocument("text/calendar")) { write(it, Export::ics) }
    private val openBackup = registerForActivityResult(OpenDocument()) { if (it != null) restore(it) }
    private val openAttachment = registerForActivityResult(OpenDocument()) { if (it != null) addAttachment(it) }
    private val askNotifications = registerForActivityResult(RequestPermission()) { Sync.refresh(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        locked = app.prefs.value.appLock && !unlockedRecently()
        if (savedInstanceState == null) {
            handle(intent)
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestNotifications()
            }
        }
        setContent {
            val settings by app.prefs.flow.collectAsStateWithLifecycle()
            GraphiumTasksTheme(settings) {
                if (locked) LockScreen(::unlock) else AppRoot(app, this)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        when (intent.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)?.let(::quickAddShared)
            Intent.ACTION_PROCESS_TEXT ->
                intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.let { quickAddShared(it.toString()) }
            ACTION_NEW -> app.openQuickAdd()
            ACTION_TODAY -> {
                app.page = null
                app.tab = Tab.TASKS
                app.filter = Filter(view = SmartView.TODAY)
            }
            ACTION_FOCUS -> {
                app.page = null
                app.tab = Tab.FOCUS
            }
            ACTION_OPEN -> {
                // Do not replace a task that is being edited.
                val task = app.store.db.value.task(intent.getLongExtra(EXTRA_ID, 0L))
                if (task != null && app.draft == null) app.edit(task)
            }
        }
    }

    /** Short shared text becomes the title; longer text goes into the notes. */
    private fun quickAddShared(text: String) {
        val clean = text.take(10_000).trim()
        if (clean.length <= 120 && '\n' !in clean) {
            app.openQuickAdd(clean)
        } else {
            app.edit(app.newTask().copy(title = clean.lineSequence().first().take(120), notes = clean))
        }
    }

    override fun onStart() {
        super.onStart()
        applyPrivacy()
        if (app.prefs.value.appLock && !unlockedRecently()) {
            locked = true
            unlock()
        }
    }

    override fun onStop() {
        super.onStop()
        if (!locked) lastSeen = SystemClock.elapsedRealtime()
    }

    /** A short grace period, so that file pickers and rotation do not ask again. */
    private fun unlockedRecently() = lastSeen != 0L && SystemClock.elapsedRealtime() - lastSeen < 30_000L

    private fun applyPrivacy() {
        if (app.prefs.value.appLock) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private fun authenticate(title: String, onSuccess: () -> Unit) {
        if (prompting) return
        prompting = true
        BiometricPrompt.Builder(this)
            .setTitle(title)
            .setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
            .build()
            .authenticate(
                CancellationSignal(),
                mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        prompting = false
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        prompting = false
                    }
                },
            )
    }

    private fun unlock() {
        // Without a screen lock there is nothing to check against.
        if (!getSystemService(KeyguardManager::class.java).isDeviceSecure) {
            locked = false
            return
        }
        authenticate("Unlock Tasks") {
            locked = false
            lastSeen = SystemClock.elapsedRealtime()
        }
    }

    override fun setAppLock(enabled: Boolean) {
        if (!getSystemService(KeyguardManager::class.java).isDeviceSecure) {
            app.notice = Notice("Set a screen lock first")
            return
        }
        authenticate(if (enabled) "Turn on app lock" else "Turn off app lock") {
            lastSeen = SystemClock.elapsedRealtime()
            app.prefs.update { it.copy(appLock = enabled) }
            applyPrivacy()
        }
    }

    override fun requestNotifications() = askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    override fun exportJson() = createJson.launch("tasks-backup-${LocalDate.now()}.json")
    override fun exportCsv() = createCsv.launch("tasks-${LocalDate.now()}.csv")
    override fun exportIcs() = createIcs.launch("tasks-${LocalDate.now()}.ics")
    override fun importJson() = openBackup.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
    override fun attach() = openAttachment.launch(arrayOf("*/*"))

    private fun write(uri: Uri?, content: (Db) -> String) {
        if (uri == null) return
        val db = app.store.db.value
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    checkNotNull(contentResolver.openOutputStream(uri, "wt")).use { it.write(content(db).toByteArray()) }
                }.isSuccess
            }
            app.notice = Notice(if (ok) "Saved" else "Could not save the file")
        }
    }

    private fun restore(uri: Uri) {
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = ByteArrayOutputStream()
                    checkNotNull(contentResolver.openInputStream(uri)).use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            bytes.write(buffer, 0, n)
                            require(bytes.size() <= MAX_IMPORT) { "File too large" }
                        }
                    }
                    dbFromJson(bytes.toString("UTF-8"))
                }
            }
            result
                .onSuccess { app.changed("Restored ${it.tasks.size} tasks", app.store.merge(it)) }
                .onFailure { app.notice = Notice("Not a Tasks backup") }
        }
    }

    private fun addAttachment(uri: Uri) {
        val draft = app.draft ?: return
        runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: "File"
        app.draft = draft.copy(attachments = draft.attachments + Attachment(name, uri.toString()))
    }

    companion object {
        const val ACTION_NEW = "com.graphium.tasks.NEW"
        const val ACTION_TODAY = "com.graphium.tasks.TODAY"
        const val ACTION_FOCUS = "com.graphium.tasks.FOCUS"
        const val ACTION_OPEN = "com.graphium.tasks.OPEN"
        const val EXTRA_ID = "id"

        /** Kept for the life of the process only, so a restart always asks again. */
        private var lastSeen = 0L
    }
}
