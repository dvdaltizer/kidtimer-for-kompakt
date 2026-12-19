package app.kompakt.kidtimer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.os.SystemClock
import app.kompakt.kidtimer.R
import kotlinx.coroutines.delay
import kotlin.math.floor

/**
 * A picture for the end of a timer, drawn as 16 × 16 blocks in an 8-bit style: `#` black, `.` white, `:` a checker of
 * the two (a grey that the panel's one-bit mode keeps). It has two [frames]; the kid screen flips between them when the
 * time is up, for a little animation (a blink, a flap, a puff of smoke).
 */
@Immutable
data class Picture(val id: String, val name: String, val frames: List<List<String>>) {
    init {
        require(frames.isNotEmpty() && frames.all { f -> f.size == SIZE && f.all { it.length == SIZE && it.all { c -> c in "#.:" } } }) { id }
    }

    /** The drawn part's bounds over every frame, as (left, top, right, bottom) in blocks, right and bottom exclusive. */
    val bounds: IntArray by lazy {
        val all = frames.flatten()
        val cols = (0 until SIZE).filter { c -> all.any { it[c] != '.' } }
        val lines = (0 until SIZE).filter { r -> frames.any { f -> f[r].any { it != '.' } } }
        intArrayOf(cols.first(), lines.first(), cols.last() + 1, lines.last() + 1)
    }

    companion object { const val SIZE = 16 }
}

/** The picture's name in the phone's language (scripts/words.py), under its tile and read out for it. */
val Picture.label: Int
    @androidx.annotation.StringRes get() = when (id) {
        "bear" -> R.string.pic_bear
        "dinosaur" -> R.string.pic_dinosaur
        "koala" -> R.string.pic_koala
        "cat" -> R.string.pic_cat
        "dog" -> R.string.pic_dog
        "butterfly" -> R.string.pic_butterfly
        "shark" -> R.string.pic_shark
        "rocket" -> R.string.pic_rocket
        "train" -> R.string.pic_train
        "racecar" -> R.string.pic_racecar
        "princess" -> R.string.pic_princess
        else -> R.string.pic_smiley
    }

