package com.huangder.lumibooks.domain.model

enum class CatalogProgressScope(val storageKey: String) {
    BOOK("book"),
    CHAPTER("chapter");

    companion object {
        fun fromKey(key: String?): CatalogProgressScope =
            entries.firstOrNull { it.storageKey == key } ?: BOOK
    }
}
