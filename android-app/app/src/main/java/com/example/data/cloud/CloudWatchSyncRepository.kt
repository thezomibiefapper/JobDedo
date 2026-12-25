package com.example.data.cloud

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.data.model.StudentProfile
import com.example.data.model.WatchEntity
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class CloudWatchDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val familyId: String = "",
    val noticeId: String? = null,
    val noticeTitle: String = "",
    val targetDateIso: String? = null,
    val stageLabel: String? = null,
    val notifyNew: Boolean = true,
    val daysBefore: Long = 10L,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudUserProfileDoc(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val qualification: String = "",
    val category: String = "",
    val homeState: String = "",
    val dobIso: String = "",
    val signInCount: Long = 1L,
    @ServerTimestamp val firstSignInAt: Timestamp? = null,
    @ServerTimestamp val lastSignInAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SheetSyncConfigDoc(
    val webhookUrl: String = "",
    val enabled: Boolean = false,
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class CloudWatchSyncRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        return uid
    }

    private fun sanitizeDocId(raw: String): String {
        val clean = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        return clean.ifBlank { "watch_${System.currentTimeMillis()}" }
    }

    // --- User Profile Registry (/users/{uid}) ---

    suspend fun upsertUserProfile(
        email: String,
        displayName: String,
        photoUrl: String?,
        profile: StudentProfile,
        incrementSignIn: Boolean = false
    ): Result<CloudUserProfileDoc> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanEmail = email.trim().take(160)
            val cleanName = displayName.trim().take(120).ifBlank { cleanEmail.substringBefore('@') }
            val cleanPhoto = photoUrl?.trim()?.take(400)?.takeIf { it.startsWith("https://") }
            val cleanQual = profile.qualification.label.take(64)
            val cleanCat = profile.category.label.take(32)
            val cleanState = profile.homeStateCode.orEmpty().take(32)
            val cleanDob = profile.dobIso.orEmpty().take(24)

            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val snap = docRef.get().await()

            val nextCount: Long
            if (snap.exists()) {
                val prevCount = snap.getLong("signInCount") ?: 1L
                nextCount = if (incrementSignIn) (prevCount + 1L).coerceAtMost(1_000_000L) else prevCount
                val updateMap = mutableMapOf<String, Any>(
                    "email" to cleanEmail,
                    "displayName" to cleanName,
                    "qualification" to cleanQual,
                    "category" to cleanCat,
                    "homeState" to cleanState,
                    "dobIso" to cleanDob,
                    "lastSignInAt" to FieldValue.serverTimestamp()
                )
                if (incrementSignIn) updateMap["signInCount"] = FieldValue.increment(1L)
                if (cleanPhoto != null) updateMap["photoUrl"] = cleanPhoto
                docRef.update(updateMap).await()
            } else {
                nextCount = 1L
                val createMap = mutableMapOf<String, Any>(
                    "uid" to uid,
                    "email" to cleanEmail,
                    "displayName" to cleanName,
                    "qualification" to cleanQual,
                    "category" to cleanCat,
                    "homeState" to cleanState,
                    "dobIso" to cleanDob,
                    "signInCount" to nextCount,
                    "firstSignInAt" to FieldValue.serverTimestamp(),
                    "lastSignInAt" to FieldValue.serverTimestamp()
                )
                if (cleanPhoto != null) createMap["photoUrl"] = cleanPhoto
                docRef.set(createMap).await()
            }

            Result.success(
                CloudUserProfileDoc(
                    id = uid,
                    uid = uid,
                    email = cleanEmail,
                    displayName = cleanName,
                    photoUrl = cleanPhoto,
                    qualification = cleanQual,
                    category = cleanCat,
                    homeState = cleanState,
                    dobIso = cleanDob,
                    signInCount = nextCount
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun fetchAllRegisteredUsers(): Result<List<CloudUserProfileDoc>> {
        val path = "users"
        return try {
            requireUserId()
            val snap = db.collection("users")
                .orderBy("lastSignInAt", Query.Direction.DESCENDING)
                .limit(500)
                .get()
                .await()
            val users = snap.toObjects(
                CloudUserProfileDoc::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(users)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    // --- Owner-Managed Google Sheet Webhook Config (/app_config/sheets_sync) ---

    suspend fun getSheetSyncConfig(): Result<SheetSyncConfigDoc?> {
        val path = "app_config/sheets_sync"
        return try {
            requireUserId()
            val snap = db.collection("app_config").document("sheets_sync").get().await()
            if (!snap.exists()) return Result.success(null)
            Result.success(
                snap.toObject(SheetSyncConfigDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun saveSheetSyncConfig(webhookUrl: String, enabled: Boolean): Result<Unit> {
        val path = "app_config/sheets_sync"
        return try {
            requireUserId()
            val cleanUrl = webhookUrl.trim()
            if (cleanUrl.isNotEmpty() && !GoogleSheetLeadSync.isValidAppsScriptUrl(cleanUrl)) {
                return Result.failure(
                    IllegalArgumentException("Enter a valid Google Apps Script URL (https://script.google.com/macros/s/.../exec)")
                )
            }
            val email = auth.currentUser?.email.orEmpty().take(160)
            val payload = mapOf(
                "webhookUrl" to cleanUrl,
                "enabled" to (enabled && cleanUrl.isNotEmpty()),
                "updatedBy" to email,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("app_config").document("sheets_sync").set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Deletes the signed-in user's watches subcollection, Firestore profile doc, and Firebase Auth account
     * to satisfy Google Play's in-app Account & Data Deletion requirement.
     * Guards against partial deletion (orphaned Auth account) when Firebase's session is too old.
     */
    suspend fun deleteUserAccountAndData(): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        return try {
            val cachedGoogleToken = lastGoogleIdToken
            var reauthed = false
            if (!cachedGoogleToken.isNullOrBlank()) {
                reauthed = runCatching {
                    user.reauthenticate(GoogleAuthProvider.getCredential(cachedGoogleToken, null)).await()
                }.isSuccess
            }
            val lastSignInMs = user.metadata?.lastSignInTimestamp ?: 0L
            val sessionAgeMs = System.currentTimeMillis() - lastSignInMs
            if (!reauthed && (lastSignInMs == 0L || sessionAgeMs > 4 * 60 * 1000L)) {
                return Result.failure(
                    IllegalStateException("For security, please sign out and sign in again with Google, then tap Delete account & cloud data.")
                )
            }

            val watchesSnap = db.collection("users").document(uid).collection("watches").get().await()
            for (doc in watchesSnap.documents) {
                doc.reference.delete().await()
            }
            db.collection("users").document(uid).delete().await()
            user.delete().await()
            Result.success(Unit)
        } catch (e: FirebaseAuthRecentLoginRequiredException) {
            Result.failure(
                IllegalStateException("For security, please sign out and sign in again with Google, then tap Delete account & cloud data.")
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid")
            Result.failure(e)
        }
    }

    // --- Per-User Watches (/users/{uid}/watches/{watchId}) ---

    fun observeWatches(expectedUid: String): Flow<List<CloudWatchDoc>> = flow {
        val uid = requireUserId()
        if (uid != expectedUid) return@flow
        val path = "users/$uid/watches"
        emitAll(
            db.collection("users").document(uid).collection("watches")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudWatchDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertWatch(watch: WatchEntity): Result<Unit> {
        val docId = sanitizeDocId(watch.id)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/watches/$docId"
        return try {
            val uid = requireUserId()
            val familyId = watch.familyId.trim().take(64).ifBlank { "unmatched" }
            val title = watch.noticeTitle.trim().take(200).ifBlank { familyId }
            val safeDays = watch.daysBefore.coerceIn(0, 90).toLong()

            val docRef = db.collection("users").document(uid).collection("watches").document(docId)
            docPath = docRef.path
            val existingSnap = docRef.get().await()

            if (existingSnap.exists()) {
                val updatePayload = mutableMapOf<String, Any>(
                    "familyId" to familyId,
                    "noticeId" to (watch.noticeId?.take(128) ?: FieldValue.delete()),
                    "noticeTitle" to title,
                    "targetDateIso" to (watch.targetDateIso?.take(32) ?: FieldValue.delete()),
                    "stageLabel" to (watch.stageLabel?.take(64) ?: FieldValue.delete()),
                    "notifyNew" to watch.notifyNew,
                    "daysBefore" to safeDays,
                    "active" to watch.active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updatePayload).await()
            } else {
                val createPayload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "familyId" to familyId,
                    "noticeId" to watch.noticeId?.take(128),
                    "noticeTitle" to title,
                    "targetDateIso" to watch.targetDateIso?.take(32),
                    "stageLabel" to watch.stageLabel?.take(64),
                    "notifyNew" to watch.notifyNew,
                    "daysBefore" to safeDays,
                    "active" to watch.active,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(createPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteWatch(watchId: String): Result<Unit> {
        val docId = sanitizeDocId(watchId)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/watches/$docId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("watches").document(docId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
