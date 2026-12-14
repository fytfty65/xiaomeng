package com.omniroute.app.feature.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omniroute.app.R
import com.omniroute.app.core.network.dto.CandidateDto
import com.omniroute.app.core.ui.theme.EditionSurface
import com.omniroute.app.core.ui.theme.FolioSerif
import com.omniroute.app.core.ui.theme.spatialIsland
import com.omniroute.app.feature.auth.BrandOrange
import com.omniroute.app.feature.auth.ErrorBg
import com.omniroute.app.feature.auth.ErrorFg
import com.omniroute.app.feature.auth.Ink
import com.omniroute.app.feature.auth.InlineBanner
import com.omniroute.app.feature.auth.Muted

/**
 * 「先选怎么去」步骤：出发地 → 目的地的城际交通候选。
 *
 * <p>候选由网关统一排序（契合度 × 价格）；票价拿不到时如实标「未核实」，
 * 并给出「查价」跳转，避免把估算讲成确定价。
 */
@Composable
internal fun TransportChoiceContent(
    origin: String,
    destination: String,
    startDate: String,
    options: List<CandidateDto>,
    loading: Boolean,
    error: String?,
    selectedId: String?,
    onSelect: (String) -> Unit,
    onRetry: () -> Unit,
    onConfirm: () -> Unit,
    onSkip: () -> Unit,
) {
    // 外层规划页已经提供纵向滚动，这里只负责内容排版，避免嵌套滚动崩溃。
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        // 顶部导航已经显示「选择怎么去」，这里用出发地 → 目的地做页首，避免重复标题。
        Text(
            text = buildString {
                append(origin.ifBlank { "—" })
                append("  →  ")
                append(destination.ifBlank { "—" })
            },
            color = Ink,
            fontSize = 28.sp,
            lineHeight = 38.sp,
            fontFamily = FolioSerif,
        )
        if (startDate.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(text = startDate, color = Muted, fontSize = 13.sp)
        }
        Spacer(Modifier.height(16.dp))

        when {
            loading -> Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .spatialIsland()
                    .padding(vertical = 26.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = BrandOrange,
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.plan_transport_loading), color = Muted, fontSize = 13.sp)
            }

            error != null -> Column {
                InlineBanner(text = error, bg = ErrorBg, fg = ErrorFg, icon = Icons.Filled.Warning)
                Spacer(Modifier.height(10.dp))
                TransportRetryRow(onRetry = onRetry, onSkip = onSkip)
            }

            options.isEmpty() -> Column(Modifier.fillMaxWidth().spatialIsland().padding(18.dp)) {
                Text(stringResource(R.string.plan_transport_empty), color = Muted, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                TransportRetryRow(onRetry = onRetry, onSkip = onSkip)
            }

            else -> {
                Text(
                    stringResource(R.string.plan_transport_select_hint),
                    color = Muted,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(10.dp))
                options.forEach { option ->
                    TransportOptionCard(
                        option = option,
                        selected = option.id == selectedId,
                        onSelect = { onSelect(option.id) },
                    )
                    Spacer(Modifier.height(10.dp))
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onSkip) {
                        Text(stringResource(R.string.plan_transport_skip), color = Muted, fontSize = 13.sp)
                    }
                    Spacer(Modifier.weight(1f))
                    Surface(
                        onClick = onConfirm,
                        color = BrandOrange,
                        shape = RoundedCornerShape(5.dp),
                    ) {
                        Text(
                            stringResource(R.string.plan_transport_confirm) + "  →",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun TransportRetryRow(onRetry: () -> Unit, onSkip: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onSkip) {
            Text(stringResource(R.string.plan_transport_skip), color = Muted, fontSize = 13.sp)
        }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onRetry) {
            Text(stringResource(R.string.plan_transport_retry), color = BrandOrange, fontSize = 13.sp)
        }
    }
}

@Composable
private fun TransportOptionCard(
    option: CandidateDto,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        color = EditionSurface,
        shape = shape,
        modifier = Modifier
            .fillMaxWidth()
            .border(if (selected) 2.dp else 1.dp, if (selected) BrandOrange else Color.White.copy(alpha = 0.14f), shape)
            .clip(shape)
            .clickable(onClick = onSelect),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = option.name,
                    color = Ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = priceText(option),
                    color = if (option.price > 0) BrandOrange else Muted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (option.durationMinutes > 0) {
                    Text(
                        stringResource(
                            R.string.plan_transport_duration,
                            option.durationMinutes / 60,
                            option.durationMinutes % 60,
                        ),
                        color = Muted,
                        fontSize = 12.sp,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                val tags = option.tags.orEmpty().filter { it.isNotBlank() }
                if (tags.isNotEmpty()) {
                    Text(tags.joinToString(" · "), color = Muted, fontSize = 12.sp)
                }
                Spacer(Modifier.weight(1f))
                if (selected) {
                    Box(
                        modifier = Modifier
                            .background(BrandOrange, CircleShape)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text("已选", color = Color.White, fontSize = 10.sp)
                    }
                }
            }
            val reason = option.reasons.orEmpty().firstOrNull { it.isNotBlank() }
            if (reason != null) {
                Spacer(Modifier.height(6.dp))
                Text(reason, color = Muted, fontSize = 12.sp)
            }
            if (option.price <= 0) {
                val url = option.verificationUrl?.takeIf { it.startsWith("http") }
                    ?: option.bookingUrl?.takeIf { it.startsWith("http") }
                if (url != null) {
                    PriceCheckLink(url)
                }
            }
        }
    }
}

@Composable
private fun PriceCheckLink(url: String) {
    val uriHandler = LocalUriHandler.current
    TextButton(
        onClick = { runCatching { uriHandler.openUri(url) } },
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
    ) {
        Text(stringResource(R.string.plan_transport_check_price) + "  ↗", color = BrandOrange, fontSize = 12.sp)
    }
}

private fun priceText(option: CandidateDto): String {
    if (option.price > 0) return "¥${option.price.toInt()}/人"
    // 估算价优先展示区间（本身就是 ¥200–500/人 这种可直接感知的花销），
    // 只有连区间都没有时才退到「区间估算 / 暂无可核实价格」这类状态文案。
    val range = option.priceRange
    if (!range.isNullOrBlank() && range != "未提供") return range
    val label = option.priceLabel
    if (!label.isNullOrBlank()) return label
    return "票价未核实"
}
