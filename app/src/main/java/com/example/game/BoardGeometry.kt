package com.example.game

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.BlueDark
import com.example.ui.theme.BlueLight
import com.example.ui.theme.BluePrimary
import com.example.ui.theme.BlueYardBg
import com.example.ui.theme.GreenDark
import com.example.ui.theme.GreenLight
import com.example.ui.theme.GreenPrimary
import com.example.ui.theme.GreenYardBg
import com.example.ui.theme.PurpleDark
import com.example.ui.theme.PurpleLight
import com.example.ui.theme.PurplePrimary
import com.example.ui.theme.PurpleYardBg
import com.example.ui.theme.RedDark
import com.example.ui.theme.RedLight
import com.example.ui.theme.RedPrimary
import com.example.ui.theme.RedYardBg

enum class PlayerColor(
    val defaultName: String,
    val startIndex: Int,
    val primaryColor: Color,
    val lightColor: Color,
    val darkColor: Color,
    val yardColor: Color
) {
    // Counter-clockwise starting at each yard's entry 'F' cell:
    // Top-Left (RED) -> Bottom-Left (PURPLE) -> Bottom-Right (GREEN) -> Top-Right (BLUE)
    RED("Vermelho", 0, RedPrimary, RedLight, RedDark, RedYardBg),
    PURPLE("Roxo", 20, PurplePrimary, PurpleLight, PurpleDark, PurpleYardBg),
    GREEN("Verde", 40, GreenPrimary, GreenLight, GreenDark, GreenYardBg),
    BLUE("Azul", 60, BluePrimary, BlueLight, BlueDark, BlueYardBg)
}

