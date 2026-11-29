package com.example.ui.viewmodel

import com.example.data.model.AdDurationTier
import com.example.data.model.BundledPromoAds
import com.example.data.model.ShortReel
import com.example.data.model.SponsoredAd
import com.example.data.model.isCampaignLive
import com.example.data.repository.EphemeralGuestRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReelsAndAdsPolicyTest {

    @Test
    fun only24HourTierIsFreeAndPaidTiersHaveNonZeroPrice() {
        assertTrue(AdDurationTier.HOURS_24.isFree)
        assertEquals(0, AdDurationTier.HOURS_24.priceCents)
        assertEquals(24, AdDurationTier.HOURS_24.durationHours)

        val paidTiers = listOf(
            AdDurationTier.DAYS_3,
            AdDurationTier.DAYS_5,
            AdDurationTier.DAYS_7,
            AdDurationTier.MONTH_1
        )
        paidTiers.forEach { tier ->
            assertFalse("Paid tier ${tier.wireId} must not be free", tier.isFree)
            assertTrue("Paid tier ${tier.wireId} must cost > 0", tier.priceCents > 0)
        }
    }

    @Test
    fun guestRepositoryActivates24hFreeAdImmediatelyAndKeepsPaidPlansPendingPayment() = runTest {
        val repo = EphemeralGuestRepository(guestUid = "guest_test_1")

        repo.createSponsoredAd(
            advertiserName = "Tienda Prueba",
            headline = "Anuncio Gratis 24h",
            bodyText = "Visible ya mismo",
            ctaLabel = "Ver",
            targetUrl = "https://facuedu.uy",
            tier = AdDurationTier.HOURS_24,
            mediaUri = "file:///tmp/promo_24h.mp4"
        ).getOrThrow()

        repo.createSponsoredAd(
            advertiserName = "Tienda Prueba",
            headline = "Campaña 1 Mes",
            bodyText = "Plan pago",
            ctaLabel = "Ver",
            targetUrl = "",
            tier = AdDurationTier.MONTH_1,
            mediaUri = "file:///tmp/promo_1m.mp4"
        ).getOrThrow()

        val activeAds = repo.observeActiveFeedAds().first()
        assertEquals(1, activeAds.size)
        assertEquals("Anuncio Gratis 24h", activeAds.first().headline)
        assertEquals("free_active", activeAds.first().billingStatus)
        assertTrue(activeAds.first().isCampaignLive())

        val myAds = repo.observeMyAds("guest_test_1").first()
        assertEquals(2, myAds.size)
        val paidAd = myAds.first { it.durationTier == AdDurationTier.MONTH_1.wireId }
        assertEquals("pending_payment", paidAd.billingStatus)
        assertEquals(1499, paidAd.priceCents)
        assertFalse(paidAd.isCampaignLive())

        repo.publishShortReel(
            authorName = "Invitado",
            title = "Short IA",
            caption = "Creado",
            sourceType = "ai_generated",
            aiAutoSpawned = true
        ).getOrThrow()
        assertEquals(1, repo.observeShortReels().first().size)

        // Closing guest mode wipes all reels and ads in RAM
        repo.wipeAllData()
        assertTrue(repo.observeShortReels().first().isEmpty())
        assertTrue(repo.observeMyAds("guest_test_1").first().isEmpty())
    }

    @Test
    fun mergeReelsAndAdsInterleavesLiveAdsIntoFeed() {
        val reels = listOf(
            ShortReel(id = "r1", title = "Reel 1"),
            ShortReel(id = "r2", title = "Reel 2"),
            ShortReel(id = "r3", title = "Reel 3")
        )
        val liveAd = SponsoredAd(
            id = "ad1",
            headline = "Promo 24h",
            billingStatus = "free_active",
            expiresAtMillis = System.currentTimeMillis() + 60_000L
        )
        val expiredAd = SponsoredAd(
            id = "ad_old",
            headline = "Vencido",
            billingStatus = "free_active",
            expiresAtMillis = System.currentTimeMillis() - 60_000L
        )

        val merged = ReelsViewModel.mergeReelsAndAds(reels, listOf(liveAd, expiredAd))
        assertEquals(4, merged.size)
        assertTrue(merged[0] is ReelsFeedEntry.ReelItem)
        assertTrue(merged[1] is ReelsFeedEntry.ReelItem)
        assertTrue(merged[2] is ReelsFeedEntry.AdItem)
        assertEquals("ad1", (merged[2] as ReelsFeedEntry.AdItem).ad.id)
        assertTrue(merged[3] is ReelsFeedEntry.ReelItem)
    }

    @Test
    fun bundledOfficialVideoAdsContainThreeLivePromoVideosIncludedInFeed() {
        val bundled = BundledPromoAds.officialVideoAds
        assertEquals(3, bundled.size)
        assertEquals(
            listOf(
                "ad_a1_tus_mensajes",
                "ad_a2_todo_en_una_app",
                "ad_t1_cambiador_frases"
            ),
            bundled.map { it.localVideoResName }
        )
        assertTrue(bundled.all { it.isCampaignLive() })

        val emptyReelsFeed = ReelsViewModel.mergeReelsAndAds(emptyList(), bundled)
        assertEquals(3, emptyReelsFeed.size)
        assertTrue(emptyReelsFeed.all { it is ReelsFeedEntry.AdItem })
    }

    @Test
    fun creatingSponsoredAdWithoutVideoFailsValidation() = runTest {
        val repo = EphemeralGuestRepository(guestUid = "guest_test_no_video")

        val result = repo.createSponsoredAd(
            advertiserName = "Sin Video",
            headline = "Anuncio incompleto",
            bodyText = "No tiene video adjunto",
            ctaLabel = "Ver más",
            targetUrl = "",
            tier = AdDurationTier.HOURS_24,
            mediaUri = ""
        )

        assertTrue("Creating an ad without a video must fail", result.isFailure)
        assertTrue(repo.observeMyAds("guest_test_no_video").first().isEmpty())
    }
}
