package com.example.blockpuzzle

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.min
import kotlin.math.roundToInt

class GameBoardView(context: Context) : View(context) {

    // ---------------- কনফিগ ----------------
    private val N = 15   // ← ১৫×১৫ গ্রিড

    private val palette = intArrayOf(
        0xFFE63946.toInt(), 0xFFF4A261.toInt(), 0xFF2A9D8F.toInt(),
        0xFF457B9D.toInt(), 0xFF9D4EDD.toInt(), 0xFFF72585.toInt(),
        0xFF06D6A0.toInt(), 0xFFFFD166.toInt()
    )

    private val shapeTemplates: List<Array<IntArray>> = listOf(
        arrayOf(intArrayOf(1)),
        arrayOf(intArrayOf(1, 1)),
        arrayOf(intArrayOf(1), intArrayOf(1)),
        arrayOf(intArrayOf(1, 1, 1)),
        arrayOf(intArrayOf(1), intArrayOf(1), intArrayOf(1)),
        arrayOf(intArrayOf(1, 1), intArrayOf(1, 1)),
        arrayOf(intArrayOf(1, 0), intArrayOf(1, 1)),
        arrayOf(intArrayOf(0, 1), intArrayOf(1, 1)),
        arrayOf(intArrayOf(1, 1), intArrayOf(1, 0)),
        arrayOf(intArrayOf(1, 1), intArrayOf(0, 1)),
        arrayOf(intArrayOf(1, 1, 1), intArrayOf(0, 1, 0)),
        arrayOf(intArrayOf(0, 1, 0), intArrayOf(1, 1, 1)),
        arrayOf(intArrayOf(1, 1, 1), intArrayOf(1, 0, 0)),
        arrayOf(intArrayOf(1, 1, 1), intArrayOf(0, 0, 1)),
        arrayOf(intArrayOf(1, 0, 0), intArrayOf(1, 1, 1)),
        arrayOf(intArrayOf(0, 0, 1), intArrayOf(1, 1, 1))
    )

    // ---------------- স্টেট ----------------
    private val filled = Array(N) { BooleanArray(N) }
    private val cellColor = Array(N) { IntArray(N) }

    private var score = 0
    private var gameOver = false

    private val prefs = context.getSharedPreferences("blockpuzzle", 0)
    private var best = prefs.getInt("best", 0)

    data class Block(val shape: Array<IntArray>, val color: Int)
    private val tray = arrayOfNulls<Block>(3)

    private var dragIdx = -1
    private var dragCenterX = 0f
    private var dragCenterY = 0f
    private var previewR = -1
    private var previewC = -1
    private var previewValid = false

    // লেআউট
    private var cell = 0f
    private var boardLeft = 0f
    private var boardTop = 0f
    private var trayY = 0f

    // পেইন্ট
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val rect = RectF()

    init {
        generateTray()
    }

    // ---------------- লেআউট ----------------
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val pad = 12f
        val scoreH = h * 0.10f
        val trayReserve = h * 0.22f

        val boardAvailH = h - scoreH - trayReserve - pad * 2
        val boardAvailW = w - pad * 2

        cell = min(boardAvailW / N, boardAvailH / N)
        val boardSize = cell * N

        boardLeft = (w - boardSize) / 2f
        boardTop = scoreH + pad