data class NormalizedCell(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val label: String,
    val fillColor: Color? = null,
    val textColor: Color = Color(0xFF111111),
    val rotationDeg: Float = 0f
) {
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

data class BoardPoint(val xF: Float, val yF: Float)

object BoardGeometry {

    const val ARM_END = 0.415f
    const val ARM_FAR = 0.585f
    const val OUTER_THICK = 0.042f
    const val MID_THICK = 0.086f
    const val YARD_SIZE = 0.407f

    private const val V_STEP = ARM_END / 9f
    private const val H_STEP = ARM_END / 10f

    // Exact 80-cell counter-clockwise outer track matching the attached board image
    val OUTER_TRACK: List<NormalizedCell> = buildOuterTrack()

    // 4x9 Roman numeral home corridors (I..IX) leading from each arm's FICHA cell to center
    val HOME_CORRIDORS: Map<PlayerColor, List<NormalizedCell>> = buildHomeCorridors()

    // FICHA tip squares (15, 35, 55, 75): always protected from captures; 2+ opponent pawns here block passage
    val FICHA_TRACK_INDICES: Set<Int> = setOf(15, 35, 55, 75)

    // Safe houses: all 8 'F' cells + all 4 'FICHA' cells
    val SAFE_TRACK_INDICES: Set<Int> = setOf(
        0, 10, 15,
        20, 30, 35,
        40, 50, 55,
        60, 70, 75
    )

    // 4 white pawn circles inside each corner yard matching the attachment positions
    val BASE_SLOTS: Map<PlayerColor, List<BoardPoint>> = mapOf(
        // Top-Left yard: 4 circles horizontal near top-right
        PlayerColor.RED to listOf(
            BoardPoint(0.245f, 0.068f), BoardPoint(0.292f, 0.068f),
            BoardPoint(0.339f, 0.068f), BoardPoint(0.386f, 0.068f)
        ),
        // Bottom-Left yard: 4 circles vertical near top-left
        PlayerColor.PURPLE to listOf(
            BoardPoint(0.068f, 0.620f), BoardPoint(0.068f, 0.667f),
            BoardPoint(0.068f, 0.714f), BoardPoint(0.068f, 0.761f)
        ),
        // Bottom-Right yard: 4 circles horizontal near bottom-left
        PlayerColor.GREEN to listOf(
            BoardPoint(0.620f, 0.932f), BoardPoint(0.667f, 0.932f),
            BoardPoint(0.714f, 0.932f), BoardPoint(0.761f, 0.932f)
        ),
        // Top-Right yard: 4 circles vertical near bottom-right
        PlayerColor.BLUE to listOf(
            BoardPoint(0.932f, 0.245f), BoardPoint(0.932f, 0.292f),
            BoardPoint(0.932f, 0.339f), BoardPoint(0.932f, 0.386f)
        )
    )

    // Center white goal box (0.415..0.585, 0.457..0.543)
    val GOAL_SLOTS: Map<PlayerColor, List<BoardPoint>> = mapOf(
        PlayerColor.RED to listOf(
            BoardPoint(0.450f, 0.476f), BoardPoint(0.482f, 0.476f),
            BoardPoint(0.450f, 0.502f), BoardPoint(0.482f, 0.502f)
        ),
        PlayerColor.PURPLE to listOf(
            BoardPoint(0.435f, 0.522f), BoardPoint(0.466f, 0.522f),
            BoardPoint(0.435f, 0.494f), BoardPoint(0.466f, 0.494f)
        ),
        PlayerColor.GREEN to listOf(
            BoardPoint(0.518f, 0.522f), BoardPoint(0.550f, 0.522f),
            BoardPoint(0.518f, 0.494f), BoardPoint(0.550f, 0.494f)
        ),
        PlayerColor.BLUE to listOf(
            BoardPoint(0.518f, 0.476f), BoardPoint(0.550f, 0.476f),
            BoardPoint(0.518f, 0.502f), BoardPoint(0.550f, 0.502f)
        )
    )

    fun toGlobalTrackIndex(color: PlayerColor, progress: Int): Int? {
        if (progress !in 0..75) return null
        return (color.startIndex + progress) % OUTER_TRACK.size
    }

    fun getPawnBoardPoint(pawn: Pawn): BoardPoint {
        return when {
            pawn.progress < 0 -> BASE_SLOTS[pawn.color]!![pawn.id]
            pawn.progress in 0..75 -> {
                val idx = (pawn.color.startIndex + pawn.progress) % OUTER_TRACK.size
                val cell = OUTER_TRACK[idx]
                BoardPoint(cell.centerX, cell.centerY)
            }
            pawn.progress in 76..84 -> {
                val cell = HOME_CORRIDORS[pawn.color]!![pawn.progress - 76]
                BoardPoint(cell.centerX, cell.centerY)
            }
            else -> GOAL_SLOTS[pawn.color]!![pawn.id]
        }
    }

    fun isSafeGlobalTrackIndex(index: Int, safeStarsEnabled: Boolean): Boolean {
        if (index in FICHA_TRACK_INDICES) return true
        if (!safeStarsEnabled) return false
        return index in SAFE_TRACK_INDICES
    }

    fun isTrackSquareBlockedForMover(
        globalIndex: Int,
        moverColor: PlayerColor,
        allPawns: List<Pawn>
    ): Boolean {
        if (globalIndex !in OUTER_TRACK.indices) return false
        val countsByOpponent = mutableMapOf<PlayerColor, Int>()
        for (other in allPawns) {
            if (other.color != moverColor && other.progress in 0..75) {
                if (toGlobalTrackIndex(other.color, other.progress) == globalIndex) {
                    val nextCount = (countsByOpponent[other.color] ?: 0) + 1
                    if (nextCount >= 2) return true
                    countsByOpponent[other.color] = nextCount
                }
            }
        }
        return false
    }

    fun isFichaBlockedForMover(
        globalIndex: Int,
        moverColor: PlayerColor,
        allPawns: List<Pawn>
    ): Boolean = isTrackSquareBlockedForMover(globalIndex, moverColor, allPawns)

    fun getBlockedTrackIndices(allPawns: List<Pawn>): Set<Int> {
        val counts = mutableMapOf<Pair<Int, PlayerColor>, Int>()
        val blocked = mutableSetOf<Int>()
        for (pawn in allPawns) {
            if (pawn.progress in 0..75) {
                val idx = toGlobalTrackIndex(pawn.color, pawn.progress) ?: continue
                val key = idx to pawn.color
                val next = (counts[key] ?: 0) + 1
                counts[key] = next
                if (next >= 2) blocked.add(idx)
            }
        }
        return blocked
    }

    fun getBlockedFichaIndices(allPawns: List<Pawn>): Set<Int> =
        getBlockedTrackIndices(allPawns).filterTo(mutableSetOf()) { it in FICHA_TRACK_INDICES }

    private fun buildOuterTrack(): List<NormalizedCell> {
        val list = ArrayList<NormalizedCell>(80)

        // 0..4: Top Arm left col going DOWN (F Blue, 1, 2, 3, 4)
        val topLeftColX = ARM_END
        val topLeftColR = ARM_END + OUTER_THICK
        val topLeftLabels = listOf("F", "1", "2", "3", "4")
        topLeftLabels.forEachIndexed { i, lbl ->
            val row = i + 4
            list.add(
                NormalizedCell(
                    left = topLeftColX,
                    top = row * V_STEP,
                    right = topLeftColR,
                    bottom = (row + 1) * V_STEP,
                    label = lbl,
                    fillColor = if (lbl == "F") BluePrimary else null,
                    textColor = if (lbl == "F") Color.White else Color(0xFF111111),
                    rotationDeg = -90f
                )
            )
        }

        // 5..14: Left Arm top row going LEFT (5, 6, 7, 8, 9, F Blue, 11, 12, 13, 14)
        val leftTopY = ARM_END
        val leftTopB = ARM_END + OUTER_THICK
        val leftTopLabels = listOf("5", "6", "7", "8", "9", "F", "11", "12", "13", "14")
        leftTopLabels.forEachIndexed { i, lbl ->
            val col = 9 - i
            list.add(
                NormalizedCell(
                    left = col * H_STEP,
                    top = leftTopY,
                    right = (col + 1) * H_STEP,
                    bottom = leftTopB,
                    label = lbl,
                    fillColor = if (lbl == "F") BluePrimary else null,
                    textColor = if (lbl == "F") Color.White else Color(0xFF111111),
                    rotationDeg = 180f
                )
            )
        }

        // 15: Left Arm tip FICHA (Purple)
        list.add(
            NormalizedCell(
                left = 0f,
                top = ARM_END + OUTER_THICK,
                right = H_STEP,
                bottom = ARM_FAR - OUTER_THICK,
                label = "FICHA",
                fillColor = PurplePrimary,
                textColor = Color.White,
                rotationDeg = 90f
            )
        )

        // 16..24: Left Arm bottom row going RIGHT (16, 17, 18, 19, F Purple, 1, 2, 3, 4) -> wait 16..25 includes 5!
        val leftBotY = ARM_FAR - OUTER_THICK
        val leftBotB = ARM_FAR
        val leftBotLabels = listOf("16", "17", "18", "19", "F", "1", "2", "3", "4", "5")
        leftBotLabels.forEachIndexed { col, lbl ->
            list.add(
                NormalizedCell(
                    left = col * H_STEP,
                    top = leftBotY,
                    right = (col + 1) * H_STEP,
                    bottom = leftBotB,
                    label = lbl,
                    fillColor = if (lbl == "F") PurplePrimary else null,
                    textColor = if (lbl == "F") Color.White else Color(0xFF111111),
                    rotationDeg = 0f
                )
            )
        }

        // 26..34: Bottom Arm left col going DOWN (6, 7, 8, 9, F Purple, 11, 12, 13, 14)
        val botLeftX = ARM_END
        val botLeftR = ARM_END + OUTER_THICK
        val botLeftLabels = listOf("6", "7", "8", "9", "F", "11", "12", "13", "14")
        botLeftLabels.forEachIndexed { i, lbl ->
            val top = ARM_FAR + i * V_STEP
            list.add(
                NormalizedCell(
                    left = botLeftX,
                    top = top,
                    right = botLeftR,
                    bottom = top + V_STEP,
                    label = lbl,
                    fillColor = if (lbl == "F") PurplePrimary else null,
                    textColor = if (lbl == "F") Color.White else Color(0xFF111111),
                    rotationDeg = -90f
                )
            )
        }

        // 35: Bottom Arm tip FICHA (Green)
        list.add(
            NormalizedCell(
                left = ARM_END + OUTER_THICK,
                top = 1f - V_STEP,
                right = ARM_FAR - OUTER_THICK,
                bottom = 1f,
                label = "FICHA",
                fillColor = GreenPrimary,
                textColor = Color.White,
                rotationDeg = 0f
            )
        )

        // 36..44: Bottom Arm right col going UP (16, 17, 18, 19, F Green, 1, 2, 3, 4)
        val botRightX = ARM_FAR - OUTER_THICK
        val botRightR = ARM_FAR
        val botRightLabels = listOf("16", "17", "18", "19", "F", "1", "2", "3", "4")
        botRightLabels.forEachIndexed { i, lbl ->
            val row = 8 - i
            val top = ARM_FAR + row * V_STEP
            list.add(
                NormalizedCell(
                    left = botRightX,
                    top = top,
                    right = botRightR,
                    bottom = top + V_STEP,
                    label = lbl,
                    fillColor = if (lbl == "F") GreenPrimary else null,
                    textColor = if (lbl == "F") Color.White else Color(0xFF111111),
                    rotationDeg = 90f
                )
            )
        }

        // 45..54: Right Arm bottom row going RIGHT (5, 6, 7, 8, 9, F Green, 11, 12, 13, 14)
        val rightBotY = ARM_FAR - OUTER_THICK
        val rightBotB = ARM_FAR
        val rightBotLabels = listOf("5", "6", "7", "8", "9", "F", "11", "12", "13", "14")
        rightBotLabels.forEachIndexed { i, lbl ->
            val left = ARM_FAR + i * H_STEP
            list.add(
                NormalizedCell(
                    left = left,
                    top = rightBotY,
                    right = left + H_STEP,
                    bottom = rightBotB,
                    label = lbl,
                    fillColor = if (lbl == "F") GreenPrimary else null,
                    textColor = if (lbl == "F") Color.White else Color(0xFF111111),
                    rotationDeg = 0f
                )
            )
        }

        // 55: Right Arm tip FICHA (Red)
        list.add(
            NormalizedCell(
                left = 1f - H_STEP,
                top = ARM_END + OUTER_THICK,
                right = 1f,
                bottom = ARM_FAR - OUTER_THICK,
                label = "FICHA",
                fillColor = RedPrimary,
                textColor = Color.White,
                rotationDeg = -90f
            )
        )

        // 56..65: Right Arm top row going LEFT (16, 17, 18, 19, F Red, 1, 2, 3, 4, 5)
        val rightTopY = ARM_END
        val rightTopB = ARM_END + OUTER_THICK
        val rightTopLabels = listOf("16", "17", "18", "19", "F", "1", "2", "3", "4", "5")
        rightTopLabels.forEachIndexed { i, lbl ->
            val col = 9 - i
            val left = ARM_FAR + col * H_STEP
            list.add(
                NormalizedCell(
                    left = left,
                    top = rightTopY,
                    right = left + H_STEP,
                    bottom = rightTopB,
                    label = lbl,
                    fillColor = if (lbl == "F") RedPrimary else null,
                    textColor = if (lbl == "F") Color.White else Color(0xFF111111),
                    rotationDeg = 180f
                )
            )
        }

        // 66..74: Top Arm right col going UP (6, 7, 8, 9, F Red, 11, 12, 13, 14)
        val topRightX = ARM_FAR - OUTER_THICK
        val topRightR = ARM_FAR
        val topRightLabels = listOf("6", "7", "8", "9", "F", "11", "12", "13", "14")
        topRightLabels.forEachIndexed { i, lbl ->
            val row = 8 - i
            list.add(
                NormalizedCell(
                    left = topRightX,
                    top = row * V_STEP,
                    right = topRightR,
                    bottom = (row + 1) * V_STEP,
                    label = lbl,
                    fillColor = if (lbl == "F") RedPrimary else null,
                    textColor = if (lbl == "F") Color.White else Color(0xFF111111),
                    rotationDeg = 90f
                )
            )
        }

        // 75: Top Arm tip FICHA (Blue)
        list.add(
            NormalizedCell(
                left = ARM_END + OUTER_THICK,
                top = 0f,
                right = ARM_FAR - OUTER_THICK,
                bottom = V_STEP,
                label = "FICHA",
                fillColor = BluePrimary,
                textColor = Color.White,
                rotationDeg = 180f
            )
        )

        // 76..79: Top Arm left col going DOWN (16, 17, 18, 19)
        val topFinishTail = listOf("16", "17", "18", "19")
        topFinishTail.forEachIndexed { row, lbl ->
            list.add(
                NormalizedCell(
                    left = topLeftColX,
                    top = row * V_STEP,
                    right = topLeftColR,
                    bottom = (row + 1) * V_STEP,
                    label = lbl,
                    rotationDeg = -90f
                )
            )
        }

        return list
    }

    private fun buildHomeCorridors(): Map<PlayerColor, List<NormalizedCell>> {
        val romans = listOf("I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX")
        val midLeft = ARM_END + OUTER_THICK
        val midRight = ARM_FAR - OUTER_THICK
        val midTop = ARM_END + OUTER_THICK
        val midBot = ARM_FAR - OUTER_THICK

        // Top corridor (RED player finishes here, I..VIII downward, IX spans center top)
        val redCorridor = romans.mapIndexed { idx, label ->
            if (idx < 8) {
                val row = idx + 1
                NormalizedCell(midLeft, row * V_STEP, midRight, (row + 1) * V_STEP, label)
            } else {
                NormalizedCell(ARM_END, ARM_END, ARM_FAR, midTop, label)
            }
        }

        // Left corridor (PURPLE player finishes here, I..IX rightward)
        val purpleCorridor = romans.mapIndexed { idx, label ->
            val col = idx + 1
            NormalizedCell(col * H_STEP, midTop, (col + 1) * H_STEP, midBot, label, rotationDeg = 90f)
        }

        // Bottom corridor (GREEN player finishes here, I..VIII upward, IX spans center bottom)
        val greenCorridor = romans.mapIndexed { idx, label ->
            if (idx < 8) {
                val row = 7 - idx
                val top = ARM_FAR + row * V_STEP
                NormalizedCell(midLeft, top, midRight, top + V_STEP, label)
            } else {
                NormalizedCell(ARM_END, midBot, ARM_FAR, ARM_FAR, label)
            }
        }

        // Right corridor (BLUE player finishes here, I..IX leftward)
        val blueCorridor = romans.mapIndexed { idx, label ->
            val col = 8 - idx
            val left = ARM_FAR + col * H_STEP
            NormalizedCell(left, midTop, left + H_STEP, midBot, label, rotationDeg = -90f)
        }

        return mapOf(
            PlayerColor.RED to redCorridor,
            PlayerColor.PURPLE to purpleCorridor,
            PlayerColor.GREEN to greenCorridor,
            PlayerColor.BLUE to blueCorridor
        )
    }
}
