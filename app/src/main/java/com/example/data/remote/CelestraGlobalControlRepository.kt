package com.example.data.remote

import com.example.util.OperationType
import com.example.util.handleFirestoreError
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.Date
import java.util.UUID

enum class CloudControlPhase {
    LOCAL_UNAUTHENTICATED,
    ONLINE,
    GLOBAL_SHUTDOWN,
    FAIL_CLOSED_MISSING_DOC,
    FAIL_CLOSED_ERROR
}

data class GlobalControlSyncState(
    val phase: CloudControlPhase = CloudControlPhase.LOCAL_UNAUTHENTICATED,
    val cloudOnline: Boolean = true,
    val reason: String = "Local mode (Sign in with Google to sync Global Control 2.0)",
    val updatedBy: String? = null,
    val lastCommand: String? = null,
    val installationId: String = "",
    val syncedInstallationCount: Int = 0,
    val backendHubConnected: Boolean = false
) {
    val isFailClosedBlocked: Boolean
        get() = phase == CloudControlPhase.GLOBAL_SHUTDOWN ||
            phase == CloudControlPhase.FAIL_CLOSED_ERROR ||
            phase == CloudControlPhase.FAIL_CLOSED_MISSING_DOC
}

sealed interface GlobalControlSnapshot {
    data class Online(
        val updatedBy: String?,
        val reason: String,
        val lastCommand: String?
    ) : GlobalControlSnapshot

    data class OfflineByShutdown(
        val updatedBy: String?,
        val reason: String,
        val lastCommand: String?
    ) : GlobalControlSnapshot

    data object MissingDoc : GlobalControlSnapshot

    data class Error(val message: String) : GlobalControlSnapshot
}

/**
 * Firestore-backed Global Control System 2.0 repository.
 * Uses the named Firestore database instance injected from the caller.
 */
