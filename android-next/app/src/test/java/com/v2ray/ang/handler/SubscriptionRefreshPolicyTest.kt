package com.v2ray.ang.handler

import com.v2ray.ang.dto.entities.SubscriptionItem
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class SubscriptionRefreshPolicyTest {
    private val now = 123456789L
    private val item = SubscriptionItem(remarks = "account", url = TnglAuthClient.SUBSCRIPTION_URL,
        autoUpdate = true, lastUpdated = now - 3_600_000L)

    @Test fun sixHourScheduleAndOneHourFreshness() {
        assertEquals(360L, SubscriptionRefreshPolicy.PERIOD_MINUTES)
        assertFalse(SubscriptionRefreshPolicy.due(item.copy(lastUpdated = now), now))
        assertFalse(SubscriptionRefreshPolicy.due(item, now - 1))
        assertTrue(SubscriptionRefreshPolicy.due(item, now))
        assertTrue(SubscriptionRefreshPolicy.due(item.copy(lastUpdated = -1), now))
        assertTrue(SubscriptionRefreshPolicy.due(item.copy(lastUpdated = now + 1), now))
    }

    @Test fun skipMissingDisabledAndUnrelatedSubscriptions() {
        assertFalse(SubscriptionRefreshPolicy.due(null, now))
        assertFalse(SubscriptionRefreshPolicy.due(item.copy(enabled = false), now))
        assertFalse(SubscriptionRefreshPolicy.due(item.copy(autoUpdate = false), now))
        assertFalse(SubscriptionRefreshPolicy.due(item.copy(url = "https://example.org"), now))
        assertFalse(SubscriptionRefreshPolicy.due(item.copy(remarks = ""), now))
    }

    @Test fun rejectLateResponseAfterLogoutLoginOrNewerRefresh() {
        assertTrue(SubscriptionRefreshPolicy.sameSubscription(item, item.copy()))
        assertFalse(SubscriptionRefreshPolicy.sameSubscription(item, null))
        assertFalse(SubscriptionRefreshPolicy.sameSubscription(item, item.copy(addedTime = item.addedTime + 1)))
        assertFalse(SubscriptionRefreshPolicy.sameSubscription(item, item.copy(remarks = "other")))
        assertFalse(SubscriptionRefreshPolicy.sameSubscription(item, item.copy(lastUpdated = now)))
        assertFalse(SubscriptionRefreshPolicy.sameSubscription(item, item.copy(autoUpdate = false)))
    }
}
