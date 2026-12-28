package com.corewatch.companion.face

/** How the Face Gallery orders, searches and relates faces. No Android in here, so it is unit tested. */
object FaceLists {
    /** Faces copied within this time of each other came together (an app update, an import). */
    private const val SAME_BATCH_MS = 60_000L

    /**
     * Newest first: the faces that came with this app version in the order of [latest], then the other batches from
     * new to old. Within a batch the order stays, because that is the order they were meant to be seen in.
     */
    fun newestFirst(faces: List<MarketFaces.Face>, latest: List<String>): List<MarketFaces.Face> {
        val rank = latest.withIndex().associate { (i, n) -> n to i }
        val (new, rest) = faces.partition { it.name in rank }
        val batches = mutableListOf<MutableList<MarketFaces.Face>>()
        rest.sortedWith(compareBy({ it.modified }, { it.name })).forEach { f ->
            val open = batches.lastOrNull()
            if (open != null && f.modified - open.last().modified <= SAME_BATCH_MS) open += f else batches += mutableListOf(f)
        }
        return new.sortedBy { rank[it.name] } + batches.asReversed().flatten()
    }

    /**
     * Which bundled faces an app update copies into the library. [present]: the faces that are there now;
     * [lastVersion]: the bundle that was copied last, null on a first start; [newSince]: the bundle that brought [latest].
     * Faces that are there are refreshed, new ones are added, and what the user deleted is not brought back. Coming
     * from a bundle older than the one before [newSince], everything is copied: what is missing may never have arrived.
     */
    fun toCopy(bundled: List<String>, present: Set<String>, lastVersion: Int?, newSince: Int, latest: List<String>): List<String> {
        val wanted = when {
            lastVersion == null || lastVersion < newSince - 1 -> bundled
            lastVersion < newSince -> bundled.filter { it in present || it in latest }
            else -> bundled.filter { it in present }
        }
        return wanted.sortedBy { latest.indexOf(it) }
    }

    /** Every word of [query] must be in the face's name, in one of its style names or in one of its [colours]. */
    fun matches(face: MarketFaces.Face, query: String, colours: Set<FaceColour> = emptySet()): Boolean {
        val words = query.lowercase().split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return true
        val text = (listOf(face.name) + (FaceStyles.of(face.name) - FaceStyle.ALL).map { it.label } + colours.map { it.label }).joinToString(" ").lowercase()
        return words.all { it in text }
    }

    /** First words that different designs happen to share ("Red Hand" and "Red Moon" have nothing else in common). */
    private val SHARED_WORDS = setOf(
        "Activity", "Blue", "Dot", "Green", "Market face", "Minimal", "Neon", "Night", "One Hand", "Orange", "Pink", "Pixel",
        "Red", "Ring Minutes", "Violet", "Volt", "Word", "Yellow",
    )

    /** Faces whose name doesn't say which design they belong to. */
    private val DESIGNS = mapOf(
        "Chrono White" to "Chrono White", "Compass Duo" to "Compass Duo", "Duo Teal" to "Compass Duo", "Duo Blue" to "Duo Blue",
        "Split Grey" to "Split Grey", "Split Line" to "Split Line", "Tall Numerals" to "Tall Numerals", "Tall Ice" to "Tall Numerals",
        "World Ring" to "World Ring", "World Bronze" to "World Ring", "Red Outline" to "Tall Outline *", "Volt Tall" to "Volt Tall *",
        "Green Bokeh" to "Bokeh *", "Activity Arcs" to "Arcs *",
    )

    /** What faces of the same design have in common: the name without its last word, the colour ("Globe Blue", "Globe White"). */
    fun design(name: String): String {
        DESIGNS[name]?.let { return it }
        val first = name.substringBeforeLast(' ', "")
        val alone = first.isEmpty() || first in SHARED_WORDS || name.substringAfterLast(' ').all { it.isDigit() }
        return if (alone) name else "$first *"
    }

    /** The same design in other colours. */
    fun similar(face: MarketFaces.Face, all: List<MarketFaces.Face>): List<MarketFaces.Face> {
        val design = design(face.name)
        return all.filter { it.name != face.name && design(it.name) == design }
    }

    /** One face for each design, the first of it in the list, and how many of its colours the list has. */
    fun designs(faces: List<MarketFaces.Face>): List<Pair<MarketFaces.Face, Int>> =
        faces.groupBy { design(it.name) }.values.map { it.first() to it.size }

    /**
     * Up to [size] different designs for one row of the front page. Faces that other rows have already ([taken]) are
     * left out, so the rows don't all show the same newest faces.
     */
    fun shelf(faces: List<MarketFaces.Face>, taken: Set<String>, size: Int): List<MarketFaces.Face> {
        val used = taken.map(::design).toSet()
        return designs(faces).map { it.first }.filter { design(it.name) !in used }.take(size)
    }
}
