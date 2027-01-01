package com.noteworky.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapsLinkTest {
    private fun assertPin(lat: Double, lng: Double, link: MapsLink.Parsed?) {
        requireNotNull(link) { "no link parsed" }
        assertEquals(lat, link.lat!!, 1e-6)
        assertEquals(lng, link.lng!!, 1e-6)
    }

    @Test fun `place links give the pin, not the map centre`() {
        val url = "https://www.google.com/maps/place/Phoenix+Marketcity/@18.5618,73.9140,17z/data=!3m1!4b1!4m6!3m5!1s0x3bc2c147b8b3a3bf:0x6f7fdcd0c0e3a0c1!8m2!3d18.5621547!4d73.9166498!16s"
        val p = MapsLink.parse(url)
        assertPin(18.5621547, 73.9166498, p)
        assertEquals("Phoenix Marketcity", p!!.label)
    }

    @Test fun `falls back to the map centre when there is no pin`() {
        assertPin(18.5204, 73.8567, MapsLink.parse("https://www.google.com/maps/@18.5204,73.8567,15z"))
    }

    @Test fun `query style links`() {
        assertPin(18.52, 73.85, MapsLink.parse("https://maps.google.com/?q=18.52,73.85"))
        assertPin(-33.8688, 151.2093, MapsLink.parse("https://www.google.com/maps/search/?api=1&query=-33.8688%2C151.2093"))
        assertPin(12.97, 77.59, MapsLink.parse("https://www.google.com/maps?ll=12.97,77.59&z=14"))
        assertPin(28.6139, 77.209, MapsLink.parse("https://www.google.com/maps/dir/?api=1&destination=28.6139,77.2090"))
    }

    @Test fun `a query that is an address gives a label but no pin`() {
        val p = MapsLink.parse("https://www.google.com/maps/search/?api=1&query=College+auditorium%2C+Pune")!!
        assertNull(p.lat)
        assertEquals("College auditorium, Pune", p.label)
    }

    @Test fun `geo uris`() {
        assertPin(18.5, 73.8, MapsLink.parse("geo:18.5,73.8?z=12"))
        val named = MapsLink.parse("geo:0,0?q=18.51,73.81(Home)")
        assertPin(18.51, 73.81, named)
        assertEquals("Home", named!!.label)
    }

    @Test fun `short links need resolving over the network`() {
        val p = MapsLink.parse("https://maps.app.goo.gl/AbC123xyz")!!
        assertTrue(p.needsResolve)
        assertNull(p.lat)
        assertTrue(MapsLink.parse("https://goo.gl/maps/AbC123")!!.needsResolve)
        assertFalse(MapsLink.parse("https://maps.google.com/?q=1,2")!!.needsResolve)
    }

    @Test fun `finds the link inside text shared from Maps`() {
        val shared = "Phoenix Marketcity\nViman Nagar, Pune\nhttps://maps.app.goo.gl/AbC123xyz"
        assertEquals("https://maps.app.goo.gl/AbC123xyz", MapsLink.findUrl(shared))
        assertNull(MapsLink.findUrl("just a place name"))
    }

    @Test fun `consent pages wrap the real link`() {
        val wrapped = "https://consent.google.com/m?continue=https://www.google.com/maps/place/X/@1.5,2.5,17z&gl=DE"
        assertPin(1.5, 2.5, MapsLink.parse(wrapped))
    }

    @Test fun `rejects out of range coordinates and non map links`() {
        assertNull(MapsLink.parse("https://maps.google.com/?q=91,10")?.lat)
        assertNull(MapsLink.parse("https://maps.google.com/?q=10,181")?.lat)
        assertNull(MapsLink.parse("https://example.com/@18.5,73.8,12z"))
        assertNull(MapsLink.parse("not a link"))
        assertNull(MapsLink.parse(""))
    }

    @Test fun `builds a geo uri to open in any maps app`() {
        assertEquals("geo:18.5,73.8?q=18.5,73.8(Phoenix%20Mall)", MapsLink.geoUri(18.5, 73.8, "Phoenix Mall"))
        assertEquals("geo:0,0?q=College%20auditorium", MapsLink.geoUri(null, null, "College auditorium"))
    }
}