/** The pictures to choose from, made for the app. */
object Pictures {
    val all = listOf(
        // Smiley: giggles.
        Picture("smiley", "Smiley", listOf(
            listOf(
                ".....######.....",
                "...##......##...",
                "..#..........#..",
                ".#............#.",
                ".#............#.",
                "#...##....##...#",
                "#...##....##...#",
                "#...##....##...#",
                "#..............#",
                "#.::.#....#.::.#",
                "#.::..####..::.#",
                ".#............#.",
                ".#............#.",
                "..#..........#..",
                "...##......##...",
                ".....######.....",
            ),
            listOf(
                ".....######.....",
                "...##......##...",
                "..#..........#..",
                ".#............#.",
                ".#............#.",
                "#...##....##...#",
                "#..#..#..#..#..#",
                "#..............#",
                "#..............#",
                "#.::.######.::.#",
                "#.::.#....#.::.#",
                ".#....####....#.",
                ".#............#.",
                "..#..........#..",
                "...##......##...",
                ".....######.....",
            ),
        )),
        // Bear: blinks and says oh.
        Picture("bear", "Bear", listOf(
            listOf(
                ".###........###.",
                "#:::#......#:::#",
                "#::##########::#",
                ".##..........##.",
                ".#............#.",
                "#..............#",
                "#...##....##...#",
                "#...##....##...#",
                "#..............#",
                "#.....####.....#",
                "#......##......#",
                "#.....#..#.....#",
                ".#.....##.....#.",
                ".#............#.",
                "..##........##..",
                "....########....",
            ),
            listOf(
                ".###........###.",
                "#:::#......#:::#",
                "#::##########::#",
                ".##..........##.",
                ".#............#.",
                "#..............#",
                "#..............#",
                "#...##....##...#",
                "#..............#",
                "#.....####.....#",
                "#......##......#",
                "#.....#..#.....#",
                ".#....#..#....#.",
                ".#.....##.....#.",
                "..##........##..",
                "....########....",
            ),
        )),
        // T-rex: opens its jaw wide to roar, teeth showing.
        Picture("dinosaur", "T-rex", listOf(
            listOf(
                ".........######.",
                "........#::::::#",
                "........#:.#:::#",
                "........#::::::#",
                "........#::#####",
                "........#:::#.#.",
                ".......#:::::##.",
                "......#:::::#...",
                "#....#::::::##..",
                "#:..#:::::::#...",
                ".#:#::::::::#...",
                "..#::::::::#....",
                "...##::::##.....",
                ".....#:##:#.....",
                ".....#:#.#:#....",
                "....##.#.##.....",
            ),
            listOf(
                ".........######.",
                "........#::::::#",
                "........#:.#:::#",
                "........#:::####",
                "........#::#....",
                "........#::#.#.#",
                ".......#:::#####",
                "......#:::::#...",
                "#....#::::::##..",
                "#:..#:::::::#...",
                ".#:#::::::::#...",
                "..#::::::::#....",
                "...##::::##.....",
                ".....#:##:#.....",
                ".....#:#.#:#....",
                "....##.#.##.....",
            ),
        )),
        // Koala: blinks.
        Picture("koala", "Koala", listOf(
            listOf(
                ".####......####.",
                "#::::#....#::::#",
                "#:::::####:::::#",
                "#:::#......#:::#",
                ".###........###.",
                "..#..........#..",
                ".#...##..##...#.",
                ".#...##..##...#.",
                "#......##......#",
                "#.....####.....#",
                "#.....####.....#",
                "#.....####.....#",
                ".#.....##.....#.",
                ".#............#.",
                "..##........##..",
                "....########....",
            ),
            listOf(
                ".####......####.",
                "#::::#....#::::#",
                "#:::::####:::::#",
                "#:::#......#:::#",
                ".###........###.",
                "..#..........#..",
                ".#............#.",
                ".#...##..##...#.",
                "#......##......#",
                "#.....####.....#",
                "#.....####.....#",
                "#.....####.....#",
                ".#.....##.....#.",
                ".#............#.",
                "..##........##..",
                "....########....",
            ),
        )),
        // Cat: blinks and meows.
        Picture("cat", "Cat", listOf(
            listOf(
                ".#............#.",
                ".##..........##.",
                ".#:#........#:#.",
                ".#::#......#::#.",
                ".#...######...#.",
                ".#............#.",
                "#..............#",
                "#...##....##...#",
                "#...##....##...#",
                "#..............#",
                "#......##......#",
                "#.....#..#.....#",
                ".#.....##.....#.",
                "..#..........#..",
                "...##......##...",
                ".....######.....",
            ),
            listOf(
                ".#............#.",
                ".##..........##.",
                ".#:#........#:#.",
                ".#::#......#::#.",
                ".#...######...#.",
                ".#............#.",
                "#..............#",
                "#..............#",
                "#...##....##...#",
                "#..............#",
                "#......##......#",
                "#.....#..#.....#",
                ".#....#..#....#.",
                "..#....##....#..",
                "...##......##...",
                ".....######.....",
            ),
        )),
        // Dog: blinks and pants.
        Picture("dog", "Dog", listOf(
            listOf(
                "...##########...",
                ".##..........##.",
                "#::#........#::#",
                "#::#........#::#",
                "#::#.##..##.#::#",
                "#::#.##..##.#::#",
                "#::#........#::#",
                "#::#..####..#::#",
                ".###..####..###.",
                "..#....##....#..",
                "..#..#.##.#..#..",
                "..#...#..#...#..",
                "..#....::....#..",
                "...#...::...#...",
                "....########....",
                "................",
            ),
            listOf(
                "...##########...",
                ".##..........##.",
                "#::#........#::#",
                "#::#........#::#",
                "#::#........#::#",
                "#::#.##..##.#::#",
                "#::#........#::#",
                "#::#..####..#::#",
                ".###..####..###.",
                "..#....##....#..",
                "..#..#.##.#..#..",
                "..#...#..#...#..",
                "..#....::....#..",
                "...#...::...#...",
                "....###::###....",
                "......#::#......",
            ),
        )),
        // Butterfly: flaps.
        Picture("butterfly", "Butterfly", listOf(
            listOf(
                ".....#....#.....",
                "......#..#......",
                ".###...##...###.",
                "#:::#..##..#:::#",
                "#:#::#.##.#::#:#",
                "#::::#.##.#::::#",
                ".#::::####::::#.",
                "..####.##.####..",
                "..#::#.##.#::#..",
                ".#:::#.##.#:::#.",
                ".#::#..##..#::#.",
                "..##...##...##..",
                "................",
                "................",
                "................",
                "................",
            ),
            listOf(
                "......#..#......",
                "......#..#......",
                "....##.##.##....",
                "...#::####::#...",
                "...#:#:##:#:#...",
                "...#:::##:::#...",
                "....########....",
                "....##.##.##....",
                "...#::####::#...",
                "...#:#.##.#:#...",
                "....#..##..#....",
                ".......##.......",
                "................",
                "................",
                "................",
                "................",
            ),
        )),
        // Shark: blows a bubble.
        Picture("shark", "Shark", listOf(
            listOf(
                "................",
                "................",
                "......##........",
                ".....#:#........",
                "....#::#........",
                "#..##::#####....",
                "##.#:::::::::##.",
                "#:#::::::::##::#",
                "#::#.......##..#",
                "#:#............#",
                "##.#..#.#.#...#.",
                "#...##########..",
                "................",
                "................",
                "................",
                "................",
            ),
            listOf(
                "..............#.",
                ".............#.#",
                "......##......#.",
                ".....#:#........",
                "....#::#........",
                "#..##::#####....",
                "##.#:::::::::##.",
                "#:#::::::::##::#",
                "#::#.......##..#",
                "#:#............#",
                "##.#..#.#.#...#.",
                "#...##########..",
                "................",
                "................",
                "................",
                "................",
            ),
        )),
        // Rocket: flame flickers, stars twinkle.
        Picture("rocket", "Rocket", listOf(
            listOf(
                ".......##.......",
                "......#..#......",
                ".....#....#.....",
                ".....#....#.....",
                ".....#.##.#.....",
                ".....##..##.....",
                ".....#.##.#.....",
                ".....#....#.....",
                ".....#....#.....",
                "....##....##....",
                "...#.#....#.#...",
                "..#..#....#..#..",
                "..####::::####..",
                "......#..#......",
                ".....#.##.#.....",
                "......#..#......",
            ),
            listOf(
                ".......##.......",
                "......#..#......",
                ".#...#....#.....",
                ".....#....#.....",
                ".....#.##.#.....",
                ".....##..##.....",
                ".....#.##.#.....",
                ".....#....#...#.",
                ".....#....#.....",
                "....##....##....",
                "...#.#....#.#...",
                "..#..#....#..#..",
                "..####::::####..",
                ".....#.##.#.....",
                "......#..#......",
                ".......##.......",
            ),
        )),
        // Train: puffs smoke, wheels turn.
        Picture("train", "Train", listOf(
            listOf(
                "................",
                "..##............",
                ".#..#...........",
                "..##....#######.",
                "...##...#.....#.",
                "...##...#.##..#.",
                "...##...#.##..#.",
                ".########.....#.",
                "#:::::::#######.",
                "#:::::::#.....#.",
                "###############.",
                ".###..###..###..",
                ".#.#..#.#..#.#..",
                ".###..###..###..",
                "................",
                "................",
            ),
            listOf(
                ".##.............",
                "#..#............",
                ".##..#..........",
                "....#.#.#######.",
                "...##...#.....#.",
                "...##...#.##..#.",
                "...##...#.##..#.",
                ".########.....#.",
                "#:::::::#######.",
                "#:::::::#.....#.",
                "###############.",
                ".#.#..#.#..#.#..",
                "..#....#....#...",
                ".#.#..#.#..#.#..",
                "................",
                "................",
            ),
        )),
        // Race car: exhaust puffs, wheels turn.
        Picture("racecar", "Race car", listOf(
            listOf(
                "................",
                "................",
                "................",
                "##..............",
                "##......###.....",
                ".#.....#:::#....",
                ".##########.....",
                ".#.........####.",
                "#.::::::::::::.#",
                "#..####..####..#",
                "##.#::####::#.##",
                "...#::#..#::#...",
                "...####..####...",
                "................",
                "................",
                "................",
            ),
            listOf(
                "................",
                "................",
                "................",
                "##..............",
                "##......###.....",
                ".#.....#:::#....",
                ".##########.....",
                ".#.........####.",
                "#.::::::::::::.#",
                "#..####..####..#",
                "##.#:.####:.#.##",
                ".#.#.:#..#.:#...",
                "#..####..####...",
                ".#..............",
                "................",
                "................",
            ),
        )),
        // Princess: blinks, crown sparkles.
        Picture("princess", "Princess", listOf(
            listOf(
                "....#..##..#....",
                "....##.##.##....",
                "....########....",
                "...#::::::::#...",
                "..#::::::::::#..",
                ".#::#......#::#.",
                ".#:#........#:#.",
                ".#:#.##..##.#:#.",
                ".#:#.##..##.#:#.",
                ".#:#........#:#.",
                ".#:#.#....#.#:#.",
                ".#:#..####..#:#.",
                ".#::#......#::#.",
                "#::::######::::#",
                "#:::#......#:::#",
                ".###........###.",
            ),
            listOf(
                "#...#..##..#...#",
                "....##.##.##....",
                "....########....",
                "...#::::::::#...",
                "..#::::::::::#..",
                ".#::#......#::#.",
                ".#:#........#:#.",
                ".#:#........#:#.",
                ".#:#.##..##.#:#.",
                ".#:#........#:#.",
                ".#:#.#....#.#:#.",
                ".#:#..####..#:#.",
                ".#::#......#::#.",
                "#::::######::::#",
                "#:::#......#:::#",
                ".###........###.",
            ),
        )),
    )

