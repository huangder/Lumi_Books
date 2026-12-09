package com.huangder.lumibooks.domain.model

internal fun <T> List<T>.moveRule(id: String, delta: Int, ruleId: (T) -> String): List<T> {
    val index = indexOfFirst { ruleId(it) == id }
    val target = index + delta
    if (index < 0 || target !in indices || target == index) return this
    return toMutableList().apply { add(target, removeAt(index)) }
}
