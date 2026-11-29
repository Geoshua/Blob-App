package com.geoshua.childsafety.core.questionnaire

import org.json.JSONObject

enum class Outcome { ALL_OK, UNSURE, NEEDS_HELP }

/** The fixed flag set answers may set (SPEC-app.md 3.6). Wire names are the `f` values of the payload. */
enum class QFlag(val key: String) {
    IMAGE_SENT("image_sent"),
    PAYMENT_DEMANDED("payment_demanded"),
    PAID("paid"),
    THREAT_MADE("threat_made"),
    KNOWS_PERSON_OFFLINE("knows_person_offline"),
    MEETING_PLANNED("meeting_planned"),
    WANTS_ADULT("wants_adult");

    companion object {
        fun fromKey(key: String): QFlag? = entries.firstOrNull { it.key == key }
    }
}

/** Icons an answer can carry; the overlay maps each to a drawable. */
enum class AnswerIcon(val key: String) {
    YES("yes"), NO("no"), OK("ok"), UNSURE("unsure");

    companion object {
        fun fromKey(key: String): AnswerIcon? = entries.firstOrNull { it.key == key }
    }
}

data class Answer(val label: String, val icon: String, val next: String, val set: List<String>)

sealed interface Node {
    data class Question(val text: String, val answers: List<Answer>) : Node

    /** [lines]: for NEEDS_HELP the first actions, for UNSURE the tip, for ALL_OK a thank-you. */
    data class End(val outcome: Outcome, val lines: List<String>) : Node
}

data class Tree(val id: String, val version: Int, val start: String, val nodes: Map<String, Node>) {
    companion object {
        fun fromJson(json: String): Tree {
            val root = JSONObject(json)
            val nodes = root.getJSONObject("nodes")
            val out = LinkedHashMap<String, Node>()
            for (id in nodes.keys()) {
                val n = nodes.getJSONObject(id)
                out[id] = if (n.has("outcome")) {
                    val lines = n.optJSONArray("lines")
                    Node.End(
                        Outcome.valueOf(n.getString("outcome")),
                        if (lines == null) emptyList() else (0 until lines.length()).map(lines::getString),
                    )
                } else {
                    val answers = n.getJSONArray("answers")
                    Node.Question(
                        n.getString("text"),
                        (0 until answers.length()).map { i ->
                            val a = answers.getJSONObject(i)
                            val set = a.optJSONArray("set")
                            Answer(
                                a.getString("label"),
                                a.getString("icon"),
                                a.getString("next"),
                                if (set == null) emptyList() else (0 until set.length()).map(set::getString),
                            )
                        },
                    )
                }
            }
            return Tree(root.getString("id"), root.getInt("version"), root.getString("start"), out)
        }

        const val MAX_QUESTIONS = 4
    }

    /** Every rule of SPEC-app.md 3.6 the engine can check. Empty list: the tree is valid. */
    fun validate(): List<String> {
        val errors = ArrayList<String>()
        if (start !in nodes) errors += "$id: start node '$start' missing"
        for ((nid, node) in nodes) {
            if (node !is Node.Question) continue
            if (node.text.isBlank()) errors += "$id/$nid: empty text"
            if (node.answers.size !in 2..3) errors += "$id/$nid: ${node.answers.size} answers, need 2 to 3"
            if (node.answers.none { it.icon == AnswerIcon.UNSURE.key }) {
                errors += "$id/$nid: no 'don't know / don't want to say' answer"
            }
            for (a in node.answers) {
                if (a.label.isBlank()) errors += "$id/$nid: answer without label"
                if (AnswerIcon.fromKey(a.icon) == null) errors += "$id/$nid: unknown icon '${a.icon}'"
                if (a.next !in nodes) errors += "$id/$nid: answer goes to missing node '${a.next}'"
                for (f in a.set) if (QFlag.fromKey(f) == null) errors += "$id/$nid: unknown flag '$f'"
            }
        }
        // Every path from the start reaches an outcome within MAX_QUESTIONS questions, without loops.
        fun walk(nid: String, depth: Int, seen: Set<String>) {
            val node = nodes[nid] ?: return
            if (node is Node.Question) {
                if (nid in seen) { errors += "$id: loop through '$nid'"; return }
                if (depth >= MAX_QUESTIONS) { errors += "$id: path longer than $MAX_QUESTIONS questions at '$nid'"; return }
                node.answers.forEach { walk(it.next, depth + 1, seen + nid) }
            }
        }
        if (start in nodes) walk(start, 0, emptySet())
        nodes.forEach { (nid, n) ->
            if (n is Node.End && n.outcome != Outcome.ALL_OK && n.lines.isEmpty()) errors += "$id/$nid: outcome without lines"
            if (n is Node.End && n.outcome == Outcome.NEEDS_HELP && n.lines.size > 3) errors += "$id/$nid: more than 3 first actions"
        }
        return errors
    }
}

/** One run through a tree: current node, way back, flags set so far. */
class Session(val tree: Tree) {
    private class Taken(val node: String, val set: List<String>, val icon: String)

    private val path = ArrayList<Taken>() // node id, flags set by the answer taken there, its icon
    var current: String = tree.start
        private set

    val node: Node get() = tree.nodes.getValue(current)

    val flags: Set<QFlag>
        get() = path.flatMap { it.set }.mapNotNull(QFlag::fromKey).toSortedSet()

    /** Questions answered with "I don't know / don't want to say". The guide treats these as "maybe". */
    val unsureOn: Set<String>
        get() = path.filter { it.icon == AnswerIcon.UNSURE.key }.map { it.node }.toSet()

    /** Questions the child has answered so far. */
    val answered: Set<String> get() = path.map { it.node }.toSet()

    val questionNumber: Int get() = path.size + 1

    val canGoBack: Boolean get() = path.isNotEmpty()

    val outcome: Outcome? get() = (node as? Node.End)?.outcome

    fun answer(index: Int) {
        val q = node as? Node.Question ?: return
        val a = q.answers.getOrNull(index) ?: return
        path += Taken(current, a.set, a.icon)
        current = a.next
    }

    fun back() {
        if (path.isEmpty()) return
        current = path.removeAt(path.lastIndex).node
    }
}
