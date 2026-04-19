package com.fieldexplorer.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fieldexplorer.AppContainer
import com.fieldexplorer.ui.theme.FieldExplorerTheme
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecapScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun recapScreenShowsGlobalFieldExplorerHeader() {
        val container = AppContainer(composeRule.activity)

        runBlocking {
            container.settingsRepository.setDisplayName("Novianto Syahmud")
        }

        composeRule.setContent {
            FieldExplorerTheme {
                RecapScreen(
                    container = container,
                    onOpenEdit = { _, _ -> },
                )
            }
        }

        composeRule.onNodeWithText("Field Explorer").assertIsDisplayed()
        composeRule.onNodeWithText("Rekap Temuan").assertIsDisplayed()
    }
}
