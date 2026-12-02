package com.example.data.repository

import android.content.Context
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
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Persistent local repository for saved Name + Password accounts.
 * Persists chats, E2EE messages, contacts, calls, AI history, Reels, and Ads to
 * per-account storage under filesDir/accounts/<uid>/messenger_data.json.
 */
class PersistentLocalRepository(
    context: Context,
    private val accountUid: String
) : MessengerDataSource {

    private val appContext = context.applicationContext ?: context
    private val ioLock = Any()
    private val accountDir: File by lazy {
        val safeUid = accountUid.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        File(File(appContext.filesDir, "accounts"), safeUid).apply { mkdirs() }
    }
    private val storageFile: File by lazy { File(accountDir, "messenger_data.json") }

    private val profileFlow = MutableStateFlow<UserProfile?>(null)
    private val chatsFlow = MutableStateFlow<List<EncryptedChat>>(emptyList())
    private val messagesFlow = MutableStateFlow<Map<String, List<EncryptedMessage>>>(emptyMap())
    private val contactsFlow = MutableStateFlow<List<SavedContact>>(emptyList())
    private val callsFlow = MutableStateFlow<List<VideoCallSession>>(emptyList())
    private val aiTurnsFlow = MutableStateFlow<List<AiAssistantTurn>>(emptyList())
    private val shortReelsFlow = MutableStateFlow<List<ShortReel>>(emptyList())
    private val sponsoredAdsFlow = MutableStateFlow<List<SponsoredAd>>(emptyList())

    init {
        loadFromDisk()
    }

    override suspend fun ensureUserProvisioned(
        uid: String,
        displayName: String,
        email: String?,
        photoUrl: String?,
        publicKeyBase64: String,
        keyFingerprint: String
    ): Result<Unit> = runCatching {
        val now = Timestamp.now()
        val existing = profileFlow.value
        profileFlow.value = UserProfile(
            id = accountUid,
            userId = accountUid,
            displayName = displayName.trim().ifBlank { existing?.displayName ?: "Usuario" },
            email = email.orEmpty(),
            photoUrl = photoUrl.orEmpty(),
            publicKeyBase64 = publicKeyBase64,
            keyFingerprint = keyFingerprint,
            statusMessage = "Cuenta guardada en dispositivo",
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        saveToDisk()
    }

    override fun observeUserProfile(userId: String): Flow<UserProfile?> = profileFlow

    override fun observeChats(userId: String): Flow<List<EncryptedChat>> = chatsFlow.map { list ->
        list.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
    }

    override suspend fun createChat(
        title: String,
        chatType: String,
        memberUids: List<String>,
        peerName: String,
        peerPublicKey: String,
        lastPreviewCipher: String,
        lastPreviewIv: String
    ): Result<String> = createChatWithId(
        chatId = UUID.randomUUID().toString(),
        title = title,
        chatType = chatType,
        memberUids = memberUids,
        peerName = peerName,
        peerPublicKey = peerPublicKey,
        lastPreviewCipher = lastPreviewCipher,
        lastPreviewIv = lastPreviewIv
    )

    suspend fun createChatWithId(
        chatId: String,
        title: String,
        chatType: String,
        memberUids: List<String>,
        peerName: String = "",
        peerPublicKey: String = "",
        lastPreviewCipher: String = "",
        lastPreviewIv: String = ""
    ): Result<String> = runCatching {
        val now = Timestamp.now()
        val normalizedMembers = (listOf(accountUid) + memberUids).distinct().take(10)
        val newChat = EncryptedChat(
            id = chatId,
            createdBy = accountUid,
            title = title.trim().ifBlank { "Chat Cifrado" }.take(100),
            chatType = chatType,
            memberUids = normalizedMembers,
            peerName = peerName.ifBlank { "Contacto E2EE" },
            peerPublicKey = peerPublicKey,
            lastPreviewCipher = lastPreviewCipher,
            lastPreviewIv = lastPreviewIv,
            encryptionAlgo = "AES-256-GCM",
            createdAt = now,
            updatedAt = now
        )
        chatsFlow.update { current -> listOf(newChat) + current }
        saveToDisk()
        chatId
    }

    override fun observeMessages(chatId: String, userId: String): Flow<List<EncryptedMessage>> =
        messagesFlow.map { map ->
            map[chatId].orEmpty().sortedBy { it.createdAt ?: Timestamp(0, 0) }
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
    ): Result<String> = sendMessageWithId(
        msgId = UUID.randomUUID().toString(),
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

    suspend fun sendMessageWithId(
        msgId: String,
        chatId: String,
        senderName: String,
        memberUids: List<String>,
        ciphertext: String,
        iv: String,
        messageType: String = "text",
        docName: String = "",
        docMime: String = "",
        docSizeBytes: Long = 0L,
        docChecksum: String = "",
        docPayloadCipher: String = "",
        docPayloadIv: String = "",
        previewCipher: String = ciphertext.take(400),
        previewIv: String = iv
    ): Result<String> = runCatching {
        val now = Timestamp.now()
        val message = EncryptedMessage(
            id = msgId,
            chatId = chatId,
            senderId = accountUid,
            senderName = senderName.ifBlank { "Usuario" },
            memberUids = (listOf(accountUid) + memberUids).distinct(),
            ciphertext = ciphertext,
            iv = iv,
            messageType = messageType,
            docName = docName,
            docMime = docMime,
            docSizeBytes = docSizeBytes,
            docChecksum = docChecksum,
            docPayloadCipher = docPayloadCipher,
            docPayloadIv = docPayloadIv,
            createdAt = now
        )
        messagesFlow.update { current ->
            val updatedList = current[chatId].orEmpty() + message
            current + (chatId to updatedList)
        }
        chatsFlow.update { chats ->
            chats.map { chat ->
                if (chat.id == chatId) {
                    chat.copy(
                        lastPreviewCipher = previewCipher.take(500),
                        lastPreviewIv = previewIv.take(64),
                        updatedAt = now
                    )
                } else {
                    chat
                }
            }
        }
        saveToDisk()
        msgId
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
    ): Result<String> = runCatching {
        val msgId = UUID.randomUUID().toString()
        val now = Timestamp.now()
        val message = EncryptedMessage(
            id = msgId,
            chatId = chatId,
            senderId = senderId.ifBlank { "teacher" },
            senderName = senderName.ifBlank { "Maestra" },
            memberUids = (listOf(accountUid) + memberUids).distinct(),
            ciphertext = ciphertext,
            iv = iv,
            messageType = messageType,
            createdAt = now
        )
        messagesFlow.update { current ->
            val updatedList = current[chatId].orEmpty() + message
            current + (chatId to updatedList)
        }
        chatsFlow.update { chats ->
            chats.map { chat ->
                if (chat.id == chatId) {
                    chat.copy(
                        lastPreviewCipher = previewCipher.take(500),
                        lastPreviewIv = previewIv.take(64),
                        updatedAt = now
                    )
                } else {
                    chat
                }
            }
        }
        saveToDisk()
        msgId
    }

    override fun observeContacts(userId: String): Flow<List<SavedContact>> =
        contactsFlow.map { list -> list.sortedBy { it.displayName.lowercase() } }

    override suspend fun lookupDirectoryCard(targetUid: String): Result<DirectoryCard?> =
        Result.success(null)

    override suspend fun addContact(
        contactUid: String,
        displayName: String,
        handle: String,
        publicKeyBase64: String,
        keyFingerprint: String
    ): Result<String> = runCatching {
        val contactId = UUID.randomUUID().toString()
        val now = Timestamp.now()
        val contact = SavedContact(
            id = contactId,
            userId = accountUid,
            contactUid = contactUid.trim(),
            displayName = displayName.trim().ifBlank { "Contacto" },
            handle = handle.trim().ifBlank { "@contacto" },
            publicKeyBase64 = publicKeyBase64,
            keyFingerprint = keyFingerprint,
            createdAt = now,
            updatedAt = now
        )
        contactsFlow.update { it + contact }
        saveToDisk()
        contactId
    }

    override fun observeCalls(userId: String): Flow<List<VideoCallSession>> =
        callsFlow.map { list ->
            list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    override suspend fun startCall(
        callerName: String,
        calleeName: String,
        chatId: String,
        memberUids: List<String>,
        callType: String
    ): Result<String> = startCallWithId(
        callId = UUID.randomUUID().toString(),
        callerName = callerName,
        calleeName = calleeName,
        chatId = chatId,
        memberUids = memberUids,
        callType = callType
    )

    suspend fun startCallWithId(
        callId: String,
        callerName: String,
        calleeName: String,
        chatId: String,
        memberUids: List<String>,
        callType: String = "video"
    ): Result<String> = runCatching {
        val now = Timestamp.now()
        val call = VideoCallSession(
            id = callId,
            callerId = accountUid,
            callerName = callerName.ifBlank { "Usuario" },
            calleeName = calleeName.ifBlank { "Sala Segura" },
            chatId = chatId,
            memberUids = (listOf(accountUid) + memberUids).distinct(),
            callType = callType,
            status = "active",
            isEncrypted = true,
            durationSeconds = 0L,
            createdAt = now,
            updatedAt = now
        )
        callsFlow.update { listOf(call) + it }
        saveToDisk()
        callId
    }

    override suspend fun updateCallStatus(
        callId: String,
        status: String,
        durationSeconds: Long
    ): Result<Unit> = runCatching {
        val now = Timestamp.now()
        callsFlow.update { calls ->
            calls.map { call ->
                if (call.id == callId && call.status != "ended") {
                    call.copy(
                        status = status,
                        durationSeconds = durationSeconds.coerceIn(0L, 86400L),
                        updatedAt = now
                    )
                } else {
                    call
                }
            }
        }
        saveToDisk()
    }

    override fun observeAiTurns(userId: String): Flow<List<AiAssistantTurn>> =
        aiTurnsFlow.map { list -> list.sortedBy { it.createdAt ?: Timestamp(0, 0) } }

    override suspend fun saveAiTurn(
        role: String,
        mode: String,
        text: String,
        modelUsed: String,
        mediaSummary: String
    ): Result<String> = runCatching {
        val turnId = UUID.randomUUID().toString()
        val turn = AiAssistantTurn(
            id = turnId,
            userId = accountUid,
            role = role,
            mode = mode,
            text = text.take(16000),
            modelUsed = modelUsed.take(80),
            mediaSummary = mediaSummary.take(300),
            createdAt = Timestamp.now()
        )
        aiTurnsFlow.update { it + turn }
        saveToDisk()
        turnId
    }

    override fun observeShortReels(): Flow<List<ShortReel>> = shortReelsFlow.map { list ->
        list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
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
    ): Result<String> = publishShortReelWithId(
        reelId = UUID.randomUUID().toString(),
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

    suspend fun publishShortReelWithId(
        reelId: String,
        authorName: String,
        title: String,
        caption: String,
        sourceType: String,
        mediaUri: String = "",
        previewImageBase64: String = "",
        aiModelUsed: String = "",
        aiPrompt: String = "",
        aiAutoSpawned: Boolean = false
    ): Result<String> = runCatching {
        val safeSource = if (sourceType == "ai_generated") "ai_generated" else "user_video"
        val reel = ShortReel(
            id = reelId,
            authorId = accountUid,
            authorName = authorName.trim().ifBlank { "Creador Facuedu" }.take(80),
            title = title.trim().ifBlank { "Short en Facuedu" }.take(120),
            caption = caption.trim().take(500),
            sourceType = safeSource,
            mediaUri = mediaUri.take(2000),
            previewImageBase64 = previewImageBase64.take(350000),
            aiModelUsed = aiModelUsed.take(80),
            aiPrompt = aiPrompt.take(500),
            likeCount = 0L,
            aiAutoSpawned = aiAutoSpawned,
            createdAt = Timestamp.now()
        )
        shortReelsFlow.update { listOf(reel) + it }
        saveToDisk()
        reelId
    }

    override suspend fun likeShortReel(reelId: String): Result<Unit> = runCatching {
        shortReelsFlow.update { reels ->
            reels.map { if (it.id == reelId) it.copy(likeCount = it.likeCount + 1L) else it }
        }
        saveToDisk()
    }

    override suspend fun deleteShortReel(reelId: String): Result<Unit> = runCatching {
        shortReelsFlow.update { reels -> reels.filterNot { it.id == reelId } }
        saveToDisk()
    }

    override fun observeActiveFeedAds(): Flow<List<SponsoredAd>> = sponsoredAdsFlow.map { ads ->
        val now = System.currentTimeMillis()
        ads.filter { it.isCampaignLive(now) }
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
    }

    override fun observeMyAds(userId: String): Flow<List<SponsoredAd>> = sponsoredAdsFlow.map { ads ->
        ads.filter { it.ownerId == userId }
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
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
    ): Result<String> = createSponsoredAdWithId(
        adId = UUID.randomUUID().toString(),
        advertiserName = advertiserName,
        headline = headline,
        bodyText = bodyText,
        ctaLabel = ctaLabel,
        targetUrl = targetUrl,
        tier = tier,
        mediaUri = mediaUri,
        previewImageBase64 = previewImageBase64
    )

    suspend fun createSponsoredAdWithId(
        adId: String,
        advertiserName: String,
        headline: String,
        bodyText: String,
        ctaLabel: String,
        targetUrl: String,
        tier: AdDurationTier,
        mediaUri: String = "",
        previewImageBase64: String = ""
    ): Result<String> = runCatching {
        val safeMediaUri = mediaUri.trim()
        require(safeMediaUri.isNotBlank()) { "El anuncio debe incluir un video obligatorio." }
        val isFree24h = tier == AdDurationTier.HOURS_24
        val ad = SponsoredAd(
            id = adId,
            ownerId = accountUid,
            advertiserName = advertiserName.trim().ifBlank { "Anunciante" }.take(80),
            headline = headline.trim().ifBlank { "Anuncio en Reels" }.take(100),
            bodyText = bodyText.trim().ifBlank { "Promoción en Facuedu.uy Mennseger" }.take(300),
            ctaLabel = ctaLabel.trim().ifBlank { "Ver más" }.take(40),
            targetUrl = targetUrl.trim().take(500),
            durationTier = tier.wireId,
            durationHours = tier.durationHours,
            priceCents = tier.priceCents,
            billingStatus = if (isFree24h) "free_active" else "pending_payment",
            mediaUri = safeMediaUri.take(2000),
            previewImageBase64 = previewImageBase64.take(350000),
            expiresAtMillis = if (isFree24h) System.currentTimeMillis() + 24L * 60L * 60L * 1000L else 0L,
            impressions = 0L,
            createdAt = Timestamp.now()
        )
        sponsoredAdsFlow.update { listOf(ad) + it }
        saveToDisk()
        adId
    }

    override suspend fun updateAdBillingStatus(adId: String, newStatus: String): Result<Unit> = runCatching {
        sponsoredAdsFlow.update { ads ->
            ads.map { ad ->
                if (ad.id != adId) ad
                else {
                    val allowed = if (ad.durationTier == AdDurationTier.HOURS_24.wireId) {
                        newStatus in setOf("free_active", "paused", "expired")
                    } else {
                        newStatus in setOf("pending_payment", "paused", "expired")
                    }
                    if (allowed) ad.copy(billingStatus = newStatus) else ad
                }
            }
        }
        saveToDisk()
    }

    override suspend fun recordAdImpression(adId: String): Result<Unit> = runCatching {
        sponsoredAdsFlow.update { ads ->
            ads.map { if (it.id == adId) it.copy(impressions = it.impressions + 1L) else it }
        }
        saveToDisk()
    }

    override suspend fun deleteSponsoredAd(adId: String): Result<Unit> = runCatching {
        sponsoredAdsFlow.update { ads -> ads.filterNot { it.id == adId } }
        saveToDisk()
    }

    private fun saveToDisk() {
        synchronized(ioLock) {
            runCatching {
                val root = JSONObject().apply {
                    profileFlow.value?.let { p ->
                        put(
                            "profile",
                            JSONObject().apply {
                                put("id", p.id)
                                put("userId", p.userId)
                                put("displayName", p.displayName)
                                put("email", p.email)
                                put("photoUrl", p.photoUrl)
                                put("publicKeyBase64", p.publicKeyBase64)
                                put("keyFingerprint", p.keyFingerprint)
                                put("statusMessage", p.statusMessage)
                                put("createdAtMillis", p.createdAt.toMillis())
                                put("updatedAtMillis", p.updatedAt.toMillis())
                            }
                        )
                    }
                    put("chats", JSONArray().apply {
                        chatsFlow.value.forEach { c ->
                            put(JSONObject().apply {
                                put("id", c.id)
                                put("createdBy", c.createdBy)
                                put("title", c.title)
                                put("chatType", c.chatType)
                                put("memberUids", JSONArray(c.memberUids))
                                put("peerName", c.peerName)
                                put("peerPublicKey", c.peerPublicKey)
                                put("lastPreviewCipher", c.lastPreviewCipher)
                                put("lastPreviewIv", c.lastPreviewIv)
                                put("encryptionAlgo", c.encryptionAlgo)
                                put("createdAtMillis", c.createdAt.toMillis())
                                put("updatedAtMillis", c.updatedAt.toMillis())
                            })
                        }
                    })
                    put("messages", JSONObject().apply {
                        messagesFlow.value.forEach { (chatId, msgs) ->
                            put(chatId, JSONArray().apply {
                                msgs.forEach { m ->
                                    put(JSONObject().apply {
                                        put("id", m.id)
                                        put("chatId", m.chatId)
                                        put("senderId", m.senderId)
                                        put("senderName", m.senderName)
                                        put("memberUids", JSONArray(m.memberUids))
                                        put("ciphertext", m.ciphertext)
                                        put("iv", m.iv)
                                        put("messageType", m.messageType)
                                        put("docName", m.docName)
                                        put("docMime", m.docMime)
                                        put("docSizeBytes", m.docSizeBytes)
                                        put("docChecksum", m.docChecksum)
                                        put("docPayloadCipher", m.docPayloadCipher)
                                        put("docPayloadIv", m.docPayloadIv)
                                        put("createdAtMillis", m.createdAt.toMillis())
                                    })
                                }
                            })
                        }
                    })
                    put("contacts", JSONArray().apply {
                        contactsFlow.value.forEach { c ->
                            put(JSONObject().apply {
                                put("id", c.id)
                                put("userId", c.userId)
                                put("contactUid", c.contactUid)
                                put("displayName", c.displayName)
                                put("handle", c.handle)
                                put("publicKeyBase64", c.publicKeyBase64)
                                put("keyFingerprint", c.keyFingerprint)
                                put("createdAtMillis", c.createdAt.toMillis())
                                put("updatedAtMillis", c.updatedAt.toMillis())
                            })
                        }
                    })
                    put("calls", JSONArray().apply {
                        callsFlow.value.forEach { call ->
                            put(JSONObject().apply {
                                put("id", call.id)
                                put("callerId", call.callerId)
                                put("callerName", call.callerName)
                                put("calleeName", call.calleeName)
                                put("chatId", call.chatId)
                                put("memberUids", JSONArray(call.memberUids))
                                put("callType", call.callType)
                                put("status", call.status)
                                put("isEncrypted", call.isEncrypted)
                                put("durationSeconds", call.durationSeconds)
                                put("createdAtMillis", call.createdAt.toMillis())
                                put("updatedAtMillis", call.updatedAt.toMillis())
                            })
                        }
                    })
                    put("aiTurns", JSONArray().apply {
                        aiTurnsFlow.value.forEach { t ->
                            put(JSONObject().apply {
                                put("id", t.id)
                                put("userId", t.userId)
                                put("role", t.role)
                                put("mode", t.mode)
                                put("text", t.text)
                                put("modelUsed", t.modelUsed)
                                put("mediaSummary", t.mediaSummary)
                                put("createdAtMillis", t.createdAt.toMillis())
                            })
                        }
                    })
                    put("shortReels", JSONArray().apply {
                        shortReelsFlow.value.forEach { r ->
                            put(JSONObject().apply {
                                put("id", r.id)
                                put("authorId", r.authorId)
                                put("authorName", r.authorName)
                                put("title", r.title)
                                put("caption", r.caption)
                                put("sourceType", r.sourceType)
                                put("mediaUri", r.mediaUri)
                                put("previewImageBase64", r.previewImageBase64)
                                put("aiModelUsed", r.aiModelUsed)
                                put("aiPrompt", r.aiPrompt)
                                put("likeCount", r.likeCount)
                                put("aiAutoSpawned", r.aiAutoSpawned)
                                put("createdAtMillis", r.createdAt.toMillis())
                            })
                        }
                    })
                    put("sponsoredAds", JSONArray().apply {
                        sponsoredAdsFlow.value.forEach { a ->
                            put(JSONObject().apply {
                                put("id", a.id)
                                put("ownerId", a.ownerId)
                                put("advertiserName", a.advertiserName)
                                put("headline", a.headline)
                                put("bodyText", a.bodyText)
                                put("ctaLabel", a.ctaLabel)
                                put("targetUrl", a.targetUrl)
                                put("durationTier", a.durationTier)
                                put("durationHours", a.durationHours)
                                put("priceCents", a.priceCents)
                                put("billingStatus", a.billingStatus)
                                put("mediaUri", a.mediaUri)
                                put("previewImageBase64", a.previewImageBase64)
                                put("expiresAtMillis", a.expiresAtMillis)
                                put("impressions", a.impressions)
                                put("createdAtMillis", a.createdAt.toMillis())
                            })
                        }
                    })
                }
                val tmp = File(accountDir, "messenger_data.json.tmp")
                tmp.writeText(root.toString())
                if (!tmp.renameTo(storageFile)) {
                    storageFile.writeText(root.toString())
                    tmp.delete()
                }
            }
        }
    }

    private fun loadFromDisk() {
        synchronized(ioLock) {
            if (!storageFile.exists()) return
            runCatching {
                val root = JSONObject(storageFile.readText())
                root.optJSONObject("profile")?.let { p ->
                    profileFlow.value = UserProfile(
                        id = p.optString("id"),
                        userId = p.optString("userId"),
                        displayName = p.optString("displayName"),
                        email = p.optString("email"),
                        photoUrl = p.optString("photoUrl"),
                        publicKeyBase64 = p.optString("publicKeyBase64"),
                        keyFingerprint = p.optString("keyFingerprint"),
                        statusMessage = p.optString("statusMessage"),
                        createdAt = p.optLong("createdAtMillis").toTimestampOrNull(),
                        updatedAt = p.optLong("updatedAtMillis").toTimestampOrNull()
                    )
                }

                root.optJSONArray("chats")?.let { arr ->
                    val list = buildList {
                        for (i in 0 until arr.length()) {
                            val c = arr.optJSONObject(i) ?: continue
                            add(
                                EncryptedChat(
                                    id = c.optString("id"),
                                    createdBy = c.optString("createdBy"),
                                    title = c.optString("title"),
                                    chatType = c.optString("chatType", "direct"),
                                    memberUids = c.optJSONArray("memberUids").toStringList(),
                                    peerName = c.optString("peerName"),
                                    peerPublicKey = c.optString("peerPublicKey"),
                                    lastPreviewCipher = c.optString("lastPreviewCipher"),
                                    lastPreviewIv = c.optString("lastPreviewIv"),
                                    encryptionAlgo = c.optString("encryptionAlgo", "AES-256-GCM"),
                                    createdAt = c.optLong("createdAtMillis").toTimestampOrNull(),
                                    updatedAt = c.optLong("updatedAtMillis").toTimestampOrNull()
                                )
                            )
                        }
                    }
                    chatsFlow.value = list
                }

                root.optJSONObject("messages")?.let { mapObj ->
                    val resultMap = mutableMapOf<String, List<EncryptedMessage>>()
                    val keys = mapObj.keys()
                    while (keys.hasNext()) {
                        val chatId = keys.next()
                        val arr = mapObj.optJSONArray(chatId) ?: continue
                        val msgs = buildList {
                            for (i in 0 until arr.length()) {
                                val m = arr.optJSONObject(i) ?: continue
                                add(
                                    EncryptedMessage(
                                        id = m.optString("id"),
                                        chatId = m.optString("chatId"),
                                        senderId = m.optString("senderId"),
                                        senderName = m.optString("senderName"),
                                        memberUids = m.optJSONArray("memberUids").toStringList(),
                                        ciphertext = m.optString("ciphertext"),
                                        iv = m.optString("iv"),
                                        messageType = m.optString("messageType", "text"),
                                        docName = m.optString("docName"),
                                        docMime = m.optString("docMime"),
                                        docSizeBytes = m.optLong("docSizeBytes"),
                                        docChecksum = m.optString("docChecksum"),
                                        docPayloadCipher = m.optString("docPayloadCipher"),
                                        docPayloadIv = m.optString("docPayloadIv"),
                                        createdAt = m.optLong("createdAtMillis").toTimestampOrNull()
                                    )
                                )
                            }
                        }
                        resultMap[chatId] = msgs
                    }
                    messagesFlow.value = resultMap
                }

                root.optJSONArray("contacts")?.let { arr ->
                    contactsFlow.value = buildList {
                        for (i in 0 until arr.length()) {
                            val c = arr.optJSONObject(i) ?: continue
                            add(
                                SavedContact(
                                    id = c.optString("id"),
                                    userId = c.optString("userId"),
                                    contactUid = c.optString("contactUid"),
                                    displayName = c.optString("displayName"),
                                    handle = c.optString("handle"),
                                    publicKeyBase64 = c.optString("publicKeyBase64"),
                                    keyFingerprint = c.optString("keyFingerprint"),
                                    createdAt = c.optLong("createdAtMillis").toTimestampOrNull(),
                                    updatedAt = c.optLong("updatedAtMillis").toTimestampOrNull()
                                )
                            )
                        }
                    }
                }

                root.optJSONArray("calls")?.let { arr ->
                    callsFlow.value = buildList {
                        for (i in 0 until arr.length()) {
                            val call = arr.optJSONObject(i) ?: continue
                            add(
                                VideoCallSession(
                                    id = call.optString("id"),
                                    callerId = call.optString("callerId"),
                                    callerName = call.optString("callerName"),
                                    calleeName = call.optString("calleeName"),
                                    chatId = call.optString("chatId"),
                                    memberUids = call.optJSONArray("memberUids").toStringList(),
                                    callType = call.optString("callType", "video"),
                                    status = call.optString("status", "ended"),
                                    isEncrypted = call.optBoolean("isEncrypted", true),
                                    durationSeconds = call.optLong("durationSeconds"),
                                    createdAt = call.optLong("createdAtMillis").toTimestampOrNull(),
                                    updatedAt = call.optLong("updatedAtMillis").toTimestampOrNull()
                                )
                            )
                        }
                    }
                }

                root.optJSONArray("aiTurns")?.let { arr ->
                    aiTurnsFlow.value = buildList {
                        for (i in 0 until arr.length()) {
                            val t = arr.optJSONObject(i) ?: continue
                            add(
                                AiAssistantTurn(
                                    id = t.optString("id"),
                                    userId = t.optString("userId"),
                                    role = t.optString("role", "user"),
                                    mode = t.optString("mode", "chat"),
                                    text = t.optString("text"),
                                    modelUsed = t.optString("modelUsed"),
                                    mediaSummary = t.optString("mediaSummary"),
                                    createdAt = t.optLong("createdAtMillis").toTimestampOrNull()
                                )
                            )
                        }
                    }
                }

                root.optJSONArray("shortReels")?.let { arr ->
                    shortReelsFlow.value = buildList {
                        for (i in 0 until arr.length()) {
                            val r = arr.optJSONObject(i) ?: continue
                            add(
                                ShortReel(
                                    id = r.optString("id"),
                                    authorId = r.optString("authorId"),
                                    authorName = r.optString("authorName"),
                                    title = r.optString("title"),
                                    caption = r.optString("caption"),
                                    sourceType = r.optString("sourceType", "user_video"),
                                    mediaUri = r.optString("mediaUri"),
                                    previewImageBase64 = r.optString("previewImageBase64"),
                                    aiModelUsed = r.optString("aiModelUsed"),
                                    aiPrompt = r.optString("aiPrompt"),
                                    likeCount = r.optLong("likeCount"),
                                    aiAutoSpawned = r.optBoolean("aiAutoSpawned", false),
                                    createdAt = r.optLong("createdAtMillis").toTimestampOrNull()
                                )
                            )
                        }
                    }
                }

                root.optJSONArray("sponsoredAds")?.let { arr ->
                    sponsoredAdsFlow.value = buildList {
                        for (i in 0 until arr.length()) {
                            val a = arr.optJSONObject(i) ?: continue
                            add(
                                SponsoredAd(
                                    id = a.optString("id"),
                                    ownerId = a.optString("ownerId"),
                                    advertiserName = a.optString("advertiserName"),
                                    headline = a.optString("headline"),
                                    bodyText = a.optString("bodyText"),
                                    ctaLabel = a.optString("ctaLabel", "Ver más"),
                                    targetUrl = a.optString("targetUrl"),
                                    durationTier = a.optString("durationTier", "24_hours"),
                                    durationHours = a.optInt("durationHours", 24),
                                    priceCents = a.optInt("priceCents", 0),
                                    billingStatus = a.optString("billingStatus", "free_active"),
                                    mediaUri = a.optString("mediaUri"),
                                    previewImageBase64 = a.optString("previewImageBase64"),
                                    expiresAtMillis = a.optLong("expiresAtMillis"),
                                    impressions = a.optLong("impressions"),
                                    createdAt = a.optLong("createdAtMillis").toTimestampOrNull()
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    private fun Timestamp?.toMillis(): Long {
        if (this == null) return 0L
        return seconds * 1000L + (nanoseconds / 1_000_000L)
    }

    private fun Long.toTimestampOrNull(): Timestamp? {
        if (this <= 0L) return null
        return Timestamp(this / 1000L, ((this % 1000L) * 1_000_000L).toInt())
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length()) {
                val item = optString(i)
                if (item.isNotBlank()) add(item)
            }
        }
    }
}
