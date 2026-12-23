package com.obboy.keyboard

import java.text.Normalizer

/** One word to write, and the keys that write it. [keys] name keys on a computer keyboard, as in [Key]. */
class Task(val word: String, val keys: String)

/** A few lines to write. Each line is some words. */
class Lesson(val title: Int, val tip: Int, vararg lines: String) {
    val lines: List<List<Task>> = lines.map { l -> l.split(' ').map { t -> t.split('=', limit = 2).let { Task(it[0], it[1]) } } }
}

/** The practice page. A test types every word of it through the core, by the exact rules and by the smart ones. */
object Lessons {
    private val AVRO = listOf(
        Lesson(R.string.lesson_first, R.string.tip_space, "অব্যয়=obZoy", "আমি=ami বাংলায়=banglay লিখছি=likhochi"),
        Lesson(R.string.lesson_big, R.string.tip_big, "টাকা=Taka ডাক=Dak", "বাড়ি=baRi হরিণ=horiN"),
        Lesson(R.string.lesson_h, R.string.tip_h, "খাতা=khata ভাত=bhat ছবি=chobi", "ধান=dhan ঝড়=jhoR"),
        Lesson(R.string.lesson_o, R.string.tip_o, "কলম=kolom আমরা=amora আপনি=aponi"),
        Lesson(R.string.lesson_joined, R.string.tip_joined, "বন্ধু=bondhu শিক্ষা=shikkha", "বিজ্ঞান=biggan আনন্দ=anondo"),
        Lesson(R.string.lesson_signs, R.string.tip_signs, "চাঁদ=ca^d সত্য=sotZo কর্ম=korrmo"),
        Lesson(R.string.lesson_line, R.string.tip_line, "আজ=aj আকাশ=akash খুব=khub সুন্দর=sundor", "ভালো=bhalO থাকবেন=thakoben"),
    )
    private val PROBHAT = listOf(
        Lesson(R.string.lesson_first, R.string.tip_space, "অব্যয়=Ab/Zz", "আমি=vmi বাংলায়=baLlaz লিখছি=liKCi"),
        Lesson(R.string.lesson_plain, R.string.tip_plain, "কলম=klm নদী=nqe দেশ=q[x"),
        Lesson(R.string.lesson_second, R.string.tip_big, "ভাত=Baf খাতা=Kafa ছবি=Cbi", "ধান=Qan ঘর=Gr"),
        Lesson(R.string.lesson_vowels, R.string.tip_vowels, "মেয়ে=m[z[ ভালো=Bal]", "তুমি=fumi ভূমি=Bwmi"),
        Lesson(R.string.lesson_joined, R.string.tip_hasanta, "বন্ধু=bn/Qu শিক্ষা=xik/Sa", "আনন্দ=vnn/q সত্য=sf/Z"),
        Lesson(R.string.lesson_signs, R.string.tip_signs_probhat, "চাঁদ=ca>q কৃষক=k<Sk"),
        Lesson(R.string.lesson_line, R.string.tip_line, "আজ=vj আকাশ=vkax খুব=Kub সুন্দর=sun/qr", "ভালো=Bal] থাকবেন=Fakb[n"),
    )

    fun of(layout: Int) = if (layout == Core.PROBHAT) PROBHAT else AVRO

    private val gaps = Regex("\\s+")
    private fun plain(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD)

    /** How many words of [line] stand in [text], or -1 if a finished word is not the one asked for. [enter]: the last is finished too. */
    fun done(line: List<Task>, text: String, enter: Boolean = false): Int {
        val words = text.trim().split(gaps).filter { it.isNotEmpty() }
        val finished = if (enter || text.lastOrNull()?.isWhitespace() == true) words else words.dropLast(1)
        val right = finished.zip(line).takeWhile { (a, b) -> plain(a) == plain(b.word) }.size
        return if (right < finished.size) -1 else right
    }
}
