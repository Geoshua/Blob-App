package com.geoshua.childsafety.core

val testKeyer = HmacContactKeyer("unit-test-secret".toByteArray())

fun text(text: String, left: Int, top: Int, right: Int, bottom: Int, id: String? = null) =
    UiNode(text = text, viewId = id, bounds = Box(left, top, right, bottom))

fun input(top: Int) = UiNode(text = "Message", bounds = Box(40, top, 900, top + 120), editable = true)

fun screenOf(vararg nodes: UiNode) = UiNode(bounds = Box(0, 0, 1080, 2400), children = nodes.toList())
