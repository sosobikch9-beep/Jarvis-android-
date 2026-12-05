package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.JarvisViewModel
import com.example.ui.theme.LocalJarvisPalette

@Composable
fun OrganizerScreen(
    viewModel: JarvisViewModel,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilterChip(
                selected = tabIndex == 0,
                onClick = { tabIndex = 0 },
                label = { Text("Field Notes") },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = palette.surface,
                    selectedContainerColor = palette.accentPrimary,
                    selectedLabelColor = palette.voidBg,
                    labelColor = palette.textSecondary
                ),
                modifier = Modifier.testTag("organizer_notes_tab")
            )
            FilterChip(
                selected = tabIndex == 1,
                onClick = { tabIndex = 1 },
                label = { Text("Directives (Tasks)") },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = palette.surface,
                    selectedContainerColor = palette.accentPrimary,
                    selectedLabelColor = palette.voidBg,
                    labelColor = palette.textSecondary
                ),
                modifier = Modifier.testTag("organizer_tasks_tab")
            )
        }

        if (tabIndex == 0) {
            NotesScreen(viewModel = viewModel, modifier = Modifier.weight(1f))
        } else {
            TasksScreen(viewModel = viewModel, modifier = Modifier.weight(1f))
        }
    }
}
