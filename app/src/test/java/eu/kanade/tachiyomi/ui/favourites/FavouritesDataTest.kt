package eu.kanade.tachiyomi.ui.favourites

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.data.Favourites_manga
import tachiyomi.data.manga.FavouritesRepository
import tachiyomi.data.manga.FavouritesRepository.Label
import tachiyomi.data.manga.FavouritesRepository.Member
import tachiyomi.domain.library.model.SavedTagGraph
import tachiyomi.domain.library.model.TagGraphNode
import tachiyomi.domain.manga.model.Manga

/**
 * SY-specific file
 */
class FavouritesDataTest {

    @Test
    fun `dismissed merges include old pairs and unavailable tags and can be restored individually`() {
        val data = FavouritesData(
            library = emptyList(),
            snapshot = FavouritesRepository.Snapshot(emptyList(), listOf(Label("tag", "Romance", "love", "Love"))),
        )
        val current = "group\u0000romance\u0000love"
        val deleted = "group\u0000romance\u0000deleted"
        val pair = "action\u0000actions"
        val dismissed = setOf(current, deleted, pair)

        data.dismissedTagMerges(dismissed) shouldBe listOf(
            DismissedTagMerge(pair, "action", "actions"),
            DismissedTagMerge(deleted, "romance", null),
            DismissedTagMerge(current, "romance", "Love"),
        )
        data.dismissedTagMerges(dismissed - deleted).map { it.key } shouldBe listOf(pair, current)
    }

    @Test
    fun `grouped authors count a shared title once and members still have individual lists`() {
        val first = Manga.create().copy(id = 1, source = 42, url = "/a", ogAuthor = "Yamada, A. Yamada", ogGenre = listOf("Drama", "Драма"))
        val second = Manga.create().copy(id = 2, source = 42, url = "/b", ogAuthor = "A. Yamada", ogGenre = listOf("Драма"))
        val data = FavouritesData(
            library = listOf(first, second),
            snapshot = FavouritesRepository.Snapshot(
                manga = listOf(Favourites_manga(42, "/a", true, 10), Favourites_manga(42, "/b", false, 5)),
                labels = listOf(
                    Label("tag", "Drama", "tags", "Merged tags"),
                    Label("tag", "Драма", "tags", "Merged tags"),
                    Label("tag", "Action"),
                    Label("author", "Yamada", "authors", "Merged authors"),
                    Label("author", "A. Yamada", "authors", "Merged authors"),
                ),
            ),
        )

        val groupedAuthor = data.labels(FavouritesKind.AUTHORS, frequent = true).single()
        groupedAuthor.name shouldBe "Merged authors"
        groupedAuthor.visits shouldBe 15L
        groupedAuthor.manga.map { it.manga.id }.toSet() shouldBe setOf(1L, 2L)
        val route = FavouritesTitlesRoute(FavouritesListRoute(FavouritesKind.AUTHORS, false), "Yamada", individual = true)
        data.titles(route).map { it.manga.id } shouldBe listOf(1L)

        data.labels(FavouritesKind.TAGS, frequent = false).map { it.name } shouldBe listOf("Merged tags", "action")
        data.labels(FavouritesKind.TAGS, frequent = true).map { it.name to it.visits } shouldBe
            listOf("drama" to 10L, "драма" to 15L)
    }

