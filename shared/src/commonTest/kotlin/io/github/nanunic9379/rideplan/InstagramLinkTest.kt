package io.github.nanunic9379.rideplan

import io.github.nanunic9379.rideplan.profile.InstagramLink
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InstagramLinkTest {
    @Test
    fun postAndReelLinksGiveTheirCode() {
        assertEquals("CuE2WNQs6vH", InstagramLink.postCode("https://www.instagram.com/p/CuE2WNQs6vH/"))
        assertEquals("CuE2WNQs6vH", InstagramLink.postCode("https://instagram.com/p/CuE2WNQs6vH"))
        assertEquals("C7xZ0aCNk2P", InstagramLink.postCode("https://www.instagram.com/reel/C7xZ0aCNk2P/"))
        assertEquals("C7xZ0aCNk2P", InstagramLink.postCode("https://m.instagram.com/reels/C7xZ0aCNk2P/"))
    }

    @Test
    fun queryStringsAndFragmentsAreIgnored() {
        assertEquals("CuE2WNQs6vH", InstagramLink.postCode("https://www.instagram.com/p/CuE2WNQs6vH/?utm_source=ig_web_copy_link&igsh=abc"))
        assertEquals("CuE2WNQs6vH", InstagramLink.postCode("https://www.instagram.com/p/CuE2WNQs6vH?img_index=2#top"))
    }

    @Test
    fun shortHostAndProfilePrefixWork() {
        assertEquals("CuE2WNQs6vH", InstagramLink.postCode("https://instagr.am/p/CuE2WNQs6vH/"))
        assertEquals("CuE2WNQs6vH", InstagramLink.postCode("https://www.instagram.com/google/p/CuE2WNQs6vH/"))
        assertEquals("C7xZ0aCNk2P", InstagramLink.postCode("https://www.instagram.com/someone/reel/C7xZ0aCNk2P/"))
    }

    @Test
    fun otherAddressesAreNotPosts() {
        assertNull(InstagramLink.postCode("https://www.instagram.com/google/"))
        assertNull(InstagramLink.postCode("https://www.instagram.com/p/"))
        assertNull(InstagramLink.postCode("https://example.org/p/CuE2WNQs6vH/"))
        assertNull(InstagramLink.postCode("https://notinstagram.com/p/CuE2WNQs6vH/"))
        assertNull(InstagramLink.postCode("http://www.instagram.com/p/CuE2WNQs6vH/"))
        assertNull(InstagramLink.postCode("https://user@www.instagram.com/p/CuE2WNQs6vH/"))
        assertFalse(InstagramLink.isInstagram("https://example.org/a.jpg"))
        assertTrue(InstagramLink.isInstagram("https://www.instagram.com/p/CuE2WNQs6vH/"))
    }

    @Test
    fun mediaAndEmbedAddressesAreBuiltFromTheCode() {
        val url = "https://instagr.am/reel/C7xZ0aCNk2P/?igsh=1"
        assertEquals("https://www.instagram.com/p/C7xZ0aCNk2P/media/?size=l", InstagramLink.mediaUrl(url))
        assertEquals("https://www.instagram.com/p/C7xZ0aCNk2P/embed/", InstagramLink.embedUrl(url))
        assertNull(InstagramLink.mediaUrl("https://example.org/a.jpg"))
    }

    @Test
    fun theEmbedPagePictureIsRead() {
        val html = """<div><img class="EmbeddedMediaImage" alt="Post by &#064;x" src="https://scontent.cdninstagram.com/v/a.jpg?stp=dst&amp;_nc_cat=1"/></div>"""
        assertEquals("https://scontent.cdninstagram.com/v/a.jpg?stp=dst&_nc_cat=1", InstagramLink.pictureInEmbed(html))
        assertNull(InstagramLink.pictureInEmbed("<html>login</html>"))
        assertNull(InstagramLink.pictureInEmbed("""<img class="EmbeddedMediaImage" src="http://insecure.example/a.jpg">"""))
    }
}
