package com.fieldexplorer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fieldexplorer.domain.model.PhotoKind
import com.fieldexplorer.importexport.FIELD_EXPLORER_ARCHIVE_EXTENSION
import com.fieldexplorer.importexport.extractArchiveUri
import com.fieldexplorer.importexport.isFieldExplorerArchive
import com.fieldexplorer.location.ForegroundLocationService
import com.fieldexplorer.ui.navigation.FieldExplorerApp
import com.fieldexplorer.ui.navigation.FieldExplorerRoute
import com.fieldexplorer.ui.theme.FieldExplorerTheme
import kotlinx.coroutines.launch
import android.provider.OpenableColumns

class MainActivity : ComponentActivity() {
    private var lastHandledImportToken: String? = null
    private var launchRequest: LaunchRequest? by mutableStateOf(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lastHandledImportToken = savedInstanceState?.getString(STATE_LAST_HANDLED_IMPORT_TOKEN)
        maybeStartForegroundLocationService()
        handleArchiveIntent(intent)
        if (savedInstanceState == null) {
            launchRequest = consumeLaunchRequest(intent)
        }
        val app = application as FieldExplorerApplication
        setContent {
            FieldExplorerRoot(
                container = app.container,
                launchRequest = launchRequest,
            )
        }
    }

    override fun onResume() {
        super.onResume()
        maybeStartForegroundLocationService()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleArchiveIntent(intent)
        launchRequest = consumeLaunchRequest(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_LAST_HANDLED_IMPORT_TOKEN, lastHandledImportToken)
    }

    private fun maybeStartForegroundLocationService() {
        val hasLocationPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
        if (hasLocationPermission) {
            ForegroundLocationService.start(this)
        }
    }

    private fun handleArchiveIntent(intent: Intent?) {
        val archiveUri = intent?.extractArchiveUri() ?: return
        if (!shouldHandleArchiveIntent(intent, archiveUri)) return
        val token = buildString {
            append(intent.action.orEmpty())
            append('|')
            append(intent.type.orEmpty())
            append('|')
            append(archiveUri)
        }
        if (token == lastHandledImportToken) return
        lastHandledImportToken = token

        val app = application as FieldExplorerApplication
        lifecycleScope.launch {
            runCatching {
                if ((intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0) {
                    contentResolver.takePersistableUriPermission(
                        archiveUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
            }
            runCatching {
                app.container.importService.importArchive(archiveUri)
            }.onSuccess { importedCount ->
                Toast.makeText(
                    this@MainActivity,
                    "Import selesai: $importedCount laporan dipulihkan.",
                    Toast.LENGTH_LONG,
                ).show()
            }.onFailure { error ->
                lastHandledImportToken = null
                Toast.makeText(
                    this@MainActivity,
                    error.message ?: "File .fex gagal dibuka.",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    private fun shouldHandleArchiveIntent(
        intent: Intent,
        archiveUri: android.net.Uri,
    ): Boolean {
        if (archiveUri.isFieldExplorerArchive(intent.type)) return true
        val displayName = resolveDisplayName(archiveUri)?.lowercase().orEmpty()
        if (displayName.endsWith(FIELD_EXPLORER_ARCHIVE_EXTENSION)) return true
        return intent.type in setOf("application/octet-stream", "application/zip") &&
            (intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_VIEW)
    }

    private fun resolveDisplayName(uri: android.net.Uri): String? =
        runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex >= 0 && cursor.moveToFirst()) {
                        cursor.getString(nameIndex)
                    } else {
                        null
                    }
                }
        }.getOrNull()

    private fun consumeLaunchRequest(intent: Intent?): LaunchRequest? {
        val request = LaunchRequest(
            photoKind = intent?.getStringExtra(EXTRA_LAUNCH_PHOTO_KIND)
                ?.let { value -> runCatching { PhotoKind.valueOf(value) }.getOrNull() },
            route = intent?.getStringExtra(EXTRA_OPEN_ROUTE),
        ).takeIf { it.photoKind != null || !it.route.isNullOrBlank() }

        intent?.removeExtra(EXTRA_LAUNCH_PHOTO_KIND)
        intent?.removeExtra(EXTRA_OPEN_ROUTE)
        return request
    }

    companion object {
        const val EXTRA_LAUNCH_PHOTO_KIND = "launch_photo_kind"
        const val EXTRA_OPEN_ROUTE = "open_route"
        private const val STATE_LAST_HANDLED_IMPORT_TOKEN = "state_last_handled_import_token"

        fun createGalleryIntent(context: android.content.Context): Intent =
            Intent(context, MainActivity::class.java).apply {
                putExtra(EXTRA_OPEN_ROUTE, FieldExplorerRoute.Gallery.route)
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
    }
}

data class LaunchRequest(
    val photoKind: PhotoKind? = null,
    val route: String? = null,
    val token: Long = System.nanoTime(),
)

@Composable
private fun FieldExplorerRoot(
    container: AppContainer,
    launchRequest: LaunchRequest? = null,
) {
    val settings by container.settingsRepository.appSettings.collectAsStateWithLifecycle(
        initialValue = com.fieldexplorer.domain.model.AppSettings(darkMode = false),
    )
    FieldExplorerTheme(useDarkTheme = settings.darkMode) {
        FieldExplorerApp(
            container = container,
            launchRequest = launchRequest,
        )
    }
}
