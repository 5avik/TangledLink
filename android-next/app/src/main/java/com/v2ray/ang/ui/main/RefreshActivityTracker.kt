package com.v2ray.ang.ui.main

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal class RefreshActivityTracker {
    private val active = MutableStateFlow(0)
    val count = active.asStateFlow()

    suspend fun track(block: suspend () -> Unit) {
        active.update { it + 1 }
        try {
            block()
        } finally {
            active.update { it - 1 }
        }
    }
}
