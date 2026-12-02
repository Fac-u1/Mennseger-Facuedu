package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.ai.FacuAiService
import com.example.data.model.AdDurationTier
import com.example.data.model.BundledPromoAds
import com.example.data.repository.ResilientMessengerRepository
import com.example.security.GuestSessionController
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReelsAndAdsPersistenceTest {

    private lateinit var context: Context
    private val testUid = "acct_persist_reels_ads_test"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        FirebaseApp.getApps(context).toList().forEach { app ->
            runCatching { app.delete() }
        }
        File(File(context.filesDir, "accounts"), testUid).deleteRecursively()
        File(context.filesDir, "reels_media").deleteRecursively()
    }

    @After
    fun tearDown() {
        File(File(context.filesDir, "accounts"), testUid).deleteRecursively()
        File(context.filesDir, "reels_media").deleteRecursively()
    }

    @Test
    fun signedInReelsAndAdsPersistAcrossAppRestartWithoutFirebase() {
        val reelsMediaDir = File(context.filesDir, "reels_media").apply { mkdirs() }
        val reelVideo = File(reelsMediaDir, "test_user_reel.mp4").apply {
            writeBytes(byteArrayOf(0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70))
        }
        val adVideo = File(reelsMediaDir, "test_ad_promo.mp4").apply {
            writeBytes(byteArrayOf(0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70))
        }

        // Session 1: Signed-in user publishes a Reel and a 24h Sponsored Ad
        val (reelId, adId) = runBlocking(Dispatchers.IO) {
            val firstSessionRepo = ResilientMessengerRepository(context, testUid)
            val createdReelId = firstSessionRepo.publishShortReel(
                authorName = "Facundo",
                title = "Mi video persistente",
                caption = "Debe quedar guardado al cerrar la app",
                sourceType = "user_video",
                mediaUri = Uri.fromFile(reelVideo).toString(),
                previewImageBase64 = ""
            ).getOrThrow()

            val createdAdId = firstSessionRepo.createSponsoredAd(
                advertiserName = "Academia Facuedu",
                headline = "Curso Anual UY",
                bodyText = "Visitanos en nuestra web oficial",
                ctaLabel = "Abrir sitio",
                targetUrl = "facuedu.uy",
                tier = AdDurationTier.HOURS_24,
                mediaUri = Uri.fromFile(adVideo).toString()
            ).getOrThrow()

            createdReelId to createdAdId
        }

        // Simulate app closure (including disk cache/docs cleanup) and reopen with fresh repository instance
        GuestSessionController.wipeDiskArtifacts(context)

        val reopenedRepo = ResilientMessengerRepository(context, testUid)
        val (persistedReels, persistedFeedAds, persistedMyAds) = runBlocking(Dispatchers.IO) {
            Triple(
                reopenedRepo.observeShortReels().first(),
                reopenedRepo.observeActiveFeedAds().first(),
                reopenedRepo.observeMyAds(testUid).first()
            )
        }

        assertEquals(1, persistedReels.size)
        assertEquals(reelId, persistedReels.first().id)
        assertEquals("Mi video persistente", persistedReels.first().title)
        assertTrue(reelVideo.exists() && reelVideo.length() > 0L)

        assertEquals(1, persistedFeedAds.size)
        assertEquals(adId, persistedFeedAds.first().id)
        assertEquals(1, persistedMyAds.size)
        assertEquals("Curso Anual UY", persistedMyAds.first().headline)
        assertTrue(adVideo.exists() && adVideo.length() > 0L)

        // ReelsViewModel feed immediately exposes saved reel, user ad, and official promo ads
        val store = ViewModelStore()
        val collectScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        try {
            val factory = ReelsViewModel.provideFactory(
                appContext = context,
                repository = reopenedRepo,
                aiService = FacuAiService(context),
                currentUserId = testUid,
                currentUserName = "Facundo"
            )
            val vm = ViewModelProvider(store, factory)[ReelsViewModel::class.java]
            val entriesDeferred = CompletableDeferred<List<ReelsFeedEntry>>()
            collectScope.launch {
                val success = vm.feedState
                    .filterIsInstance<UiState.Success<List<ReelsFeedEntry>>>()
                    .first()
                entriesDeferred.complete(success.data)
            }

            val deadline = System.currentTimeMillis() + 5_000L
            while (!entriesDeferred.isCompleted && System.currentTimeMillis() < deadline) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(20L)
            }
            assertTrue("ReelsViewModel.feedState should emit Success", entriesDeferred.isCompleted)
            val entries = runBlocking { entriesDeferred.await() }

            assertTrue(
                entries.any { it is ReelsFeedEntry.ReelItem && it.reel.id == reelId }
            )
            assertTrue(
                entries.any { it is ReelsFeedEntry.AdItem && it.ad.id == adId }
            )
            BundledPromoAds.officialVideoAds.forEach { officialAd ->
                assertTrue(
                    "Bundled official ad ${officialAd.id} should remain visible in feed",
                    entries.any { it is ReelsFeedEntry.AdItem && it.ad.id == officialAd.id }
                )
            }
        } finally {
            collectScope.cancel()
            store.clear()
        }
    }
}
