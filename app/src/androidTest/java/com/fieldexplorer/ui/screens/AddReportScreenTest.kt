package com.fieldexplorer.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fieldexplorer.AppContainer
import com.fieldexplorer.domain.model.PhotoKind
import com.fieldexplorer.ui.theme.FieldExplorerTheme
import kotlinx.coroutines.runBlocking
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AddReportScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun initialPhotoKindShowsPhotoSourceDialogAndCanBeDismissed() {
        val container = AppContainer(composeRule.activity)

        composeRule.setContent {
            FieldExplorerTheme {
                AddReportScreen(
                    container = container,
                    initialPhotoKind = PhotoKind.BEFORE_MAIN,
                    onSaved = {},
                )
            }
        }

        composeRule.onNodeWithText("Field Explorer").assertIsDisplayed()
        composeRule.onNodeWithText("Tambah Foto").assertIsDisplayed()
        composeRule.onNodeWithText("GALERI").assertIsDisplayed()
        composeRule.onNodeWithText("KAMERA").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Tutup popup pilih foto").assertIsDisplayed().performClick()
        assertTrue(composeRule.onAllNodesWithText("Tambah Foto").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun blockFieldIsHiddenWhenNoDatasetHasBeenImported() {
        val container = AppContainer(composeRule.activity)

        runBlocking {
            container.datasetRepository.clearImportedDataset()
        }

        composeRule.setContent {
            FieldExplorerTheme {
                AddReportScreen(
                    container = container,
                    onSaved = {},
                )
            }
        }

        assertTrue(composeRule.onAllNodesWithText("Blok Temuan").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun blockStackIsShownWhenDatasetHasBeenImported() {
        val container = AppContainer(composeRule.activity)

        runBlocking {
            container.datasetRepository.clearImportedDataset()
            val csvFile = File(composeRule.activity.cacheDir, "dataset-block-stack.csv").apply {
                writeText(
                    """
                    Unit,Divisi,Komplek,Blok,Luas,Jumlah Pokok
                    SMSE,SMSE3,SMSE14D49,P31,21.27,2651
                    SMSE,SMSE3,SMSE14D49,P32,21.27,2651
                    SMSE,SMSE3,SMSE14D49,P33,21.27,2651
                    SMSE,SMSE3,SMSE14D49,Q31,21.27,2651
                    SMSE,SMSE3,SMSE14D49,Q32,21.27,2651
                    """.trimIndent(),
                )
            }
            container.datasetRepository.importDatasetFromUri(android.net.Uri.fromFile(csvFile))
        }

        composeRule.setContent {
            FieldExplorerTheme {
                AddReportScreen(
                    container = container,
                    onSaved = {},
                )
            }
        }

        composeRule.onNodeWithText("Blok Temuan").assertIsDisplayed()
        composeRule.onNodeWithText("P31").assertIsDisplayed()
        composeRule.onNodeWithText("P32").assertIsDisplayed()
        composeRule.onNodeWithText("P33").assertIsDisplayed()
        composeRule.onNodeWithText("Q31").assertIsDisplayed()
        composeRule.onNodeWithText("Q32").assertIsDisplayed()
    }
}
