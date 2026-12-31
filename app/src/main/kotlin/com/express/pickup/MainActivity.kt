package com.express.pickup

import android.Manifest
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.express.pickup.ui.AppViewModel
import com.express.pickup.ui.YiqujianApp
import kotlinx.coroutines.launch

/**
 * Pure offline native Compose + Miuix Activity. Requests zero network permissions.
 */
class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels()

    private val smsPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val canAskAgain = shouldShowRequestPermissionRationale(Manifest.permission.READ_SMS)
        viewModel.onSmsPermissionResult(granted = granted, canAskAgain = canAskAgain)
    }

    private val barcodePickerLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) viewModel.importBarcodeScreenshot(uri)
    }

    private val barcodeLegacyPickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) viewModel.importBarcodeScreenshot(uri)
    }

    private val illustrationPickerLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) viewModel.updateCustomIllustration(uri)
    }

    private val illustrationLegacyPickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) viewModel.updateCustomIllustration(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyEdgeToEdge()
        handleIncomingIntent(intent)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.requestSmsPermission.collect {
                    smsPermissionLauncher.launch(Manifest.permission.READ_SMS)
                }
            }
        }

        setContent {
            YiqujianApp(
                viewModel = viewModel,
                onPickBarcodeImage = ::launchBarcodePicker,
                onPickIllustrationImage = ::launchIllustrationPicker,
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        applyEdgeToEdge()
        PickupMessageStore.setListener {
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    viewModel.drainPendingMessages()
                }
            }
        }
        PickupNotificationService.ensureBoundOrScan(this)
        viewModel.refreshAutoImportStatus()
        viewModel.drainPendingMessages()
    }

    override fun onPause() {
        PickupMessageStore.setListener(null)
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && !isFinishing && !isDestroyed) {
            applyEdgeToEdge()
            viewModel.onAppFocused()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyEdgeToEdge()
    }

    private fun launchBarcodePicker() {
        try {
            barcodePickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        } catch (_: Throwable) {
            try {
                barcodeLegacyPickerLauncher.launch("image/*")
            } catch (_: Throwable) {
                // Ignore if no image picker is available on device.
            }
        }
    }

    private fun launchIllustrationPicker() {
        try {
            illustrationPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        } catch (_: Throwable) {
            try {
                illustrationLegacyPickerLauncher.launch("image/*")
            } catch (_: Throwable) {
                // Ignore if no image picker is available on device.
            }
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val mime = intent.type
        if (Intent.ACTION_SEND == intent.action && mime != null && mime.startsWith("text/")) {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            val sharedSubject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
            intent.removeExtra(Intent.EXTRA_TEXT)
            intent.removeExtra(Intent.EXTRA_SUBJECT)
            if (!sharedText.isNullOrBlank()) {
                PickupMessageStore.enqueue(
                    context = this,
                    source = "share",
                    app = "分享",
                    title = sharedSubject.orEmpty(),
                    text = sharedText,
                    timestamp = System.currentTimeMillis(),
                )
                viewModel.drainPendingMessages()
            }
        }
    }

    private fun applyEdgeToEdge() {
        val isDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val style = SystemBarStyle.auto(
            lightScrim = Color.TRANSPARENT,
            darkScrim = Color.TRANSPARENT,
            detectDarkMode = { res ->
                (res.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    Configuration.UI_MODE_NIGHT_YES
            },
        )
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = !isDark
            isAppearanceLightNavigationBars = !isDark
        }
    }
}
