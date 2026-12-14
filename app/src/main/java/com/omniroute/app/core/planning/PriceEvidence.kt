package com.omniroute.app.core.planning

/** A verified POI or a working external link says nothing about its price. */
internal enum class PriceEvidence(val label: String) {
    Unknown("价格待核实"), Estimate("预算参考"), Published("来源标价")
}

internal fun priceEvidence(
    lodging: Boolean, status: String?, estimated: Boolean, provider: String?, observedAt: String?,
): PriceEvidence {
    val state = status?.trim()?.lowercase()
    return when {
        lodging || state in setOf("unknown", "stale", "unavailable", "expired") -> PriceEvidence.Unknown
        estimated || state == "estimated" -> PriceEvidence.Estimate
        state in setOf("verified", "official", "verified_official_price", "confirmed") &&
            !provider.isNullOrBlank() && !observedAt.isNullOrBlank() -> PriceEvidence.Published
        else -> PriceEvidence.Unknown
    }
}

internal val RouteNode.evidence: PriceEvidence
    get() = priceEvidence(isHotel, if (trust == "stale" || trust == "unknown") trust else priceStatus,
        isEstimated, sourceLabel, observedAt)

internal fun RouteNode.costForDisplay(): String? = when {
    isHotel -> "房价待核实"
    costEstimate.isBlank() -> null
    evidence == PriceEvidence.Unknown -> evidence.label
    else -> "${evidence.label} · $costEstimate"
}
