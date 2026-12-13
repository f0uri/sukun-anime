package com.youssef.sukun.data.model

import com.youssef.sukun.data.api.AniListMedia

/**
 * One AniList entry, reduced to what deciding a card needs.
 *
 * [edges] are the relations AniList itself declares, with just enough of the other entry to
 * place it. Nothing here is guessed from a title.
 */
data class ShowNode(
    val id: Int,
    val title: String,
    val format: String,
    val seasonYear: Int?,
    val edges: List<ShowEdge> = emptyList()
)

/** One relation AniList declares: what it is, and which entry it points at. */
data class ShowEdge(
    val type: String,
    val targetId: Int,
    val targetFormat: String,
    val targetSeasonYear: Int?,
    val targetTitle: String
)

/** One card: the first season, and every season that belongs under it. */
data class ShowGroup(
    val root: ShowNode,
    val seasons: List<ShowNode>
) {
    val id: Int get() = root.id
    val title: String get() = root.title
    val seasonCount: Int get() = seasons.size
}

/**
 * Which entries are one card.
 *
 * The rule is AniList's own relation graph and nothing else: two entries are the same show
 * when one is the other's PREQUEL, SEQUEL or PARENT, both are a run of episodes, and both
 * were actually fetched. Titles are never compared, because "Black Clover" and "Black
 * Clover: Sword of the Wizard King" are one a season and one a film, and "Petit Clover" is
 * a side story, and a title comparison cannot tell those apart from a second season.
 *
 * A film, an OVA, a special or a short is never chained, even when AniList calls it a
 * sequel: it stays its own card with its own format, which is his rule and also the truth.
 */
object ShowGraph {

    /** The formats that are a run of episodes rather than a single thing. */
    private val RUN_FORMATS = setOf("TV", "TV_SHORT", "ONA")

    /** The relations that mean "another part of the same run". */
    private val CHAIN = setOf("PREQUEL", "SEQUEL", "PARENT")

    fun group(nodes: List<ShowNode>): List<ShowGroup> {
        val byId = nodes.associateBy { it.id }
        val parent = HashMap<Int, Int>()

        fun find(start: Int): Int {
            var current = start
            var guard = 0
            while (guard++ < 256) {
                val next = parent[current] ?: return current
                if (next == current) return current
                current = next
            }
            return current
        }

        fun union(one: Int, other: Int) {
            val a = find(one)
            val b = find(other)
            if (a != b) parent[b] = a
        }

        for (node in nodes) {
            if (node.format !in RUN_FORMATS) continue
            for (edge in node.edges) {
                if (edge.type !in CHAIN) continue
                if (edge.targetFormat !in RUN_FORMATS) continue
                // An entry that was not fetched cannot be grouped with this one: a relation
                // to something we do not hold is not evidence about anything we show.
                if (!byId.containsKey(edge.targetId)) continue
                union(node.id, edge.targetId)
            }
        }

        val inputOrder = HashMap<Int, Int>()
        nodes.forEachIndexed { index, node -> inputOrder[node.id] = index }

        val components = LinkedHashMap<Int, MutableList<ShowNode>>()
        for (node in nodes) {
            components.getOrPut(find(node.id)) { ArrayList() }.add(node)
        }

        val groups = components.values.map { members ->
            // The first season is the earliest year, and the earliest id when the year is
            // missing or shared: AniList's ids rise as entries are created.
            val seasons = members.sortedWith(
                compareBy({ it.seasonYear ?: Int.MAX_VALUE }, { it.id })
            )
            ShowGroup(root = seasons.first(), seasons = seasons)
        }
        // The order the entries arrived in, which is the search's own relevance order.
        return groups.sortedBy { group ->
            group.seasons.minOf { inputOrder[it.id] ?: Int.MAX_VALUE }
        }
    }

    /** An AniList entry as a node of that graph. */
    fun nodeOf(media: AniListMedia): ShowNode = ShowNode(
        id = media.id,
        title = media.title?.english ?: media.title?.romaji ?: media.title?.native.orEmpty(),
        format = media.format.orEmpty(),
        seasonYear = media.seasonYear,
        edges = media.relations?.edges.orEmpty().mapNotNull { edge ->
            // The API's own edge type allows a null edge, so one bad entry is skipped
            // rather than failing the whole group.
            val item = edge ?: return@mapNotNull null
            val node = item.node ?: return@mapNotNull null
            val type = item.relationType ?: return@mapNotNull null
            ShowEdge(
                type = type,
                targetId = node.id,
                targetFormat = node.format.orEmpty(),
                targetSeasonYear = node.seasonYear,
                targetTitle = node.title?.english ?: node.title?.romaji
                    ?: node.title?.native.orEmpty()
            )
        }
    )
}