    /** The picture called [id], or the smiley. */
    fun byId(id: String) = all.firstOrNull { it.id == id } ?: all.first()

    /** How each one moves: the blinkers blink now and then, the butterfly, rocket, train and car keep going. */
    val motions = mapOf(
        "smiley" to Motion(2600, 180, flips = 3), // a giggle
        "bear" to Motion(3200, 450),
        "dinosaur" to Motion(3000, 900),          // a long roar, jaw open
        "koala" to Motion(3400, 250),
        "cat" to Motion(3000, 500),
        "dog" to Motion(2400, 700),
        "butterfly" to Motion(520, 260),
        "shark" to Motion(2200, 600),
        "rocket" to Motion(400, 200),
        "train" to Motion(800, 400),
        "racecar" to Motion(440, 220),
        "princess" to Motion(3200, 300),
    )
}

/**
 * How a picture moves: every [cycle] ms it shows its second frame [flips] times, each for [step] ms with [step] ms of
 * the first between, and the first frame the rest of the time. A blink is one short flip in a long cycle; flapping wings
 * are one flip in a cycle of two steps, so they never stop.
 */
@Immutable
data class Motion(val cycle: Long, val step: Long, val flips: Int = 1)

/**
 * Which frame [this] shows [t] ms into moving (0 before that, or at a negative [t]). Each [seed] (a tile's place on the
 * screen) goes a little slower or faster and starts at its own point, spread by the golden ratio, so neighbours never
 * blink together and the whole set looks lively rather than in step.
 */