    @Test
    fun `tag groups apply exclusions to any and all and share members`() {
        val library = listOf(
            listOf("Drama"),
            listOf("Comedy"),
            listOf("Drama", "Comedy"),
            listOf("Drama", "Comedy", "Romance"),
            listOf("Drama", "Comedy", "Parody"),
            listOf("Romance"),
        ).mapIndexed { index, tags ->
            Manga.create().copy(id = index + 1L, ogTitle = "Title ${index + 1}", ogGenre = tags)
        }
        val data = FavouritesData(
            library = library,
            snapshot = FavouritesRepository.Snapshot(
                manga = emptyList(),
                labels = listOf(
                    Label("tag", "Drama"),
                    Label("tag", "Drama", "any", "Any"),
                    Label("tag", "Comedy", "any", "Any"),
                    Label("tag", "Romance", "any", "Any", excluded = true),
                    Label("tag", "Drama", "all", "All", requireAll = true),
                    Label("tag", "Comedy", "all", "All", requireAll = true),
                    Label("tag", "Romance", "all", "All", requireAll = true, excluded = true),
                    Label("tag", "Parody", "all", "All", requireAll = true, excluded = true),
                    Label("tag", "Drama", "missing", "Missing", requireAll = true),
                    Label("tag", "Missing", "missing", "Missing", requireAll = true),
                ),
            ),
        )

        data.labels(FavouritesKind.TAGS, frequent = false).associate { it.name to it.manga.map { title -> title.manga.id } } shouldBe mapOf(
            "All" to listOf(3L),
            "Any" to listOf(1L, 2L, 3L, 5L),
            "Missing" to emptyList(),
            "drama" to listOf(1L, 3L, 4L, 5L),
        )
    }

    @Test
    fun `group references use current source rules and act as one condition`() {
        val library = listOf(
            listOf("Drama", "Comedy"),
            listOf("drama", "Parody", "Shonen"),
            listOf("Драма", "Parody"),
            listOf("Drama", "Comedy", "Romance"),
            listOf("ДРАМА", "Comedy", "Horror"),
            listOf("Drama", "Comedy", "Horror", "Medical"),
            listOf("Comedy"),
            listOf("Dorama", "Parody"),
        ).mapIndexed { index, tags ->
            Manga.create().copy(id = index + 1L, ogTitle = "Title ${index + 1}", ogGenre = tags)
        }
        val labels = listOf(
            Label("tag", "Drama", "drama", "Drama aliases"),
            Label("tag", "drama", "drama", "Drama aliases"),
            Label("tag", "Драма", "drama", "Drama aliases"),
            Label("tag", "ДРАМА", "drama", "Drama aliases"),
            Label("tag", "Romance", "drama", "Drama aliases", excluded = true),
            Label("tag", "Comedy", "funny", "Comedy aliases"),
            Label("tag", "Parody", "funny", "Comedy aliases"),
            Label("tag", "Horror", "scary", "Scary"),
            Label("tag", "Medical", "scary", "Scary", excluded = true),
            Label("tag", "Old drama group name", "mixed", "Drama and comedy", requireAll = true, referencedGroupId = "drama"),
            Label("tag", "Comedy aliases", "mixed", "Drama and comedy", requireAll = true, referencedGroupId = "funny"),
            Label("tag", "Shonen", "mixed", "Drama and comedy", requireAll = true, excluded = true),
            Label("tag", "Scary", "mixed", "Drama and comedy", requireAll = true, excluded = true, referencedGroupId = "scary"),
            Label("tag", "Drama aliases", "either", "Drama or comedy", referencedGroupId = "drama"),
            Label("tag", "Comedy", "either", "Drama or comedy"),
            Label("tag", "Scary", "either", "Drama or comedy", excluded = true, referencedGroupId = "scary"),
        )
        val data = FavouritesData(library, FavouritesRepository.Snapshot(emptyList(), labels))
        val mixed = requireNotNull(data.tagGroup("mixed"))
        mixed.manga.map { it.manga.id } shouldBe listOf(1L, 3L, 6L)
        mixed.members.map { it.name } shouldBe listOf("Comedy aliases", "Drama aliases")
        requireNotNull(data.tagGroup("either")).manga.map { it.manga.id } shouldBe listOf(1L, 2L, 3L, 4L, 6L, 7L)
        data.referenceableGroups().map { it.groupId } shouldBe listOf("funny", "drama", "scary")
        data.addedLabels(FavouritesKind.TAGS).contains("old drama group name") shouldBe false

        val updated = labels + Label("tag", "Dorama", "drama", "Drama aliases")
        val refreshed = FavouritesData(library, FavouritesRepository.Snapshot(emptyList(), updated))
        requireNotNull(refreshed.tagGroup("mixed")).manga.map { it.manga.id } shouldBe listOf(1L, 3L, 6L, 8L)

        val removed = FavouritesData(library, FavouritesRepository.Snapshot(emptyList(), labels.filterNot { it.groupId == "drama" }))
        requireNotNull(removed.tagGroup("mixed")).manga shouldBe emptyList()
    }

