package com.geoshua.childsafety.core.detect

import com.geoshua.childsafety.core.AppId
import com.geoshua.childsafety.core.Direction
import com.geoshua.childsafety.core.MessageEvent
import com.geoshua.childsafety.core.Source
import java.io.File

/** The real cue lists and thresholds, read from ../text-model (tests run in android/app). */
private fun textModel(name: String): String {
    val file = listOf("../../text-model/$name", "../text-model/$name", "text-model/$name")
        .map(::File).firstOrNull(File::exists)
        ?: error("text-model/$name not found from ${File(".").absolutePath}")
    return file.readText(Charsets.UTF_8)
}

val realCues: CueSet by lazy { CueSet.fromJson(textModel("cues.json")) }
val realThresholds: Thresholds by lazy { Thresholds.fromJson(textModel("thresholds.json")) }

fun newEngine() = FlagEngine(realCues, realThresholds)

fun incoming(text: String, contact: String = "c1", at: Long = 0, title: String? = null, sender: String? = null, group: Boolean = false) =
    MessageEvent(AppId.WHATSAPP, contact, Direction.INCOMING, text, group, at, Source.NOTIFICATION, debugTitle = title, debugSender = sender)

fun outgoing(text: String, contact: String = "c1") =
    MessageEvent(AppId.WHATSAPP, contact, Direction.OUTGOING, text, false, 0, Source.SCREEN)
