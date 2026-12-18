package pl.hibanax.luma

import java.text.Normalizer
import java.util.Locale
import java.util.UUID
import kotlinx.serialization.Serializable

const val MAX_TIMER = 24 * 60 * 60 * 1000L
const val DOCK = "dock"
const val TODAY = "today"
const val MAIN = "main"
val polish = Locale.forLanguageTag("pl-PL")

fun id() = UUID.randomUUID().toString()

fun String.indexKey() =
    Normalizer.normalize(lowercase(polish).replace('ł', 'l'), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .trim()

@Serializable
enum class Style(val title: String) {
    Normal("Domyślne"),
    Dark("Ciemne"),
    Clear("Szklane"),
    Tint("Barwione"),
}

@Serializable
enum class Tone(val title: String) {
    Light("Jasny"),
    Dark("Ciemny"),
    Auto("Auto"),
}

@Serializable
data class Look(
    val large: Boolean = false,
    val lumaIcons: Boolean = true,
    val iconChoices: Map<String, Emblem?> = emptyMap(),
    val style: Style = Style.Normal,
    val tone: Tone = Tone.Auto,
    val hue: Float = 2f,
    val saturation: Float = .74f,
    val opacity: Float = .36f,
    val solid: Boolean = false,
    val still: Boolean = false,
    val theme: Tone = Tone.Auto,
)

@Serializable
data class Paper(
    val source: String = "pearl",
    val x: Float = .5f,
    val y: Float = .5f,
    val zoom: Float = 1f,
    val blur: Boolean = false,
)

@Serializable
data class Pairing(
    val home: Paper = Paper(),
    val lock: Paper = Paper(),
    val tall: Float = 1.25f,
    val serif: Boolean = false,
    val battery: Boolean = true,
    val left: Int = 0,
    val right: Int = 1,
)

@Serializable
data class Profile(
    val id: String = MAIN,
    val name: String = "Osobisty",
    val symbol: String = "Dom",
    val look: Look = Look(),
    val hidden: Set<String> = emptySet(),
    val last: String = "one",
    val pairing: Pairing = Pairing(),
    val tint: Int = 0,
)

@Serializable
enum class Card(val title: String) {
    Clock("Zegar"),
    Calendar("Kalendarz"),
    Battery("Baterie"),
    Photo("Zdjęcie"),
    Host("Widżet Androida"),
}

@Serializable
data class Tile(
    val id: String = id(),
    val page: String = "one",
    val slot: Int = 0,
    val w: Int = 1,
    val h: Int = 1,
    val apps: List<String> = emptyList(),
    val folder: String? = null,
    val cards: List<Card> = emptyList(),
    val index: Int = 0,
    val provider: String? = null,
    val widgetId: Int? = null,
    val photo: String? = null,
) {
    val column
        get() = slot % 4

    val row
        get() = slot / 4

    val card
        get() = cards.getOrNull(index)

    val host
        get() = card == Card.Host

    val isApp
        get() = apps.size == 1 && folder == null

    fun fits() =
        slot >= 0 &&
            w in 1..4 &&
            h in 1..6 &&
            column + w <= 4 &&
            when (page) {
                DOCK -> slot < 4 && isApp
                TODAY -> row + h <= 600 && cards.isNotEmpty()
                else -> slot < 24 && row + h <= 6
            }

    fun accepts(other: Tile) =
        id != other.id &&
            cards.isNotEmpty() &&
            other.cards.isNotEmpty() &&
            !host &&
            !other.host &&
            cards.size + other.cards.size <= 64 &&
            w == other.w &&
            h == other.h &&
            (Card.Photo !in cards || Card.Photo !in other.cards)

    fun moveCard(from: Int, to: Int): Tile {
        if (from !in cards.indices || to !in cards.indices || from == to) return this
        // Track the original positions so a repeated card type retains the correct selection.
        val order = cards.indices.toMutableList()
        order.add(to, order.removeAt(from))
        return copy(cards = order.map { cards[it] }, index = order.indexOf(index))
    }

    fun overlaps(b: Tile) =
        page == b.page &&
            column < b.column + b.w &&
            b.column < column + w &&
            row < b.row + b.h &&
            b.row < row + h

    companion object {
        fun card(type: Card, w: Int = 2, h: Int = 2, page: String = "one", slot: Int = 0) =
            Tile(page = page, w = w, h = h, slot = slot, cards = listOf(type))
    }
}

@Serializable
enum class Tool(val title: String, val size: Int = 1) {
    Network("Łączność", 2),
    Music("Multimedia", 2),
    Focus("Profile", 2),
    Bright("Jasność"),
    Sound("Głośność"),
    Flash("Latarka"),
    Camera("Aparat"),
    Timer("Minutnik"),
    Clock("Zegar"),
    Wifi("Wi-Fi"),
    Bluetooth("Bluetooth"),
    Data("Dane mobilne"),
    Plane("Tryb samolotowy"),
    Settings("Ustawienia"),
    Alerts("Powiadomienia"),
    Home("Luma"),
}

@Serializable data class Control(val tool: Tool, val group: Int = 0, val span: Int = tool.size)

@Serializable
data class Layout(
    val version: Int = 1,
    val pages: List<String> = listOf("one"),
    val tiles: List<Tile> = emptyList(),
    val profiles: List<Profile> = listOf(Profile()),
    val active: String = MAIN,
    val until: Long = 0,
    val previous: String = MAIN,
    val controls: List<Control> =
        listOf(
                Tool.Network,
                Tool.Music,
                Tool.Focus,
                Tool.Bright,
                Tool.Sound,
                Tool.Timer,
                Tool.Clock,
                Tool.Flash,
                Tool.Camera,
                Tool.Alerts,
                Tool.Settings,
                Tool.Home,
            )
            .map { Control(it) } +
            listOf(Tool.Wifi, Tool.Bluetooth, Tool.Data, Tool.Plane).map { Control(it, 1, 2) },
    val initialized: Boolean = false,
    val known: Set<String> = emptySet(),
    val autoAdd: Boolean = false,
    val recent: List<String> = emptyList(),
    val timer: Long = 0,
    val pausedMillis: Long = 0,
    val timerDuration: Long = 0,
    val alertStyle: Int = 1,
) {
    val profile
        get() = profiles.first { it.id == active }

    val visible
        get() = pages.filterNot { it in profile.hidden }

    val current
        get() = profile.last.takeIf { it in visible } ?: visible.first()

    fun update(p: Profile) = copy(profiles = profiles.map { if (it.id == p.id) p else it })

    fun select(page: String) = if (page in visible) update(profile.copy(last = page)) else this

    fun remaining(now: Long) =
        if (pausedMillis > 0) pausedMillis else (timer - now).coerceAtLeast(0)

    fun startTimer(now: Long, duration: Long): Layout {
        if (duration !in 1..MAX_TIMER) return this
        return copy(timer = now + duration, timerDuration = duration, pausedMillis = 0)
    }

    fun pauseOrResume(now: Long): Layout {
        val left = remaining(now)
        return when {
            left == 0L -> stopTimer()
            pausedMillis > 0 -> copy(timer = now + left, pausedMillis = 0)
            else -> copy(timer = 0, pausedMillis = left.coerceAtMost(MAX_TIMER))
        }
    }

    fun extendTimer(now: Long): Layout {
        val left = remaining(now)
        if (left <= 0 || left > MAX_TIMER - 60000) return this
        val total = (maxOf(timerDuration, left) + 60000).coerceAtMost(MAX_TIMER)
        return if (pausedMillis > 0) copy(pausedMillis = left + 60000, timerDuration = total)
        else copy(timer = timer + 60000, timerDuration = total)
    }

    fun stopTimer() = copy(timer = 0, pausedMillis = 0, timerDuration = 0)

    fun expire(now: Long): Layout {
        val reset = until in 1..now
        return copy(
            timer = if (timer <= now) 0 else timer,
            timerDuration = if (timer <= now && pausedMillis == 0L) 0 else timerDuration,
            active = if (reset) previous else active,
            previous = if (reset) MAIN else previous,
            until = if (reset) 0 else until,
        )
    }

    fun addPage(page: String = id()): Layout = copy(pages = pages + page).select(page)

    fun withoutPage(page: String): Layout {
        if (page !in pages || pages.size <= 1 || tiles.any { it.page == page }) return this
        val rest = pages - page
        return copy(
            pages = rest,
            profiles =
                profiles.map { p ->
                    val hidden =
                        (p.hidden - page).let {
                            if (it.containsAll(rest)) it - rest.first() else it
                        }
                    p.copy(
                        hidden = hidden,
                        last = p.last.takeIf { it in rest } ?: rest.first { it !in hidden },
                    )
                },
        )
    }

    fun replace(tile: Tile) = copy(tiles = tiles.map { if (it.id == tile.id) tile else it })

    fun remove(tile: Tile) = copy(tiles = tiles.filterNot { it.id == tile.id })

    fun free(tile: Tile) = tile.fits() && tiles.none { it.id != tile.id && it.overlaps(tile) }

    fun firstFree(tile: Tile, page: String): Tile? {
        val slots =
            when (page) {
                DOCK -> 4
                TODAY -> 2400
                else -> 24
            }
        return (0 until slots).firstNotNullOfOrNull { n ->
            tile.copy(page = page, slot = n).takeIf(::free)
        }
    }

    // Place on the requested page first. A full grid never displaces a different item.
    fun insert(tile: Tile, page: String = current, otherPages: Boolean = false): Layout {
        val base = remove(tile)
        val options = if (otherPages) listOf(page) + (visible - page) else listOf(page)
        val found = options.firstNotNullOfOrNull { base.firstFree(tile, it) }
        if (found != null) return base.copy(tiles = base.tiles + found)
        if (page == DOCK || page == TODAY) return this
        val next = base.addPage()
        return next.copy(tiles = next.tiles + tile.copy(page = next.current, slot = 0))
    }

    fun drop(id: String, page: String, slot: Int, combine: Boolean = true): Layout {
        val src = tiles.find { it.id == id } ?: return this
        val dest = src.copy(page = page, slot = slot)
        if (page !in pages && page != DOCK && page != TODAY || !dest.fits()) return this
        if (free(dest)) return replace(dest)
        val target = tiles.singleOrNull { it.id != id && it.overlaps(dest) } ?: return this
        if (combine && page != DOCK) {
            if (src.isApp && target.apps.isNotEmpty()) {
                return remove(src)
                    .replace(
                        target.copy(
                            apps = target.apps + src.apps,
                            folder = target.folder ?: "Folder",
                        )
                    )
            }
            if (target.accepts(src)) {
                return remove(src)
                    .replace(
                        target.copy(
                            cards = target.cards + src.cards,
                            photo = target.photo ?: src.photo,
                        )
                    )
            }
        }
        if (src.w != target.w || src.h != target.h || slot != target.slot) return this
        val back = target.copy(page = src.page, slot = src.slot)
        return if (back.fits()) replace(dest).replace(back) else this
    }

    /**
     * Moves [id] to [slot] on [page], as on iOS: when an icon is in the way, it and the icons
     * after it shift one cell on in reading order (past widgets) up to the first gap, or back
     * towards the place [id] left when that is earlier on the same page. On a full
     * page the last one goes to the next page with room, or to a new page. Larger tiles only
     * move to a free place or swap with a tile of their size.
     */
    fun place(id: String, page: String, slot: Int): Layout {
        val src = tiles.find { it.id == id } ?: return this
        val dest = src.copy(page = page, slot = slot)
        if (page !in pages && page != DOCK || !dest.fits()) return this
        if (free(dest)) return replace(dest)
        fun small(t: Tile) = t.w == 1 && t.h == 1 && t.apps.isNotEmpty()
        if (!small(src)) return drop(id, page, slot, combine = false)
        var result = remove(src)
        if (result.tiles.none { it.overlaps(dest) && small(it) }) return this
        var carry = src
        // On its own page the icons move towards the place it left, as in a list.
        val back = src.page == page && src.slot < slot
        for (cell in if (back) slot downTo 0 else slot until if (page == DOCK) 4 else 24) {
            val spot = carry.copy(page = page, slot = cell)
            val there = result.tiles.filter { it.overlaps(spot) }
            when {
                there.isEmpty() ->
                    return if (spot.fits()) result.copy(tiles = result.tiles + spot) else this
                there.size == 1 && small(there[0]) -> {
                    if (!spot.fits()) return this
                    result = result.copy(tiles = result.tiles - there[0] + spot)
                    carry = there[0]
                }
            }
        }
        if (back || page == DOCK) return this
        val after = result.visible.dropWhile { it != page }.drop(1)
        val room = after.firstNotNullOfOrNull { result.firstFree(carry, it) }
        if (room != null) return result.copy(tiles = result.tiles + room)
        if (result.pages.size >= 256) return this
        val next = result.addPage().select(result.current)
        return next.copy(tiles = next.tiles + carry.copy(page = next.pages.last(), slot = 0))
    }

    fun separate(id: String, position: Int): Layout {
        val tile = tiles.find { it.id == id } ?: return this
        if (tile.cards.size < 2 || position !in tile.cards.indices) return this
        val cards = tile.cards.filterIndexed { i, _ -> i != position }
        val remaining =
            tile.copy(
                cards = cards,
                index =
                    when {
                        tile.index > position -> tile.index - 1
                        else -> tile.index.coerceAtMost(cards.lastIndex)
                    },
                photo = tile.photo.takeIf { Card.Photo in cards },
            )
        val card = tile.cards[position]
        val single =
            Tile.card(card, tile.w, tile.h, tile.page)
                .copy(photo = tile.photo.takeIf { card == Card.Photo })
        val next = replace(remaining).insert(single, tile.page)
        return if (next.tiles.size == tiles.size + 1 && next.pages.size <= 256) next else this
    }

    fun extract(folder: Tile, key: String): Layout {
        if (key !in folder.apps || folder.folder == null) return this
        val rest = folder.apps - key
        // A folder left with one app turns back into that app's icon.
        val base =
            if (rest.isEmpty()) remove(folder)
            else replace(folder.copy(apps = rest, folder = folder.folder.takeIf { rest.size > 1 }))
        return base.insert(Tile(apps = listOf(key)), folder.page)
    }

    fun reconcile(keys: List<String>, favorites: List<String>): Layout {
        if (keys.isEmpty()) return this
        if (initialized) {
            val changed =
                if (autoAdd)
                    keys
                        .filterNot { it in known }
                        .fold(this) { s, key ->
                            if (s.tiles.any { key in it.apps }) s
                            else s.insert(Tile(apps = listOf(key)), s.visible.last(), true)
                        }
                else this
            return changed.copy(
                known = known + keys,
                tiles =
                    changed.tiles.map {
                        if (it.folder != null && it.apps.size == 1) it.copy(folder = null) else it
                    },
            )
        }
        val ordered = (favorites.filter { it in keys } + keys).distinct()
        val dock =
            ordered.take(4).mapIndexed { i, key -> Tile(page = DOCK, slot = i, apps = listOf(key)) }
        val starter =
            listOf(
                Tile.card(Card.Clock),
                Tile.card(Card.Calendar, slot = 2),
                Tile.card(Card.Battery, page = TODAY),
                Tile.card(Card.Calendar, page = TODAY, slot = 2),
                Tile.card(Card.Clock, 4, 2, TODAY, 8),
            )
        // Every app gets a place: as many pages as the apps need, in the order given.
        return copy(tiles = starter + dock, initialized = true, known = keys.toSet())
            .let { first ->
                ordered.drop(4).fold(first) { s, key ->
                    if (s.pages.size >= 256) s
                    else s.insert(Tile(apps = listOf(key)), s.pages.last())
                }
            }
            .select(pages.first())
    }

    /**
     * Lays the single app icons out again in [order], from the first page on. The dock, folders,
     * widgets and the Today view stay; pages left empty are removed, new ones added as needed.
     */
    fun arrange(order: List<String>): Layout {
        val fixed = tiles.filter { it.page == DOCK || it.page == TODAY || !it.isApp }
        val placed = fixed.flatMapTo(mutableSetOf()) { it.apps }
        var result = pages.fold(copy(tiles = fixed)) { s, page -> s.withoutPage(page) }
        val start = result.visible.first()
        val queue = ArrayDeque(order.distinct().filterNot { it in placed })
        val added = mutableListOf<Tile>()
        for (page in result.visible) for (slot in 0 until 24) {
            if (queue.isEmpty()) break
            if (result.free(Tile(page = page, slot = slot)))
                added += Tile(page = page, slot = slot, apps = listOf(queue.removeFirst()))
        }
        result = result.copy(tiles = result.tiles + added)
        while (queue.isNotEmpty() && result.pages.size < 256) {
            result = result.addPage()
            val page = result.pages.last()
            val batch =
                (0 until minOf(24, queue.size)).map {
                    Tile(page = page, slot = it, apps = listOf(queue.removeFirst()))
                }
            result = result.copy(tiles = result.tiles + batch)
        }
        return result.select(start)
    }

    /**
     * Puts the apps of [keys] that are on no page yet onto [page], in order, and onto new pages
     * after it when they do not fit.
     */
    fun fill(keys: List<String>, page: String): Layout {
        if (page !in pages) return this
        val queue = ArrayDeque(keys.distinct().filterNot { k -> tiles.any { k in it.apps } })
        var result = this
        var target = page
        while (queue.isNotEmpty()) {
            val batch =
                (0 until 24)
                    .filter { result.free(Tile(page = target, slot = it)) }
                    .take(queue.size)
                    .map { Tile(page = target, slot = it, apps = listOf(queue.removeFirst())) }
            result = result.copy(tiles = result.tiles + batch)
            if (queue.isEmpty() || result.pages.size >= 256) break
            result = result.addPage()
            target = result.pages.last()
        }
        return result
    }

    fun detachWidget(widgetId: Int): Layout =
        copy(tiles = tiles.map { if (it.widgetId == widgetId) it.copy(widgetId = null) else it })

    fun portable() =
        copy(
            tiles = tiles.map { it.copy(widgetId = null) },
            recent = emptyList(),
            timer = 0,
            pausedMillis = 0,
            timerDuration = 0,
            until = 0,
            previous = MAIN,
        )

    fun verified(): Layout = apply {
        require(version == 1 && pages.size in 1..256 && pages.distinct() == pages)
        require(pages.none { it.isBlank() || it == TODAY || it == DOCK })
        require(profiles.size in 1..100 && profiles.map { it.id }.distinct().size == profiles.size)
        require(listOf(MAIN, active, previous).all { key -> profiles.any { it.id == key } })
        require(timer >= 0 && pausedMillis in 0..MAX_TIMER && timerDuration in 0..MAX_TIMER)
        require(timer == 0L || pausedMillis == 0L)
        require(alertStyle in 0..2 && known.size <= 20000)
        require(
            controls.distinctBy { it.tool } == controls &&
                controls.all { it.span in 1..2 && it.group in 0..3 }
        )
        for (p in profiles) {
            require(p.id.isNotBlank() && p.id.length <= 96)
            require(p.name.isNotBlank() && p.name.length <= 60 && p.tint in 0..4)
            require(pages.any { it !in p.hidden } && pages.containsAll(p.hidden))
            require(
                p.look.hue in 0f..360f && p.look.saturation in 0f..1f && p.look.opacity in 0f..1f
            )
            require(
                p.look.iconChoices.size <= 2000 &&
                    p.look.iconChoices.keys.all { it.isNotBlank() && it.length <= 1024 }
            )
            require(p.pairing.tall in .75f..2f && p.pairing.left in 0..3 && p.pairing.right in 0..3)
            for (paper in listOf(p.pairing.home, p.pairing.lock)) {
                require(paper.x in 0f..1f && paper.y in 0f..1f && paper.zoom in 1f..4f)
                require(paper.source in papers || hashPattern.matches(paper.source))
            }
        }
        require(tiles.size <= 6000 && tiles.distinctBy { it.id }.size == tiles.size)
        require(
            tiles.mapNotNull { it.widgetId }.let { it.distinct() == it && it.all { id -> id > 0 } }
        )
        val used = mutableSetOf<Pair<String, Int>>()
        val keys = mutableSetOf<String>()
        for (t in tiles) {
            require(t.id.isNotBlank() && t.id.length <= 96)
            require(t.fits() && (t.page in pages || t.page == DOCK || t.page == TODAY))
            require(t.apps.isEmpty() xor t.cards.isEmpty())
            require(t.apps.all { it.isNotBlank() && keys.add(it) })
            if (t.apps.isNotEmpty())
                require(t.w == 1 && t.h == 1 && (t.isApp || !t.folder.isNullOrBlank()))
            if (t.cards.isNotEmpty())
                require(t.card != null && t.folder == null && t.cards.size <= 64)
            if (Card.Host in t.cards) require(t.cards.size == 1 && !t.provider.isNullOrBlank())
            else require(t.widgetId == null && t.provider == null)
            if (t.photo != null) require(hashPattern.matches(t.photo))
            for (x in 0 until t.w) for (y in 0 until t.h) require(
                used.add(t.page to t.slot + x + y * 4)
            )
        }
    }
}

val papers = listOf("pearl", "dusk", "tide", "sand")
val hashPattern = Regex("[a-f0-9]{64}")