    @Test
    fun `case variants are one label that matches every spelling`() {
        val library = listOf("drama", "Drama", "DrAMa").mapIndexed { index, tag ->
            Manga.create().copy(id = index + 1L, ogTitle = "Title ${index + 1}", ogGenre = listOf(tag))
        }
        val data = FavouritesData(
            library = library,
            snapshot = FavouritesRepository.Snapshot(emptyList(), listOf(Label("tag", "Drama"))),
        )

        data.allLabels(FavouritesKind.TAGS) shouldBe listOf("drama")
        val label = data.labels(FavouritesKind.TAGS, frequent = false).single()
        label.name shouldBe "drama"
        label.manga.map { it.manga.id } shouldBe listOf(1L, 2L, 3L)
        data.memberCount(FavouritesKind.TAGS, Member("DRAMA")) shouldBe 3
    }

    @Test
    fun `group members differing only by case are shown once`() {
        val library = listOf(Manga.create().copy(id = 1, ogGenre = listOf("Drama")))
        val data = FavouritesData(
            library = library,
            snapshot = FavouritesRepository.Snapshot(
                emptyList(),
                listOf(
                    Label("tag", "Drama", "group", "Group"),
                    Label("tag", "drama", "group", "Group"),
                ),
            ),
        )

        data.labels(FavouritesKind.TAGS, frequent = false).single().members.map { it.name } shouldBe listOf("drama")
    }

    @Test
    fun `tag graph narrows tags to the titles sharing every selected node`() {
        val library = listOf(
            listOf("Action"),
            listOf("Action", "Comedy"),
            listOf("Action", "Comedy", "Drama"),
            listOf("Comedy", "Drama"),
            listOf("Drama"),
            listOf("Action", "Drama"),
        ).mapIndexed { index, tags ->
            Manga.create().copy(id = index + 1L, ogTitle = "Title ${index + 1}", ogGenre = tags)
        }
        val data = FavouritesData(
            library = library,
            snapshot = FavouritesRepository.Snapshot(
                emptyList(),
                listOf(
                    Label("tag", "Action"),
                    Label("tag", "Comedy", "funny", "Funny"),
                    Label("tag", "Drama", "funny", "Funny"),
                ),
            ),
        )
        val action = TagGraphNode("action")
        val funny = TagGraphNode("Funny", "funny")
        val entries: (Boolean, List<TagGraphNode>) -> Map<String, Int> = { favouritesOnly, nodes ->
            data.tagGraphEntries(favouritesOnly, nodes, FavouritesSort.NAME, descending = false, randomSeed = 0)
                .associate { it.label.name to it.count }
        }

        entries(true, emptyList()) shouldBe mapOf("Funny" to 5, "action" to 4)
        entries(true, listOf(action)) shouldBe mapOf("Funny" to 3, "action" to 4)
        entries(true, listOf(funny)) shouldBe mapOf("Funny" to 5, "action" to 3)
        entries(true, listOf(action, funny)) shouldBe mapOf("Funny" to 3, "action" to 3)
        entries(false, listOf(action)) shouldBe mapOf("action" to 4, "comedy" to 2, "drama" to 2)
        data.tagGraphManga(listOf(action, funny)).map { it.manga.id } shouldBe listOf(2L, 3L, 6L)
        data.titles(
            FavouritesTitlesRoute(FavouritesListRoute(FavouritesKind.TAGS, false), tagNodes = listOf(action, funny)),
        ).map { it.manga.id } shouldBe listOf(2L, 3L, 6L)
    }