fun Picture.frameAt(t: Long, seed: Int = 0): Int {
    if (t < 0 || frames.size < 2) return 0
    val m = Pictures.motions[id] ?: return 0
    val pace = 1 + 0.25 * (((seed + 1) * 0.618034) % 1.0)
    val cycle = (m.cycle * pace).toLong()
    val step = (m.step * pace).toLong().coerceAtLeast(1)
    val u = Math.floorMod(t + ((((seed + 1) * 0.754878) % 1.0) * cycle).toLong(), cycle)
    return if (u < (2 * m.flips - 1) * step && (u / step) % 2 == 0L) 1 else 0
}

/** How often a moving picture's clock is read; a frame only redraws when it changes. */
private const val TICK_MS = 50L

/** Milliseconds since [active] last turned on, read every [TICK_MS] while it's on; −1 while it's off. */
@Composable
fun motionClock(active: Boolean): State<Long> {
    val t = remember { mutableLongStateOf(-1L) }
    LaunchedEffect(active) {
        if (!active) { t.longValue = -1; return@LaunchedEffect }
        val start = SystemClock.uptimeMillis()
        while (true) {
            t.longValue = SystemClock.uptimeMillis() - start
            delay(TICK_MS)
        }
    }
    return t
}

/** [picture] moving to [clock] at its own pace for [seed] (see [frameAt]); only a change of frame redraws it. */
@Composable
fun MovingPixelArt(picture: Picture, clock: State<Long>, seed: Int, modifier: Modifier = Modifier, inverted: Boolean = false) {
    val frame by remember(picture, seed) { derivedStateOf { picture.frameAt(clock.value, seed) } }
    PixelArt(picture, modifier, frame, inverted)
}

