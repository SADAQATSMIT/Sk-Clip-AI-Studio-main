package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.PlanTier
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.NeonGradientButton
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StudioBrushes
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary

@Composable
fun PlansScreen(
    currentPlan: PlanTier,
    onSelectPlan: (PlanTier) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Pricing & Plans",
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White
                )
                Text(
                    text = "Choose your SK Clip AI Studio tier. Plan changes sync immediately to your account (preview toggle — no payment charged).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )
            }
        }

        // Free Plan Card
        item {
            val isActive = currentPlan == PlanTier.FREE
            NeonGlassCard(
                modifier = Modifier.fillMaxWidth(),
                highlightBorder = isActive
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Free Plan", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                            Text("$0 / month", style = MaterialTheme.typography.titleMedium, color = ElectricCyan)
                        }
                        if (isActive) ActivePlanBadge()
                    }
                    PlanFeatureRow("Videos up to 5 minutes", ElectricCyan)
                    PlanFeatureRow("Automatic and manual clipping (up to 3 clips)", ElectricCyan)
                    PlanFeatureRow("English, Urdu & Hindi translation preview", ElectricCyan)
                    PlanFeatureRow("AI voice-over script & playback", ElectricCyan)
                    PlanFeatureRow("Basic captions & SRT export", ElectricCyan)

                    if (!isActive) {
                        OutlinedButton(
                            onClick = { onSelectPlan(PlanTier.FREE) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("select_free_plan_btn"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, NavyBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary)
                        ) {
                            Text("Switch to Free Plan")
                        }
                    }
                }
            }
        }

        // Premium Plan Card
        item {
            val isActive = currentPlan == PlanTier.PREMIUM
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(StudioBrushes.premiumBannerGradient)
                    .border(1.5.dp, ElectricCyan.copy(alpha = 0.7f), RoundedCornerShape(22.dp))
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.WorkspacePremium, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(28.dp))
                            Column {
                                Text("Premium Studio", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                                Text("$19 / month (preview)", style = MaterialTheme.typography.titleMedium, color = ElectricCyan)
                            }
                        }
                        if (isActive) ActivePlanBadge()
                    }

                    PlanFeatureRow("Videos longer than 5 minutes (up to 4 hours)", Color.White)
                    PlanFeatureRow("Full video English, Urdu & Hindi translation", Color.White)
                    PlanFeatureRow("Full AI voice-over dubbing script workflows", Color.White)
                    PlanFeatureRow("Advanced manual editing & 1:1 Square preset", Color.White)
                    PlanFeatureRow("Multiple / unlimited highlight clips per project", Color.White)
                    PlanFeatureRow("Advanced Neon Glow, Karaoke & Cinema captions", Color.White)

                    Spacer(Modifier.height(4.dp))

                    if (isActive) {
                        OutlinedButton(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, StatusSuccess.copy(alpha = 0.7f))
                        ) {
                            Text("Premium Studio Active", color = StatusSuccess, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        NeonGradientButton(
                            text = "Activate Premium Studio (Preview)",
                            icon = Icons.Filled.WorkspacePremium,
                            onClick = { onSelectPlan(PlanTier.PREMIUM) },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "select_premium_plan_btn"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivePlanBadge() {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(StatusSuccess.copy(alpha = 0.2f))
            .border(1.dp, StatusSuccess, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text("ACTIVE", style = MaterialTheme.typography.labelSmall, color = StatusSuccess)
    }
}

@Composable
private fun PlanFeatureRow(text: String, tint: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = tint)
    }
}
