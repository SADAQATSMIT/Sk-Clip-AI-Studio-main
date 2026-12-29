package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.PlanTier
import com.example.data.model.StudioLanguage
import com.example.data.model.UserProfile
import com.example.data.model.VoiceStyle
import com.example.ui.components.LanguageSelectorRow
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.NeonGradientButton
import com.example.ui.components.SkBrandLogoBadge
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.StatusError
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import java.util.Locale

@Composable
fun SettingsScreen(
    profile: UserProfile?,
    userEmail: String,
    onSaveSettings: (
        displayName: String,
        defaultSourceLang: StudioLanguage,
        defaultTargetLang: StudioLanguage,
        preferredVoice: VoiceStyle,
        autoCaptionsEnabled: Boolean,
        speechRate: Double
    ) -> Unit,
    onOpenPlans: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var displayName by remember(profile?.displayName) { mutableStateOf(profile?.displayName ?: "SK Creator") }
    var sourceLang by remember(profile?.defaultSourceLang) { mutableStateOf(profile?.sourceLanguage ?: StudioLanguage.ENGLISH) }
    var targetLang by remember(profile?.defaultTargetLang) { mutableStateOf(profile?.targetLanguage ?: StudioLanguage.URDU) }
    var voiceStyle by remember(profile?.preferredVoice) { mutableStateOf(profile?.voiceStyle ?: VoiceStyle.STUDIO_PRO) }
    var autoCaptions by remember(profile?.autoCaptionsEnabled) { mutableStateOf(profile?.autoCaptionsEnabled ?: true) }
    var speechRate by remember(profile?.speechRate) { mutableDoubleStateOf(profile?.speechRate ?: 1.0) }
    val plan = profile?.planTier ?: PlanTier.FREE

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "User Settings",
                style = MaterialTheme.typography.headlineLarge,
                color = Color.White
            )
        }

        // Account Card
        item {
            NeonGlassCard(modifier = Modifier.fillMaxWidth(), highlightBorder = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    SkBrandLogoBadge(size = 56.dp)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(displayName, style = MaterialTheme.typography.titleLarge, color = Color.White)
                        Text(
                            userEmail.ifBlank { profile?.email.orEmpty() }.ifBlank { "Google Account Connected" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                        Text(
                            text = if (plan == PlanTier.PREMIUM) "Premium Studio Active" else "Free Plan (5 min max)",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (plan == PlanTier.PREMIUM) ElectricCyan else ElectricPurple
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenPlans,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ElectricPurple.copy(alpha = 0.6f)),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.WorkspacePremium, contentDescription = null, tint = ElectricPurple, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Plans", color = ElectricPurple)
                    }
                }
            }
        }

        // Studio Preferences
        item {
            NeonGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Creator Defaults", style = MaterialTheme.typography.titleLarge, color = Color.White)

                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it.take(80) },
                        label = { Text("Display name") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = NavyBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_name_input")
                    )

                    Text("Default Source Language", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    LanguageSelectorRow(selected = sourceLang, onSelect = { sourceLang = it })

                    Text("Default Target Language", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    LanguageSelectorRow(selected = targetLang, onSelect = { targetLang = it })

                    Text("Preferred Voice Persona", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        VoiceStyle.entries.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { style ->
                                    val selected = voiceStyle == style
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (selected) ElectricCyan.copy(alpha = 0.18f) else NavySurfaceElevated)
                                            .border(1.dp, if (selected) ElectricCyan else NavyBorder, RoundedCornerShape(12.dp))
                                            .clickable { voiceStyle = style }
                                            .padding(12.dp)
                                    ) {
                                        Text(
                                            text = style.displayName,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) ElectricCyan else Color.White,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto Captions", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                            Text("Enable subtitles by default on new projects", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                        }
                        Switch(
                            checked = autoCaptions,
                            onCheckedChange = { autoCaptions = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = ElectricCyan
                            ),
                            modifier = Modifier.testTag("settings_autocaptions_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Default TTS Speech Rate", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                        Text(String.format(Locale.US, "%.2fx", speechRate), style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                    }
                    Slider(
                        value = speechRate.toFloat().coerceIn(0.5f, 2.0f),
                        onValueChange = { speechRate = it.toDouble() },
                        valueRange = 0.5f..2.0f,
                        colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan, inactiveTrackColor = NavySurfaceElevated)
                    )

                    NeonGradientButton(
                        text = "Save Studio Settings",
                        icon = Icons.Filled.Save,
                        onClick = { onSaveSettings(displayName, sourceLang, targetLang, voiceStyle, autoCaptions, speechRate) },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "settings_save_btn"
                    )
                }
            }
        }

        // Sign Out
        item {
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("settings_sign_out_btn"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, StatusError.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = StatusError.copy(alpha = 0.12f),
                    contentColor = StatusError
                )
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Sign Out", fontWeight = FontWeight.Bold)
            }
        }
    }
}
