package com.example.gnssmonitor.presentation.telemetry

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.gnssmonitor.R
import com.example.gnssmonitor.domain.model.SpoofingDetectionResult
import com.example.gnssmonitor.domain.model.SpoofingRiskLevel
import com.example.gnssmonitor.domain.model.SpoofingTrigger

private val GreenNormal = Color(0xFF2E7D32)
private val OrangeSuspicious = Color(0xFFE65100)
private val RedHighRisk = Color(0xFFC62828)

@Composable
fun SpoofingDetectorCard(
    spoofingResult: SpoofingDetectionResult,
    modifier: Modifier = Modifier
) {
    val riskColor = when (spoofingResult.riskLevel) {
        SpoofingRiskLevel.NORMAL -> GreenNormal
        SpoofingRiskLevel.SUSPICIOUS -> OrangeSuspicious
        SpoofingRiskLevel.HIGH_RISK -> RedHighRisk
    }

    val riskTitle = when (spoofingResult.riskLevel) {
        SpoofingRiskLevel.NORMAL -> stringResource(R.string.risk_normal)
        SpoofingRiskLevel.SUSPICIOUS -> stringResource(R.string.risk_suspicious)
        SpoofingRiskLevel.HIGH_RISK -> stringResource(R.string.risk_high_risk)
    }

    val riskDesc = when (spoofingResult.riskLevel) {
        SpoofingRiskLevel.NORMAL -> stringResource(R.string.desc_risk_normal)
        SpoofingRiskLevel.SUSPICIOUS -> stringResource(R.string.desc_risk_suspicious)
        SpoofingRiskLevel.HIGH_RISK -> stringResource(R.string.desc_risk_high_risk)
    }

    val riskIcon = when (spoofingResult.riskLevel) {
        SpoofingRiskLevel.NORMAL -> Icons.Rounded.GppGood
        SpoofingRiskLevel.SUSPICIOUS -> Icons.Rounded.GppMaybe
        SpoofingRiskLevel.HIGH_RISK -> Icons.Rounded.GppBad
    }

    val cardModifier = if (spoofingResult.riskLevel != SpoofingRiskLevel.NORMAL) {
        modifier.fillMaxWidth().border(1.5.dp, riskColor, RoundedCornerShape(16.dp))
    } else {
        modifier.fillMaxWidth()
    }

    Card(
        modifier = cardModifier,
        colors = CardDefaults.cardColors(
            containerColor = riskColor.copy(alpha = if (spoofingResult.riskLevel == SpoofingRiskLevel.NORMAL) 0.06f else 0.12f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(riskColor.copy(alpha = 0.25f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = riskIcon,
                            contentDescription = null,
                            tint = riskColor,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = stringResource(R.string.title_spoofing_detector),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.fmt_spoofing_status, riskTitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = riskColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Surface(
                    color = riskColor,
                    shape = RoundedCornerShape(8.dp),
                    tonalElevation = 2.dp
                ) {
                    Text(
                        text = riskTitle,
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Text(
                text = riskDesc,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (spoofingResult.activeTriggers.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.lbl_active_triggers, spoofingResult.activeTriggers.size),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = riskColor
                )

                spoofingResult.activeTriggers.forEach { trigger ->
                    TriggerCard(trigger = trigger)
                }
            }
        }
    }
}

@Composable
private fun TriggerCard(trigger: SpoofingTrigger) {
    val trigColor = when (trigger.severity) {
        SpoofingRiskLevel.NORMAL -> GreenNormal
        SpoofingRiskLevel.SUSPICIOUS -> OrangeSuspicious
        SpoofingRiskLevel.HIGH_RISK -> RedHighRisk
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = trigColor.copy(alpha = 0.15f)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(trigger.titleResId),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = trigColor
                )
                trigger.detailMessage?.let { detail ->
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.labelSmall,
                        color = trigColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Text(
                text = stringResource(trigger.descriptionResId),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
