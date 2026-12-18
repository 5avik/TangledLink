package com.v2ray.ang.ui.main

import android.content.Context
import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.v2ray.ang.handler.Announcement
import com.v2ray.ang.handler.Announcements
import com.v2ray.ang.ui.compose.ThemeManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

private val animationsKey = booleanPreferencesKey("animations")
private val Context.desktopPreferences by preferencesDataStore(
    name = "desktop_appearance",
    produceMigrations = {
        listOf(object : DataMigration<Preferences> {
            override suspend fun shouldMigrate(currentData: Preferences) = currentData[animationsKey] == null
            override suspend fun migrate(currentData: Preferences): Preferences =
                currentData.toMutablePreferences().apply {
                    this[animationsKey] = !ThemeManager.appearance.value.reduceEffects
                }
            override suspend fun cleanUp() = Unit
        })
    },
)

internal fun Context.mintAnimations() = desktopPreferences.data
        .map { it[animationsKey] ?: !ThemeManager.appearance.value.reduceEffects }
        .catch { if (it is IOException) emit(false) else throw it }

internal data class AnnouncementHistory(val owner: String? = null, val items: List<Announcement> = emptyList())

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@HiltViewModel
class DesktopViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val announcements: Announcements,
) : ViewModel() {
    private val preferences = context.desktopPreferences
    private val account = MutableStateFlow<String?>(null)
    private val _noticeError = MutableStateFlow(false)
    val noticeError = _noticeError.asStateFlow()
    internal val history = account.flatMapLatest { owner ->
        announcements.history(owner).map { AnnouncementHistory(owner, it) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AnnouncementHistory())
    val animations = context.mintAnimations()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    private val _settingsError = MutableStateFlow(false)
    val settingsError = _settingsError.asStateFlow()

    fun setAnimations(enabled: Boolean) {
        viewModelScope.launch {
            try {
                preferences.edit { it[animationsKey] = enabled }
                _settingsError.value = false
            } catch (_: IOException) {
                _settingsError.value = true
            }
        }
    }

    fun setAccount(login: String?) {
        account.value = login
    }

    fun markNoticesRead(items: List<Announcement>) {
        viewModelScope.launch { announcements.markRead(items) }
    }

    suspend fun pollNotices() {
        announcements.schedule()
        while (true) {
            _noticeError.value = !announcements.refresh()
            delay(30_000)
        }
    }
}
