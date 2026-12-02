package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import com.example.R
import com.example.ui.components.TextureVideoPlayer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ShortReel
import com.example.data.model.SponsoredAd
import com.example.ui.viewmodel.ReelsFeedEntry
import com.example.ui.viewmodel.ReelsViewModel
import com.example.ui.viewmodel.UiState
import java.io.File

@Composable
fun ReelsScreen(
    viewModel: ReelsViewModel,
    currentUserId: String,
    onOpenAdsSettings: () -> Unit,
    onNavigateInternalRoute: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val feedState by viewModel.feedState.collectAsStateWithLifecycle()
    val autoGenerateEnabled by viewModel.autoGenerateEnabled.collectAsStateWithLifecycle()
    val isGeneratingAiShort by viewModel.isGeneratingAiShort.collectAsStateWithLifecycle()
    val isUploadingVideo by viewModel.isUploadingVideo.collectAsStateWithLifecycle()
    val likedReelIds by viewModel.likedReelIds.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    var pendingPickedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var videoTitleInput by remember { mutableStateOf("") }
    var videoCaptionInput by remember { mutableStateOf("") }
    var showAiPromptDialog by remember { mutableStateOf(false) }
    var aiPromptInput by remember { mutableStateOf("") }

    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingPickedVideoUri = uri
            videoTitleInput = ""
            videoCaptionInput = ""
        }
    }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearStatusBanner()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF07090F))
    ) {
        when (val state = feedState) {
            is UiState.Loading -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Text("Cargando Reels y Shorts...", color = Color.White)
                }
            }

            is UiState.Error -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = state.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(onClick = { viewModel.generateAiShort(autoSpawned = false) }) {
                        Text("Generar Short con FacuIA")
                    }
                }
            }

            is UiState.Success -> {
                val entries = state.data
                val pagerState = rememberPagerState(pageCount = { entries.size })

                LaunchedEffect(entries.size, pagerState.currentPage, autoGenerateEnabled) {
                    viewModel.maybeAutoSpawnForFeed(
                        entryCount = entries.size,
                        currentPage = pagerState.currentPage
                    )
                }

                if (entries.isEmpty()) {
                    EmptyReelsState(
                        isGeneratingAi = isGeneratingAiShort,
                        isUploading = isUploadingVideo,
                        onUploadVideo = {
                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        },
                        onGenerateAi = { viewModel.generateAiShort(autoSpawned = false) },
                        onOpenAdsSettings = onOpenAdsSettings
                    )
                } else {
                    VerticalPager(
                        state = pagerState,
                        key = { index -> entries[index].stableKey },
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        val isCurrentPage = pagerState.currentPage == page
                        when (val entry = entries[page]) {
                            is ReelsFeedEntry.ReelItem -> {
                                ReelFullPage(
                                    reel = entry.reel,
                                    isCurrentPage = isCurrentPage,
                                    isLiked = likedReelIds.contains(entry.reel.id),
                                    isOwnReel = entry.reel.authorId == currentUserId,
                                    onLike = { viewModel.likeReel(entry.reel) },
                                    onDelete = { viewModel.deleteReel(entry.reel.id) },
                                    onUploadVideo = {
                                        videoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                        )
                                    },
                                    onGenerateAi = { showAiPromptDialog = true },
                                    onOpenAdsSettings = onOpenAdsSettings
                                )
                            }

                            is ReelsFeedEntry.AdItem -> {
                                LaunchedEffect(entry.ad.id, isCurrentPage) {
                                    if (isCurrentPage) {
                                        viewModel.onAdViewed(entry.ad)
                                    }
                                }
                                SponsoredAdFullPage(
                                    ad = entry.ad,
                                    isCurrentPage = isCurrentPage,
                                    onOpenAdsSettings = onOpenAdsSettings,
                                    onNavigateInternalRoute = onNavigateInternalRoute
                                )
                            }
                        }
                    }
                }
            }
        }

        // Top overlay bar for IA Auto toggle, Surprise AI Short, and Upload Video
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Movie,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Reels · Shorts",
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = autoGenerateEnabled,
                        onClick = { viewModel.setAutoGenerateEnabled(!autoGenerateEnabled) },
                        label = {
                            Text(
                                text = if (autoGenerateEnabled) "IA Auto ON" else "IA Auto OFF",
                                maxLines = 1
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Color.Black.copy(alpha = 0.55f),
                            labelColor = Color.White,
                            iconColor = Color.White,
                            selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("reels_ai_auto_toggle")
                    )

                    FilledTonalButton(
                        onClick = {
                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("reels_upload_video_button")
                    ) {
                        Icon(Icons.Filled.VideoCall, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Subir", maxLines = 1)
                    }
                }
            }

            if (isGeneratingAiShort || isUploadingVideo) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(
                            text = if (isUploadingVideo) "Subiendo video..." else "FacuIA está creando un nuevo Short...",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }

    // Publish picked user video dialog
    val pickedUri = pendingPickedVideoUri
    if (pickedUri != null) {
        AlertDialog(
            onDismissRequest = { pendingPickedVideoUri = null },
            title = { Text("Publicar Short / Reel") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = videoTitleInput,
                        onValueChange = { videoTitleInput = it },
                        label = { Text("Título del Short") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reel_upload_title_input")
                    )
                    OutlinedTextField(
                        value = videoCaptionInput,
                        onValueChange = { videoCaptionInput = it },
                        label = { Text("Descripción (opcional)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.publishUserVideo(
                            videoUri = pickedUri,
                            title = videoTitleInput,
                            caption = videoCaptionInput
                        )
                        pendingPickedVideoUri = null
                    },
                    modifier = Modifier.testTag("reel_confirm_publish_button")
                ) {
                    Text("Publicar")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPickedVideoUri = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Generate custom or spontaneous AI Short dialog
    if (showAiPromptDialog) {
        AlertDialog(
            onDismissRequest = { showAiPromptDialog = false },
            title = { Text("Crear Short con FacuIA") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Dejá el campo vacío para que la IA invente un Short sorpresa de la nada, o escribí una idea:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = aiPromptInput,
                        onValueChange = { aiPromptInput = it },
                        label = { Text("Idea opcional (ej: ciudad neón 2099)") },
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reel_ai_prompt_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val prompt = aiPromptInput.trim().takeIf { it.isNotBlank() }
                        viewModel.generateAiShort(customPrompt = prompt, autoSpawned = prompt == null)
                        aiPromptInput = ""
                        showAiPromptDialog = false
                    },
                    modifier = Modifier.testTag("reel_ai_surprise_button")
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Generar ahora")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAiPromptDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun EmptyReelsState(
    isGeneratingAi: Boolean,
    isUploading: Boolean,
    onUploadVideo: () -> Unit,
    onGenerateAi: () -> Unit,
    onOpenAdsSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Filled.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = if (isGeneratingAi) {
                "FacuIA está generando un Short de la nada..."
            } else {
                "Todavía no hay Reels en este feed"
            },
            color = Color.White,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Subí videos desde tu galería o dejá que FacuIA cree Shorts verticales automáticamente.",
            color = Color.White.copy(alpha = 0.78f),
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(modifier = Modifier.height(20.dp))
        if (isGeneratingAi || isUploading) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onUploadVideo) {
                    Icon(Icons.Filled.VideoCall, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Subir Video")
                }
                OutlinedButton(
                    onClick = onGenerateAi,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sorpresa IA")
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            TextButton(onClick = onOpenAdsSettings) {
                Icon(Icons.Filled.Campaign, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Publicar anuncio gratis (24h) en Configuración")
            }
        }
    }
}

@Composable
private fun ReelFullPage(
    reel: ShortReel,
    isCurrentPage: Boolean,
    isLiked: Boolean,
    isOwnReel: Boolean,
    onLike: () -> Unit,
    onDelete: () -> Unit,
    onUploadVideo: () -> Unit,
    onGenerateAi: () -> Unit,
    onOpenAdsSettings: () -> Unit
) {
    var isPaused by remember(reel.id) { mutableStateOf(false) }
    var isMuted by remember(reel.id) { mutableStateOf(false) }

    val playableLocalVideo = remember(reel.mediaUri) {
        hasPlayableVideoUri(reel.mediaUri)
    }

    val decodedPreview = remember(reel.previewImageBase64) {
        decodeBase64Bitmap(reel.previewImageBase64)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF07090F))
            .clickable { isPaused = !isPaused }
    ) {
        if (playableLocalVideo) {
            TextureVideoPlayer(
                videoUri = Uri.parse(reel.mediaUri),
                isPlaying = isCurrentPage && !isPaused,
                isMuted = isMuted,
                modifier = Modifier.fillMaxSize()
            )
        } else if (decodedPreview != null) {
            // Animated Ken Burns motion canvas for AI-generated vertical Shorts or cloud-synced previews
            val infiniteTransition = rememberInfiniteTransition(label = "reel_ken_burns")
            val progress by infiniteTransition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 9000, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "ken_burns_progress"
            )
            val animScale = if (isPaused || !isCurrentPage) 1.05f else 1.04f + (0.12f * progress)
            val animShiftY = if (isPaused || !isCurrentPage) 0f else (progress - 0.5f) * 32f

            Image(
                bitmap = decodedPreview.asImageBitmap(),
                contentDescription = reel.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = animScale
                        scaleY = animScale
                        translationY = animShiftY
                    }
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                Color(0xFF0A0D18),
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Movie,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.4f),
                    modifier = Modifier.size(72.dp)
                )
            }
        }

        // Play / Pause subtle indicator when paused
        if (isPaused) {
            Surface(
                color = Color.Black.copy(alpha = 0.6f),
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Reanudar",
                        tint = Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
        }

        // Bottom scrim gradient for text legibility
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                    )
                )
        )

        // Bottom-left metadata overlay
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.78f)
                .padding(start = 16.dp, bottom = 22.dp, end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "@${reel.authorName}",
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                if (reel.sourceType == "ai_generated") {
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = if (reel.aiAutoSpawned) "IA Auto" else "FacuIA",
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Text(
                text = reel.title,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (reel.caption.isNotBlank()) {
                Text(
                    text = reel.caption,
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (reel.aiModelUsed.isNotBlank()) {
                Text(
                    text = "Modelo: ${reel.aiModelUsed}",
                    color = Color.White.copy(alpha = 0.65f),
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }

        // Right-side vertical interaction rail
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 10.dp, bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = onLike,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .testTag("reel_like_button_${reel.id}")
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "Me gusta",
                        tint = if (isLiked) Color(0xFFFF4D6D) else Color.White
                    )
                }
                Text(
                    text = reel.likeCount.toString(),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall
                )
            }

            if (playableLocalVideo) {
                IconButton(
                    onClick = { isMuted = !isMuted },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (isMuted) "Activar sonido" else "Silenciar",
                        tint = Color.White
                    )
                }
            }

            IconButton(
                onClick = onGenerateAi,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f))
                    .testTag("reel_rail_ai_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = "Crear Short con IA",
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }

            IconButton(
                onClick = onUploadVideo,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
            ) {
                Icon(
                    imageVector = Icons.Filled.AddCircle,
                    contentDescription = "Subir video",
                    tint = Color.White
                )
            }

            IconButton(
                onClick = onOpenAdsSettings,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .testTag("reel_rail_ads_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Campaign,
                    contentDescription = "Configurar Anuncios",
                    tint = Color.White
                )
            }

            if (isOwnReel) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Eliminar Reel",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun SponsoredAdFullPage(
    ad: SponsoredAd,
    isCurrentPage: Boolean,
    onOpenAdsSettings: () -> Unit,
    onNavigateInternalRoute: (String) -> Unit
) {
    val context = LocalContext.current
    val resolvedVideoUri = remember(ad.id, ad.localVideoResName, ad.mediaUri) {
        when (ad.localVideoResName) {
            "ad_a1_tus_mensajes" -> Uri.parse("android.resource://${context.packageName}/${R.raw.ad_a1_tus_mensajes}")
            "ad_a2_todo_en_una_app" -> Uri.parse("android.resource://${context.packageName}/${R.raw.ad_a2_todo_en_una_app}")
            "ad_t1_cambiador_frases" -> Uri.parse("android.resource://${context.packageName}/${R.raw.ad_t1_cambiador_frases}")
            else -> if (hasPlayableVideoUri(ad.mediaUri)) Uri.parse(ad.mediaUri) else null
        }
    }
    val adBitmap = remember(ad.previewImageBase64) { decodeBase64Bitmap(ad.previewImageBase64) }
    val isOfficialBundled = ad.localVideoResName.isNotBlank() || ad.id.startsWith("bundled_")
    val hoursRemaining = remember(ad.expiresAtMillis) {
        if (ad.expiresAtMillis > System.currentTimeMillis()) {
            ((ad.expiresAtMillis - System.currentTimeMillis()) / 3_600_000L).coerceAtLeast(1L)
        } else {
            24L
        }
    }
    val badgeLabel = if (isOfficialBundled) "Anuncio oficial" else "Gratis 24h · Quedan ${hoursRemaining}h"

    val triggerAdCta: () -> Unit = {
        val internalRoute = ad.internalTargetRoute.trim()
        val rawUrl = ad.targetUrl.trim()
        when {
            internalRoute.isNotBlank() -> onNavigateInternalRoute(internalRoute)
            rawUrl.isNotBlank() -> {
                val normalizedUrl = if (
                    rawUrl.startsWith("https://", ignoreCase = true) ||
                    rawUrl.startsWith("http://", ignoreCase = true)
                ) {
                    rawUrl
                } else {
                    "https://$rawUrl"
                }
                val opened = runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalizedUrl)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    true
                }.getOrDefault(false)
                if (!opened) {
                    Toast.makeText(context, "No se pudo abrir $normalizedUrl", Toast.LENGTH_SHORT).show()
                }
            }
            else -> Toast.makeText(context, "Anuncio de ${ad.advertiserName}", Toast.LENGTH_SHORT).show()
        }
    }

    if (resolvedVideoUri != null) {
        var isPaused by remember(ad.id) { mutableStateOf(false) }
        var isMuted by remember(ad.id) { mutableStateOf(false) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF070A12))
                .clickable { isPaused = !isPaused }
        ) {
            TextureVideoPlayer(
                videoUri = resolvedVideoUri,
                isPlaying = isCurrentPage && !isPaused,
                isMuted = isMuted,
                modifier = Modifier.fillMaxSize()
            )

            if (isPaused) {
                Surface(
                    color = Color.Black.copy(alpha = 0.6f),
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Reanudar anuncio",
                            tint = Color.White,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
            }

            // Bottom gradient scrim for legible sponsored overlay
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.90f))
                        )
                    )
            )

            // Right-side audio & settings rail for video ad
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 10.dp, bottom = 148.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IconButton(
                    onClick = { isMuted = !isMuted },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .testTag("reel_ad_mute_${ad.id}")
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (isMuted) "Activar sonido del anuncio" else "Silenciar anuncio",
                        tint = Color.White
                    )
                }

                IconButton(
                    onClick = onOpenAdsSettings,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .testTag("reel_ad_settings_${ad.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Campaign,
                        contentDescription = "Configurar anuncios",
                        tint = Color.White
                    )
                }
            }

            // Bottom sponsor metadata + CTA bar
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Campaign,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "ANUNCIO · ${ad.advertiserName}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }

                    Surface(
                        color = Color.Black.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = ad.headline,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = ad.bodyText,
                    color = Color.White.copy(alpha = 0.88f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = triggerAdCta,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("reel_ad_cta_${ad.id}")
                    ) {
                        Text(ad.ctaLabel.ifBlank { "Ver más" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (ad.targetUrl.isNotBlank() && ad.internalTargetRoute.isBlank()) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenAdsSettings,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color.Black.copy(alpha = 0.45f),
                            contentColor = Color.White
                        ),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Anunciar 24h")
                    }
                }
            }
        }
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF10192D), Color(0xFF070A12))
                )
            )
    ) {
        if (adBitmap != null) {
            Image(
                bitmap = adBitmap.asImageBitmap(),
                contentDescription = ad.headline,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.35f),
                                Color.Black.copy(alpha = 0.78f)
                            )
                        )
                    )
            )
        }

        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)
            ),
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Campaign,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "ANUNCIO PATROCINADO",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }

                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Text(
                    text = ad.advertiserName,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = ad.headline,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = ad.bodyText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = triggerAdCta,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("reel_ad_cta_${ad.id}")
                ) {
                    Text(ad.ctaLabel.ifBlank { "Ver más" })
                    if (ad.targetUrl.isNotBlank() && ad.internalTargetRoute.isBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }

                TextButton(
                    onClick = onOpenAdsSettings,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text("Publicar tu anuncio gratis (24h) en Configuración")
                }
            }
        }
    }
}

private fun hasPlayableVideoUri(rawUri: String): Boolean {
    if (rawUri.isBlank()) return false
    return when {
        rawUri.startsWith("file://") -> {
            val path = Uri.parse(rawUri).path ?: return false
            File(path).let { it.exists() && it.length() > 0L }
        }
        rawUri.startsWith("content://") -> true
        rawUri.startsWith("https://", ignoreCase = true) || rawUri.startsWith("http://", ignoreCase = true) -> true
        else -> false
    }
}

private fun decodeBase64Bitmap(base64: String): Bitmap? {
    if (base64.isBlank()) return null
    return runCatching {
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()
}
