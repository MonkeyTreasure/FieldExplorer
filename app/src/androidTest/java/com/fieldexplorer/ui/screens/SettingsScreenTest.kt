package com.fieldexplorer.ui.screens

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fieldexplorer.AppContainer
import com.fieldexplorer.ui.theme.FieldExplorerTheme
import kotlinx.coroutines.runBlocking
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun userProfileShowsNameAndJobTitleWithoutEmailRow() {
        val container = AppContainer(composeRule.activity)

        runBlocking {
            container.datasetRepository.clearImportedDataset()
            container.settingsRepository.setDisplayName("Novianto Syahmud")
            container.settingsRepository.setJobTitle("Asisten Divisi")
        }

        composeRule.setContent {
            FieldExplorerTheme {
                SettingsScreen(
                    container = container,
                    onOpenRecap = {},
                )
            }
        }

        composeRule.onNodeWithText("Field Explorer").assertIsDisplayed()
        composeRule.onNodeWithText("USER PROFILE").assertIsDisplayed()
        composeRule.onNodeWithText("Novianto Syahmud").assertIsDisplayed()
        composeRule.onNodeWithText("Asisten Divisi").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("ahmad.s@fieldexplorer.io").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("profile-display-name-input").assertIsDisplayed().assert(hasSetTextAction())
        composeRule.onNodeWithTag("profile-job-title-input").assertIsDisplayed().assert(hasSetTextAction())
        composeRule.onNodeWithTag("profile-display-name-input-edit-button").assertIsDisplayed()
        composeRule.onNodeWithTag("profile-job-title-input-edit-button").assertIsDisplayed()
    }

    @Test
    fun dataManagementShowsUploadStateWhenNoDataset() {
        val container = AppContainer(composeRule.activity)

        runBlocking {
            container.datasetRepository.clearImportedDataset()
            container.settingsRepository.setDisplayName("")
            container.settingsRepository.setJobTitle("")
        }

        composeRule.setContent {
            FieldExplorerTheme {
                SettingsScreen(
                    container = container,
                    onOpenRecap = {},
                )
            }
        }

        composeRule.onNodeWithText("DATA MANAGEMENT").assertIsDisplayed()
        composeRule.onNodeWithText("Upload Data Blok").assertIsDisplayed()
        composeRule.onNodeWithText("Upload Dataset").assertIsDisplayed()
        composeRule.onNodeWithText("Download Template CSV").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("ACTIVE DATASET").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun dataManagementShowsActiveDatasetAndDeleteButton() {
        val container = AppContainer(composeRule.activity)

        runBlocking {
            container.datasetRepository.clearImportedDataset()
            val csvFile = File(composeRule.activity.cacheDir, "dataset-block-test.csv").apply {
                writeText(
                    """
                    Unit,Divisi,Komplek,Blok,Luas,Jumlah Pokok
                    SMSE,SMSE3,SMSE14D49,P33,21.27,2651
                    """.trimIndent(),
                )
            }
            container.datasetRepository.importDatasetFromUri(Uri.fromFile(csvFile))
        }

        composeRule.setContent {
            FieldExplorerTheme {
                SettingsScreen(
                    container = container,
                    onOpenRecap = {},
                )
            }
        }

        composeRule.onNodeWithText("ACTIVE DATASET").assertIsDisplayed()
        composeRule.onNodeWithText("dataset-block-test.csv").assertIsDisplayed()
        composeRule.onNodeWithText("Update Dataset").assertIsDisplayed()
        composeRule.onNodeWithTag("delete-active-dataset-button").assertIsDisplayed()
    }
}
