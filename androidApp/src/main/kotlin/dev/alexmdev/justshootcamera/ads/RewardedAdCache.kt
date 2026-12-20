package dev.alexmdev.justshootcamera.ads

internal class RewardedAdCache<Ad>(
    private val nowMillis: () -> Long,
    private val maxAgeMillis: Long,
) {
    private data class Entry<Ad>(val ad: Ad, val loadedAtMillis: Long)

    private var entry: Entry<Ad>? = null

    fun store(ad: Ad) {
        entry = Entry(ad, nowMillis())
    }

    fun hasFreshAd(): Boolean = freshEntry() != null

    // Take the entry before showing it because the SDK supports showing each object only once.
    fun take(): Ad? {
        val ad = freshEntry()?.ad
        clear()
        return ad
    }

    fun clear() {
        entry = null
    }

    private fun freshEntry(): Entry<Ad>? {
        val cached = entry ?: return null
        if (nowMillis() - cached.loadedAtMillis >= maxAgeMillis) {
            clear()
            return null
        }
        return cached
    }
}
