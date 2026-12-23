package com.example.data.remote

import android.content.Context
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class UserProfileRepository(context: Context) {

    private val appContext = context.applicationContext
    private val databaseId = appContext.getString(R.string.firestore_database_id)

    private val firestore: FirebaseFirestore by lazy {
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            FirebaseApp.initializeApp(appContext)
        }
        FirebaseFirestore.getInstance(databaseId)
    }

    private val auth: FirebaseAuth by lazy {
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            FirebaseApp.initializeApp(appContext)
        }
        FirebaseAuth.getInstance()
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión con Google para sincronizar tu perfil.")

    fun observeAccount(userId: String): Flow<UserAccountDoc?> = callbackFlow {
        val docRef = firestore.collection("users").document(userId)
        val listener = docRef.addSnapshotListener { snapshot, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.GET, "users/$userId")
                trySend(null)
                return@addSnapshotListener
            }
            if (snapshot != null && snapshot.exists()) {
                val doc = snapshot.toObject(UserAccountDoc::class.java)
                val created = snapshot.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                val updated = snapshot.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                trySend(doc?.copy(createdAt = created ?: doc.createdAt, updatedAt = updated ?: doc.updatedAt))
            } else {
                trySend(null)
            }
        }
        awaitClose { listener.remove() }
    }

    fun observeProfiles(userId: String): Flow<Map<AccountType, RoleProfileDoc>> = callbackFlow {
        val colRef = firestore.collection("users").document(userId).collection("profiles")
        val listener = colRef.addSnapshotListener { snapshot, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.LIST, "users/$userId/profiles")
                trySend(emptyMap())
                return@addSnapshotListener
            }
            val map = buildMap {
                snapshot?.documents?.forEach { docSnap ->
                    val parsed = docSnap.toObject(RoleProfileDoc::class.java) ?: return@forEach
                    val created = docSnap.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    val updated = docSnap.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    val type = AccountType.fromString(docSnap.id)
                    put(type, parsed.copy(createdAt = created ?: parsed.createdAt, updatedAt = updated ?: parsed.updatedAt))
                }
            }
            trySend(map)
        }
        awaitClose { listener.remove() }
    }

    suspend fun ensureAccountAndProfile(
        onboarding: PendingProfileOnboarding
    ): Result<Unit> {
        val path = try {
            "users/${requireUserId()}"
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val uid = requireUserId()
            val user = auth.currentUser
            val googleEmail = user?.email.orEmpty().trim()
            val effectiveName = onboarding.fullName.trim()
                .ifBlank { user?.displayName.orEmpty().trim() }
                .ifBlank { googleEmail.substringBefore("@").ifBlank { "Usuario Saltillo" } }
            val effectiveContactEmail = onboarding.contactEmail.trim()
                .ifBlank { googleEmail }
                .take(160)
            val effectivePhone = onboarding.phone.trim().take(30)

            val accountRef = firestore.collection("users").document(uid)
            val accountSnap = accountRef.get().await()
            val accountExists = accountSnap.exists()

            val targetType = onboarding.accountType
            val prevClientReady = accountSnap.getBoolean("clientProfileReady") ?: false
            val prevContractorReady = accountSnap.getBoolean("contractorProfileReady") ?: false

            val clientReady = prevClientReady || targetType == AccountType.CLIENTE
            val contractorReady = prevContractorReady || targetType.isContractorSide

            val accountPayload = buildMap<String, Any> {
                if (!accountExists) {
                    put("userId", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                }
                put("activeAccountType", targetType.name)
                put("googleEmail", googleEmail)
                put("displayName", effectiveName.take(120))
                put("contactEmail", effectiveContactEmail)
                put("phone", effectivePhone)
                put("zoneId", onboarding.zoneId.take(40))
                put("zoneName", onboarding.zoneName.take(80))
                put("clientProfileReady", clientReady)
                put("contractorProfileReady", contractorReady)
                put("updatedAt", FieldValue.serverTimestamp())
            }

            if (accountExists) {
                accountRef.update(accountPayload).await()
            } else {
                accountRef.set(accountPayload).await()
            }

            val profileRef = accountRef.collection("profiles").document(targetType.name)
            val profileSnap = profileRef.get().await()
            val profileExists = profileSnap.exists()

            val profilePayload = buildMap<String, Any> {
                if (!profileExists) {
                    put("userId", uid)
                    put("profileType", targetType.name)
                    put("createdAt", FieldValue.serverTimestamp())
                }
                put("googleEmail", googleEmail)
                put("contactEmail", effectiveContactEmail)
                put("phone", effectivePhone)
                put("fullName", effectiveName.take(120))
                put(
                    "businessName",
                    if (targetType.isContractorSide) {
                        onboarding.businessName.trim().ifBlank { effectiveName }.take(120)
                    } else {
                        ""
                    }
                )
                put("trade", onboarding.trade.name)
                put("vehicle", onboarding.vehicle.name)
                put("zoneId", onboarding.zoneId.take(40))
                put("zoneName", onboarding.zoneName.take(80))
                if (!profileExists) {
                    put("clabe", "")
                    put("bio", "")
                }
                put("profileCompleted", true)
                put("updatedAt", FieldValue.serverTimestamp())
            }

            if (profileExists) {
                profileRef.update(profilePayload).await()
            } else {
                profileRef.set(profilePayload, SetOptions.merge()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(handleFirestoreError(e, OperationType.WRITE, path))
        }
    }

    suspend fun switchActiveAccountType(targetType: AccountType): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "users/$uid"
        return try {
            val accountRef = firestore.collection("users").document(uid)
            val accountSnap = accountRef.get().await()
            val prevClientReady = accountSnap.getBoolean("clientProfileReady") ?: false
            val prevContractorReady = accountSnap.getBoolean("contractorProfileReady") ?: false

            val updateMap = hashMapOf<String, Any>(
                "activeAccountType" to targetType.name,
                "clientProfileReady" to (prevClientReady || targetType == AccountType.CLIENTE),
                "contractorProfileReady" to (prevContractorReady || targetType.isContractorSide),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            accountRef.update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(handleFirestoreError(e, OperationType.UPDATE, path))
        }
    }

    suspend fun saveProfile(profile: RoleProfileDoc): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val type = profile.typeEnum
        val profilePath = "users/$uid/profiles/${type.name}"
        return try {
            val user = auth.currentUser
            val googleEmail = profile.googleEmail.ifBlank { user?.email.orEmpty() }.trim().take(160)
            val accountRef = firestore.collection("users").document(uid)
            val profileRef = accountRef.collection("profiles").document(type.name)
            val exists = profileRef.get().await().exists()

            val safePhotoUrl = profile.photoUrl.trim()
                .takeIf { it.isBlank() || (!MediaUploadRepository.isTemporaryBlobUrl(it) && it.startsWith("https://")) }
                ?: ""

            val payload = buildMap<String, Any> {
                if (!exists) {
                    put("userId", uid)
                    put("profileType", type.name)
                    put("createdAt", FieldValue.serverTimestamp())
                }
                put("googleEmail", googleEmail)
                put("contactEmail", profile.contactEmail.trim().take(160))
                put("phone", profile.phone.trim().take(30))
                put("fullName", profile.fullName.trim().ifBlank { user?.displayName.orEmpty().ifBlank { "Usuario Saltillo" } }.take(120))
                put("businessName", profile.businessName.trim().take(120))
                put("trade", profile.trade.take(40))
                put("vehicle", profile.vehicle.take(40))
                put("zoneId", profile.zoneId.take(40))
                put("zoneName", profile.zoneName.take(80))
                put("clabe", profile.clabe.trim().take(30))
                put("bio", profile.bio.trim().take(400))
                put("photoUrl", safePhotoUrl.take(1024))
                put("followersCount", profile.followersCount.coerceAtLeast(0))
                put("projectsCount", profile.projectsCount.coerceAtLeast(0))
                put("profileCompleted", true)
                put("updatedAt", FieldValue.serverTimestamp())
            }

            if (exists) {
                profileRef.update(payload).await()
            } else {
                profileRef.set(payload).await()
            }

            val accountSnap = accountRef.get().await()
            if (accountSnap.exists()) {
                val accountUpdate = hashMapOf<String, Any>(
                    "activeAccountType" to type.name,
                    "displayName" to profile.fullName.trim().ifBlank { user?.displayName.orEmpty().ifBlank { "Usuario Saltillo" } }.take(120),
                    "contactEmail" to profile.contactEmail.trim().take(160),
                    "phone" to profile.phone.trim().take(30),
                    "zoneId" to profile.zoneId.take(40),
                    "zoneName" to profile.zoneName.take(80),
                    "photoUrl" to safePhotoUrl.take(1024),
                    "followersCount" to profile.followersCount.coerceAtLeast(0),
                    "clientProfileReady" to ((accountSnap.getBoolean("clientProfileReady") ?: false) || type == AccountType.CLIENTE),
                    "contractorProfileReady" to ((accountSnap.getBoolean("contractorProfileReady") ?: false) || type.isContractorSide),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                accountRef.update(accountUpdate).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(handleFirestoreError(e, OperationType.WRITE, profilePath))
        }
    }

    fun observePosts(userId: String): Flow<List<UserPostDoc>> = callbackFlow {
        val colRef = firestore.collection("users").document(userId).collection("posts")
        val listener = colRef.addSnapshotListener { snapshot, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.LIST, "users/$userId/posts")
                trySend(emptyList())
                return@addSnapshotListener
            }
            val list = snapshot?.documents?.mapNotNull { docSnap ->
                runCatching {
                    val parsed = docSnap.toObject(UserPostDoc::class.java) ?: return@runCatching null
                    val created = docSnap.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    val updated = docSnap.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    parsed.copy(
                        id = docSnap.id,
                        createdAt = created ?: parsed.createdAt,
                        updatedAt = updated ?: parsed.updatedAt
                    )
                }.getOrNull()
            }?.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }.orEmpty()
            trySend(list)
        }
        awaitClose { listener.remove() }
    }

    suspend fun savePost(post: UserPostDoc): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (post.mediaUrl.isBlank() || MediaUploadRepository.isTemporaryBlobUrl(post.mediaUrl) || !post.mediaUrl.startsWith("https://")) {
            return Result.failure(
                IllegalArgumentException("No se guarda en Firestore una URL temporal (blob: o local). Se requiere la downloadURL permanente de Firebase Storage.")
            )
        }
        val safePostId = post.id.ifBlank { "post_${System.currentTimeMillis()}" }.take(100)
        val path = "users/$uid/posts/$safePostId"
        return try {
            val postRef = firestore.collection("users").document(uid).collection("posts").document(safePostId)
            val exists = postRef.get().await().exists()
            val payload = buildMap<String, Any> {
                if (!exists) {
                    put("userId", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                }
                put("authorName", post.authorName.trim().ifBlank { "Usuario Saltillo" }.take(120))
                put("authorRole", AccountType.fromString(post.authorRole).name)
                put("type", if (post.type in setOf("POST", "VIDEO", "REEL")) post.type else "POST")
                put("title", post.title.trim().take(140))
                put("description", post.description.trim().take(500))
                put("mediaUrl", post.mediaUrl.trim().take(1024))
                put("mimeType", post.mimeType.trim().take(80))
                put("zoneName", post.zoneName.trim().take(80))
                put("isVideo", post.isVideo)
                put("durationSec", post.durationSec.coerceIn(0, 600))
                put("likes", post.likes.coerceAtLeast(0))
                put("views", post.views.coerceAtLeast(0))
                put("updatedAt", FieldValue.serverTimestamp())
            }
            if (exists) {
                postRef.update(payload).await()
            } else {
                postRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(handleFirestoreError(e, OperationType.WRITE, path))
        }
    }

    suspend fun deletePost(postId: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "users/$uid/posts/$postId"
        return try {
            firestore.collection("users").document(uid).collection("posts").document(postId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(handleFirestoreError(e, OperationType.DELETE, path))
        }
    }
}
