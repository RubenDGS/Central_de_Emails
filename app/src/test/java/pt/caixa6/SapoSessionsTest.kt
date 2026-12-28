package pt.caixa6

import org.junit.Assert.*
import org.junit.Test

class SapoSessionsTest {
    private class Page {
        var route = "email/42"
        val selected = mutableSetOf("a", "b")
        var draft = "mensagem por enviar"
    }

    @Test fun backgroundChecksNeverReuseBrowsingPage() {
        val store = SapoSessions<Page>()
        val tab = store.getOrCreate("rita", false) { Page() }
        val monitor = store.getOrCreate("rita", true) { Page() }
        assertNotSame(tab, monitor)
        monitor.route = "inbox"
        monitor.selected.clear()
        monitor.draft = ""
        assertEquals("email/42", tab.route)
        assertEquals(setOf("a", "b"), tab.selected)
        assertEquals("mensagem por enviar", tab.draft)
    }

    @Test fun returningToTabNeverRequestsAnotherInitialNavigation() {
        val store = SapoSessions<Page>()
        val tab = store.getOrCreate("rita", false) { Page() }
        assertTrue(store.needsInitialLoad(tab))
        repeat(30) {
            assertSame(tab, store.getOrCreate("rita", false) { error("must reuse the tab") })
            assertFalse(store.needsInitialLoad(tab))
        }
        assertEquals("email/42", tab.route)
        assertEquals(setOf("a", "b"), tab.selected)
    }

    @Test fun monitorCrashCannotDeleteOpenTab() {
        val store = SapoSessions<Page>()
        val tab = store.getOrCreate("rita", false) { Page() }
        val monitor = store.getOrCreate("rita", true) { Page() }
        assertTrue(store.forget("rita", true, monitor))
        assertSame(tab, store.browsing["rita"])
        assertFalse(store.monitoring.containsKey("rita"))
    }

    @Test fun delayedCrashCallbackCannotDeleteReplacementPage() {
        val store = SapoSessions<Page>()
        val old = store.getOrCreate("rita", true) { Page() }
        store.forget("rita", true, old)
        val replacement = store.getOrCreate("rita", true) { Page() }
        assertFalse(store.forget("rita", true, old))
        assertSame(replacement, store.monitoring["rita"])
    }

    @Test fun newBrowsingPageLoadsOnceAfterCrash() {
        val store = SapoSessions<Page>()
        val first = store.getOrCreate("rita", false) { Page() }
        assertTrue(store.needsInitialLoad(first))
        store.forget("rita", false, first)
        val second = store.getOrCreate("rita", false) { Page() }
        assertNotSame(first, second)
        assertTrue(store.needsInitialLoad(second))
        assertFalse(store.needsInitialLoad(second))
    }

    @Test fun accountsRemainSeparateInBothBuckets() {
        val store = SapoSessions<Page>()
        val tabs = listOf("rita", "mae", "pai").flatMap { id ->
            listOf(store.getOrCreate(id, false) { Page() }, store.getOrCreate(id, true) { Page() })
        }
        assertEquals(6, tabs.toSet().size)
    }
    @Test fun leonorMessagesNeverBelongToRitaEvenIfRitaWasPreviouslySelected() {
        val store = SapoSessions<Page>()
        val rita = store.getOrCreate("rita", false) { Page() }
        val leonor = store.getOrCreate("leonor", false) { Page() }
        assertTrue(store.owns("rita", rita))
        assertTrue(store.owns("leonor", leonor))
        assertFalse(store.owns("rita", leonor))
        assertFalse(store.owns("leonor", rita))
        assertFalse(store.owns("rita", null))
    }

    @Test fun backgroundSourcesAlsoRemainBoundToTheirOwnAccount() {
        val store = SapoSessions<Page>()
        val monitor = store.getOrCreate("leonor", true) { Page() }
        assertTrue(store.owns("leonor", monitor))
        assertFalse(store.owns("rita", monitor))
    }

    @Test fun replacedSessionsCannotContinueUpdatingAccountCounters() {
        val store = SapoSessions<Page>()
        val old = store.getOrCreate("rita", false) { Page() }
        store.forget("rita", false, old)
        val current = store.getOrCreate("rita", false) { Page() }
        assertFalse(store.owns("rita", old))
        assertTrue(store.owns("rita", current))
    }
}
