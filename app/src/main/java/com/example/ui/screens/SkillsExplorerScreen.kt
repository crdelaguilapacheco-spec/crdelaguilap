package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ClipboardHelper
import com.example.model.GeminiSkillInfo
import com.example.model.SearchUiState
import com.example.ui.components.CliCommandBuilderCard
import com.example.ui.components.HeroBannerCard
import com.example.ui.components.SearchGroundingSection
import com.example.ui.components.SkillDetailCard

@Composable
fun SkillsExplorerScreen(
    skills: List<GeminiSkillInfo>,
    skillFilterQuery: String,
    selectedSkill: GeminiSkillInfo,
    queryText: String,
    searchState: SearchUiState,
    onSkillFilterChange: (String) -> Unit,
    onSelectSkill: (GeminiSkillInfo) -> Unit,
    onQueryChange: (String) -> Unit,
    onRunSearch: (String?) -> Unit,
    onResearchSkill: () -> Unit,
    onCopiedMessage: (String) -> Unit,
    onAnimateDemo: (GeminiSkillInfo) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val copiedNotice = stringResource(R.string.copied_to_clipboard)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                HeroBannerCard()
            }

            item {
                CliCommandBuilderCard(
                    selectedSkill = selectedSkill,
                    onSelectSkill = onSelectSkill,
                    onCopyCommand = { cmd ->
                        val copied = ClipboardHelper.copyText(
                            context = context,
                            label = "Comando CLI Gemini",
                            text = cmd
                        ) || runCatching {
                            clipboardManager.setText(AnnotatedString(cmd))
                            true
                        }.getOrDefault(false)
                        onCopiedMessage(
                            if (copied) copiedNotice else "No se pudo copiar al portapapeles."
                        )
                    },
                    onResearchSkill = onResearchSkill,
                    onAnimateDemo = onAnimateDemo
                )
            }

            item {
                SearchGroundingSection(
                    queryText = queryText,
                    searchState = searchState,
                    onQueryChange = onQueryChange,
                    onRunSearch = onRunSearch,
                    onStatusMessage = onCopiedMessage
                )
            }

            item {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.skills_catalog_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    OutlinedTextField(
                        value = skillFilterQuery,
                        onValueChange = onSkillFilterChange,
                        placeholder = { Text(stringResource(R.string.skill_filter_hint)) },
                        shape = RoundedCornerShape(14.dp),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.FilterList,
                                contentDescription = null
                            )
                        },
                        trailingIcon = {
                            if (skillFilterQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { onSkillFilterChange("") },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("clear_skill_filter_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Clear,
                                        contentDescription = stringResource(R.string.clear_filter)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("skill_filter_input")
                    )
                }
            }

            if (skills.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.empty_skills_message),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = { onSkillFilterChange("") },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("reset_skill_filter_button")
                            ) {
                                Text(stringResource(R.string.clear_filter))
                            }
                        }
                    }
                }
            } else {
                items(skills, key = { it.id }) { skill ->
                    SkillDetailCard(
                        skill = skill,
                        isSelected = skill.id == selectedSkill.id,
                        onSelect = { onSelectSkill(skill) },
                        onCopySample = { cmd ->
                            val copied = ClipboardHelper.copyText(
                                context = context,
                                label = "Comando CLI Gemini",
                                text = cmd
                            ) || runCatching {
                                clipboardManager.setText(AnnotatedString(cmd))
                                true
                            }.getOrDefault(false)
                            onCopiedMessage(
                                if (copied) copiedNotice else "No se pudo copiar al portapapeles."
                            )
                        },
                        onAnimateDemo = onAnimateDemo,
                        modifier = Modifier.animateItem()
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
