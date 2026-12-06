package ca.seansarrasin.giftbuying

import java.net.HttpURLConnection
import java.net.URL

/**
 * Downloads gift-data.json from the repo's `data` branch (blocking; call
 * off the main thread). Same shape as Fernie Cam's SnapshotFetcher.
 */
object DataFetcher {

    const val DATA_URL =
        "https://raw.githubusercontent.com/Sean864367/gift-buying-app/data/gift-data.json"

    fun download(url: String): ByteArray? {
        var conn: HttpURLConnection? = null
        return try {
            conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 15_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("User-Agent", "GiftBuying/1.0 (Android)")
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            conn.inputStream.use { it.readBytes() }
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /** Fetch the current dataset text, cache-busted; null on any failure. */
    fun fetchData(nowMillis: Long): String? =
        download("$DATA_URL?t=$nowMillis")?.toString(Charsets.UTF_8)
}
