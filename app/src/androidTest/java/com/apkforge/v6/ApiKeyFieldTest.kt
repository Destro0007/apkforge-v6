package com.apkforge.v6

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.apkforge.v6.ui.settings.ApiKeyField
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Regression test: the API key field must accept input when no key has been saved yet. */
class ApiKeyFieldTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun emptyFieldAcceptsTypedKeyAndSavesIt() {
        var saved: String? = null
        rule.setContent {
            ApiKeyField(
                label = "OpenRouter API Key",
                value = "",
                visible = true,
                onToggleVisibility = {},
                onSave = { saved = it },
                helpText = "help"
            )
        }
        rule.onNodeWithText("OpenRouter API Key").performTextInput("sk-or-v1-abc123")
        rule.onNodeWithText("Save Key").assertIsEnabled()
        rule.onNodeWithText("Save Key").performClick()
        assertEquals("sk-or-v1-abc123", saved)
    }
}
