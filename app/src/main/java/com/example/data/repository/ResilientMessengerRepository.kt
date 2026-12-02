package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.data.model.AdDurationTier
import com.example.data.model.AiAssistantTurn
import com.example.data.model.DirectoryCard
import com.example.data.model.EncryptedChat
import com.example.data.model.EncryptedMessage
import com.example.data.model.SavedContact
import com.example.data.model.ShortReel
import com.example.data.model.SponsoredAd
import com.example.data.model.UserProfile
import com.example.data.model.VideoCallSession
import com.example.data.model.isCampaignLive
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private const val RESILIENT_TAG = "ResilientRepo"

/**
 * Local-first, cloud-resilient repository for signed-in accounts.
 *
 * Guarantees immediate disk persistence for Reels, Sponsored Ads, Chats, Messages, Calls,
 * Contacts, and AI Turns via [PersistentLocalRepository], while opportunistically syncing
 * with Firestore ([MessengerRepository]) whenever Firebase is initialized and authenticated.
 *
 * Cloud failures (offline, unprovisioned anonymous auth, permission errors) never wipe out
 * or block locally saved Reels and Ads upon app restart.
 */
class ResilientMessengerRepository(
    context: Context,
    private val accountUid: String
) : MessengerDataSource {

    private val appContext: Context = context.applicationContext ?: context
    private val local = PersistentLocalRepository(appContext, accountUid)
    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val deletedReelIds = MutableStateFlow<Set<String>>(emptySet())
    private val deletedAdIds = MutableStateFlow<Set<String>>(emptySet())

    @Volatile
    private var cachedCloudRepo: MessengerRepository? = null

    private fun getCloudRepoOrNull(): MessengerRepository? {
        cachedCloudRepo?.let { return it }
        if (runCatching { FirebaseApp.getApps(appContext).isNotEmpty() }.getOrDefault(false)) {
            return runCatching {
                MessengerRepository(appContext).also { cachedCloudRepo = it }
            }.getOrNull()
        }
        return null
    }

    private suspend fun ensureCloudAuthUid(): String? {
        if (!runCatching { FirebaseApp.getApps(appContext).isNotEmpty() }.getOrDefault(false)) {
            return null
        }
        val auth = runCatching { Firebase.auth }.getOrNull() ?: return null
        auth.currentUser?.uid?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                auth.signInAnonymously().await().user?.uid
            }.onFailure { err ->
                Log.w(RESILIENT_TAG, "Cloud anonymous auth unavailable; continuing local-first", err)
            }.getOrNull()
        }
    }

    override suspend fun ensureUserProvisioned(
        uid: String,
        displayName: String,
        email: String?,
        photoUrl: String?,
        publicKeyBase64: String,
        keyFingerprint: String
    ): Result<Unit> {
        val localResult = local.ensureUserProvisioned(
            uid = uid,
            displayName = displayName,
            email = email,
            photoUrl = photoUrl,
            publicKeyBase64 = publicKeyBase64,
            keyFingerprint = keyFingerprint
        )
        bgScope.launch {
            val cloud = getCloudRepoOrNull() ?: return@launch
            val cloudUid = ensureCloudAuthUid() ?: return@launch
            runCatching {
                cloud.ensureUserProvisioned(
                    uid = cloudUid,
                    displayName = displayName,
                    email = email,
                    photoUrl = photoUrl,
                    publicKeyBase64 = publicKeyBase64,
                    keyFingerprint = keyFingerprint
                )
            }
        }
        return localResult
    }

    override fun observeUserProfile(userId: String): Flow<UserProfile?> =
        local.observeUserProfile(userId)

    override fun observeChats(userId: String): Flow<List<EncryptedChat>> {
        val cloudFlow: Flow<List<EncryptedChat>> = flow {
            val cloud = getCloudRepoOrNull()
            val cloudUid = if (cloud != null) ensureCloudAuthUid() else null
            if (cloud != null && cloudUid != null) {
                emitAll(cloud.observeChats(cloudUid))
            } else {
                emit(emptyList())
            }
        }
            .onStart { emit(emptyList()) }
            .catch { e ->
                if (e is CancellationException) throw e
                Log.w(RESILIENT_TAG, "Cloud chats stream unavailable", e)
                emit(emptyList())
            }

        return combine(local.observeChats(userId), cloudFlow) { localChats, cloudChats ->
            (localChats + cloudChats)
                .distinctBy { it.id }
                .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
        }
    }

    override suspend fun createChat(
        title: String,
        chatType: String,
        memberUids: List<String>,
        peerName: String,
        peerPublicKey: String,
        lastPreviewCipher: String,
        lastPreviewIv: String
    ): Result<String> {
        val chatId = UUID.randomUUID().toString()
        val localResult = local.createChatWithId(
            chatId = chatId,
            title = title,
            chatType = chatType,
            memberUids = memberUids,
            peerName = peerName,
            peerPublicKey = peerPublicKey,
            lastPreviewCipher = lastPreviewCipher,
            lastPreviewIv = lastPreviewIv
        )
        if (chatType in CLOUD_ALLOWED_CHAT_TYPES) {
            bgScope.launch {
                val cloud = getCloudRepoOrNull() ?: return@launch
                if (ensureCloudAuthUid() != null) {
                    runCatching {
                        cloud.createChatWithId(
                            chatId = chatId,
                            title = title,
                            chatType = chatType,
                            memberUids = memberUids,
                            peerName = peerName,
                            peerPublicKey = peerPublicKey,
                            lastPreviewCipher = lastPreviewCipher,
                            lastPreviewIv = lastPreviewIv
                        )
                    }
                }
            }
        }
        return localResult
    }

    override fun observeMessages(chatId: String, userId: String): Flow<List<EncryptedMessage>> {
        val cloudFlow: Flow<List<EncryptedMessage>> = flow {
            val cloud = getCloudRepoOrNull()
            val cloudUid = if (cloud != null) ensureCloudAuthUid() else null
            if (cloud != null && cloudUid != null) {
                emitAll(cloud.observeMessages(chatId, cloudUid))
            } else {
                emit(emptyList())
            }
        }
            .onStart { emit(emptyList()) }
            .catch { e ->
                if (e is CancellationException) throw e
                Log.w(RESILIENT_TAG, "Cloud messages stream unavailable", e)
                emit(emptyList())
            }

        return combine(local.observeMessages(chatId, userId), cloudFlow) { localMsgs, cloudMsgs ->
            (localMsgs + cloudMsgs)
                .distinctBy { it.id }
                .sortedBy { it.createdAt ?: Timestamp(0, 0) }
        }
    }

    override suspend fun sendMessage(
        chatId: String,
        senderName: String,
        memberUids: List<String>,
        ciphertext: String,
        iv: String,
        messageType: String,
        docName: String,
        docMime: String,
        docSizeBytes: Long,
        docChecksum: String,
        docPayloadCipher: String,
        docPayloadIv: String,
        previewCipher: String,
        previewIv: String
    ): Result<String> {
        val msgId = UUID.randomUUID().toString()
        val localResult = local.sendMessageWithId(
            msgId = msgId,
            chatId = chatId,
            senderName = senderName,
            memberUids = memberUids,
            ciphertext = ciphertext,
            iv = iv,
            messageType = messageType,
            docName = docName,
            docMime = docMime,
            docSizeBytes = docSizeBytes,
            docChecksum = docChecksum,
            docPayloadCipher = docPayloadCipher,
            docPayloadIv = docPayloadIv,
            previewCipher = previewCipher,
            previewIv = previewIv
        )
        bgScope.launch {
            val cloud = getCloudRepoOrNull() ?: return@launch
            if (ensureCloudAuthUid() != null) {
                runCatching {
                    cloud.sendMessageWithId(
                        messageId = msgId,
                        chatId = chatId,
                        senderName = senderName,
                        memberUids = memberUids,
                        ciphertext = ciphertext,
                        iv = iv,
                        messageType = messageType,
                        docName = docName,
                        docMime = docMime,
                        docSizeBytes = docSizeBytes,
                        docChecksum = docChecksum,
                        docPayloadCipher = docPayloadCipher,
                        docPayloadIv = docPayloadIv,
                        previewCipher = previewCipher,
                        previewIv = previewIv
                    )
                }
            }
        }
        return localResult
    }

    override suspend fun sendIncomingMessage(
        chatId: String,
        senderId: String,
        senderName: String,
        memberUids: List<String>,
        ciphertext: String,
        iv: String,
        messageType: String,
        previewCipher: String,
        previewIv: String
    ): Result<String> = local.sendIncomingMessage(
        chatId = chatId,
        senderId = senderId,
        senderName = senderName,
        memberUids = memberUids,
        ciphertext = ciphertext,
        iv = iv,
        messageType = messageType,
        previewCipher = previewCipher,
        previewIv = previewIv
    )

    override fun observeContacts(userId: String): Flow<List<SavedContact>> {
        val cloudFlow: Flow<List<SavedContact>> = flow {
            val cloud = getCloudRepoOrNull()
            val cloudUid = if (cloud != null) ensureCloudAuthUid() else null
            if (cloud != null && cloudUid != null) {
                emitAll(cloud.observeContacts(cloudUid))
            } else {
                emit(emptyList())
            }
        }
            .onStart { emit(emptyList()) }
            .catch { e ->
                if (e is CancellationException) throw e
                emit(emptyList())
            }

        return combine(local.observeContacts(userId), cloudFlow) { localContacts, cloudContacts ->
            (localContacts + cloudContacts)
                .distinctBy { it.contactUid.ifBlank { it.id } }
                .sortedBy { it.displayName.lowercase() }
        }
    }

    override suspend fun lookupDirectoryCard(targetUid: String): Result<DirectoryCard?> {
        val cloud = getCloudRepoOrNull() ?: return Result.success(null)
        if (ensureCloudAuthUid() == null) return Result.success(null)
        return runCatching { cloud.lookupDirectoryCard(targetUid).getOrNull() }
    }

    override suspend fun addContact(
        contactUid: String,
        displayName: String,
        handle: String,
        publicKeyBase64: String,
        keyFingerprint: String
    ): Result<String> {
        val localResult = local.addContact(
            contactUid = contactUid,
            displayName = displayName,
            handle = handle,
            publicKeyBase64 = publicKeyBase64,
            keyFingerprint = keyFingerprint
        )
        bgScope.launch {
            val cloud = getCloudRepoOrNull() ?: return@launch
            if (ensureCloudAuthUid() != null) {
                runCatching {
                    cloud.addContact(
                        contactUid = contactUid,
                        displayName = displayName,
                        handle = handle,
                        publicKeyBase64 = publicKeyBase64,
                        keyFingerprint = keyFingerprint
                    )
                }
            }
        }
        return localResult
    }

    override fun observeCalls(userId: String): Flow<List<VideoCallSession>> {
        val cloudFlow: Flow<List<VideoCallSession>> = flow {
            val cloud = getCloudRepoOrNull()
            val cloudUid = if (cloud != null) ensureCloudAuthUid() else null
            if (cloud != null && cloudUid != null) {
                emitAll(cloud.observeCalls(cloudUid))
            } else {
                emit(emptyList())
            }
        }
            .onStart { emit(emptyList()) }
            .catch { e ->
                if (e is CancellationException) throw e
                emit(emptyList())
            }

        return combine(local.observeCalls(userId), cloudFlow) { localCalls, cloudCalls ->
            (localCalls + cloudCalls)
                .distinctBy { it.id }
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
    }

    override suspend fun startCall(
        callerName: String,
        calleeName: String,
        chatId: String,
        memberUids: List<String>,
        callType: String
    ): Result<String> {
        val callId = UUID.randomUUID().toString()
        val localResult = local.startCallWithId(
            callId = callId,
            callerName = callerName,
            calleeName = calleeName,
            chatId = chatId,
            memberUids = memberUids,
            callType = callType
        )
        bgScope.launch {
            val cloud = getCloudRepoOrNull() ?: return@launch
            if (ensureCloudAuthUid() != null) {
                runCatching {
                    cloud.startCallWithId(
                        callId = callId,
                        callerName = callerName,
                        calleeName = calleeName,
                        chatId = chatId,
                        memberUids = memberUids,
                        callType = callType
                    )
                }
            }
        }
        return localResult
    }

    override suspend fun updateCallStatus(
        callId: String,
        status: String,
        durationSeconds: Long
    ): Result<Unit> {
        val localResult = local.updateCallStatus(callId, status, durationSeconds)
        bgScope.launch {
            val cloud = getCloudRepoOrNull() ?: return@launch
            if (ensureCloudAuthUid() != null) {
                runCatching { cloud.updateCallStatus(callId, status, durationSeconds) }
            }
        }
        return localResult
    }

    override fun observeAiTurns(userId: String): Flow<List<AiAssistantTurn>> =
        local.observeAiTurns(userId)

    override suspend fun saveAiTurn(
        role: String,
        mode: String,
        text: String,
        modelUsed: String,
        mediaSummary: String
    ): Result<String> {
        val localResult = local.saveAiTurn(role, mode, text, modelUsed, mediaSummary)
        bgScope.launch {
            val cloud = getCloudRepoOrNull() ?: return@launch
            if (ensureCloudAuthUid() != null) {
                runCatching { cloud.saveAiTurn(role, mode, text, modelUsed, mediaSummary) }
            }
        }
        return localResult
    }

    override fun observeShortReels(): Flow<List<ShortReel>> {
        val cloudFlow: Flow<List<ShortReel>> = flow {
            val cloud = getCloudRepoOrNull()
            val cloudUid = if (cloud != null) ensureCloudAuthUid() else null
            if (cloud != null && cloudUid != null) {
                emitAll(cloud.observeShortReels())
            } else {
                emit(emptyList())
            }
        }
            .onStart { emit(emptyList()) }
            .catch { e ->
                if (e is CancellationException) throw e
                Log.w(RESILIENT_TAG, "Cloud reels stream unavailable; showing local reels", e)
                emit(emptyList())
            }

        return combine(
            local.observeShortReels(),
            cloudFlow,
            deletedReelIds
        ) { localReels, cloudReels, deleted ->
            val cloudById = cloudReels.associateBy { it.id }
            val mergedLocal = localReels.map { localItem ->
                val cloudMatch = cloudById[localItem.id]
                if (cloudMatch != null) {
                    localItem.copy(
                        likeCount = maxOf(localItem.likeCount, cloudMatch.likeCount),
                        mediaUri = localItem.mediaUri.takeIf { hasLocalFile(it) } ?: cloudMatch.mediaUri
                    )
                } else {
                    localItem
                }
            }
            val localIds = mergedLocal.map { it.id }.toSet()
            val extraCloud = cloudReels.filterNot { it.id in localIds }
            (mergedLocal + extraCloud)
                .filterNot { it.id in deleted }
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
    }

    override suspend fun publishShortReel(
        authorName: String,
        title: String,
        caption: String,
        sourceType: String,
        mediaUri: String,
        previewImageBase64: String,
        aiModelUsed: String,
        aiPrompt: String,
        aiAutoSpawned: Boolean
    ): Result<String> {
        val reelId = UUID.randomUUID().toString()
        val localResult = local.publishShortReelWithId(
            reelId = reelId,
            authorName = authorName,
            title = title,
            caption = caption,
            sourceType = sourceType,
            mediaUri = mediaUri,
            previewImageBase64 = previewImageBase64,
            aiModelUsed = aiModelUsed,
            aiPrompt = aiPrompt,
            aiAutoSpawned = aiAutoSpawned
        )
        bgScope.launch {
            val cloud = getCloudRepoOrNull() ?: return@launch
            if (ensureCloudAuthUid() != null) {
                runCatching {
                    cloud.publishShortReelWithId(
                        reelId = reelId,
                        authorName = authorName,
                        title = title,
                        caption = caption,
                        sourceType = sourceType,
                        mediaUri = mediaUri,
                        previewImageBase64 = previewImageBase64,
                        aiModelUsed = aiModelUsed,
                        aiPrompt = aiPrompt,
                        aiAutoSpawned = aiAutoSpawned
                    )
                }
            }
        }
        return localResult
    }

    override suspend fun likeShortReel(reelId: String): Result<Unit> {
        val localResult = local.likeShortReel(reelId)
        bgScope.launch {
            val cloud = getCloudRepoOrNull() ?: return@launch
            if (ensureCloudAuthUid() != null) {
                runCatching { cloud.likeShortReel(reelId) }
            }
        }
        return localResult
    }

    override suspend fun deleteShortReel(reelId: String): Result<Unit> {
        deletedReelIds.update { it + reelId }
        val localResult = local.deleteShortReel(reelId)
        bgScope.launch {
            val cloud = getCloudRepoOrNull() ?: return@launch
            if (ensureCloudAuthUid() != null) {
                runCatching { cloud.deleteShortReel(reelId) }
            }
        }
        return localResult
    }

    override fun observeActiveFeedAds(): Flow<List<SponsoredAd>> {
        val cloudFlow: Flow<List<SponsoredAd>> = flow {
            val cloud = getCloudRepoOrNull()
            val cloudUid = if (cloud != null) ensureCloudAuthUid() else null
            if (cloud != null && cloudUid != null) {
                emitAll(cloud.observeActiveFeedAds())
            } else {
                emit(emptyList())
            }
        }
            .onStart { emit(emptyList()) }
            .catch { e ->
                if (e is CancellationException) throw e
                Log.w(RESILIENT_TAG, "Cloud active ads stream unavailable; showing local ads", e)
                emit(emptyList())
            }

        return combine(
            local.observeActiveFeedAds(),
            cloudFlow,
            deletedAdIds
        ) { localAds, cloudAds, deleted ->
            val now = System.currentTimeMillis()
            val cloudById = cloudAds.associateBy { it.id }
            val mergedLocal = localAds.map { localAd ->
                val cloudMatch = cloudById[localAd.id]
                if (cloudMatch != null) {
                    localAd.copy(
                        impressions = maxOf(localAd.impressions, cloudMatch.impressions),
                        mediaUri = localAd.mediaUri.takeIf { hasLocalFile(it) } ?: cloudMatch.mediaUri
                    )
                } else {
                    localAd
                }
            }
            val localIds = mergedLocal.map { it.id }.toSet()
            val extraCloud = cloudAds.filterNot { it.id in localIds }
            (mergedLocal + extraCloud)
                .filter { it.id !in deleted && it.isCampaignLive(now) }
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
    }

    override fun observeMyAds(userId: String): Flow<List<SponsoredAd>> {
        val cloudFlow: Flow<List<SponsoredAd>> = flow {
            val cloud = getCloudRepoOrNull()
            val cloudUid = if (cloud != null) ensureCloudAuthUid() else null
            if (cloud != null && cloudUid != null) {
                emitAll(cloud.observeMyAds(cloudUid))
            } else {
                emit(emptyList())
            }
        }
            .onStart { emit(emptyList()) }
            .catch { e ->
                if (e is CancellationException) throw e
                Log.w(RESILIENT_TAG, "Cloud myAds stream unavailable; showing local ads", e)
                emit(emptyList())
            }

        return combine(
            local.observeMyAds(userId),
            cloudFlow,
            deletedAdIds
        ) { localAds, cloudAds, deleted ->
            (localAds + cloudAds)
                .distinctBy { it.id }
                .filterNot { it.id in deleted }
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
    }

    override suspend fun createSponsoredAd(
        advertiserName: String,
        headline: String,
        bodyText: String,
        ctaLabel: String,
        targetUrl: String,
        tier: AdDurationTier,
        mediaUri: String,
        previewImageBase64: String
    ): Result<String> {
        val adId = UUID.randomUUID().toString()
        val localResult = local.createSponsoredAdWithId(
            adId = adId,
            advertiserName = advertiserName,
            headline = headline,
            bodyText = bodyText,
            ctaLabel = ctaLabel,
            targetUrl = targetUrl,
            tier = tier,
            mediaUri = mediaUri,
            previewImageBase64 = previewImageBase64
        )
        bgScope.launch {
            val cloud = getCloudRepoOrNull() ?: return@launch
            if (ensureCloudAuthUid() != null) {
                runCatching {
                    cloud.createSponsoredAdWithId(
                        adId = adId,
                        advertiserName = advertiserName,
                        headline = headline,
                        bodyText = bodyText,
                        ctaLabel = ctaLabel,
                        targetUrl = targetUrl,
                        tier = tier,
                        mediaUri = mediaUri,
                        previewImageBase64 = previewImageBase64
                    )
                }
            }
        }
        return localResult
    }

    override suspend fun updateAdBillingStatus(adId: String, newStatus: String): Result<Unit> {
        val localResult = local.updateAdBillingStatus(adId, newStatus)
        bgScope.launch {
            val cloud = getCloudRepoOrNull() ?: return@launch
            if (ensureCloudAuthUid() != null) {
                runCatching { cloud.updateAdBillingStatus(adId, newStatus) }
            }
        }
        return localResult
    }

    override suspend fun recordAdImpression(adId: String): Result<Unit> {
        val localResult = local.recordAdImpression(adId)
        bgScope.launch {
            val cloud = getCloudRepoOrNull() ?: return@launch
            if (ensureCloudAuthUid() != null) {
                runCatching { cloud.recordAdImpression(adId) }
            }
        }
        return localResult
    }

    override suspend fun deleteSponsoredAd(adId: String): Result<Unit> {
        deletedAdIds.update { it + adId }
        val localResult = local.deleteSponsoredAd(adId)
        bgScope.launch {
            val cloud = getCloudRepoOrNull() ?: return@launch
            if (ensureCloudAuthUid() != null) {
                runCatching { cloud.deleteSponsoredAd(adId) }
            }
        }
        return localResult
    }

    private fun hasLocalFile(rawUri: String): Boolean {
        if (!rawUri.startsWith("file://")) return false
        val path = Uri.parse(rawUri).path ?: return false
        return File(path).let { it.exists() && it.length() > 0L }
    }

    private companion object {
        val CLOUD_ALLOWED_CHAT_TYPES = setOf("direct", "group", "vault")
    }
}
