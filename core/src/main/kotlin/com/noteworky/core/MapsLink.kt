package com.noteworky.core

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Reads a pin out of the links people paste from Google Maps (and geo: links).
 * Pitfall: "@lat,lng" in a place link is where the map was centred, not the place.
 * The place itself is in "!3d<lat>!4d<lng>", so that wins when both exist.
 * Short links (maps.app.goo.gl) hold no coordinates; the app must follow the redirect.
 */
object MapsLink {
    data class Parsed(val lat: Double?, val lng: Double?, val label: String?, val needsResolve: Boolean, val url: String) {
        val hasPin get() = lat != null && lng != null
    }

    private val urlShape = Regex("^https?://([^/?#]+)([^?#]*)(?:\\?([^#]*))?", RegexOption.IGNORE_CASE)
    private val pin = Regex("!3d(-?\\d+(?:\\.\\d+)?)!4d(-?\\d+(?:\\.\\d+)?)")
    private val centre = Regex("@(-?\\d+(?:\\.\\d+)?),(-?\\d+(?:\\.\\d+)?)")
    private val coords = Regex("^\\s*(-?\\d+(?:\\.\\d+)?)\\s*,\\s*(-?\\d+(?:\\.\\d+)?)\\s*(?:\\((.*)\\))?$")
    private val place = Regex("/maps/place/([^/]+)")
    private val anyUrl = Regex("(https?://\\S+|geo:\\S+)", RegexOption.IGNORE_CASE)

    fun findUrl(text: String): String? = anyUrl.find(text)?.value?.trimEnd('.', ',', ')', ';')

    fun parse(input: String): Parsed? {
        val s = input.trim()
        if (s.isEmpty()) return null
        if (s.startsWith("geo:", ignoreCase = true)) return geo(s)
        val m = urlShape.find(s) ?: return null
        val host = m.groupValues[1].lowercase()
        val path = m.groupValues[2]
        val params = query(m.groupValues[3])

        if (host.startsWith("consent.google.")) return params["continue"]?.let(::parse)
        if (host == "maps.app.goo.gl" || (host == "goo.gl" && path.startsWith("/maps"))) return Parsed(null, null, null, true, s)
        val isMaps = (Regex("^(www\\.)?google\\.[a-z.]+$").matches(host) && path.startsWith("/maps")) || host.startsWith("maps.google.")
        if (!isMaps) return null

        var lat: Double? = null
        var lng: Double? = null
        var label: String? = place.find(path)?.groupValues?.get(1)?.let(::decode)?.takeIf { it.isNotBlank() }

        pin.find(s)?.let { lat = it.groupValues[1].toDouble(); lng = it.groupValues[2].toDouble() }
        if (lat == null) {
            for (key in listOf("q", "query", "ll", "center", "destination", "daddr")) {
                val v = params[key] ?: continue
                val c = coords.matchEntire(v)
                if (c != null) { lat = c.groupValues[1].toDouble(); lng = c.groupValues[2].toDouble(); break }
                if (label == null && key in setOf("q", "query", "destination", "daddr")) label = v.takeIf { it.isNotBlank() }
            }
        }
        if (lat == null) centre.find(path)?.let { lat = it.groupValues[1].toDouble(); lng = it.groupValues[2].toDouble() }
        if (!inRange(lat, lng)) { lat = null; lng = null }
        return Parsed(lat, lng, label, false, s)
    }

    private fun geo(s: String): Parsed {
        val body = s.substring(4)
        val path = body.substringBefore('?')
        val params = query(body.substringAfter('?', ""))
        var lat: Double? = null
        var lng: Double? = null
        var label: String? = null
        coords.matchEntire(path)?.let { lat = it.groupValues[1].toDouble(); lng = it.groupValues[2].toDouble() }
        params["q"]?.let { q ->
            val c = coords.matchEntire(q)
            if (c != null) {
                lat = c.groupValues[1].toDouble(); lng = c.groupValues[2].toDouble()
                label = c.groupValues[3].takeIf { it.isNotBlank() }
            } else {
                label = q.takeIf { it.isNotBlank() }
                if (lat == 0.0 && lng == 0.0) { lat = null; lng = null }
            }
        }
        if (!inRange(lat, lng)) { lat = null; lng = null }
        return Parsed(lat, lng, label, false, s)
    }

    private fun inRange(lat: Double?, lng: Double?) = lat != null && lng != null && lat in -90.0..90.0 && lng in -180.0..180.0

    private fun query(q: String): Map<String, String> = q.split('&').mapNotNull { kv ->
        val k = kv.substringBefore('=', "").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        k.lowercase() to decode(kv.substringAfter('='))
    }.toMap()

    private fun decode(s: String) = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    /** A geo: link any maps app on the phone can open. */
    fun geoUri(lat: Double?, lng: Double?, label: String?): String {
        val name = label?.trim()?.takeIf { it.isNotEmpty() }
        return if (lat != null && lng != null) "geo:$lat,$lng?q=$lat,$lng" + (name?.let { "(${enc(it)})" } ?: "")
        else "geo:0,0?q=" + enc(name ?: "")
    }
}
