package pt.caixa6

import java.util.Collections
import java.util.IdentityHashMap

/** Browsing tabs and background checks must never own the same page instance. */
internal class SapoSessions<T : Any> {
    val browsing = linkedMapOf<String, T>()
    val monitoring = linkedMapOf<String, T>()
    private val loaded = Collections.newSetFromMap(IdentityHashMap<T, Boolean>())

    fun getOrCreate(accountId: String, background: Boolean, create: () -> T): T {
        val bucket = if (background) monitoring else browsing
        return bucket[accountId] ?: create().also { bucket[accountId] = it }
    }

    fun owns(accountId: String, page: T?): Boolean =
        page != null && (browsing[accountId] === page || monitoring[accountId] === page)

    fun needsInitialLoad(page: T): Boolean = loaded.add(page)

    fun forget(accountId: String, background: Boolean, expected: T): Boolean {
        val bucket = if (background) monitoring else browsing
        if (bucket[accountId] !== expected) return false
        bucket.remove(accountId)
        loaded.remove(expected)
        return true
    }
}