    @Test
    fun `aliases merge tag spellings in lists, groups and the tag graph`() {
        val library = listOf(
            listOf("Sci-Fi"),
            listOf("Sci Fi", "Drama"),
            listOf("Science Fiction"),
        ).mapIndexed { index, tags ->
            Manga.create().copy(id = index + 1L, ogTitle = "Title ${index + 1}", ogGenre = tags)
        }
        val data = FavouritesData(
            library = library,
            snapshot = FavouritesRepository.Snapshot(
                emptyList(),
                listOf(
                    Label("tag", "Sci Fi"),
                    Label("tag", "Drama"),
                ),
            ),
            aliases = mapOf("sci fi" to "science fiction"),
        )

        data.labels(FavouritesKind.TAGS, frequent = false).map { it.name to it.manga.size } shouldBe
            listOf("drama" to 1, "science fiction" to 3)
        data.tagNames() shouldBe listOf("drama", "science fiction")
        data.titles(
            FavouritesTitlesRoute(FavouritesListRoute(FavouritesKind.TAGS, false), "science fiction", individual = true),
        ).map { it.manga.id } shouldBe listOf(1L, 2L, 3L)
        data.tagGraphEntries(true, listOf(TagGraphNode("Sci Fi")), FavouritesSort.NAME, false, 0)
            .map { it.label.name to it.count } shouldBe listOf("drama" to 1, "science fiction" to 3)
    }

    @Test
    fun `merge suggestions find near names and tags carried by the same titles`() {
        val library = listOf(
            listOf("Science Fiction", "Drama"),
            listOf("Science Fiction", "Drama"),
            listOf("Science Fiction"),
            listOf("романтика", "romance"),
            listOf("романтика", "romance"),
            listOf("романтика", "romance"),
            listOf("Horror", "Comedy"),
            listOf("Science Ficton"),
            listOf("Science Ficton"),
        ).mapIndexed { index, tags ->
            Manga.create().copy(id = index + 1L, ogTitle = "Title ${index + 1}", ogGenre = tags)
        }
        val data = FavouritesData(
            library = library,
            snapshot = FavouritesRepository.Snapshot(emptyList(), emptyList()),
        )

        val all = data.tagMergeSuggestions(emptySet())
        all.map { it.first to it.second } shouldBe listOf(
            "science fiction" to "science ficton",
            "romance" to "романтика",
        )
        all.map { it.shared } shouldBe listOf(0, 3)
        data.tagMergeSuggestions(setOf(tagPairKey("science fiction", "science ficton")))
            .map { it.first to it.second } shouldBe listOf("romance" to "романтика")
    }

    @Test
    fun `tag graph excludes titles carrying any excluded node`() {
        val library = listOf(
            listOf("Action"),
            listOf("Action", "Comedy"),
            listOf("Action", "Comedy", "Drama"),
            listOf("Comedy", "Drama"),
            listOf("Drama"),
            listOf("Action", "Drama"),
        ).mapIndexed { index, tags ->
            Manga.create().copy(id = index + 1L, ogTitle = "Title ${index + 1}", ogGenre = tags)
        }
        val data = FavouritesData(
            library = library,
            snapshot = FavouritesRepository.Snapshot(emptyList(), emptyList()),
        )
        val action = TagGraphNode("action")
        val drama = TagGraphNode("drama", excluded = true)
        val comedy = TagGraphNode("comedy", excluded = true)

        data.tagGraphManga(listOf(action)).map { it.manga.id } shouldBe listOf(1L, 2L, 3L, 6L)
        data.tagGraphManga(listOf(action, drama)).map { it.manga.id } shouldBe listOf(1L, 2L)
        data.tagGraphManga(listOf(action, drama, comedy)).map { it.manga.id } shouldBe listOf(1L)
        data.tagGraphManga(listOf(drama)).map { it.manga.id } shouldBe listOf(1L, 2L)
        data.tagGraphEntries(false, listOf(action, drama), FavouritesSort.NAME, descending = false, randomSeed = 0)
            .map { it.label.name to it.count } shouldBe listOf("action" to 2, "comedy" to 1)
    }

