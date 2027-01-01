package com.example.data.cache

import android.content.Context
import com.example.data.ReelItem
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONArray

object FirestoreCacheConfig {
    @Volatile
    private var configured = false

    private const val FIRESTORE_CACHE_SIZE_BYTES = 100L * 1024L * 1024L

    fun getConfiguredFirestore(): FirebaseFirestore? = runCatching {
        val db = FirebaseFirestore.getInstance()
        if (!configured) {
            synchronized(this) {
                if (!configured) {
                    val settings = FirebaseFirestoreSettings.Builder()
                        .setLocalCacheSettings(
                            PersistentCacheSettings.newBuilder()
                                .setSizeBytes(FIRESTORE_CACHE_SIZE_BYTES)
                                .build()
                        )
                        .build()
                    runCatching { db.firestoreSettings = settings }
                    configured = true
                }
            }
        }
        db
    }.getOrNull()
}

/**
 * Emits cached document immediately via Source.CACHE on Dispatchers.IO,
 * then streams real-time updates using MetadataChanges.INCLUDE without
 * wiping out cached state on empty initial cache responses.
 */
fun DocumentReference.cacheFirstSnapshots(): Flow<DocumentSnapshot> = callbackFlow {
    launch(Dispatchers.IO) {
        val cached = runCatching { get(Source.CACHE).await() }.getOrNull()
        if (cached != null && cached.exists()) {
            trySend(cached)
        }
    }
    val registration = addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
        if (err != null) {
            close(err)
            return@addSnapshotListener
        }
        if (snap != null && (snap.exists() || !snap.metadata.isFromCache)) {
            trySend(snap)
        }
    }
    awaitClose { registration.remove() }
}.flowOn(Dispatchers.IO)

/**
 * Emits cached query results immediately via Source.CACHE on Dispatchers.IO,
 * then streams real-time updates using MetadataChanges.INCLUDE without
 * overwriting cached items with an empty initial cache snapshot.
 */
fun Query.cacheFirstSnapshots(): Flow<QuerySnapshot> = callbackFlow {
    launch(Dispatchers.IO) {
        val cached = runCatching { get(Source.CACHE).await() }.getOrNull()
        if (cached != null && !cached.isEmpty) {
            trySend(cached)
        }
    }
    val registration = addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
        if (err != null) {
            close(err)
            return@addSnapshotListener
        }
        if (snap != null && (!snap.isEmpty || !snap.metadata.isFromCache)) {
            trySend(snap)
        }
    }
    awaitClose { registration.remove() }
}.flowOn(Dispatchers.IO)

/**
 * Ultra-fast synchronous SharedPreferences cache for the latest 15 live Reels
 * so frame 1 of the Reels feed renders cached content immediately instead of
 * flashing an empty screen while Room/Firestore initialize.
 */
object InstantReelsCache {
    private const val PREFS_NAME = "merasukoon_instant_reels_cache"
    private const val KEY_REELS_JSON = "latest_reels_v1"
    private const val MAX_ITEMS = 15

    @Volatile
    private var memoryCache: List<ReelItem>? = null

    fun load(context: Context?): List<ReelItem> {
        memoryCache?.let { return it }
        val appCtx = context?.applicationContext ?: return emptyList()
        return runCatching {
            val raw = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_REELS_JSON, null)
            if (raw.isNullOrBlank()) {
                emptyList()
            } else {
                val arr = JSONArray(raw)
                val out = ArrayList<ReelItem>(arr.length())
                for (i in 0 until arr.length()) {
                    val itemRaw = arr.optString(i)
                    if (itemRaw.isNotBlank()) {
                        decodeReelItem(itemRaw)?.let { out.add(it) }
                    }
                }
                out.also { memoryCache = it }
            }
        }.getOrDefault(emptyList())
    }

    fun save(context: Context?, reels: List<ReelItem>) {
        val trimmed = reels.filter { it.id.isNotBlank() }.take(MAX_ITEMS)
        memoryCache = trimmed
        val appCtx = context?.applicationContext ?: return
        runCatching {
            val arr = JSONArray()
            trimmed.forEach { arr.put(encodeReelItem(it)) }
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_REELS_JSON, arr.toString())
                .apply()
        }
    }
}

