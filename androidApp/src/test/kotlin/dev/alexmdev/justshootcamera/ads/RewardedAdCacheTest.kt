package dev.alexmdev.justshootcamera.ads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RewardedAdCacheTest {
    private var now = 0L
    private val cache = RewardedAdCache<String>(nowMillis = { now }, maxAgeMillis = 100L)

    @Test
    fun aPreloadedAdCanOnlyBeTakenOnce() {
        cache.store("test ad")
        now = 99L

        assertTrue(cache.hasFreshAd())
        assertEquals("test ad", cache.take())
        assertNull(cache.take())
    }

    @Test
    fun anAdCannotBeTakenAtTheExpiryBoundary() {
        cache.store("expired ad")
        now = 100L

        assertNull(cache.take())
        assertFalse(cache.hasFreshAd())
    }

    @Test
    fun checkingAnExpiredAdLeavesRoomForTheNextLoad() {
        cache.store("expired ad")
        now = 100L
        assertFalse(cache.hasFreshAd())

        cache.store("replacement ad")
        assertEquals("replacement ad", cache.take())
    }

    @Test
    fun clearingTheCacheDropsThePreviouslyLoadedAd() {
        cache.store("test ad")
        cache.clear()

        assertNull(cache.take())
    }
}