class CelestraGlobalControlRepository(
    private val db: FirebaseFirestore?
) {

    fun observeGlobalControl(uid: String): Flow<GlobalControlSnapshot> = callbackFlow {
        if (db == null || uid.isBlank()) {
            trySend(GlobalControlSnapshot.Error("Cloud control unavailable"))
            close()
            return@callbackFlow
        }

        val docRef = db.collection(COLLECTION_SYSTEM).document(DOC_CONTROL)
        val listener = docRef.addSnapshotListener { snapshot, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.GET, PATH_SYSTEM_CONTROL)
                trySend(
                    GlobalControlSnapshot.Error(
                        error.localizedMessage ?: "Cloud control check failed"
                    )
                )
                return@addSnapshotListener
            }

            if (snapshot == null || !snapshot.exists()) {
                trySend(GlobalControlSnapshot.MissingDoc)
                return@addSnapshotListener
            }

            trySend(parseControlSnapshot(snapshot))
        }

        awaitClose { listener.remove() }
    }

    fun observeUserInstallationsCount(uid: String): Flow<Int> = callbackFlow {
        if (db == null || uid.isBlank()) {
            trySend(0)
            close()
            return@callbackFlow
        }

        val colRef = db.collection(COLLECTION_USERS)
            .document(uid)
            .collection(SUBCOLLECTION_INSTALLATIONS)
        val listener = colRef.addSnapshotListener { querySnapshot, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.LIST, "users/$uid/installations")
                return@addSnapshotListener
            }
            trySend(querySnapshot?.size() ?: 0)
        }
        awaitClose { listener.remove() }
    }

    suspend fun fetchGlobalControlOnce(): Result<GlobalControlSnapshot> {
        val firestore = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        return try {
            val snap = firestore.collection(COLLECTION_SYSTEM)
                .document(DOC_CONTROL)
                .get()
                .await()
            if (!snap.exists()) {
                Result.success(GlobalControlSnapshot.MissingDoc)
            } else {
                Result.success(parseControlSnapshot(snap))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, PATH_SYSTEM_CONTROL)
            Result.failure(e)
        }
    }

    suspend fun registerInstallationHeartbeat(
        uid: String,
        installationId: String,
        appVersion: String,
        observedEnabled: Boolean
    ): Result<Unit> {
        val firestore = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        if (uid.isBlank() || installationId.isBlank()) {
            return Result.failure(IllegalArgumentException("UID and installationId required"))
        }
        val path = "users/$uid/installations/$installationId"
        return try {
            val docRef = firestore.collection(COLLECTION_USERS)
                .document(uid)
                .collection(SUBCOLLECTION_INSTALLATIONS)
                .document(installationId)
            val existing = docRef.get().await()
            if (existing.exists()) {
                val updates = mapOf<String, Any>(
                    "uid" to uid,
                    "installationId" to installationId,
                    "platform" to "android",
                    "appVersion" to appVersion.take(32),
                    "observedEnabled" to observedEnabled,
                    "lastSeenAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            } else {
                val payload = mapOf<String, Any>(
                    "uid" to uid,
                    "installationId" to installationId,
                    "platform" to "android",
                    "appVersion" to appVersion.take(32),
                    "observedEnabled" to observedEnabled,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun syncCreatorModeState(
        uid: String,
        email: String?,
        active: Boolean
    ): Result<Unit> {
        val firestore = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        if (uid.isBlank()) return Result.failure(IllegalArgumentException("UID required"))
        val sessionPath = "creatorSessions/$uid"
        return try {
            val expiresAt = Timestamp(
                Date(System.currentTimeMillis() + if (active) CREATOR_SESSION_TTL_MS else 0L)
            )
            val payload = mapOf<String, Any>(
                "uid" to uid,
                "active" to active,
                "activatedAt" to FieldValue.serverTimestamp(),
                "expiresAt" to expiresAt
            )
            firestore.collection(COLLECTION_CREATOR_SESSIONS)
                .document(uid)
                .set(payload)
                .await()

            appendAuditLog(
                action = if (active) "CREATOR_MODE_ON" else "CREATOR_MODE_OFF",
                uid = uid,
                email = email,
                status = "SUCCESS",
                detail = if (active) "Creator Mode session activated (15m TTL)" else "Creator Mode exited to Guest Mode"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, sessionPath)
            Result.failure(e)
        }
    }

    suspend fun syncGlobalKillSwitch(
        uid: String,
        email: String?,
        enabled: Boolean,
        reason: String
    ): Result<Unit> {
        val firestore = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        if (uid.isBlank()) return Result.failure(IllegalArgumentException("UID required"))
        return try {
            val controlPayload = mapOf<String, Any>(
                "enabled" to enabled,
                "updatedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp(),
                "lastCommand" to if (enabled) "REACTIVATE" else "SHUTDOWN",
                "reason" to reason.take(256)
            )
            firestore.collection(COLLECTION_SYSTEM)
                .document(DOC_CONTROL)
                .set(controlPayload, SetOptions.merge())
                .await()

            appendAuditLog(
                action = if (enabled) "GLOBAL_REACTIVATE" else "GLOBAL_SHUTDOWN",
                uid = uid,
                email = email,
                status = "SUCCESS",
                detail = reason.take(500)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, PATH_SYSTEM_CONTROL)
            Result.failure(e)
        }
    }

    suspend fun appendAuditLog(
        action: String,
        uid: String,
        email: String?,
        status: String,
        detail: String
    ): Result<Unit> {
        val firestore = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        if (uid.isBlank()) return Result.failure(IllegalArgumentException("UID required"))
        val logId = "log_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"
        val path = "$COLLECTION_AUDIT_LOGS/$logId"
        return try {
            val data = mapOf(
                "action" to action.take(64),
                "uid" to uid,
                "email" to email?.take(200),
                "status" to status,
                "detail" to detail.take(500),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            firestore.collection(COLLECTION_AUDIT_LOGS)
                .document(logId)
                .set(data)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private fun parseControlSnapshot(snapshot: DocumentSnapshot): GlobalControlSnapshot {
        val enabled = snapshot.getBoolean("enabled") ?: false
        val updatedBy = snapshot.getString("updatedBy")
        val lastCommand = snapshot.getString("lastCommand")
        val reason = snapshot.getString("reason")
            ?: if (enabled) "CELESTRA online" else "CELESTRA is shut down by creator Fejiro."
        return if (enabled) {
            GlobalControlSnapshot.Online(
                updatedBy = updatedBy,
                reason = reason,
                lastCommand = lastCommand
            )
        } else {
            GlobalControlSnapshot.OfflineByShutdown(
                updatedBy = updatedBy,
                reason = reason,
                lastCommand = lastCommand
            )
        }
    }

    companion object {
        private const val COLLECTION_SYSTEM = "system"
        private const val DOC_CONTROL = "control"
        private const val PATH_SYSTEM_CONTROL = "system/control"
        private const val COLLECTION_CREATOR_SESSIONS = "creatorSessions"
        private const val COLLECTION_AUDIT_LOGS = "auditLogs"
        private const val COLLECTION_USERS = "users"
        private const val SUBCOLLECTION_INSTALLATIONS = "installations"
        private const val CREATOR_SESSION_TTL_MS = 15 * 60 * 1000L

        fun unwrapFirestoreException(throwable: Throwable): FirebaseFirestoreException? {
            var cur: Throwable? = throwable
            while (cur != null) {
                if (cur is FirebaseFirestoreException) return cur
                cur = cur.cause
            }
            return null
        }
    }
}
