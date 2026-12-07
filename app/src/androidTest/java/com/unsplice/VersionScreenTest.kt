package com.unsplice

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test

class VersionScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun settingsShowInstalledAppVersion() {
        val context = compose.activity
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        openSettings()
        compose.onNodeWithText("Installed version v$version").performScrollTo().assertIsDisplayed()
    }

    @Test fun settingsOfferAManualUpdateCheck() {
        openSettings()
        compose.onNodeWithText("Check for updates").performScrollTo().assertIsDisplayed()
    }

    private fun openSettings() {
        compose.onNodeWithTag("library-more-actions").performClick()
        compose.onNodeWithTag("open-settings").performClick()
    }
}
