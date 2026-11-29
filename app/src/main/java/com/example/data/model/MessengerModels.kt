package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val publicKeyBase64: String = "",
    val keyFingerprint: String = "",
    val statusMessage: String = "Disponible en Facuedu.uy Mennseger",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DirectoryCard(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val handle: String = "",
    val publicKeyBase64: String = "",
    val keyFingerprint: String = "",
    val isOnline: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedContact(
    @DocumentId val id: String = "",
    val userId: String = "",
    val contactUid: String = "",
    val displayName: String = "",
    val handle: String = "",
    val publicKeyBase64: String = "",
    val keyFingerprint: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EncryptedChat(
    @DocumentId val id: String = "",
    val createdBy: String = "",
    val title: String = "",
    val chatType: String = "direct",
    val memberUids: List<String> = emptyList(),
    val peerName: String = "",
    val peerPublicKey: String = "",
    val lastPreviewCipher: String = "",
    val lastPreviewIv: String = "",
    val encryptionAlgo: String = "AES-256-GCM",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EncryptedMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val memberUids: List<String> = emptyList(),
    val ciphertext: String = "",
    val iv: String = "",
    val messageType: String = "text",
    val docName: String = "",
    val docMime: String = "",
    val docSizeBytes: Long = 0L,
    val docChecksum: String = "",
    val docPayloadCipher: String = "",
    val docPayloadIv: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VideoCallSession(
    @DocumentId val id: String = "",
    val callerId: String = "",
    val callerName: String = "",
    val calleeName: String = "",
    val chatId: String = "",
    val memberUids: List<String> = emptyList(),
    val callType: String = "video",
    val status: String = "active",
    val isEncrypted: Boolean = true,
    val durationSeconds: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AiAssistantTurn(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "user",
    val mode: String = "chat",
    val text: String = "",
    val modelUsed: String = "",
    val mediaSummary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class AdDurationTier(
    val wireId: String,
    val durationHours: Int,
    val priceCents: Int,
    val label: String,
    val priceLabel: String,
    val isFree: Boolean
) {
    HOURS_24("24_hours", 24, 0, "24 horas", "GRATIS ($0)", true),
    DAYS_3("3_days", 72, 299, "3 días", "$2.99 USD", false),
    DAYS_5("5_days", 120, 449, "5 días", "$4.49 USD", false),
    DAYS_7("7_days", 168, 599, "7 días", "$5.99 USD", false),
    MONTH_1("1_month", 720, 1499, "1 mes", "$14.99 USD", false);

    companion object {
        fun fromWireId(raw: String): AdDurationTier =
            entries.firstOrNull { it.wireId == raw } ?: HOURS_24
    }
}

@Keep
@IgnoreExtraProperties
data class ShortReel(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val title: String = "",
    val caption: String = "",
    val sourceType: String = "user_video",
    val mediaUri: String = "",
    val previewImageBase64: String = "",
    val aiModelUsed: String = "",
    val aiPrompt: String = "",
    val likeCount: Long = 0L,
    val aiAutoSpawned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SponsoredAd(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val advertiserName: String = "",
    val headline: String = "",
    val bodyText: String = "",
    val ctaLabel: String = "Ver más",
    val targetUrl: String = "",
    val durationTier: String = "24_hours",
    val durationHours: Int = 24,
    val priceCents: Int = 0,
    val billingStatus: String = "free_active",
    val mediaUri: String = "",
    val previewImageBase64: String = "",
    val expiresAtMillis: Long = 0L,
    val impressions: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @get:Exclude val localVideoResName: String = "",
    @get:Exclude val internalTargetRoute: String = ""
)

fun SponsoredAd.isCampaignLive(nowMillis: Long = System.currentTimeMillis()): Boolean {
    return billingStatus == "free_active" && (expiresAtMillis == 0L || expiresAtMillis > nowMillis)
}

object BundledPromoAds {
    const val ROUTE_CHATS = "chats"
    const val ROUTE_FACU_IA = "facu_ia"
    const val ROUTE_SECURITY = "security"

    val officialVideoAds: List<SponsoredAd> = listOf(
        SponsoredAd(
            id = "bundled_ad_a1_tus_mensajes",
            ownerId = "facuedu_official",
            advertiserName = "Facuedu.uy Mennseger",
            headline = "¿Quién lee tus chats? Solo ustedes dos",
            bodyText = "Tus mensajes viajan cifrados de extremo a extremo (ECDH P-256 + AES-256-GCM) con verificación Safety Number. Android y Windows · Hecho en Uruguay.",
            ctaLabel = "Ver Seguridad E2EE",
            durationTier = AdDurationTier.HOURS_24.wireId,
            durationHours = 24,
            priceCents = 0,
            billingStatus = "free_active",
            expiresAtMillis = 0L,
            localVideoResName = "ad_a1_tus_mensajes",
            internalTargetRoute = ROUTE_SECURITY
        ),
        SponsoredAd(
            id = "bundled_ad_a2_todo_en_una_app",
            ownerId = "facuedu_official",
            advertiserName = "Facuedu.uy Mennseger",
            headline = "Todo en una sola app · Hecho en Uruguay",
            bodyText = "Chat cifrado, videollamadas en vivo, documentos verificados con SHA-256, asistente FacuIA, fotos, video y música con IA.",
            ctaLabel = "Explorar Chats",
            durationTier = AdDurationTier.HOURS_24.wireId,
            durationHours = 24,
            priceCents = 0,
            billingStatus = "free_active",
            expiresAtMillis = 0L,
            localVideoResName = "ad_a2_todo_en_una_app",
            internalTargetRoute = ROUTE_CHATS
        ),
        SponsoredAd(
            id = "bundled_ad_t1_cambiador_frases",
            ownerId = "facuedu_official",
            advertiserName = "Facuedu.uy · FacuIA",
            headline = "Decilo con el tono justo · Cambiador de frases",
            bodyText = "Elegante, divertido o dramático: FacuIA reescribe tu mensaje al instante con el tono que querés.",
            ctaLabel = "Probar FacuIA",
            durationTier = AdDurationTier.HOURS_24.wireId,
            durationHours = 24,
            priceCents = 0,
            billingStatus = "free_active",
            expiresAtMillis = 0L,
            localVideoResName = "ad_t1_cambiador_frases",
            internalTargetRoute = ROUTE_FACU_IA
        )
    )
}
