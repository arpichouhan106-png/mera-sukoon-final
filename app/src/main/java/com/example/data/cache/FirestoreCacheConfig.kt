package com.example.data.cache

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings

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
