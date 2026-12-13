package it.privacyshield.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import it.privacyshield.R
import it.privacyshield.domain.model.AppPreferences
import it.privacyshield.domain.model.EntityCategory
import it.privacyshield.domain.model.GlobalRule
import it.privacyshield.domain.model.GlobalRuleType
import it.privacyshield.engine.LocalSlmStatus

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RulesScreen(
    rules: List<GlobalRule>,
    preferences: AppPreferences,
    slmStatus: LocalSlmStatus,
    onAddRule: (String, GlobalRuleType, EntityCategory) -> Unit,
    onDeleteRule: (String) -> Unit,
    onDateShiftingChange: (Boolean, Int) -> Unit,
    onCustomCategoriesChange: (Set<EntityCategory>) -> Unit,
    onRefreshSlm: () -> Unit
) {
    var newTerm by remember { mutableStateOf("") }
    var newType by remember { mutableStateOf(GlobalRuleType.BLACKLIST) }
    var newCategory by remember { mutableStateOf(EntityCategory.CUSTOM) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = stringResource(R.string.rules_title),
            style = MaterialTheme.typography.headlineMedium
        )

        // Local Gemma SLM Status Card
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = stringResource(R.string.rules_slm_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onRefreshSlm) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.rules_slm_cd_refresh))
                    }
                }
                Text(
                    text = if (slmStatus.modelPresent) {
                        stringResource(R.string.rules_slm_active, slmStatus.modelFileName.orEmpty())
                    } else {
                        stringResource(R.string.rules_slm_fallback)
                    },
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = slmStatus.expectedDirectory,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Blacklist / Whitelist Creation Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.rules_bw_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    GlobalRuleType.entries.forEachIndexed { idx, type ->
                        SegmentedButton(
                            selected = newType == type,
                            onClick = { newType = type },
                            shape = SegmentedButtonDefaults.itemShape(idx, GlobalRuleType.entries.size)
                        ) {
                            Text(
                                stringResource(
                                    if (type == GlobalRuleType.BLACKLIST) R.string.rules_blacklist else R.string.rules_whitelist
                                )
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = newTerm,
                    onValueChange = { newTerm = it },
                    label = { Text(stringResource(R.string.rules_term_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rules_term_input")
                )
                if (newType == GlobalRuleType.BLACKLIST) {
                    Text(stringResource(R.string.rules_blacklist_cat), style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            EntityCategory.CUSTOM,
                            EntityCategory.PERSONA,
                            EntityCategory.AZIENDA,
                            EntityCategory.INDIRIZZO,
                            EntityCategory.RUOLO,
                            EntityCategory.API_KEY_TOKEN
                        ).forEach { cat ->
                            FilterChip(
                                selected = newCategory == cat,
                                onClick = { newCategory = cat },
                                label = { Text(stringResource(cat.shortBadgeRes)) }
                            )
                        }
                    }
                }
                Button(
                    onClick = {
                        onAddRule(newTerm, newType, newCategory)
                        newTerm = ""
                    },
                    enabled = newTerm.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rules_add_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.padding(3.dp))
                    Text(stringResource(R.string.rules_add_btn))
                }
            }
        }

        // Active Rules List
        if (rules.isEmpty()) {
            Text(
                text = stringResource(R.string.rules_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                rules.forEach { rule ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rule.term,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (rule.type == GlobalRuleType.BLACKLIST) {
                                        stringResource(R.string.rules_item_blacklist, stringResource(rule.category.shortBadgeRes))
                                    } else {
                                        stringResource(R.string.rules_item_whitelist)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (rule.type == GlobalRuleType.BLACKLIST) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.tertiary
                                    }
                                )
                            }
                            IconButton(onClick = { onDeleteRule(rule.id) }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.rules_cd_delete),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }

        // Date Shifting Configuration
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(
                                stringResource(R.string.rules_dateshift_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                stringResource(R.string.rules_dateshift_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = preferences.dateShiftingEnabled,
                        onCheckedChange = { onDateShiftingChange(it, preferences.dateShiftDays) },
                        modifier = Modifier.testTag("rules_dateshift_switch")
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(7, 14, 30, 90).forEach { days ->
                        FilterChip(
                            selected = preferences.dateShiftDays == days,
                            onClick = { onDateShiftingChange(preferences.dateShiftingEnabled, days) },
                            label = { Text(stringResource(R.string.rules_dateshift_days_fmt, days)) }
                        )
                    }
                }
            }
        }

        // Custom Preset Categories
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.rules_custom_cats_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                EntityCategory.entries.forEach { cat ->
                    val checked = cat in preferences.customCategories
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { isChecked ->
                                val next = if (isChecked) {
                                    preferences.customCategories + cat
                                } else {
                                    preferences.customCategories - cat
                                }
                                onCustomCategoriesChange(next)
                            }
                        )
                        Column {
                            Text(stringResource(cat.extendedLabelRes), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                stringResource(cat.shortBadgeRes),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
