package com.example.ui.components

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

private const val PLAYER_TAG = "TextureVideoPlayer"

/**
 * Lifecycle-safe video player backed by [TextureView] instead of [android.widget.VideoView] (SurfaceView).
 * Using TextureView avoids BLAST SurfaceView BufferQueueProducer `cancelBuffer` race conditions
 * inside Jetpack Compose VerticalPager and ensures clean synchronous MediaPlayer/Surface teardown.
 */
@Composable
fun TextureVideoPlayer(
    videoUri: Uri,
    isPlaying: Boolean,
    isMuted: Boolean,
    modifier: Modifier = Modifier,
    isLooping: Boolean = true
) {
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestIsMuted by rememberUpdatedState(isMuted)

    key(videoUri.toString()) {
        val controller = remember { TexturePlayerController() }

        DisposableEffect(videoUri, isPlaying, isMuted) {
            controller.syncPlayback(isPlaying = isPlaying, isMuted = isMuted)
            onDispose {
                controller.pauseSafely()
            }
        }

        DisposableEffect(videoUri) {
            onDispose {
                controller.releaseAll()
            }
        }

        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = false
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(
                            surfaceTexture: SurfaceTexture,
                            width: Int,
                            height: Int
                        ) {
                            controller.attachAndPrepare(
                                textureView = this@apply,
                                surfaceTexture = surfaceTexture,
                                videoUri = videoUri,
                                isLooping = isLooping,
                                shouldPlayProvider = { latestIsPlaying },
                                isMutedProvider = { latestIsMuted }
                            )
                        }

                        override fun onSurfaceTextureSizeChanged(
                            surfaceTexture: SurfaceTexture,
                            width: Int,
                            height: Int
                        ) {
                            controller.applyAspectFitTransform(this@apply, width, height)
                        }

                        override fun onSurfaceTextureDestroyed(surfaceTexture: SurfaceTexture): Boolean {
                            controller.releaseAll()
                            return true
                        }

                        override fun onSurfaceTextureUpdated(surfaceTexture: SurfaceTexture) = Unit
                    }
                }
            },
            onRelease = { view ->
                view.surfaceTextureListener = null
                controller.releaseAll()
            },
            modifier = modifier
        )
    }
}

private class TexturePlayerController {
    private var mediaPlayer: MediaPlayer? = null
    private var surface: Surface? = null
    private var isPrepared = false
    private var isReleased = false
    private var videoWidth = 0
    private var videoHeight = 0

    fun attachAndPrepare(
        textureView: TextureView,
        surfaceTexture: SurfaceTexture,
        videoUri: Uri,
        isLooping: Boolean,
        shouldPlayProvider: () -> Boolean,
        isMutedProvider: () -> Boolean
    ) {
        releaseAll()
        isReleased = false
        isPrepared = false

        val newSurface = Surface(surfaceTexture)
        surface = newSurface

        val player = MediaPlayer()
        mediaPlayer = player

        runCatching {
            player.setSurface(newSurface)
            player.setDataSource(textureView.context.applicationContext, videoUri)
            player.isLooping = isLooping
            player.setOnVideoSizeChangedListener { _, width, height ->
                if (!isReleased && width > 0 && height > 0) {
                    videoWidth = width
                    videoHeight = height
                    applyAspectFitTransform(textureView, textureView.width, textureView.height)
                }
            }
            player.setOnPreparedListener { mp ->
                if (isReleased || mediaPlayer !== mp) return@setOnPreparedListener
                isPrepared = true
                if (mp.videoWidth > 0 && mp.videoHeight > 0) {
                    videoWidth = mp.videoWidth
                    videoHeight = mp.videoHeight
                    applyAspectFitTransform(textureView, textureView.width, textureView.height)
                }
                syncPlayback(isPlaying = shouldPlayProvider(), isMuted = isMutedProvider())
            }
            player.setOnErrorListener { _, what, extra ->
                Log.w(PLAYER_TAG, "MediaPlayer error ($what, $extra) for $videoUri")
                true
            }
            player.prepareAsync()
        }.onFailure { err ->
            Log.e(PLAYER_TAG, "Failed preparing video $videoUri", err)
            releaseAll()
        }
    }

    fun syncPlayback(isPlaying: Boolean, isMuted: Boolean) {
        val player = mediaPlayer ?: return
        if (isReleased || !isPrepared) return
        runCatching {
            val volume = if (isMuted || !isPlaying) 0f else 1f
            player.setVolume(volume, volume)
            if (isPlaying && !player.isPlaying) {
                player.start()
            } else if (!isPlaying && player.isPlaying) {
                player.pause()
            }
        }
    }

    fun pauseSafely() {
        val player = mediaPlayer ?: return
        if (isReleased || !isPrepared) return
        runCatching {
            if (player.isPlaying) {
                player.pause()
            }
        }
    }

    fun applyAspectFitTransform(textureView: TextureView, viewWidth: Int, viewHeight: Int) {
        if (viewWidth <= 0 || viewHeight <= 0 || videoWidth <= 0 || videoHeight <= 0) return
        val videoAspect = videoWidth.toFloat() / videoHeight.toFloat()
        val viewAspect = viewWidth.toFloat() / viewHeight.toFloat()
        val scaleX: Float
        val scaleY: Float
        if (videoAspect > viewAspect) {
            scaleX = 1f
            scaleY = viewAspect / videoAspect
        } else {
            scaleX = videoAspect / viewAspect
            scaleY = 1f
        }
        val matrix = Matrix()
        matrix.setScale(scaleX, scaleY, viewWidth / 2f, viewHeight / 2f)
        textureView.setTransform(matrix)
    }

    fun releaseAll() {
        isReleased = true
        isPrepared = false
        val player = mediaPlayer
        mediaPlayer = null
        if (player != null) {
            runCatching {
                player.setOnPreparedListener(null)
                player.setOnVideoSizeChangedListener(null)
                player.setOnErrorListener(null)
                if (player.isPlaying) {
                    player.stop()
                }
                player.setSurface(null)
                player.reset()
            }
            runCatching { player.release() }
        }
        val surf = surface
        surface = null
        if (surf != null) {
            runCatching { surf.release() }
        }
    }
}
