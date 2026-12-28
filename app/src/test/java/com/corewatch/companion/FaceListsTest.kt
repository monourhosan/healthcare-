package com.corewatch.companion

import com.corewatch.companion.face.FaceColour
import com.corewatch.companion.face.FaceLists
import com.corewatch.companion.face.MarketFaces
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Order, search and "other colours" in the Face Gallery. */
class FaceListsTest {
    private fun face(name: String, seconds: Long = 0) = MarketFaces.Face(File("$name.bin"), name, 1, seconds * 1000)
    private fun List<MarketFaces.Face>.names() = map { it.name }

    @Test fun `newest batch comes first and keeps its own order`() {
        val faces = listOf(face("Old A", 0), face("Old B", 1), face("Mid A", 1000), face("Mid B", 1001), face("New A", 5000), face("New B", 5001))
        assertEquals(listOf("New A", "New B", "Mid A", "Mid B", "Old A", "Old B"), FaceLists.newestFirst(faces.shuffled(), emptyList()).names())
    }

    @Test fun `on a fresh install the latest faces are still first`() {
        val faces = listOf(face("Paper", 0), face("Terminal", 1), face("Live 2 Blue", 2), face("Live 1 Mint", 3))
        assertEquals(
            listOf("Live 1 Mint", "Live 2 Blue", "Paper", "Terminal"),
            FaceLists.newestFirst(faces, listOf("Live 1 Mint", "Live 2 Blue", "Deleted one")).names(),
        )
    }

    @Test fun `no face is lost or doubled`() {
        val faces = (0 until 200).map { face("Face $it", it * 37L) }
        val sorted = FaceLists.newestFirst(faces, listOf("Face 3", "Face 150"))
        assertEquals(200, sorted.size)
        assertEquals(faces.toSet(), sorted.toSet())
    }

    @Test fun `search looks at names and styles, in any order`() {
        val f = face("Tower Red")
        assertTrue(FaceLists.matches(f, ""))
        assertTrue(FaceLists.matches(f, "red"))
        assertTrue(FaceLists.matches(f, " RED tower "))
        assertTrue(FaceLists.matches(f, "neon red"))
        assertFalse(FaceLists.matches(f, "blue"))
        assertFalse(FaceLists.matches(f, "analog"))
    }

    @Test fun `similar faces share everything but the last word`() {
        val all = listOf("Globe Blue", "Globe White", "Live 1 Mint", "Live 1 Coral", "Live 2 Blue", "Paper", "Terminal").map { face(it) }
        assertEquals(listOf("Globe White"), FaceLists.similar(all[0], all).names())
        assertEquals(listOf("Live 1 Coral"), FaceLists.similar(all[2], all).names())
        assertEquals(emptyList<String>(), FaceLists.similar(all[5], all).names())
    }

    @Test fun `faces that only share a first word are not the same design`() {
        val all = listOf("Red Hand", "Red Moon", "Volt Run", "Volt Pill", "Split Line", "Split Red", "Split Blue", "Tall Ice", "Tall Mint", "Market face 1", "Market face 2").map { face(it) }
        listOf(0, 1, 2, 3, 4, 7, 9).forEach { assertEquals(all[it].name, emptyList<String>(), FaceLists.similar(all[it], all).names()) }
        assertEquals(listOf("Split Blue"), FaceLists.similar(all[5], all).names())
    }

    @Test fun `each design is listed once with its number of colours`() {
        val all = listOf("Globe Blue", "Paper", "Globe White", "Red Hand", "Red Moon").map { face(it) }
        assertEquals(listOf("Globe Blue" to 2, "Paper" to 1, "Red Hand" to 1, "Red Moon" to 1), FaceLists.designs(all).map { it.first.name to it.second })
    }

    @Test fun `a row leaves out designs that another row has`() {
        val all = listOf("Globe Blue", "Paper", "Globe White", "Red Hand", "Red Moon").map { face(it) }
        assertEquals(listOf("Paper", "Red Hand"), FaceLists.shelf(all, setOf("Globe White"), 2).names())
        assertEquals(emptyList<String>(), FaceLists.shelf(all, all.names().toSet(), 5).names())
    }

    @Test fun `search finds a colour that is not in the name`() {
        assertTrue(FaceLists.matches(face("Paper"), "blue paper", setOf(FaceColour.BLUE)))
        assertFalse(FaceLists.matches(face("Paper"), "blue"))
    }

    @Test fun `colours come from the picture`() {
        val black = 0xFF000000.toInt()
        val white = 0xFFFFFFFF.toInt()
        val red = 0xFFFF2010.toInt()
        val blue = 0xFF1040FF.toInt()
        fun picture(vararg parts: Pair<Int, Int>) = parts.flatMap { (c, n) -> List(n) { c } }.toIntArray()
        assertEquals(setOf(FaceColour.MONO), FaceColour.of(picture(black to 900, white to 100)))
        assertEquals(setOf(FaceColour.MONO), FaceColour.of(picture(black to 100)))
        assertEquals(setOf(FaceColour.MONO), FaceColour.of(picture(black to 800, white to 195, red to 5)))
        assertEquals(setOf(FaceColour.RED), FaceColour.of(picture(black to 800, white to 100, red to 100)))
        assertEquals(setOf(FaceColour.RED), FaceColour.of(picture(red to 100, blue to 20)))
        assertEquals(setOf(FaceColour.RED, FaceColour.BLUE), FaceColour.of(picture(red to 100, blue to 90)))
        assertEquals(setOf(FaceColour.GREEN), FaceColour.of(picture(0xFF30D060.toInt() to 50)))
        assertEquals(setOf(FaceColour.YELLOW), FaceColour.of(picture(0xFFFFE010.toInt() to 50)))
    }

    @Test fun `an update refreshes what is there and leaves deleted faces deleted`() {
        val bundled = listOf("Deleted", "New A", "New B", "Old")
        val latest = listOf("New B", "New A")
        // rebuilt faces only: a new face that the user already deleted does not come back either
        assertEquals(listOf("Old", "New A"), FaceLists.toCopy(bundled, setOf("Old", "New A", "Imported"), 14, 14, latest))
        assertEquals(listOf("Old", "New B", "New A"), FaceLists.toCopy(bundled, setOf("Old"), 13, 14, latest))
        assertEquals(bundled.toSet(), FaceLists.toCopy(bundled, setOf("Old"), 12, 14, latest).toSet())
        assertEquals(bundled.toSet(), FaceLists.toCopy(bundled, emptySet(), null, 14, latest).toSet())
    }

    @Test
    fun `new colours of a favourite are found beside it`() {
        val all = listOf("Red Outline", "Tall Outline Lime", "Volt Tall", "Volt Tall Red", "Volt Run", "Green Bokeh", "Bokeh Blue", "Activity Arcs", "Arcs Ocean").map { face(it) }
        assertEquals(listOf("Tall Outline Lime"), FaceLists.similar(all[0], all).names())
        assertEquals(listOf("Volt Tall Red"), FaceLists.similar(all[2], all).names())
        assertEquals(listOf("Bokeh Blue"), FaceLists.similar(all[5], all).names())
        assertEquals(listOf("Activity Arcs"), FaceLists.similar(all[8], all).names())
    }
}