    @Test
    fun `groups stay on top and are sorted by name, manga count or randomly`() {
        val library = listOf(
            listOf("Action"),
            listOf("Action", "Comedy"),
            listOf("Action", "Comedy", "Drama"),
        ).mapIndexed { index, tags ->
            Manga.create().copy(id = index + 1L, ogTitle = "Title ${index + 1}", ogGenre = tags)
        }
        val data = FavouritesData(
            library = library,
            snapshot = FavouritesRepository.Snapshot(
                emptyList(),
                listOf(
                    Label("tag", "Action"),
                    Label("tag", "Comedy", "merged", "Merged"),
                    Label("tag", "Drama", "drama-group", "Drama group"),
                ),
            ),
        )
        val names: (FavouritesSort, Boolean) -> List<String> = { sort, descending ->
            data.labels(FavouritesKind.TAGS, frequent = false, sort = sort, descending = descending).map { it.name }
        }

        names(FavouritesSort.NAME, false) shouldBe listOf("Drama group", "Merged", "action")
        names(FavouritesSort.NAME, true) shouldBe listOf("Merged", "Drama group", "action")
        names(FavouritesSort.MANGA_COUNT, false) shouldBe listOf("Drama group", "Merged", "action")
        names(FavouritesSort.MANGA_COUNT, true) shouldBe listOf("Merged", "Drama group", "action")
        data.labels(FavouritesKind.TAGS, frequent = false, sort = FavouritesSort.RANDOM, randomSeed = 7)
            .map { it.name }.toSet() shouldBe setOf("Drama group", "Merged", "action")
    }

    @Test
    fun `saved graphs sort by name or manga count and carry their matching titles`() {
        val library = listOf(
            listOf("Action"),
            listOf("Action", "Comedy"),
            listOf("Drama"),
        ).mapIndexed { index, tags ->
            Manga.create().copy(id = index + 1L, ogTitle = "Title ${index + 1}", ogGenre = tags)
        }
        val data = FavouritesData(
            library = library,
            snapshot = FavouritesRepository.Snapshot(
                emptyList(),
                emptyList(),
                listOf(
                    SavedTagGraph("drama", "Drama", nodes = listOf(TagGraphNode("drama"))),
                    SavedTagGraph("action", "Action", nodes = listOf(TagGraphNode("action"))),
                ),
            ),
        )

        data.sortedGraphs(FavouritesSort.NAME).map { it.graph.name } shouldBe listOf("Action", "Drama")
        data.sortedGraphs(FavouritesSort.NAME, descending = true).map { it.graph.name } shouldBe listOf("Drama", "Action")
        data.sortedGraphs(FavouritesSort.MANGA_COUNT).map { it.graph.name } shouldBe listOf("Drama", "Action")
        data.sortedGraphs(FavouritesSort.MANGA_COUNT, descending = true).map { it.graph.name } shouldBe listOf("Action", "Drama")
        data.sortedGraphs(FavouritesSort.NAME).first().manga.size shouldBe 2
    }

