package com.lensai.app.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lensai.app.AppViewModel
import com.lensai.app.BuildConfig
import com.lensai.app.R
import com.lensai.app.settings.Prefs
import com.lensai.app.storage.captureTarget
import com.lensai.app.ui.navigation.Screen
import com.lensai.app.ui.components.MessageBar
import com.lensai.app.ui.screens.EditorScreen
import com.lensai.app.ui.screens.HistoryScreen
import com.lensai.app.ui.screens.HomeScreen
import com.lensai.app.ui.screens.SettingsScreen
import com.lensai.app.ui.screens.TextPageScreen
import kotlinx.coroutines.delay

@Composable
fun AppRoot(vm: AppViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { vm.openImage(it) }
    }

    var captureUri by remember { mutableStateOf<Uri?>(null) }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) captureUri?.let { vm.openImage(it) }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            val pair = captureTarget(context)
            captureUri = pair.second
            takePicture.launch(pair.second)
        } else {
            vm.showMessage(context.getString(R.string.permission_needed), true)
        }
    }
    // Some OEM pickers (XOS among them) hand back a media uri whose read grant does not
    // cover the provider that owns it, so the app also asks for the media permission up front.
    val mediaPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // Whatever he answers, the picker still opens: its own grant may be enough.
        pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            Prefs.setSaveFolder(context, uri.toString())
            vm.showMessage(context.getString(R.string.done))
        }
    }

    fun launchPicker() {
        pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    fun launchPickerWithAccess() {
        val permission = if (android.os.Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        val granted = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        if (granted) launchPicker() else mediaPermission.launch(permission)
    }

    fun launchCamera() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            val pair = captureTarget(context)
            captureUri = pair.second
            takePicture.launch(pair.second)
        } else {
            cameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(Unit) {
        val intent = activity?.intent
        if (BuildConfig.DEBUG && intent?.getBooleanExtra("open_sample", false) == true) {
            // Debug builds only: the emulator run opens the bundled sample without the picker.
            vm.openSampleFromAssets()
            return@LaunchedEffect
        }
        val data = intent?.data
        if (data != null) vm.openImage(data)
    }

    LaunchedEffect(state.message) {
        if (state.message != null) {
            // an error stays long enough to read and screenshot
            delay(if (state.messageIsError) 9000 else 3800)
            vm.clearMessage()
        }
    }

    BackHandler(enabled = true) {
        if (!vm.back()) activity?.finish()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Box(Modifier.weight(1f)) {
                when (state.screen) {
                    Screen.Home -> HomeScreen(vm, state, onPickImage = { launchPickerWithAccess() }, onCamera = { launchCamera() })
                    Screen.Editor -> EditorScreen(vm, state)
                    Screen.History -> HistoryScreen(vm, state)
                    Screen.Settings -> SettingsScreen(vm, onChooseFolder = { folderPicker.launch(null) })
                    Screen.About -> TextPageScreen(
                        title = stringResource(R.string.about),
                        body = stringResource(R.string.about_body),
                        onBack = { vm.back() },
                    )
                    Screen.Privacy -> TextPageScreen(
                        title = stringResource(R.string.privacy),
                        body = stringResource(R.string.privacy_body),
                        onBack = { vm.back() },
                    )
                }
            }
            state.message?.let { message ->
                MessageBar(text = message, isError = state.messageIsError)
            }
        }
    }
}
