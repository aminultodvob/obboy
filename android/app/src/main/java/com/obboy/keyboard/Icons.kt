package com.obboy.keyboard

import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path

/** Our own line icons, on a 24 by 24 grid. */
class Icons(private val density: Float) {
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val place = Matrix()

    fun draw(c: Canvas, x: Float, y: Float, color: Int, filled: Boolean = false, scale: Float = 1f, build: Path.() -> Unit) {
        line.color = color
        line.style = if (filled) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
        path.rewind()
        path.build()
        // The path itself grows, not the canvas: before Android 9 it was painted small and then stretched, and came out blurred.
        val s = density * scale
        place.setScale(s, s)
        place.postTranslate(x - 12 * s, y - 12 * s)
        path.transform(place)
        line.strokeWidth = 1.8f * s
        c.drawPath(path, line)
    }

    companion object {
        private val CW = Path.Direction.CW

        fun Path.lines(vararg v: Float) {
            moveTo(v[0], v[1])
            for (i in 2 until v.size step 2) lineTo(v[i], v[i + 1])
        }

        fun Path.poly(vararg v: Float) {
            lines(*v)
            close()
        }

        val shift: Path.() -> Unit = {
            poly(12f, 4f, 4f, 12.5f, 8.2f, 12.5f, 8.2f, 18.5f, 15.8f, 18.5f, 15.8f, 12.5f, 20f, 12.5f)
        }
        val shiftLock: Path.() -> Unit = {
            shift()
            lines(8.2f, 22f, 15.8f, 22f)
        }
        val backspace: Path.() -> Unit = {
            poly(9f, 5.5f, 20.5f, 5.5f, 20.5f, 18.5f, 9f, 18.5f, 3f, 12f)
            lines(12f, 9.7f, 16.6f, 14.3f)
            lines(16.6f, 9.7f, 12f, 14.3f)
        }
        val space: Path.() -> Unit = { lines(4f, 11f, 4f, 15.5f, 20f, 15.5f, 20f, 11f) }
        val tab: Path.() -> Unit = {
            lines(3.5f, 12f, 16f, 12f)
            lines(11.5f, 7f, 16.5f, 12f, 11.5f, 17f)
            lines(20.5f, 6f, 20.5f, 18f)
        }
        /** Two halves of a conjunct moving apart. */
        val split: Path.() -> Unit = {
            for (y in listOf(4f, 10.3f, 16.6f)) lines(12f, y, 12f, y + 3.4f)
            poly(7.5f, 8.8f, 7.5f, 15.2f, 3f, 12f)
            poly(16.5f, 8.8f, 16.5f, 15.2f, 21f, 12f)
        }
        val globe: Path.() -> Unit = {
            addCircle(12f, 12f, 9f, CW)
            addOval(8f, 3f, 16f, 21f, CW)
            lines(3f, 12f, 21f, 12f)
        }
        val sliders: Path.() -> Unit = {
            lines(4f, 8f, 13f, 8f)
            addCircle(16f, 8f, 2.6f, CW)
            lines(20f, 16f, 11f, 16f)
            addCircle(8f, 16f, 2.6f, CW)
        }
        val search: Path.() -> Unit = {
            addCircle(10.5f, 10.5f, 5.8f, CW)
            lines(15f, 15f, 20f, 20f)
        }
        val forward: Path.() -> Unit = { lines(9.5f, 5.5f, 16f, 12f, 9.5f, 18.5f) }
        val clipboard: Path.() -> Unit = {
            addRoundRect(5f, 5f, 19f, 21f, 3f, 3f, CW)
            addRoundRect(8.8f, 2.8f, 15.2f, 7f, 1.6f, 1.6f, CW)
            lines(8.8f, 12f, 15.2f, 12f)
            lines(8.8f, 16f, 13f, 16f)
        }
        val palette: Path.() -> Unit = {
            moveTo(12f, 3.4f)
            cubicTo(7.2f, 3.4f, 3.4f, 7.2f, 3.4f, 12f)
            cubicTo(3.4f, 16.8f, 7.2f, 20.6f, 12f, 20.6f)
            cubicTo(13.6f, 20.6f, 14.4f, 19.6f, 14.4f, 18.4f)
            cubicTo(14.4f, 17.2f, 13.6f, 16.8f, 13.6f, 15.8f)
            cubicTo(13.6f, 14.7f, 14.4f, 14f, 15.5f, 14f)
            lineTo(17.4f, 14f)
            cubicTo(19.3f, 14f, 20.6f, 12.7f, 20.6f, 10.9f)
            cubicTo(20.6f, 6.6f, 16.7f, 3.4f, 12f, 3.4f)
            close()
            for ((x, y) in listOf(7.6f to 12.2f, 9.6f to 8.3f, 14f to 7.6f)) addCircle(x, y, .35f, CW)
        }
        val pin: Path.() -> Unit = {
            poly(8.5f, 3.5f, 15.5f, 3.5f, 14.5f, 10f, 17.5f, 13.8f, 6.5f, 13.8f, 9.5f, 10f)
            lines(12f, 14f, 12f, 20.5f)
        }
        val cross: Path.() -> Unit = {
            lines(6.5f, 6.5f, 17.5f, 17.5f)
            lines(17.5f, 6.5f, 6.5f, 17.5f)
        }
        val plus: Path.() -> Unit = {
            lines(12f, 5f, 12f, 19f)
            lines(5f, 12f, 19f, 12f)
        }
        val pen: Path.() -> Unit = {
            poly(4.5f, 19.5f, 5.5f, 15f, 16f, 4.5f, 19.5f, 8f, 9f, 18.5f)
            lines(13.5f, 7f, 17f, 10.5f)
        }
        val bin: Path.() -> Unit = {
            lines(4.5f, 7f, 19.5f, 7f)
            lines(9f, 7f, 9.6f, 4.2f, 14.4f, 4.2f, 15f, 7f)
            lines(6.5f, 7f, 7.4f, 19.8f, 16.6f, 19.8f, 17.5f, 7f)
            lines(10.3f, 11f, 10.5f, 16f)
            lines(13.7f, 11f, 13.5f, 16f)
        }
        val more: Path.() -> Unit = {
            for (x in listOf(5.5f, 14f)) for (y in listOf(5.5f, 14f)) addRoundRect(x, y, x + 5f, y + 5f, 1.4f, 1.4f, CW)
        }
        val microphone: Path.() -> Unit = {
            addRoundRect(9f, 3f, 15f, 13.6f, 3f, 3f, CW)
            moveTo(5.8f, 10.8f)
            cubicTo(5.8f, 19f, 18.2f, 19f, 18.2f, 10.8f)
            lines(12f, 17f, 12f, 20.8f)
        }
        /** A keyboard moved to one side. */
        val keyboard: Path.() -> Unit = {
            addRoundRect(2.5f, 5.5f, 21.5f, 18.5f, 3f, 3f, CW)
            for (x in listOf(6.5f, 10.2f, 13.9f, 17.6f)) lines(x, 9.6f, x + .01f, 9.6f)
            lines(8.5f, 14.4f, 15.5f, 14.4f)
        }
        /** Lines of writing, and the cursor. */
        val words: Path.() -> Unit = {
            lines(3.5f, 7f, 13f, 7f)
            lines(3.5f, 12f, 10f, 12f)
            lines(3.5f, 17f, 12f, 17f)
            lines(18f, 5.5f, 18f, 18.5f)
            lines(16f, 4f, 18f, 5.5f, 20f, 4f)
            lines(16f, 20f, 18f, 18.5f, 20f, 20f)
        }
        /** A phone that shakes. */
        val buzz: Path.() -> Unit = {
            addRoundRect(8f, 4f, 16f, 20f, 2.2f, 2.2f, CW)
            lines(4.8f, 8.5f, 4.8f, 15.5f)
            lines(19.2f, 8.5f, 19.2f, 15.5f)
            lines(1.8f, 10.5f, 1.8f, 13.5f)
            lines(22.2f, 10.5f, 22.2f, 13.5f)
        }
        val hand: Path.() -> Unit = {
            addRoundRect(3f, 6f, 21f, 18f, 2.5f, 2.5f, CW)
            lines(9f, 6f, 9f, 18f)
            lines(12.2f, 10.4f, 12.3f, 10.4f)
            lines(15f, 10.4f, 15.1f, 10.4f)
            lines(17.8f, 10.4f, 17.9f, 10.4f)
            lines(12.8f, 14.2f, 17.2f, 14.2f)
        }
        val height: Path.() -> Unit = {
            lines(12f, 4f, 12f, 20f)
            lines(8f, 8f, 12f, 4f, 16f, 8f)
            lines(8f, 16f, 12f, 20f, 16f, 16f)
        }
        /** A letter and a tick: words are put right. */
        val corrects: Path.() -> Unit = {
            lines(3.5f, 16f, 8.5f, 4f, 13.5f, 16f)
            lines(5.4f, 11.8f, 11.6f, 11.8f)
            lines(12.5f, 17.8f, 15.5f, 20.6f, 21f, 14f)
        }
        /** The same letter with a line below: words stay as typed. */
        val exact: Path.() -> Unit = {
            lines(7f, 16f, 12f, 4f, 17f, 16f)
            lines(8.9f, 11.8f, 15.1f, 11.8f)
            lines(5f, 20.4f, 19f, 20.4f)
        }
        val expand: Path.() -> Unit = {
            lines(14f, 5f, 19f, 5f, 19f, 10f)
            lines(10f, 19f, 5f, 19f, 5f, 14f)
            lines(19f, 5f, 13.5f, 10.5f)
            lines(5f, 19f, 10.5f, 13.5f)
        }
        val back: Path.() -> Unit = { lines(14.5f, 5.5f, 8f, 12f, 14.5f, 18.5f) }
        val up: Path.() -> Unit = { lines(5.5f, 15f, 12f, 8.5f, 18.5f, 15f) }
        val down: Path.() -> Unit = { lines(5.5f, 9f, 12f, 15.5f, 18.5f, 9f) }

        // ---- Working on what is written ----

        /** The cursor, and the ways it can go. */
        val edit: Path.() -> Unit = {
            lines(12f, 5.4f, 12f, 18.6f)
            lines(10f, 4.4f, 12f, 5.4f, 14f, 4.4f)
            lines(10f, 19.6f, 12f, 18.6f, 14f, 19.6f)
            lines(6.4f, 8.6f, 3f, 12f, 6.4f, 15.4f)
            lines(17.6f, 8.6f, 21f, 12f, 17.6f, 15.4f)
        }
        val start: Path.() -> Unit = {
            lines(4.5f, 6f, 4.5f, 18f)
            lines(20f, 12f, 8.5f, 12f)
            lines(13f, 7.5f, 8.5f, 12f, 13f, 16.5f)
        }
        val end: Path.() -> Unit = {
            lines(19.5f, 6f, 19.5f, 18f)
            lines(4f, 12f, 15.5f, 12f)
            lines(11f, 7.5f, 15.5f, 12f, 11f, 16.5f)
        }
        /** Two lines of writing with a dashed frame around them. */
        val all: Path.() -> Unit = {
            corners(3.5f, 2.6f)
            for (at in listOf(3.5f, 20.5f)) {
                lines(10.6f, at, 13.4f, at)
                lines(at, 10.6f, at, 13.4f)
            }
            lines(8f, 10f, 16f, 10f)
            lines(8f, 14f, 13f, 14f)
        }
        val copy: Path.() -> Unit = {
            addRoundRect(8.5f, 8.5f, 20.5f, 20.5f, 2.8f, 2.8f, CW)
            moveTo(5.4f, 15.5f)
            quadTo(3.5f, 15.2f, 3.5f, 12.8f)
            lineTo(3.5f, 6.4f)
            quadTo(3.5f, 3.5f, 6.4f, 3.5f)
            lineTo(12.8f, 3.5f)
            quadTo(15.2f, 3.5f, 15.5f, 5.4f)
        }
        val cut: Path.() -> Unit = {
            addCircle(6.2f, 7f, 2.6f, CW)
            addCircle(6.2f, 17f, 2.6f, CW)
            lines(8.4f, 8.5f, 20.5f, 16.8f)
            lines(8.4f, 15.5f, 20.5f, 7.2f)
        }
        val numbers: Path.() -> Unit = {
            lines(2.8f, 9.2f, 5f, 7.4f, 5f, 16.6f)
            moveTo(8.8f, 9.8f)
            cubicTo(8.8f, 6.6f, 13.6f, 6.6f, 13.6f, 9.7f)
            cubicTo(13.6f, 11.8f, 9.6f, 13.8f, 8.7f, 16.6f)
            lineTo(13.9f, 16.6f)
            lines(17f, 7.4f, 21.2f, 7.4f, 18.7f, 10.9f)
            cubicTo(22.4f, 10.7f, 22.2f, 16.6f, 18.8f, 16.6f)
            cubicTo(17.7f, 16.6f, 17f, 16.1f, 16.6f, 15.2f)
        }
        val picture: Path.() -> Unit = {
            addRoundRect(3.5f, 4.5f, 20.5f, 19.5f, 3f, 3f, CW)
            addCircle(8.6f, 9.4f, 1.5f, CW)
            lines(4.2f, 17.2f, 9.4f, 13f, 12.4f, 15.4f, 16.2f, 11f, 20f, 14.8f)
        }
        /** What a camera sees, with the picture in it. */
        val shot: Path.() -> Unit = {
            corners(3.5f, 4.6f)
            addCircle(12f, 12f, 3.4f, CW)
        }

        /** Four round corners, [edge] from the outside and [long] on each arm. */
        private fun Path.corners(edge: Float, long: Float) {
            for (x in listOf(edge, 24f - edge)) for (y in listOf(edge, 24f - edge)) {
                val h = if (x < 12f) 1f else -1f
                val v = if (y < 12f) 1f else -1f
                moveTo(x + h * (long + .4f), y)
                lineTo(x + h * 2.4f, y)
                quadTo(x, y, x, y + v * 2.4f)
                lineTo(x, y + v * (long + .4f))
            }
        }

        fun enter(a: KeyboardView.Action): Path.() -> Unit = when (a) {
            KeyboardView.Action.NEW_LINE -> ({
                lines(19f, 6f, 19f, 13f, 5f, 13f)
                lines(9.5f, 8.5f, 5f, 13f, 9.5f, 17.5f)
            })
            KeyboardView.Action.SEND -> ({ poly(4f, 5f, 20.5f, 12f, 4f, 19f, 6.5f, 12f) })
            KeyboardView.Action.SEARCH -> search
            KeyboardView.Action.NEXT -> ({
                lines(4f, 12f, 16.5f, 12f)
                lines(11f, 6.5f, 16.5f, 12f, 11f, 17.5f)
                lines(20f, 6f, 20f, 18f)
            })
            KeyboardView.Action.DONE -> ({ lines(4.5f, 12.5f, 9.5f, 17.5f, 19.5f, 7f) })
            KeyboardView.Action.GO -> ({
                lines(4f, 12f, 19f, 12f)
                lines(13f, 6f, 19f, 12f, 13f, 18f)
            })
        }

        val smile: Path.() -> Unit = {
            addCircle(12f, 12f, 8.8f, CW)
            addArc(7.6f, 7.6f, 16.4f, 16.4f, 20f, 140f)
            lines(9f, 9.4f, 9f, 10.2f)
            lines(15f, 9.4f, 15f, 10.2f)
        }

        val gif: Path.() -> Unit = {
            addRoundRect(1.8f, 5.6f, 22.2f, 18.4f, 3.6f, 3.6f, CW)
            moveTo(9.4f, 10.4f)
            cubicTo(8.6f, 9.1f, 5.6f, 9.1f, 5.6f, 12f)
            cubicTo(5.6f, 14.9f, 9.6f, 15.1f, 9.6f, 12.4f)
            lineTo(8f, 12.4f)
            lines(12.6f, 9.6f, 12.6f, 14.4f)
            lines(18.6f, 9.6f, 15.6f, 9.6f, 15.6f, 14.4f)
            lines(15.6f, 12f, 18f, 12f)
        }
        /** A square of paper that peels off at one corner, with a smile on it. */
        val sticker: Path.() -> Unit = {
            moveTo(20.5f, 13f)
            lineTo(20.5f, 7f)
            quadTo(20.5f, 3.5f, 17f, 3.5f)
            lineTo(7f, 3.5f)
            quadTo(3.5f, 3.5f, 3.5f, 7f)
            lineTo(3.5f, 17f)
            quadTo(3.5f, 20.5f, 7f, 20.5f)
            lineTo(13f, 20.5f)
            lineTo(20.5f, 13f)
            lineTo(16f, 13f)
            quadTo(13f, 13f, 13f, 16f)
            lineTo(13f, 20.5f)
            lines(8.6f, 8.4f, 8.6f, 8.6f)
            lines(14.6f, 8.4f, 14.6f, 8.6f)
            moveTo(8.2f, 12f)
            quadTo(9.4f, 13.6f, 11.2f, 13.4f)
        }
        /** A face made of signs. */
        val face: Path.() -> Unit = {
            lines(4.6f, 9f, 4.6f, 9.1f)
            lines(4.6f, 15f, 4.6f, 15.1f)
            lines(8.6f, 12f, 12.6f, 12f)
            moveTo(16.4f, 5.8f)
            cubicTo(20.6f, 9.4f, 20.6f, 14.6f, 16.4f, 18.2f)
        }

        val clock: Path.() -> Unit = {
            addCircle(12f, 12f, 8.8f, CW)
            lines(12f, 7f, 12f, 12.3f, 15.6f, 14.4f)
        }
        /** A picture that comes down from somewhere. */
        val bring: Path.() -> Unit = {
            lines(12f, 3.5f, 12f, 13.5f)
            lines(8f, 9.8f, 12f, 13.8f, 16f, 9.8f)
            moveTo(3.8f, 13.5f)
            lineTo(3.8f, 17f)
            quadTo(3.8f, 20f, 6.8f, 20f)
            lineTo(17.2f, 20f)
            quadTo(20.2f, 20f, 20.2f, 17f)
            lineTo(20.2f, 13.5f)
        }

        /** Recent, then the nine groups. */
        val TABS: List<Path.() -> Unit> = listOf(
            clock,
            smile,
            {
                addCircle(12f, 7.5f, 3.8f, CW)
                moveTo(4.5f, 20.5f)
                cubicTo(4.5f, 11.5f, 19.5f, 11.5f, 19.5f, 20.5f)
            },
            {
                moveTo(5f, 19f)
                cubicTo(3f, 9f, 9f, 4.5f, 20f, 4.5f)
                cubicTo(20f, 15f, 14.5f, 20f, 7f, 17f)
                lines(4f, 21f, 13.5f, 11f)
            },
            {
                lines(4.5f, 9.5f, 16.5f, 9.5f, 16.5f, 14.5f)
                moveTo(4.5f, 9.5f)
                lineTo(4.5f, 14.5f)
                cubicTo(4.5f, 20.5f, 16.5f, 20.5f, 16.5f, 14.5f)
                addArc(13.5f, 10.5f, 20.5f, 16f, -90f, 180f)
                lines(8.5f, 3.8f, 8.5f, 6.4f)
                lines(12.5f, 3.8f, 12.5f, 6.4f)
            },
            {
                addCircle(12f, 12f, 8.8f, CW)
                lines(3.2f, 12f, 20.8f, 12f)
                lines(12f, 3.2f, 12f, 20.8f)
                addArc(-3f, 5f, 8f, 19f, -52f, 104f)
                addArc(16f, 5f, 27f, 19f, 128f, 104f)
            },
            {
                poly(3.5f, 16.5f, 3.5f, 12f, 5.5f, 11f, 7.5f, 6.5f, 16.5f, 6.5f, 18.5f, 11f, 20.5f, 12f, 20.5f, 16.5f)
                lines(5.5f, 11f, 18.5f, 11f)
                addCircle(7.5f, 17f, 1.8f, CW)
                addCircle(16.5f, 17f, 1.8f, CW)
            },
            {
                moveTo(9f, 17f)
                cubicTo(9f, 14f, 5.8f, 13f, 5.8f, 9.2f)
                cubicTo(5.8f, 1f, 18.2f, 1f, 18.2f, 9.2f)
                cubicTo(18.2f, 13f, 15f, 14f, 15f, 17f)
                close()
                lines(9.8f, 20.5f, 14.2f, 20.5f)
            },
            {
                moveTo(12f, 20f)
                cubicTo(-2f, 11f, 6f, 1.5f, 12f, 7.5f)
                cubicTo(18f, 1.5f, 26f, 11f, 12f, 20f)
            },
            {
                lines(5.5f, 21f, 5.5f, 4f)
                moveTo(5.5f, 4.5f)
                cubicTo(10f, 2f, 13f, 7f, 19f, 4.5f)
                lineTo(19f, 13.5f)
                cubicTo(13f, 16f, 10f, 11f, 5.5f, 13.5f)
            },
        )
    }
}