/**
 * [picture]'s [frame], as big as fits in whole screen pixels per block (so every block is crisp), with its drawn part
 * in the middle: a picture that doesn't fill its 16 × 16 (the shark, the car) still sits centred, and stays put as its
 * frames change. [inverted] swaps black and white, for a chosen tile.
 */
@Composable
fun PixelArt(picture: Picture, modifier: Modifier = Modifier, frame: Int = 0, inverted: Boolean = false) {
    val name = androidx.compose.ui.res.stringResource(picture.label)
    Canvas(modifier.semantics { contentDescription = name }) {
        drawPixelArt(picture, frame, if (inverted) Color.White else Color.Black, Offset.Zero, size)
    }
}

/** Draws [picture]'s [frame] in [ink], as big as fits in the [area] at [topLeft] (see [PixelArt]). */
fun DrawScope.drawPixelArt(picture: Picture, frame: Int, ink: Color, topLeft: Offset, area: Size) {
    val rows = picture.frames[frame % picture.frames.size]
    val cell = floor(area.minDimension / Picture.SIZE).coerceAtLeast(1f)
    val (l, t, r, b) = picture.bounds.toList()
    val left = floor(topLeft.x + (area.width - (r - l) * cell) / 2) - l * cell
    val top = floor(topLeft.y + (area.height - (b - t) * cell) / 2) - t * cell
    // The checker's squares, in whole pixels: a quarter of a block, so a big picture shows a blocky texture.
    val sub = floor(cell / 4).coerceAtLeast(1f)
    for (y in rows.indices) for (x in rows[y].indices) {
        val ox = left + x * cell
        val oy = top + y * cell
        when (rows[y][x]) {
            '#' -> drawRect(ink, Offset(ox, oy), Size(cell, cell))
            // The checker runs on one grid across the whole picture, so neighbouring blocks join without a seam.
            ':' -> {
                var gy = floor(oy / sub) * sub
                while (gy < oy + cell) {
                    var gx = floor(ox / sub) * sub
                    while (gx < ox + cell) {
                        if (Math.floorMod((gx / sub).toInt() + (gy / sub).toInt(), 2) == 0) {
                            val x0 = maxOf(gx, ox)
                            val y0 = maxOf(gy, oy)
                            drawRect(ink, Offset(x0, y0), Size(minOf(gx + sub, ox + cell) - x0, minOf(gy + sub, oy + cell) - y0))
                        }
                        gx += sub
                    }
                    gy += sub
                }
            }
        }
    }
}