    @Test
    fun `tag cloud weighs favourite tags and groups co-occurring ones into blocks`() {
        val library = listOf(
            listOf("Action", "Fantasy"),
            listOf("Action", "Fantasy"),
            listOf("Action", "Fantasy"),
            listOf("Action", "Romance"),
            listOf("Comedy", "Romance"),
            listOf("Drama"),
        ).mapIndexed { index, tags ->
            Manga.create().copy(
                id = index + 1L,
                source = 42,
                url = "/t${index + 1}",
                ogTitle = "Title ${index + 1}",
                ogGenre = tags,
            )
        }
        val data = FavouritesData(
            library = library,
            snapshot = FavouritesRepository.Snapshot(
                manga = listOf(
                    Favourites_manga(42, "/t1", true, 5),
                    Favourites_manga(42, "/t4", true, 0),
                ),
                labels = emptyList(),
            ),
        )

        val libraryCloud = data.tagCloud(favouritesOnly = false)
        libraryCloud.tags.map { it.name } shouldBe listOf("action", "fantasy", "romance", "comedy", "drama")
        libraryCloud.blocks.map { block -> block.topTags to block.count } shouldBe
            listOf(listOf("action", "fantasy") to 4)

        val favouritesCloud = data.tagCloud(favouritesOnly = true)
        favouritesCloud.tags.map { it.name } shouldBe listOf("action", "fantasy", "romance")
        favouritesCloud.blocks shouldBe emptyList()
    }

    @Test
    fun `a cloud route matches any of its tags and can keep only starred titles`() {
        val library = listOf(
            listOf("Action", "Fantasy"),
            listOf("Action", "Fantasy"),
            listOf("Action", "Fantasy"),
            listOf("Action", "Romance"),
            listOf("Comedy", "Romance"),
            listOf("Drama"),
        ).mapIndexed { index, tags ->
            Manga.create().copy(
                id = index + 1L,
                source = 42,
                url = "/t${index + 1}",
                ogTitle = "Title ${index + 1}",
                ogGenre = tags,
            )
        }
        val data = FavouritesData(
            library = library,
            snapshot = FavouritesRepository.Snapshot(
                manga = listOf(
                    Favourites_manga(42, "/t1", true, 0),
                    Favourites_manga(42, "/t4", true, 0),
                ),
                labels = emptyList(),
            ),
        )
        val list = FavouritesListRoute(FavouritesKind.TAGS, frequent = false)

        data.titles(FavouritesTitlesRoute(list, name = "block", anyTags = listOf("Fantasy", "Romance")))
            .map { it.manga.id } shouldBe listOf(1L, 2L, 3L, 4L, 5L)
        data.titles(
            FavouritesTitlesRoute(list, name = "block", anyTags = listOf("Fantasy", "Romance"), starredOnly = true),
        ).map { it.manga.id } shouldBe listOf(1L, 4L)
    }

    @Test
    fun `tag specificity puts titles with rarer tags first`() {
        val library = listOf(
            listOf("Action", "Fantasy"),
            listOf("Action", "Fantasy"),
            listOf("Action", "Fantasy"),
            listOf("Action", "Romance"),
            listOf("Comedy", "Romance"),
            listOf("Drama"),
        ).mapIndexed { index, tags ->
            Manga.create().copy(
                id = index + 1L,
                source = 42,
                url = "/t${index + 1}",
                ogTitle = "Title ${index + 1}",
                ogGenre = tags,
            )
        }
        val data = FavouritesData(library, FavouritesRepository.Snapshot(emptyList(), emptyList()))

        data.tagSpecificities().entries.sortedByDescending { it.value }.map { it.key } shouldBe
            listOf(6L, 5L, 4L, 1L, 2L, 3L)
    }

    @Test
    fun `the most opened graphs come first for the favourites tab`() {
        val data = FavouritesData(
            library = emptyList(),
            snapshot = FavouritesRepository.Snapshot(
                emptyList(),
                emptyList(),
                listOf(
                    SavedTagGraph("action", "Action", visits = 2),
                    SavedTagGraph("comedy", "Comedy", visits = 9),
                    SavedTagGraph("drama", "Drama", visits = 2),
                ),
            ),
        )

        data.topGraphs(2).map { it.name } shouldBe listOf("Comedy", "Action")
        data.topGraphs(3).map { it.name } shouldBe listOf("Comedy", "Action", "Drama")
    }
}
