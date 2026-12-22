package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme

@Composable
private fun LocaleTransitionPreview(
    themeMode: String,
    initialLanguageTag: String,
    targetLanguageTag: String,
    showTransition: Boolean
) {
    GebetaBirrTheme(themeMode = themeMode) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            if (showTransition) {
                GebetaLocaleTransitionPreviewContainer(
                    initialLanguageTag = initialLanguageTag,
                    targetLanguageTag = targetLanguageTag,
                    modifier = Modifier.fillMaxSize(),
                    content = { languageTag -> LanguageSelectorPreviewContent(languageTag) }
                )
            } else {
                GebetaLocaleTransitionContainer(
                    languageTag = targetLanguageTag,
                    modifier = Modifier.fillMaxSize(),
                    content = { languageTag -> LanguageSelectorPreviewContent(languageTag) }
                )
            }
        }
    }
}

@Composable
private fun LanguageSelectorPreviewContent(languageTag: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = stringResource(R.string.settings),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.language),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                GebetaLanguageToggle(
                    selectedLanguageTag = languageTag,
                    onLanguageSelected = {},
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Preview(name = "English active · Light", showBackground = true, widthDp = 380, heightDp = 260)
@Composable
private fun EnglishLanguageLightPreview() {
    LocaleTransitionPreview("light", "en", "en", showTransition = false)
}

@Preview(name = "English active · Dark", showBackground = true, widthDp = 380, heightDp = 260)
@Composable
private fun EnglishLanguageDarkPreview() {
    LocaleTransitionPreview("dark", "en", "en", showTransition = false)
}

@Preview(name = "Amharic active · Light", showBackground = true, widthDp = 380, heightDp = 260)
@Composable
private fun AmharicLanguageLightPreview() {
    LocaleTransitionPreview("light", "am", "am", showTransition = false)
}

@Preview(name = "Amharic active · Dark", showBackground = true, widthDp = 380, heightDp = 260)
@Composable
private fun AmharicLanguageDarkPreview() {
    LocaleTransitionPreview("dark", "am", "am", showTransition = false)
}

@Preview(name = "Mid-transition · Light", showBackground = true, widthDp = 380, heightDp = 260)
@Composable
private fun MidTransitionLightPreview() {
    LocaleTransitionPreview("light", "en", "am", showTransition = true)
}

@Preview(name = "Mid-transition · Dark", showBackground = true, widthDp = 380, heightDp = 260)
@Composable
private fun MidTransitionDarkPreview() {
    LocaleTransitionPreview("dark", "en", "am", showTransition = true)
}
