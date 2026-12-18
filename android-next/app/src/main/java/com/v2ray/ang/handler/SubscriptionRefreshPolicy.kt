package com.v2ray.ang.handler

import com.v2ray.ang.dto.entities.SubscriptionItem

internal object SubscriptionRefreshPolicy {
    const val PERIOD_MINUTES = 6L * 60
    const val FRESH_MS = 60L * 60 * 1000

    fun due(item: SubscriptionItem?, now: Long): Boolean {
        if (item == null || !item.enabled || !item.autoUpdate ||
            item.url != TnglAuthClient.SUBSCRIPTION_URL || item.remarks.isBlank()) return false
        return item.lastUpdated <= 0 || item.lastUpdated > now || now - item.lastUpdated >= FRESH_MS
    }

    fun sameSubscription(before: SubscriptionItem, current: SubscriptionItem?): Boolean =
        current != null && current.enabled && current.autoUpdate &&
            before.url == current.url && before.remarks == current.remarks &&
            before.addedTime == current.addedTime && before.lastUpdated == current.lastUpdated
}
