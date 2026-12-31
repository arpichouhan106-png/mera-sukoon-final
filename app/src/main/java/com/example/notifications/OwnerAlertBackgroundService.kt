package com.example.notifications

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.data.OWNER_EMAIL
import com.example.data.OwnerEscalationNotification
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges

/**
 * Lightweight foreground background service dedicated strictly to the Owner account
 * (arpichouhan106@gmail.com). Runs with START_STICKY and a low-profile status notification
 * ("Mera Sukoon Host Active") so incoming 20-second Listener escalations trigger an
 * immediate high-priority notification with sound and vibration even when minimized or
 * when the screen is off.
 */
class OwnerAlertBackgroundService : Service() {

    private var escalationRegistration: ListenerRegistration? = null
    private var authStateListener: FirebaseAuth.AuthStateListener? = null
    private var activeOwnerUid: String = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        runCatching { FirebaseApp.initializeApp(this) }
        SukoonNotificationHelper.ensureHostServiceChannel(this)
        SukoonNotificationHelper.ensureOwnerEscalationsChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            teardownAndStop()
            return START_NOT_STICKY
        }

        val currentUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
        val email = currentUser?.email.orEmpty().trim()
        val isOwner = email.equals(OWNER_EMAIL, ignoreCase = true)

        if (!isOwner || currentUser == null) {
            Log.d(TAG, "Non-owner or signed-out state detected; stopping OwnerAlertBackgroundService.")
            teardownAndStop()
            return START_NOT_STICKY
        }

        val startedForeground = promoteToForeground()
        if (!startedForeground) {
            Log.w(TAG, "Unable to promote OwnerAlertBackgroundService to foreground; stopping safely.")
            teardownAndStop()
            return START_NOT_STICKY
        }

        if (activeOwnerUid != currentUser.uid || escalationRegistration == null) {
            activeOwnerUid = currentUser.uid
            attachAuthGuard()
            attachEscalationListener(currentUser.uid)
        }

        return START_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Log.w(TAG, "Foreground service timeout reached for fgsType=$fgsType; stopping gracefully.")
        teardownAndStop()
    }

    override fun onDestroy() {
        detachListeners()
        super.onDestroy()
    }

    private fun promoteToForeground(): Boolean {
        val notification = SukoonNotificationHelper.buildHostServiceNotification(this)
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    FOREGROUND_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(FOREGROUND_NOTIFICATION_ID, notification)
            }
            true
        } catch (t: Throwable) {
            Log.w(TAG, "startForeground failed: ${t.message}")
            false
        }
    }

    private fun attachAuthGuard() {
        val auth = runCatching { FirebaseAuth.getInstance() }.getOrNull() ?: return
        authStateListener?.let { auth.removeAuthStateListener(it) }
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            val email = firebaseAuth.currentUser?.email.orEmpty().trim()
            if (!email.equals(OWNER_EMAIL, ignoreCase = true)) {
                teardownAndStop()
            }
        }
        authStateListener = listener
        auth.addAuthStateListener(listener)
    }

    private fun attachEscalationListener(ownerUid: String) {
        escalationRegistration?.remove()
        val firestore = com.example.data.cache.FirestoreCacheConfig.getConfiguredFirestore() ?: return
        escalationRegistration = firestore.collection("owner_notifications")
            .addSnapshotListener(MetadataChanges.EXCLUDE) { snap, error ->
                if (error != null) {
                    Log.w(TAG, "Background escalation listener error: ${error.message}")
                    return@addSnapshotListener
                }
                val unreadEscalations = snap?.documents.orEmpty().mapNotNull { doc ->
                    runCatching {
                        doc.toObject(
                            OwnerEscalationNotification::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )?.copy(id = doc.id)
                    }.getOrNull()
                }.filter { esc ->
                    !esc.isRead && esc.type == "owner_listener_escalation"
                }.sortedByDescending { it.timestamp }

                unreadEscalations.forEach { esc ->
                    val title = esc.title.ifBlank { "🔔 Urgent Listener Escalation" }
                    val body = esc.message.ifBlank {
                        "${esc.userName.ifBlank { "A user" }} ko Official Host se baat karni hai"
                    }
                    SukoonNotificationHelper.showOwnerEscalationNotification(
                        context = applicationContext,
                        ownerUid = ownerUid,
                        escalationId = esc.id,
                        title = title,
                        body = body
                    )
                }
            }
    }

    private fun detachListeners() {
        runCatching { escalationRegistration?.remove() }
        escalationRegistration = null
        authStateListener?.let { listener ->
            runCatching { FirebaseAuth.getInstance().removeAuthStateListener(listener) }
        }
        authStateListener = null
    }

    private fun teardownAndStop() {
        detachListeners()
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    companion object {
        private const val TAG = "OwnerAlertBgService"
        private const val FOREGROUND_NOTIFICATION_ID = 9020
        const val ACTION_START = "com.aistudio.merasukoon.chatdost.ACTION_START_OWNER_ALERTS"
        const val ACTION_STOP = "com.aistudio.merasukoon.chatdost.ACTION_STOP_OWNER_ALERTS"

        fun isCurrentAuthOwner(): Boolean {
            val email = runCatching { FirebaseAuth.getInstance().currentUser?.email }.getOrNull().orEmpty().trim()
            return email.equals(OWNER_EMAIL, ignoreCase = true)
        }

        fun startIfOwner(context: Context) {
            if (!isCurrentAuthOwner()) return
            val appContext = context.applicationContext
            SukoonNotificationHelper.ensureHostServiceChannel(appContext)
            SukoonNotificationHelper.ensureOwnerEscalationsChannel(appContext)
            val intent = Intent(appContext, OwnerAlertBackgroundService::class.java).apply {
                action = ACTION_START
            }
            runCatching {
                ContextCompat.startForegroundService(appContext, intent)
            }.onFailure { err ->
                Log.w(TAG, "Unable to start OwnerAlertBackgroundService: ${err.message}")
            }
        }

        fun stop(context: Context) {
            val appContext = context.applicationContext
            val intent = Intent(appContext, OwnerAlertBackgroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                appContext.stopService(intent)
            }
        }
    }
}
