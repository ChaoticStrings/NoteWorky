package com.noteworky.app.place

import android.content.Context
import android.location.Geocoder
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume

/** Network and geocoding helpers for the Where screen. Each fails quietly to null. */
object Places {
    /**
     * Follows a short link (maps.app.goo.gl) to the long one, which holds the coordinates.
     * Redirects are followed by hand: HttpURLConnection won't follow http -> https hops.
     */
    suspend fun resolve(url: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            var current = url
            repeat(6) {
                val c = (URL(current).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                    connectTimeout = 6000; readTimeout = 6000
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Android) NoteWorky")
                }
                val code = c.responseCode
                val next = c.getHeaderField("Location")
                c.disconnect()
                if (code in 300..399 && next != null) current = URL(URL(current), next).toString() else return@runCatching current
            }
            current
        }.getOrNull()
    }

    data class Found(val lat: Double, val lng: Double, val label: String?)

    /** Address text to a pin, using the phone's own geocoder (no key; needs Google services or similar). */
    suspend fun geocode(context: Context, text: String): Found? {
        if (!Geocoder.isPresent() || text.isBlank()) return null
        val g = Geocoder(context)
        return withTimeoutOrNull(8000) {
            if (Build.VERSION.SDK_INT >= 33) {
                suspendCancellableCoroutine { cont ->
                    g.getFromLocationName(text, 1, object : Geocoder.GeocodeListener {
                        override fun onGeocode(list: MutableList<android.location.Address>) {
                            cont.resume(list.firstOrNull()?.let { Found(it.latitude, it.longitude, it.featureName) })
                        }
                        override fun onError(errorMessage: String?) { cont.resume(null) }
                    })
                }
            } else withContext(Dispatchers.IO) {
                @Suppress("DEPRECATION")
                runCatching { g.getFromLocationName(text, 1)?.firstOrNull()?.let { Found(it.latitude, it.longitude, it.featureName) } }.getOrNull()
            }
        }
    }
}
