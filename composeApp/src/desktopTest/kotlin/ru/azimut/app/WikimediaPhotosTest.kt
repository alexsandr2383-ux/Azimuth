package ru.azimut.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.azimut.app.core.photo.WikimediaPhotos

class WikimediaPhotosTest {
    private val json =
        """
        {"query":{"pages":[
          {"title":"File:Spring.jpg","imageinfo":[{"thumburl":"https://thumb/x/spring.jpg",
            "url":"https://full/spring.jpg","descriptionurl":"https://commons/Spring.jpg",
            "extmetadata":{"Artist":{"value":"<a href='#'>Иван</a>"},"LicenseShortName":{"value":"CC BY-SA 4.0"}}}]},
          {"title":"File:NoInfo.jpg"},
          {"title":"File:Forest.jpg","imageinfo":[{"thumburl":"https://thumb/x/forest.jpg",
            "extmetadata":{"Artist":{"value":"Petr"},"LicenseShortName":{"value":"CC0"}}}]}
        ]}}
        """.trimIndent()

    @Test
    fun `parses photos with author and licence, skips pages without images`() {
        val photos = WikimediaPhotos.parse(json)
        assertEquals(2, photos.size)
        assertEquals("Spring.jpg", photos[0].title)
        assertEquals("https://thumb/x/spring.jpg", photos[0].imageUrl)
        // HTML is stripped from the author: the label must stay readable in the description.
        assertEquals("Иван", photos[0].author)
        assertEquals("CC BY-SA 4.0", photos[0].license)
        assertEquals("CC0", photos[1].license)
    }

    @Test
    fun `broken answers give an empty list, never an exception`() {
        assertTrue(WikimediaPhotos.parse("").isEmpty())
        assertTrue(WikimediaPhotos.parse("<html>error</html>").isEmpty())
        assertTrue(WikimediaPhotos.parse("""{"query":{}}""").isEmpty())
    }
}
