package dev.mnote.app.ui.settings

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.mnote.app.kernel.KernelService
import dev.mnote.app.recognition.MathRecognitionService
import dev.mnote.app.settings.DataStoreSettingsRepository
import dev.mnote.core.kernel.MockMathKernel
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KernelSettingsUiTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun kernelRequiresConsentAndRunsDiagnostic() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(context.cacheDir, "kernel-settings-${System.nanoTime()}.preferences_pb")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { file }
        )
        val repository = DataStoreSettingsRepository(dataStore)
        val kernelService = KernelService(
            kernelFactory = { MockMathKernel(id = "fake") },
            dispatcher = Dispatchers.Unconfined
        )
        try {
            composeTestRule.setContent {
                SettingsScreen(
                    repository = repository,
                    mathRecognitionService = NoRecognitionService,
                    kernelService = kernelService,
                    onBack = {}
                )
            }

            composeTestRule.onNodeWithTag("kernel-enabled-switch")
                .performScrollTo()
                .assertIsOff()
                .performClick()
            composeTestRule.onNodeWithTag("kernel-consent-confirm").performClick()
            composeTestRule.waitUntil(5_000) {
                runCatching {
                    composeTestRule.onNodeWithTag("kernel-enabled-switch").assertIsOn()
                }.isSuccess
            }
            composeTestRule.onNodeWithTag("kernel-diagnostic-button")
                .performScrollTo()
                .performClick()
            composeTestRule.waitUntil(5_000) {
                runCatching {
                    composeTestRule.onNodeWithTag("kernel-diagnostic-result").assertExists()
                }.isSuccess
            }
            composeTestRule.onNodeWithTag("kernel-diagnostic-result")
                .assertTextContains("fake", substring = true)

            composeTestRule.onNodeWithTag("kernel-enabled-switch")
                .performScrollTo()
                .performClick()
            composeTestRule.waitUntil(5_000) {
                runCatching {
                    composeTestRule.onNodeWithTag("kernel-enabled-switch").assertIsOff()
                }.isSuccess
            }
        } finally {
            scope.cancel()
            file.delete()
        }
    }

    private object NoRecognitionService : MathRecognitionService {
        override fun isModelInstalled(): Boolean = false

        override suspend fun downloadModel(onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit) = Unit

        override suspend fun recognize(bitmap: Bitmap): String = ""
    }
}
