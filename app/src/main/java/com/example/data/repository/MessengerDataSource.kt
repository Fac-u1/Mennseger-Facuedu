package com.example.data.repository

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
import kotlinx.coroutines.flow.Flow

interface MessengerDataSource {
    suspend fun ensureUserProvisioned(
        uid: String,
        displayName: String,
        email: String?,
        photoUrl: String?,
        publicKeyBase64: String,
        keyFingerprint: String
    ): Result<Unit>

    fun observeUserProfile(userId: String): Flow<UserProfile?>

    fun observeChats(userId: String): Flow<List<EncryptedChat>>

    suspend fun createChat(
        title: String,
        chatType: String,
        memberUids: List<String>,
        peerName: String = "",
        peerPublicKey: String = "",
        lastPreviewCipher: String = "",
        lastPreviewIv: String = ""
    ): Result<String>

    fun observeMessages(chatId: String, userId: String): Flow<List<EncryptedMessage>>

    suspend fun sendMessage(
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
    ): Result<String>

    suspend fun sendIncomingMessage(
        chatId: String,
        senderId: String,
        senderName: String,
        memberUids: List<String>,
        ciphertext: String,
        iv: String,
        messageType: String = "text",
        previewCipher: String = ciphertext.take(400),
        previewIv: String = iv
    ): Result<String> = sendMessage(
        chatId = chatId,
        senderName = senderName,
        memberUids = memberUids,
        ciphertext = ciphertext,
        iv = iv,
        messageType = messageType,
        previewCipher = previewCipher,
        previewIv = previewIv
    )

    fun observeContacts(userId: String): Flow<List<SavedContact>>

    suspend fun lookupDirectoryCard(targetUid: String): Result<DirectoryCard?>

    suspend fun addContact(
        contactUid: String,
        displayName: String,
        handle: String,
        publicKeyBase64: String = "",
        keyFingerprint: String = ""
    ): Result<String>

    fun observeCalls(userId: String): Flow<List<VideoCallSession>>

    suspend fun startCall(
        callerName: String,
        calleeName: String,
        chatId: String,
        memberUids: List<String>,
        callType: String = "video"
    ): Result<String>

    suspend fun updateCallStatus(
        callId: String,
        status: String,
        durationSeconds: Long
    ): Result<Unit>

    fun observeAiTurns(userId: String): Flow<List<AiAssistantTurn>>

    suspend fun saveAiTurn(
        role: String,
        mode: String,
        text: String,
        modelUsed: String,
        mediaSummary: String = ""
    ): Result<String>

    fun observeShortReels(): Flow<List<ShortReel>>

    suspend fun publishShortReel(
        authorName: String,
        title: String,
        caption: String,
        sourceType: String,
        mediaUri: String = "",
        previewImageBase64: String = "",
        aiModelUsed: String = "",
        aiPrompt: String = "",
        aiAutoSpawned: Boolean = false
    ): Result<String>

    suspend fun likeShortReel(reelId: String): Result<Unit>

    suspend fun deleteShortReel(reelId: String): Result<Unit>

    fun observeActiveFeedAds(): Flow<List<SponsoredAd>>

    fun observeMyAds(userId: String): Flow<List<SponsoredAd>>

    suspend fun createSponsoredAd(
        advertiserName: String,
        headline: String,
        bodyText: String,
        ctaLabel: String,
        targetUrl: String,
        tier: AdDurationTier,
        mediaUri: String = "",
        previewImageBase64: String = ""
    ): Result<String>

    suspend fun updateAdBillingStatus(adId: String, newStatus: String): Result<Unit>

    suspend fun recordAdImpression(adId: String): Result<Unit>

    suspend fun deleteSponsoredAd(adId: String): Result<Unit>
}
