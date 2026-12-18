package com.v2ray.ang.ui.main

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import com.v2ray.ang.ui.compose.LocalMintMotion
import com.v2ray.ang.ui.compose.MintRefreshButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import com.v2ray.ang.dto.TrafficSnapshot
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.v2ray.ang.R
import com.v2ray.ang.ui.compose.desktopDark
import com.v2ray.ang.ui.compose.desktopShapes
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class DesktopConnectionTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun connectionControlFollowsDaemonStateAndPendingRequest() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val state = mutableStateOf(MainUiState(selectedGuid = "test"))
        val target = mutableStateOf<Boolean?>(null)
        val actions = mutableListOf<MainAction>()
        compose.setContent {
            MaterialTheme(colorScheme = desktopDark, shapes = desktopShapes) {
                ConnectionPage(state.value, target.value, null, false, {}, actions::add)
            }
        }
        compose.onNodeWithText(context.getString(R.string.next_disconnected)).assertExists()
        compose.onNodeWithText(context.getString(R.string.premium_connect)).assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(listOf(MainAction.ToggleService), actions)
            target.value = true
        }
        compose.onNodeWithText(context.getString(R.string.next_connecting)).assertExists()
        compose.onNodeWithText(context.getString(R.string.premium_connect)).assertIsNotEnabled()
        compose.runOnIdle {
            state.value = state.value.copy(isRunning = true)
            target.value = null
        }
        compose.onNodeWithText(context.getString(R.string.next_connected)).assertExists()
        compose.onNodeWithText(context.getString(R.string.premium_disconnect)).assertIsEnabled()
        compose.runOnIdle { target.value = false }
        compose.onNodeWithText(context.getString(R.string.next_disconnecting)).assertExists()
        compose.onNodeWithText(context.getString(R.string.premium_disconnect)).assertIsNotEnabled()
        compose.runOnIdle {
            state.value = state.value.copy(isRunning = false, connectionFailed = true)
            target.value = null
        }
        compose.onNodeWithText(context.getString(R.string.next_connection_error)).assertExists()
    }

    @Test
    fun refreshAnimationNeverResubmitsAndStopsWithTheRequest() {
        val label = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.premium_refresh)
        val busy = mutableStateOf(false)
        var requests = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme(colorScheme = desktopDark, shapes = desktopShapes) {
                CompositionLocalProvider(LocalMintMotion provides true) {
                    MintRefreshButton(label, busy.value) {
                        requests++
                        busy.value = true
                    }
                }
            }
        }
        compose.onNodeWithText(label).performClick()
        compose.mainClock.advanceTimeBy(1800)
        compose.onNodeWithText(label).assertIsNotEnabled()
        compose.runOnIdle {
            assertEquals(1, requests)
            busy.value = false
        }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText(label).assertIsEnabled()
        compose.runOnIdle { assertEquals(1, requests) }
    }

    @Test fun elapsedTimeKeepsControlsInPlace() = checkTimerLayout(1f)
    @Test fun elapsedTimeKeepsControlsInPlaceAtLargeFont() = checkTimerLayout(1.6f)

    private fun checkTimerLayout(scale: Float) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val state = mutableStateOf(MainUiState(isRunning = true, selectedGuid = "test"))
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                MaterialTheme(colorScheme = desktopDark, shapes = desktopShapes) {
                    ConnectionPage(state.value, null, null, false, {}, {})
                }
            }
        }
        fun top(id: Int) = compose.onNodeWithText(context.getString(id)).getUnclippedBoundsInRoot().top
        fun positions() = listOf(top(R.string.premium_disconnect), top(R.string.premium_server),
            top(R.string.next_choose_server), top(R.string.premium_refresh))
        val before = positions()
        val timer = context.getString(R.string.premium_elapsed, 123L, 4L, 5L)
        compose.onNodeWithText(timer).assertDoesNotExist()
        compose.runOnIdle {
            val sample = TrafficSnapshot("test", 500000000L, 443045000L, 0.0, 0.0, 0.0, 0.0)
            state.value = state.value.copy(traffic = TrafficUiState(latest = sample))
        }
        compose.onNodeWithText(timer).assertExists()
        assertEquals(before, positions())
        compose.runOnIdle { state.value = state.value.copy(traffic = TrafficUiState()) }
        compose.onNodeWithText(timer).assertDoesNotExist()
        assertEquals(before, positions())
    }
}
