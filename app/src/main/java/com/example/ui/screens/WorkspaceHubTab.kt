package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.JarvisViewModel
import com.example.ui.theme.LocalJarvisPalette

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkspaceHubTab(viewModel: JarvisViewModel) {
    val palette = LocalJarvisPalette.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val inbox by viewModel.inboxItems.collectAsStateWithLifecycle()
    val agenda by viewModel.agendaItems.collectAsStateWithLifecycle()
    val workspaceResult by viewModel.workspaceResultText.collectAsStateWithLifecycle()
    val researchResult by viewModel.researchResultText.collectAsStateWithLifecycle()
    val busy by viewModel.isUtilityBusy.collectAsStateWithLifecycle()

    var pastedText by remember { mutableStateOf("") }
    var recipient by remember { mutableStateOf("") }
    var researchQuery by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Google Gmail & Calendar OAuth Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(palette.surface)
                    .border(1.dp, palette.border, MaterialTheme.shapes.medium)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("GMAIL & GOOGLE CALENDAR", style = MaterialTheme.typography.labelMedium, color = palette.accentPrimary)
                val connected = settings.googleAccessToken.isNotBlank()
                Text(
                    text = if (connected) "OAuth Active • Ready to summarize inbox & manage agenda."
                    else "Not connected yet. Add Google OAuth Client ID in Settings, or use the Paste/Polish fallback below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!connected) {
                        Button(
                            onClick = { viewModel.launchGoogleOAuth() },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg),
                            modifier = Modifier.height(44.dp).testTag("workspace_connect_oauth")
                        ) { Text("Connect Google") }
                    } else {
                        Button(
                            onClick = { viewModel.refreshInbox() },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg),
                            modifier = Modifier.height(44.dp)
                        ) { Text("Unread Inbox") }
                        OutlinedButton(onClick = { viewModel.refreshAgenda() }, modifier = Modifier.height(44.dp)) {
                            Text("Check Agenda", color = palette.accentPrimary)
                        }
                        OutlinedButton(onClick = { viewModel.disconnectGoogleOAuth() }, modifier = Modifier.height(44.dp)) {
                            Text("Disconnect", color = palette.textSecondary)
                        }
                    }
                }
                if (workspaceResult.isNotBlank()) {
                    Text(workspaceResult, style = MaterialTheme.typography.bodySmall, color = palette.accentPrimary)
                }
                inbox.forEach { email ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .background(palette.surfaceElevated)
                            .padding(10.dp)
                    ) {
                        Text(email.subject, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                        Text(email.from, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                        Text(email.snippet, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                }
                agenda.forEach { ev ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .background(palette.surfaceElevated)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(ev.summary, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary, modifier = Modifier.weight(1f))
                        Text(ev.startTime.take(16), style = MaterialTheme.typography.labelSmall, color = palette.accentPrimary)
                    }
                }
            }
        }

        // 2. Paste / Polish & Multi-Channel Composer (WhatsApp / Telegram / SMS / Email)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(palette.surface)
                    .border(1.dp, palette.border, MaterialTheme.shapes.medium)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("MESSAGE COMPOSER & PASTE SUMMARY", style = MaterialTheme.typography.labelMedium, color = palette.accentPrimary)
                OutlinedTextField(
                    value = recipient,
                    onValueChange = { recipient = it },
                    label = { Text("Recipient (phone / email, optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accentPrimary, unfocusedBorderColor = palette.border, focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary)
                )
                OutlinedTextField(
                    value = pastedText,
                    onValueChange = { pastedText = it },
                    label = { Text("Paste email/text to summarize or compose message") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accentPrimary, unfocusedBorderColor = palette.border, focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary)
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.summarizeAndDraftReply(pastedText) },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg),
                        modifier = Modifier.height(44.dp)
                    ) { Text("Summarize & Draft") }
                    listOf("WhatsApp", "Telegram", "SMS", "Email").forEach { ch ->
                        OutlinedButton(
                            onClick = { viewModel.launchComposerDeepLink(ch, recipient, pastedText.ifBlank { workspaceResult }) },
                            modifier = Modifier.height(44.dp)
                        ) { Text(ch, color = palette.accentPrimary) }
                    }
                }
            }
        }

        // 3. Information & Research Tools
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(palette.surface)
                    .border(1.dp, palette.border, MaterialTheme.shapes.medium)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("RESEARCH & LIVE UTILITIES", style = MaterialTheme.typography.labelMedium, color = palette.accentPrimary)
                OutlinedTextField(
                    value = researchQuery,
                    onValueChange = { researchQuery = it },
                    label = { Text("Topic, ticker (bitcoin, eth), or FX query") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = palette.accentPrimary, unfocusedBorderColor = palette.border, focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary)
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { viewModel.runWikipediaLookup(researchQuery.ifBlank { "Iron Man" }) }, modifier = Modifier.height(42.dp)) {
                        Text("Wikipedia", color = palette.accentPrimary)
                    }
                    OutlinedButton(onClick = { viewModel.runCryptoQuote(researchQuery.ifBlank { "bitcoin" }) }, modifier = Modifier.height(42.dp)) {
                        Text("Crypto Quote", color = palette.accentPrimary)
                    }
                    OutlinedButton(onClick = { viewModel.runFxConvert(100.0, "USD", "EUR") }, modifier = Modifier.height(42.dp)) {
                        Text("100 USD->EUR", color = palette.accentPrimary)
                    }
                    Button(
                        onClick = { viewModel.submitMessage("Deep research: ${researchQuery.ifBlank { "latest AI breakthroughs" }}") },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.voidBg),
                        modifier = Modifier.height(42.dp)
                    ) { Text("Deep Research") }
                }
                if (busy) {
                    Row {
                        CircularProgressIndicator(strokeWidth = 2.dp, color = palette.accentPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Querying live relay…", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                }
                if (researchResult.isNotBlank()) {
                    Text(researchResult, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                }
            }
        }
    }
}