        val trayContentH = cell * 3f
        val remainingTop = boardTop + boardSize + pad
        val remainingH = h - remainingTop
        trayY = remainingTop + ((remainingH - trayContentH) / 2f).coerceAtLeast(0f)
    }

    // ---------------- হেল্পার ----------------
    private fun generateTray() {
        for (i in 0 until 3) {
            tray[i] = Block(shapeTemplates.random(), palette.random())
        }
    }

    private fun shapeH(s: Array<IntArray>) = s.size
    private fun shapeW(s: Array<IntArray>) = s[0].size

    private fun canPlace(shape: Array<IntArray>, r0: Int, c0: Int): Boolean {
        for (r in shape.indices) {
            for (c in shape[0].indices) {
                if (shape[r][c] == 1) {
                    val br = r0 + r
                    val bc = c0 + c
                    if (br < 0 || br >= N || bc < 0 || bc >= N) return false
                    if (filled[br][bc]) return false
                }
            }
        }
        return true
    }

    private fun place(shape: Array<IntArray>, color: Int, r0: Int, c0: Int) {
        for (r in shape.indices) {
            for (c in shape[0].indices) {
                if (shape[r][c] == 1) {
                    filled[r0 + r][c0 + c] = true
                    cellColor[r0 + r][c0 + c] = color
                }
            }
        }
        score += countCells(shape)
        val cleared = clearLines()
        if (cleared > 0) score += cleared * 50 + (cleared - 1) * 30
        if (score > best) {
            best = score
            prefs.edit().putInt("best", best).apply()
        }
    }

    private fun countCells(s: Array<IntArray>): Int {
        var n = 0
        for (row in s) for (v in row) if (v == 1) n++
        return n
    }

    private fun clearLines(): Int {
        var cleared = 0
        for (r in 0 until N) {
            var full = true
            for (c in 0 until N) if (!filled[r][c]) { full = false; break }
            if (full) {
                for (c in 0 until N) { filled[r][c] = false; cellColor[r][c] = 0 }
                cleared++
            }
        }
        for (c in 0 until N) {
            var full = true
            for (r in 0 until N) if (!filled[r][c]) { full = false; break }
            if (full) {
                for (r in 0 until N) { filled[r][c] = false; cellColor[r][c] = 0 }
                cleared++
            }
        }
        return cleared
    }

    private fun checkGameOver() {
        for (i in 0 until 3) {
            val b = tray[i] ?: continue
            for (r in 0..N - shapeH(b.shape)) {
                for (c in 0..N - shapeW(b.shape)) {
                    if (canPlace(b.shape, r, c)) return
                }
            }
        }
        gameOver = true
    }

    // ---------------- DRAW ----------------
    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(0xFF1A1A2E.toInt())

        // Score (বামে), Best (ডানে)
        val baseline = boardTop - cell * 0.35f
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.textSize = cell * 1.1f
        canvas.drawText("Score: $score", boardLeft, baseline, textPaint)

        textPaint.textAlign = Paint.Align.RIGHT
        textPaint.textSize = cell * 0.85f
        textPaint.color = 0xFFAAAAAA.toInt()
        canvas.drawText("Best: $best", boardLeft + cell * N, baseline, textPaint)

        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = Color.WHITE

        // বোর্ড ব্যাকগ্রাউন্ড
        paint.color = 0xFF16213E.toInt()
        rect.set(boardLeft - 4, boardTop - 4,
            boardLeft + cell * N + 4, boardTop + cell * N + 4)
        canvas.drawRoundRect(rect, 8f, 8f, paint)

        // গ্রিড
        for (r in 0 until N) {
            for (c in 0 until N) {
                val l = boardLeft + c * cell
                val t = boardTop + r * cell
                paint.color = if (filled[r][c]) cellColor[r][c] else 0xFF0F3460.toInt()
                rect.set(l + 1, t + 1, l + cell - 1, t + cell - 1)
                canvas.drawRoundRect(rect, cell * 0.15f, cell * 0.15f, paint)
            }
        }

        // প্রিভিউ (ghost)
        if (dragIdx >= 0 && previewValid && previewR >= 0) {
            tray[dragIdx]?.let { b ->
                paint.color = b.color
                paint.alpha = 140
                for (r in b.shape.indices) {
                    for (c in b.shape[0].indices) {
                        if (b.shape[r][c] == 1) {
                            val l = boardLeft + (previewC + c) * cell
                            val t = boardTop + (previewR + r) * cell
                            rect.set(l + 1, t + 1, l + cell - 1, t + cell - 1)
                            canvas.drawRoundRect(rect, cell * 0.15f, cell * 0.15f, paint)
                        }
                    }
                }
                paint.alpha = 255
            }
        }

        // ট্রে
        val slotW = width / 3f
        for (i in 0 until 3) {
            val b = tray[i] ?: continue
            if (i == dragIdx) continue
            drawTrayBlock(canvas, b, i, slotW)
        }

        // ড্র্যাগ করা ব্লক
        if (dragIdx >= 0) tray[dragIdx]?.let { drawDraggedBlock(canvas, it) }

        // গেম ওভার
        if (gameOver) {
            paint.color = 0xCC000000.toInt()
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            textPaint.textSize = cell * 2f
            canvas.drawText("Game Over", width / 2f, height / 2f - cell, textPaint)
            textPaint.textSize = cell
            canvas.drawText("Final Score: $score", width / 2f, height / 2f + cell * 0.5f, textPaint)
            textPaint.textSize = cell * 0.8f
            canvas.drawText("Tap to restart", width / 2f, height / 2f + cell * 1.5f, textPaint)
        }
    }

    private fun drawTrayBlock(canvas: Canvas, b: Block, slotIdx: Int, slotW: Float) {
        val w = shapeW(b.shape) * cell
        val h = shapeH(b.shape) * cell
        val left = slotW * slotIdx + (slotW - w) / 2f
        val top = trayY + (cell * 3 - h) / 2f
        paint.color = b.color
        for (r in b.shape.indices) {
            for (c in b.shape[0].indices) {
                if (b.shape[r][c] == 1) {
                    rect.set(left + c * cell + 1, top + r * cell + 1,
                        left + (c + 1) * cell - 1, top + (r + 1) * cell - 1)
                    canvas.drawRoundRect(rect, cell * 0.15f, cell * 0.15f, paint)
                }
            }
        }
    }

    private fun drawDraggedBlock(canvas: Canvas, b: Block) {
        val w = shapeW(b.shape) * cell
        val h = shapeH(b.shape) * cell
        val left = dragCenterX - w / 2f
        val top = dragCenterY - h / 2f
        paint.color = b.color
        paint.alpha = 220
        for (r in b.shape.indices) {
            for (c in b.shape[0].indices) {
                if (b.shape[r][c] == 1) {
                    rect.set(left + c * cell + 1, top + r * cell + 1,
                        left + (c + 1) * cell - 1, top + (r + 1) * cell - 1)
                    canvas.drawRoundRect(rect, cell * 0.15f, cell * 0.15f, paint)
                }
            }
        }
        paint.alpha = 255
    }

    // ---------------- TOUCH ----------------
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (gameOver) {
            if (event.action == MotionEvent.ACTION_DOWN) {
                score = 0
                gameOver = false
                for (r in 0 until N) for (c in 0 until N) {
                    filled[r][c] = false
                    cellColor[r][c] = 0
                }
                generateTray()
                invalidate()
            }
            return true
        }

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                val slotW = width / 3f
                for (i in 0 until 3) {
                    val b = tray[i] ?: continue
                    val w = shapeW(b.shape) * cell
                    val h = shapeH(b.shape) * cell
                    val left = slotW * i + (slotW - w) / 2f
                    val top = trayY + (cell * 3 - h) / 2f
                    if (event.x in (left - 30f)..(left + w + 30f) &&
                        event.y in (top - 30f)..(top + h + 30f)) {
                        dragIdx = i
                        dragCenterX = event.x
                        dragCenterY = event.y
                        updatePreview()
                        invalidate()
                        return true
                    }
                }
            }

            MotionEvent.ACTION_MOVE -> {
                if (dragIdx >= 0) {
                    dragCenterX = event.x
                    dragCenterY = event.y
                    updatePreview()
                    invalidate()
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragIdx >= 0 && previewValid) {
                    val b = tray[dragIdx]!!
                    place(b.shape, b.color, previewR, previewC)
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    tray[dragIdx] = null
                    if (tray.all { it == null }) generateTray()
                    checkGameOver()
                }
                dragIdx = -1
                previewR = -1
                previewC = -1
                previewValid = false
                invalidate()
                return true
            }
        }
        return true
    }

    private fun updatePreview() {
        if (dragIdx < 0) return
        val b = tray[dragIdx] ?: return
        val w = shapeW(b.shape)
        val h = shapeH(b.shape)
        val shapeLeft = dragCenterX - w * cell / 2f
        val shapeTop = dragCenterY - h * cell / 2f
        previewC = ((shapeLeft - boardLeft) / cell).roundToInt()
        previewR = ((shapeTop - boardTop) / cell).roundToInt()
        previewValid = canPlace(b.shape, previewR, previewC)
    }
}
