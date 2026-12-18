package com.v2ray.ang.handler

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.multiprocess.RemoteWorkManager
import androidx.work.WorkerParameters
import com.v2ray.ang.AppConfig
import com.v2ray.ang.R
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Entity(primaryKeys = ["owner", "id"])
data class Announcement(
    val owner: String,
    val id: String,
    val title: String,
    val body: String,
    val received: Long,
    val expires: Long,
    val read: Boolean = false,
    val delivered: Boolean = false,
)

@Dao
interface AnnouncementDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(items: List<Announcement>)

    @Query("SELECT * FROM Announcement WHERE owner = '' OR owner = :owner ORDER BY received DESC, id LIMIT 100")
    fun history(owner: String): Flow<List<Announcement>>

    @Query("UPDATE Announcement SET read = 1 WHERE owner = :owner AND id = :id")
    suspend fun markRead(owner: String, id: String)

    @Query("SELECT * FROM Announcement WHERE owner = :owner AND delivered = 0 AND read = 0 AND expires > :now ORDER BY received DESC LIMIT 10")
    suspend fun pending(owner: String, now: Long): List<Announcement>

    @Query("UPDATE Announcement SET delivered = 1 WHERE owner = :owner AND id = :id AND delivered = 0 AND read = 0")
    suspend fun claim(owner: String, id: String): Int

    @Query("DELETE FROM Announcement WHERE expires < :cutoff AND received < :cutoff")
    suspend fun prune(cutoff: Long)
}

@Database(entities = [Announcement::class], version = 1, exportSchema = false)
abstract class AnnouncementDatabase : RoomDatabase() {
    abstract fun announcements(): AnnouncementDao
}

@Singleton
class Announcements @Inject constructor(@ApplicationContext private val context: Context) {
    private val dao by lazy {
        Room.databaseBuilder(context, AnnouncementDatabase::class.java, "announcements.db")
            .enableMultiInstanceInvalidation().build().announcements()
    }
    private val refreshLock = Mutex()
    private val client = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    fun history(account: String?): Flow<List<Announcement>> = dao.history(account.orEmpty())

    suspend fun markRead(items: List<Announcement>) {
        val account = currentAccount()
        items.filter { it.owner.isEmpty() || it.owner == account }.forEach { dao.markRead(it.owner, it.id) }
    }

    fun schedule() {
        val request = PeriodicWorkRequestBuilder<AnnouncementWorker>(30, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        RemoteWorkManager.getInstance(context).enqueueUniquePeriodicWork("tngl-announcements", ExistingPeriodicWorkPolicy.KEEP, request)
    }

    suspend fun refresh(): Boolean = refreshLock.withLock {
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis() / 1000
            val token = TnglSessionStore.token()
            val account = currentAccount()
            val publicOk = fetchAndStore("", null, now)
            val personalOk = if (token != null && account != null) fetchAndStore(account, token, now) else true
            dao.prune(now - TimeUnit.DAYS.toSeconds(90))
            deliver("", now)
            if (account != null && token != null && currentAccount() == account && TnglSessionStore.token() == token) {
                deliver(account, now)
            }
            publicOk && personalOk
        }
    }

    private fun currentAccount(): String? =
        MmkvManager.decodeSubscription(AppConfig.TNGL_SUB_ID)?.remarks?.trim()?.takeIf(String::isNotEmpty)

    private suspend fun fetchAndStore(owner: String, token: String?, now: Long): Boolean {
        return try {
            val path = if (token == null) "/v1/announcements" else "/v1/announcements/personal"
            val request = Request.Builder().url(TnglAuthClient.BASE_URL + path)
                .apply { if (token != null) header("Authorization", "Bearer $token") }
                .build()
            val items = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return false
                val source = response.body.source()
                if (source.request(128 * 1024L + 1)) return false
                val entries = JSONObject(source.readUtf8()).getJSONArray("announcements")
                (0 until minOf(entries.length(), 30)).mapNotNull { index ->
                    val entry = entries.optJSONObject(index) ?: return@mapNotNull null
                    val id = entry.optString("id")
                    val title = entry.optString("title").trim()
                    val body = entry.optString("body").trim()
                    val expires = entry.optLong("expires_at")
                    if (!id.matches(NoticeId) || title.length !in 1..80 || body.length !in 1..600 || expires <= now)
                        return@mapNotNull null
                    Announcement(owner, id, title, body, now, expires)
                }
            }
            if (token != null && (token != TnglSessionStore.token() || currentAccount() != owner)) return false
            dao.insert(items)
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IOException) {
            false
        } catch (_: org.json.JSONException) {
            false
        }
    }

    private suspend fun deliver(owner: String, now: Long) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED) return
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= 26) {
            val system = context.getSystemService(NotificationManager::class.java)
            system.createNotificationChannel(NotificationChannel(
                Channel, context.getString(R.string.next_notices), NotificationManager.IMPORTANCE_DEFAULT,
            ))
            if (system.getNotificationChannel(Channel)?.importance == NotificationManager.IMPORTANCE_NONE) return
        }
        dao.pending(owner, now).forEach { item ->
            if (dao.claim(item.owner, item.id) != 0) {
                val notification = NotificationCompat.Builder(context, Channel)
                    .setSmallIcon(R.drawable.ic_tngl_status)
                    .setContentTitle(item.title)
                    .setContentText(item.body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(item.body))
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setAutoCancel(true)
                    .build()
                try {
                    manager.notify("announcement:${item.owner}:${item.id}", 0, notification)
                } catch (_: SecurityException) {
                }
            }
        }
    }

    private companion object {
        val NoticeId = Regex("[0-9a-fA-F]{32}")
        const val Channel = "tngl_announcements"
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface AnnouncementWorkerDependencies {
    fun announcements(): Announcements
}

class AnnouncementWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val dependencies = EntryPointAccessors.fromApplication(applicationContext, AnnouncementWorkerDependencies::class.java)
        return if (dependencies.announcements().refresh()) Result.success() else Result.retry()
    }
}
