package ca.seansarrasin.giftbuying

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import java.util.concurrent.Executors

/**
 * Tiny image loader for product photos: memory cache + background
 * downloads, Fernie Cam style. Only direct image URLs load — cards whose
 * photo lives in the Space's own storage (image_key, no public URL) keep
 * the initial-letter tile, as does any card whose download fails. A tile
 * is never replaced by a broken-image icon.
 */
object ImageLoader {

    private val executor = Executors.newCachedThreadPool()
    private val cache = LruCache<String, Bitmap>(48)

    /**
     * Show [card]'s photo in [image] if it has a fetchable URL; otherwise
     * leave [tile] visible. The views' tag guards against grid recycling
     * races (a slow download for a recycled cell is dropped).
     */
    fun bind(card: GiftCard, image: ImageView, tile: TextView) {
        val url = card.imageUrl?.takeIf { it.isNotBlank() }
        image.tag = url
        tile.tag = url
        if (url == null) {
            image.visibility = View.GONE
            tile.visibility = View.VISIBLE
            return
        }
        val cached = cache.get(url)
        if (cached != null) {
            image.setImageBitmap(cached)
            image.visibility = View.VISIBLE
            tile.visibility = View.GONE
            return
        }
        // Tile shows while the photo loads.
        image.visibility = View.GONE
        tile.visibility = View.VISIBLE
        executor.execute {
            val bytes = DataFetcher.download(url)
            val bmp = bytes?.let { decodeDownscaled(it) }
            if (bmp != null) cache.put(url, bmp)
            image.post {
                if (image.tag != url) return@post
                if (bmp != null) {
                    image.setImageBitmap(bmp)
                    image.visibility = View.VISIBLE
                    tile.visibility = View.GONE
                }
            }
        }
    }

    private fun decodeDownscaled(bytes: ByteArray): Bitmap? {
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        if (bmp.width <= 512) return bmp
        val scaled = Bitmap.createScaledBitmap(
            bmp, 512, (bmp.height * 512f / bmp.width).toInt().coerceAtLeast(1), true,
        )
        if (scaled !== bmp) bmp.recycle()
        return scaled
    }
}
