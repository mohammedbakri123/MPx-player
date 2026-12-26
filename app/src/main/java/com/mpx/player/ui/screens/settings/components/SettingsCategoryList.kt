package com.mpx.player.ui.screens.settings.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.model.SettingCategory
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxSpaceL
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight

@Composable
fun SettingsCategoryList(
    categories: List<SettingCategory>,
    onSelectCategory: (String) -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(top = 8.dp, bottom = 40.dp),
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        // Distinct pill search trigger styled as an input surface rather than a settings card.
        item {
            val searchShape = RoundedCornerShape(24.dp)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MpxSpaceL)
                    .defaultMinSize(minHeight = 50.dp)
                    .clip(searchShape)
                    .mpxFocusHighlight(searchShape)
                    .clickable { onOpenSearch() },
                shape = searchShape,
                color = MpxTheme.colors.surfaceVariant,
                border = BorderStroke(MpxHairline, MpxTheme.colors.borderSubtle),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = null,
                        tint = MpxTheme.colors.textMuted,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        stringResource(R.string.pref_search_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MpxTheme.colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        item { SettingsSubheader(text = stringResource(R.string.pref_section_appearance), modifier = Modifier.padding(horizontal = MpxSpaceL)) }
        item {
            SettingsCategoryCard(
                categories = listOf("appearance", "layout", "tabs").mapNotNull { id -> categories.find { it.id == id } },
                onSelect = onSelectCategory,
            )
        }
        item { SettingsSubheader(text = stringResource(R.string.pref_section_playback), modifier = Modifier.padding(horizontal = MpxSpaceL)) }
        item {
            SettingsCategoryCard(
                categories = listOf("player", "music_player", "gestures", "pip").mapNotNull { id -> categories.find { it.id == id } },
                onSelect = onSelectCategory,
            )
        }
        item { SettingsSubheader(text = stringResource(R.string.pref_section_files), modifier = Modifier.padding(horizontal = MpxSpaceL)) }
        item {
            SettingsCategoryCard(
                categories = listOf("list").mapNotNull { id -> categories.find { it.id == id } },
                onSelect = onSelectCategory,
            )
        }
        item { SettingsSubheader(text = stringResource(R.string.pref_section_media), modifier = Modifier.padding(horizontal = MpxSpaceL)) }
        item {
            SettingsCategoryCard(
                categories = listOf("subtitle").mapNotNull { id -> categories.find { it.id == id } },
                onSelect = onSelectCategory,
            )
        }
        item { SettingsSubheader(text = stringResource(R.string.pref_section_advanced), modifier = Modifier.padding(horizontal = MpxSpaceL)) }
        item {
            SettingsCategoryCard(
                categories = listOf("advanced", "about").mapNotNull { id -> categories.find { it.id == id } },
                onSelect = onSelectCategory,
            )
        }
    }
}

@Composable
private fun SettingsCategoryCard(
    categories: List<SettingCategory>,
    onSelect: (String) -> Unit,
) {
    SettingsGroupCard(modifier = Modifier.padding(horizontal = MpxSpaceL)) {
        categories.forEachIndexed { index, category ->
            SettingsNavigationRow(
                title = category.title,
                subtitle = category.subtitle,
                icon = category.icon,
                onClick = { onSelect(category.id) },
            )
            if (index < categories.lastIndex) SettingsGroupDivider()
        }
    }
}
