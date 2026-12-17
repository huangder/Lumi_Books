package com.huangder.lumibooks.replacement

/** Keep malformed paragraphs untouched. Only commit edits when the stack balances. */
internal fun quoteEdits(text: String, offset: Int): List<ReplacementEdit> = buildList {
    val stack = ArrayDeque<Char>()
    val pending = mutableListOf<ReplacementEdit>()
    var valid = true
    for (i in 0..text.length) {
        val c = text.getOrNull(i) ?: '\n'
        if (c in "\r\n\u2029") {
            if (valid && stack.isEmpty()) addAll(pending)
            stack.clear()
            pending.clear()
            valid = true
            continue
        }
        if (!valid || c !in "“”‘’") continue
        val opening = c == '“' || c == '‘'
        if (opening) stack.addLast(if (c == '“') '”' else '’')
        val inner = stack.size % 2 == 0
        if (!opening && stack.removeLastOrNull() != c) {
            valid = false
            continue
        }
        val target = if (inner) { if (opening) '‘' else '’' } else { if (opening) '“' else '”' }
        if (target != c) pending += ReplacementEdit(offset + i, offset + i + 1, target.toString())
    }
}

internal fun BookReplacementRules.orderedGroups(): List<String> {
    val names = (groups + rules.map { it.group }).sortedBy { it.ifEmpty { "\uffff" } }
    return (groupOrder.filter { it in names } + names).distinct()
}

internal fun BookReplacementRules.arrangeGroups(order: List<String>): BookReplacementRules {
    val rank = order.withIndex().associate { it.value to it.index }
    return copy(groupOrder = order, rules = rules.sortedBy { rank[it.group] ?: Int.MAX_VALUE })
}

internal fun BookReplacementRules.arrangeChildren(group: String, order: List<String>): BookReplacementRules {
    val rank = order.withIndex().associate { it.value to it.index }
    val members = rules.filter { it.group == group }.sortedBy { rank[it.id] ?: Int.MAX_VALUE }.iterator()
    return copy(rules = rules.map { if (it.group == group) members.next() else it })
}

internal fun BookReplacementRules.visibleRuleKeys(folded: Set<String>): List<String> = buildList {
    val members = rules.groupBy { it.group }
    for (group in orderedGroups()) {
        add("group:$group")
        if (group !in folded) members[group]?.forEach { add("child:${it.id}") }
    }
}

internal fun List<String>.destination(key: String): String? {
    val index = indexOf(key)
    if (index < 0) return null
    return (take(index).lastOrNull { it.startsWith("group:") }
        ?: firstOrNull { it.startsWith("group:") })?.removePrefix("group:")
}

/** Only move the dragged definition. Folded groups have no child keys in the draft. */
internal fun BookReplacementRules.dropRule(key: String, order: List<String>): BookReplacementRules {
    val group = order.destination(key) ?: return this
    val rule = rules.firstOrNull { "child:${it.id}" == key } ?: return this
    val preceding = order.take(order.indexOf(key)).takeLastWhile { it.startsWith("child:") }.size
    val ids = rules.filter { it.group == group && it.id != rule.id }.map { it.id }.toMutableList()
    ids.add(preceding.coerceAtMost(ids.size), rule.id)
    val updated = if (rule.group == group) this else copy(
        rules = rules.map { if (it.id == rule.id) it.copy(group = group) else it }
    ).arrangeGroups(orderedGroups())
    return updated.arrangeChildren(group, ids)
}
