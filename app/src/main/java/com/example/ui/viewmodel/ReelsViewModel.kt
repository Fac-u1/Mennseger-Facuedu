package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ai.FacuAiService
import com.example.data.model.AdDurationTier
import com.example.data.model.BundledPromoAds
import com.example.data.model.ShortReel
import com.example.data.model.SponsoredAd
import com.example.data.model.isCampaignLive
import com.example.data.repository.MessengerDataSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

private const val REELS_TAG = "ReelsViewModel"

sealed interface ReelsFeedEntry {
    val stableKey: String

    data class ReelItem(val reel: ShortReel) : ReelsFeedEntry {
        override val stableKey: String = "reel_${reel.id}"
    }

    data class AdItem(val ad: SponsoredAd) : ReelsFeedEntry {
        override val stableKey: String = "ad_${ad.id}"
    }
}

class ReelsViewModel(
    private val appContext: Context,
    private val repository: MessengerDataSource,
    private val aiService: FacuAiService,
    private val currentUserId: String,
    private val currentUserName: String
) : ViewModel() {

    private val _autoGenerateEnabled = MutableStateFlow(true)
    val autoGenerateEnabled: StateFlow<Boolean> = _autoGenerateEnabled.asStateFlow()

    private val _isGeneratingAiShort = MutableStateFlow(false)
    val isGeneratingAiShort: StateFlow<Boolean> = _isGeneratingAiShort.asStateFlow()

    private val _isUploadingVideo = MutableStateFlow(false)
    val isUploadingVideo: StateFlow<Boolean> = _isUploadingVideo.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _likedReelIds = MutableStateFlow<Set<String>>(emptySet())
    val likedReelIds: StateFlow<Set<String>> = _likedReelIds.asStateFlow()

    private val isGuestAccount = currentUserId.startsWith("guest_")
    private val prefs by lazy {
        appContext.getSharedPreferences("facuedu_reels_prefs_$currentUserId", Context.MODE_PRIVATE)
    }

    private val _disabledBundledAdIds = MutableStateFlow<Set<String>>(
        if (isGuestAccount) emptySet()
        else prefs.getStringSet("disabled_bundled_ads", emptySet())?.toSet().orEmpty()
    )
    val disabledBundledAdIds: StateFlow<Set<String>> = _disabledBundledAdIds.asStateFlow()

    private val _bundledAdImpressions = MutableStateFlow<Map<String, Long>>(
        if (isGuestAccount) emptyMap() else loadBundledImpressions()
    )
    val bundledAdImpressions: StateFlow<Map<String, Long>> = _bundledAdImpressions.asStateFlow()

    private val recordedImpressions = mutableSetOf<String>()
    private var lastAutoSpawnMillis = 0L

    private fun loadBundledImpressions(): Map<String, Long> =
        BundledPromoAds.officialVideoAds.associate { ad ->
            ad.id to prefs.getLong("imp_${ad.id}", 0L)
        }.filterValues { it > 0L }

    private val reelsFlow: StateFlow<UiState<List<ShortReel>>> = repository.observeShortReels()
        .map<List<ShortReel>, UiState<List<ShortReel>>> { UiState.Success(it) }
        .catch { e ->
            if (e is CancellationException) throw e
            Log.e(REELS_TAG, "Error loading Reels", e)
            emit(UiState.Error(e.localizedMessage ?: "No se pudieron cargar los Reels."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    private val activeAdsFlow: StateFlow<List<SponsoredAd>?> = repository.observeActiveFeedAds()
        .map<List<SponsoredAd>, List<SponsoredAd>?> { ads ->
            val now = System.currentTimeMillis()
            ads.filter { it.isCampaignLive(now) }
        }
        .catch { e ->
            if (e is CancellationException) throw e
            Log.e(REELS_TAG, "Error loading active feed ads", e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val myAdsState: StateFlow<UiState<List<SponsoredAd>>> = repository.observeMyAds(currentUserId)
        .map<List<SponsoredAd>, UiState<List<SponsoredAd>>> { UiState.Success(it) }
        .catch { e ->
            if (e is CancellationException) throw e
            emit(UiState.Error(e.localizedMessage ?: "No se pudieron cargar tus anuncios."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    val feedState: StateFlow<UiState<List<ReelsFeedEntry>>> = combine(
        reelsFlow,
        activeAdsFlow,
        _disabledBundledAdIds
    ) { reelsUi, userAds, disabledBundled ->
        if (reelsUi is UiState.Loading || userAds == null) {
            return@combine UiState.Loading
        }
        val reelsList = (reelsUi as? UiState.Success)?.data.orEmpty()
        val activeBundledAds = BundledPromoAds.officialVideoAds.filterNot {
            disabledBundled.contains(it.id)
        }
        val merged = mergeReelsAndAds(reelsList, userAds + activeBundledAds)
        UiState.Success(merged)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    fun setAutoGenerateEnabled(enabled: Boolean) {
        _autoGenerateEnabled.value = enabled
        if (enabled) {
            _statusBanner.value = "IA Auto activada: generará Shorts automáticamente."
        }
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun maybeAutoSpawnForFeed(entryCount: Int, currentPage: Int) {
        if (!_autoGenerateEnabled.value || _isGeneratingAiShort.value) return
        val now = System.currentTimeMillis()
        if (now - lastAutoSpawnMillis < 25_000L) return

        val shouldSpawn = entryCount == 0 || (entryCount >= 1 && currentPage >= entryCount - 1)
        if (shouldSpawn) {
            lastAutoSpawnMillis = now
            generateAiShort(customPrompt = null, autoSpawned = true)
        }
    }

    fun generateAiShort(customPrompt: String? = null, autoSpawned: Boolean = false) {
        if (_isGeneratingAiShort.value) return
        viewModelScope.launch {
            _isGeneratingAiShort.value = true
            try {
                val generated = withContext(Dispatchers.IO) {
                    aiService.generateAutonomousAiShort(customPrompt)
                }
                val result = repository.publishShortReel(
                    authorName = if (autoSpawned) "FacuIA Shorts" else currentUserName,
                    title = generated.title,
                    caption = generated.caption,
                    sourceType = "ai_generated",
                    mediaUri = generated.mediaUri,
                    previewImageBase64 = generated.previewImageBase64,
                    aiModelUsed = generated.aiModelUsed,
                    aiPrompt = generated.promptUsed,
                    aiAutoSpawned = autoSpawned
                )
                result.onSuccess {
                    lastAutoSpawnMillis = System.currentTimeMillis()
                    _statusBanner.value = if (autoSpawned) {
                        "Nuevo Short generado automáticamente por FacuIA"
                    } else {
                        "Short IA publicado: ${generated.title}"
                    }
                }.onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "No se pudo guardar el Short IA."
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(REELS_TAG, "AI Short generation timed out", e)
                _statusBanner.value = "Tiempo de espera agotado al generar el Short con IA."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(REELS_TAG, "Failed generating AI Short", e)
                _statusBanner.value = e.localizedMessage ?: "Error al generar Short con FacuIA."
            } finally {
                _isGeneratingAiShort.value = false
            }
        }
    }

    fun publishUserVideo(videoUri: Uri, title: String, caption: String) {
        if (_isUploadingVideo.value) return
        viewModelScope.launch {
            _isUploadingVideo.value = true
            try {
                val (localUri, previewBase64) = withContext(Dispatchers.IO) {
                    copyVideoAndExtractFrame(appContext, videoUri)
                }
                repository.publishShortReel(
                    authorName = currentUserName,
                    title = title.ifBlank { "Mi Reel en Facuedu" },
                    caption = caption,
                    sourceType = "user_video",
                    mediaUri = localUri,
                    previewImageBase64 = previewBase64,
                    aiModelUsed = "",
                    aiPrompt = "",
                    aiAutoSpawned = false
                ).onSuccess {
                    _statusBanner.value = "Video publicado en Reels / Shorts."
                }.onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "No se pudo publicar el video."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(REELS_TAG, "Failed publishing user video", e)
                _statusBanner.value = e.localizedMessage ?: "Error procesando el video seleccionado."
            } finally {
                _isUploadingVideo.value = false
            }
        }
    }

    fun likeReel(reel: ShortReel) {
        if (reel.id.isBlank() || _likedReelIds.value.contains(reel.id)) return
        _likedReelIds.value = _likedReelIds.value + reel.id
        viewModelScope.launch {
            repository.likeShortReel(reel.id).onFailure {
                _likedReelIds.value = _likedReelIds.value - reel.id
            }
        }
    }

    fun deleteReel(reelId: String) {
        if (reelId.isBlank()) return
        viewModelScope.launch {
            repository.deleteShortReel(reelId)
                .onSuccess { _statusBanner.value = "Reel eliminado." }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "No se pudo eliminar el Reel." }
        }
    }

    fun toggleBundledAdEnabled(adId: String) {
        val next = if (_disabledBundledAdIds.value.contains(adId)) {
            _disabledBundledAdIds.value - adId
        } else {
            _disabledBundledAdIds.value + adId
        }
        _disabledBundledAdIds.value = next
        if (!isGuestAccount) {
            prefs.edit().putStringSet("disabled_bundled_ads", next).apply()
        }
    }

    fun onAdViewed(ad: SponsoredAd) {
        if (ad.id.isBlank() || !recordedImpressions.add(ad.id)) return
        if (ad.localVideoResName.isNotBlank() || ad.id.startsWith("bundled_")) {
            val nextCount = (_bundledAdImpressions.value[ad.id] ?: 0L) + 1L
            _bundledAdImpressions.value = _bundledAdImpressions.value + (ad.id to nextCount)
            if (!isGuestAccount) {
                prefs.edit().putLong("imp_${ad.id}", nextCount).apply()
            }
            return
        }
        viewModelScope.launch {
            repository.recordAdImpression(ad.id)
        }
    }

    fun createAdCampaign(
        advertiserName: String,
        headline: String,
        bodyText: String,
        ctaLabel: String,
        targetUrl: String,
        tier: AdDurationTier,
        imageUri: Uri?,
        videoUri: Uri? = null
    ) {
        if (videoUri == null) {
            _statusBanner.value = "Debés seleccionar un video obligatorio para crear el anuncio."
            return
        }
        viewModelScope.launch {
            val (mediaUri, videoFrameBase64) = withContext(Dispatchers.IO) {
                copyVideoAndExtractFrame(appContext, videoUri)
            }
            if (mediaUri.isBlank()) {
                _statusBanner.value = "No se pudo leer el video seleccionado. Elegí otro video válido."
                return@launch
            }
            val previewBase64 = if (imageUri != null) {
                withContext(Dispatchers.IO) {
                    decodeAndCompressImage(appContext, imageUri)
                }
            } else {
                videoFrameBase64
            }
            repository.createSponsoredAd(
                advertiserName = advertiserName.ifBlank { currentUserName },
                headline = headline,
                bodyText = bodyText,
                ctaLabel = ctaLabel.ifBlank { "Ver más" },
                targetUrl = targetUrl,
                tier = tier,
                mediaUri = mediaUri,
                previewImageBase64 = previewBase64
            ).onSuccess {
                _statusBanner.value = if (tier.isFree) {
                    "¡Anuncio activado GRATIS por 24 horas en Reels!"
                } else {
                    "Campaña '${tier.label}' (${tier.priceLabel}) guardada como Pendiente de Pago. Solo 24 horas es gratuita."
                }
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "No se pudo crear el anuncio."
            }
        }
    }

    fun togglePauseAd(ad: SponsoredAd) {
        if (ad.id.isBlank()) return
        val nextStatus = when {
            ad.durationTier == AdDurationTier.HOURS_24.wireId && ad.billingStatus == "free_active" -> "paused"
            ad.durationTier == AdDurationTier.HOURS_24.wireId && ad.billingStatus == "paused" -> {
                if (ad.expiresAtMillis > System.currentTimeMillis() || ad.expiresAtMillis == 0L) "free_active" else "expired"
            }
            ad.durationTier != AdDurationTier.HOURS_24.wireId && ad.billingStatus == "pending_payment" -> "paused"
            ad.durationTier != AdDurationTier.HOURS_24.wireId && ad.billingStatus == "paused" -> "pending_payment"
            else -> return
        }
        viewModelScope.launch {
            repository.updateAdBillingStatus(ad.id, nextStatus)
                .onFailure { _statusBanner.value = it.localizedMessage ?: "No se pudo actualizar el anuncio." }
        }
    }

    fun deleteAd(adId: String) {
        if (adId.isBlank()) return
        viewModelScope.launch {
            repository.deleteSponsoredAd(adId)
                .onSuccess { _statusBanner.value = "Anuncio eliminado." }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "No se pudo eliminar el anuncio." }
        }
    }

    companion object {
        fun mergeReelsAndAds(
            reels: List<ShortReel>,
            activeAds: List<SponsoredAd>
        ): List<ReelsFeedEntry> {
            val liveAds = activeAds.filter { it.isCampaignLive() }
            if (reels.isEmpty()) {
                return liveAds.map { ReelsFeedEntry.AdItem(it) }
            }
            if (liveAds.isEmpty()) {
                return reels.map { ReelsFeedEntry.ReelItem(it) }
            }
            val result = mutableListOf<ReelsFeedEntry>()
            var adIdx = 0
            reels.forEachIndexed { index, reel ->
                result.add(ReelsFeedEntry.ReelItem(reel))
                val shouldInsertAd = ((index + 1) % 2 == 0) || (reels.size == 1 && index == 0)
                if (shouldInsertAd && adIdx < liveAds.size) {
                    result.add(ReelsFeedEntry.AdItem(liveAds[adIdx]))
                    adIdx++
                }
            }
            if (adIdx < liveAds.size) {
                liveAds.drop(adIdx).forEach { remainingAd ->
                    result.add(ReelsFeedEntry.AdItem(remainingAd))
                }
            }
            return result
        }

        fun provideFactory(
            appContext: Context,
            repository: MessengerDataSource,
            aiService: FacuAiService,
            currentUserId: String,
            currentUserName: String
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ReelsViewModel(
                    appContext = appContext.applicationContext,
                    repository = repository,
                    aiService = aiService,
                    currentUserId = currentUserId,
                    currentUserName = currentUserName
                ) as T
            }
        }
    }
}

private fun copyVideoAndExtractFrame(context: Context, uri: Uri): Pair<String, String> {
    val mediaDir = File(context.filesDir, "reels_media").apply { mkdirs() }
    val outFile = File(mediaDir, "user_reel_${UUID.randomUUID()}.mp4")
    context.contentResolver.openInputStream(uri)?.use { input ->
        outFile.outputStream().use { output ->
            input.copyTo(output)
        }
    }
    val localUri = if (outFile.exists() && outFile.length() > 0L) {
        Uri.fromFile(outFile).toString()
    } else {
        uri.toString()
    }

    val previewBase64 = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            if (outFile.exists() && outFile.length() > 0L) {
                retriever.setDataSource(outFile.absolutePath)
            } else {
                retriever.setDataSource(context, uri)
            }
            val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            if (frame != null) compressBitmapBase64(frame) else ""
        } finally {
            retriever.release()
        }
    }.getOrDefault("")

    return localUri to previewBase64
}

private fun decodeAndCompressImage(context: Context, uri: Uri): String {
    val bitmap = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source)
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
        }
    } catch (_: Exception) {
        null
    }
    return if (bitmap != null) compressBitmapBase64(bitmap) else ""
}

private fun compressBitmapBase64(bitmap: Bitmap): String {
    val maxDim = 640
    val scale = minOf(1f, maxDim.toFloat() / maxOf(bitmap.width, bitmap.height).coerceAtLeast(1))
    val targetW = (bitmap.width * scale).toInt().coerceAtLeast(1)
    val targetH = (bitmap.height * scale).toInt().coerceAtLeast(1)
    val resized = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, targetW, targetH, true) else bitmap

    val stream = ByteArrayOutputStream()
    var quality = 72
    var encoded = ""
    while (quality >= 35) {
        stream.reset()
        resized.compress(Bitmap.CompressFormat.JPEG, quality, stream)
        encoded = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
        if (encoded.length <= 200_000) break
        quality -= 15
    }
    return encoded
}
