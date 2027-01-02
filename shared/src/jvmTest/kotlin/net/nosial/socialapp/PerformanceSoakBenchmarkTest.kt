package net.nosial.socialapp

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import net.nosial.socialapp.model.AccountDelta
import net.nosial.socialapp.model.ChatApi
import net.nosial.socialapp.model.ChatMessage
import net.nosial.socialapp.model.Conversation
import net.nosial.socialapp.model.HistoryPage
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.ui.chats.ChatsState
import net.nosial.socialapp.ui.chats.FILE_BUDGET
import net.nosial.socialapp.ui.chats.IMAGE_BUDGET
import net.nosial.socialapp.ui.common.MediaCache
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.TimeSource

@OptIn(ExperimentalTestApi::class)
class PerformanceSoakBenchmarkTest {
    private fun syntheticMessage(index: Int): ChatMessage = ChatMessage(
        id = "soak-$index",
        author = if (index % 2 == 0) "ashwin@nosial.net" else "bob@coffee.com",
        text = "Benchmark message #$index — verifying 10,000-message paging, scroll stability, and memory bounds.",
        mine = index % 2 == 0,
        time = 1_798_500_000_000L + index * 1_000L,
        replyTo = if (index > 0 && index % 7 == 0) "soak-${index - 1}" else "",
    )

    private fun percentileMs(samplesMs: List<Double>, ratio: Double): Double {
        if (samplesMs.isEmpty()) return 0.0
        val sorted = samplesMs.sorted()
        val idx = ((sorted.size - 1) * ratio).toInt().coerceIn(0, sorted.lastIndex)
        return sorted[idx]
    }

    private fun usedHeapMb(): Double {
        System.gc()
        Thread.sleep(25)
        val rt = Runtime.getRuntime()
        return (rt.totalMemory() - rt.freeMemory()).toDouble() / (1024.0 * 1024.0)
    }

    @Test
    fun tenThousandMessageSoakAndPagingStaysBounded() = withSession { session ->
        val totalMessages = 10_000
        val pageSize = 100
        val base = FakeAccount()
        val fake = object : SocialAccount by base {
            override val chats: ChatApi = object : ChatApi by base.chats {
                override suspend fun refresh() = listOf(
                    Conversation("direct-10k", "bob@coffee.com", "Bob (10k Soak)", false, "Open"),
                    Conversation("direct-side", "carol@coffee.com", "Carol", false, "Open"),
                )

                override suspend fun directHistoryPage(id: String, beforeIndex: Long, limit: Int): HistoryPage {
                    if (id != "direct-10k") return HistoryPage(emptyList(), 0L)
                    val end = if (beforeIndex <= 0L) totalMessages else beforeIndex.toInt().coerceAtMost(totalMessages)
                    val start = (end - limit).coerceAtLeast(0)
                    val page = (start until end).map(::syntheticMessage)
                    return HistoryPage(page, start.toLong())
                }
            }
        }

        val heapBeforeMb = usedHeapMb()
        var coldOpenMs = 0.0
        var tapToOpenMs = 0.0
        val uiPageLatenciesMs = mutableListOf<Double>()

        runComposeUiTest {
            val coldMark = TimeSource.Monotonic.markNow()
            setContent {
                Box(modifier = Modifier.size(1200.dp, 800.dp)) {
                    SocialAppRoot(
                        backend = FakeBackend(resumedAccount = fake),
                        initialAccount = fake,
                        session = session,
                        useCustomFont = false,
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Bob (10k Soak)").fetchSemanticsNodes().isNotEmpty()
            }
            coldOpenMs = coldMark.elapsedNow().inWholeMicroseconds / 1_000.0

            val openMark = TimeSource.Monotonic.markNow()
            onNodeWithText("Bob (10k Soak)").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Benchmark message #9999", substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            tapToOpenMs = openMark.elapsedNow().inWholeMicroseconds / 1_000.0

            // Exercise 10 real Compose UI scroll + older-history paging steps (1,100 messages mounted).
            for (step in 1..10) {
                val newestLoadedIdx = totalMessages - step * pageSize - 1
                val oldestLoadedIdx = totalMessages - (step + 1) * pageSize
                val footerIndex = step * pageSize
                val pageMark = TimeSource.Monotonic.markNow()
                onNodeWithTag("chat_transcript_list").performScrollToIndex(footerIndex)
                onNodeWithText("Load older messages").performClick()
                waitUntil(timeoutMillis = 5_000) {
                    onAllNodesWithText("Benchmark message #$newestLoadedIdx", substring = true).fetchSemanticsNodes().isNotEmpty()
                }
                uiPageLatenciesMs += pageMark.elapsedNow().inWholeMicroseconds / 1_000.0
                onNodeWithTag("chat_transcript_list").performScrollToIndex((step + 1) * pageSize - 1)
                waitUntil(timeoutMillis = 5_000) {
                    onAllNodesWithText("Benchmark message #$oldestLoadedIdx", substring = true).fetchSemanticsNodes().isNotEmpty()
                }
            }
            onNodeWithTag("chat_transcript_list").performScrollToIndex(0)
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Benchmark message #9999", substring = true).fetchSemanticsNodes().isNotEmpty()
            }
        }

        // Exercise full 100-page traversal (all 10,000 messages) through ChatsState without duplicates.
        val statePageLatenciesMs = mutableListOf<Double>()
        runBlocking(Dispatchers.Default) {
            val state = ChatsState(
                account = fake,
                scope = this,
                onVisibleChatChange = {},
                onToast = {},
            )
            val chat = Conversation("direct-10k", "bob@coffee.com", "Bob (10k Soak)", false, "Open")
            state.selected = chat
            state.loadMessagesFor(chat, showLoading = true)
            assertEquals(pageSize, state.messages.size)
            assertEquals((totalMessages - pageSize).toLong(), state.historyBefore)

            while (state.historyBefore > 0L) {
                val mark = TimeSource.Monotonic.markNow()
                val page = fake.chats.directHistoryPage(chat.id, state.historyBefore, pageSize)
                state.messages = page.messages + state.messages
                state.historyBefore = page.before
                statePageLatenciesMs += mark.elapsedNow().inWholeMicroseconds / 1_000.0
            }

            assertEquals(totalMessages, state.messages.size)
            assertEquals("soak-0", state.messages.first().id)
            assertEquals("soak-9999", state.messages.last().id)
            assertEquals(totalMessages, state.messages.map { it.id }.toSet().size)
        }

        val heapAfterMb = usedHeapMb()
        val heapDeltaMb = (heapAfterMb - heapBeforeMb).coerceAtLeast(0.0)
        val uiP50 = percentileMs(uiPageLatenciesMs, 0.50)
        val uiP95 = percentileMs(uiPageLatenciesMs, 0.95)
        val stateP95 = percentileMs(statePageLatenciesMs, 0.95)

        println(
            "[BENCHMARK:10k-soak] cold_open_ms=%.2f tap_to_open_ms=%.2f ui_page_p50_ms=%.2f ui_page_p95_ms=%.2f state_10k_p95_ms=%.2f heap_delta_mb=%.2f"
                .format(coldOpenMs, tapToOpenMs, uiP50, uiP95, stateP95, heapDeltaMb),
        )

        assertTrue(uiPageLatenciesMs.size == 10)
        assertTrue(statePageLatenciesMs.size == 99)
        assertTrue(heapDeltaMb < 256.0, "Heap delta during 10k soak should stay bounded, got ${heapDeltaMb}MB")
    }

    @Test
    fun mediaCacheTransferSoakAndAccountSwitchLeakAudit() {
        // 1. Verify MediaCache enforces strict byte budgets across 60 MiB of synthetic transfers.
        val fileCache = MediaCache<ByteArray>(FILE_BUDGET) { it.size.toLong() }
        val imageCache = MediaCache<ByteArray>(IMAGE_BUDGET) { it.size.toLong() }
        val chunkSize = 2 * 1024 * 1024
        var maxFileHeld = 0L
        var maxImageHeld = 0L
        for (i in 0 until 30) {
            val payload = ByteArray(chunkSize) { (i + it).toByte() }
            fileCache["file-$i"] = payload
            imageCache["img-$i"] = payload
            maxFileHeld = maxOf(maxFileHeld, fileCache.heldBytes)
            maxImageHeld = maxOf(maxImageHeld, imageCache.heldBytes)
            assertTrue(fileCache.heldBytes <= FILE_BUDGET, "File cache exceeded budget: ${fileCache.heldBytes}")
            assertTrue(imageCache.heldBytes <= IMAGE_BUDGET, "Image cache exceeded budget: ${imageCache.heldBytes}")
        }
        assertTrue(fileCache.entryCount <= (FILE_BUDGET / chunkSize).toInt())
        assertTrue(imageCache.entryCount <= (IMAGE_BUDGET / chunkSize).toInt())

        // 2. Verify zero duplicated waitUpdates polling across tab switches and clean teardown on account switch/close.
        val dir = Files.createTempDirectory("socialapp-leak-audit").toFile()
        try {
            val store = AccountStore(dir.absolutePath)
            val activeWaitersA = AtomicInteger(0)
            val maxWaitersA = AtomicInteger(0)
            val waitCallsA = AtomicInteger(0)
            val gateA = CompletableDeferred<Unit>()
            val baseA = FakeAccount(accountAddress = "alice@coffee.com")
            val accountA = object : SocialAccount by baseA {
                override suspend fun waitUpdates(afterSeq: Long, timeoutMs: Int): List<AccountDelta> {
                    val concurrent = activeWaitersA.incrementAndGet()
                    waitCallsA.incrementAndGet()
                    maxWaitersA.accumulateAndGet(concurrent, ::maxOf)
                    return try {
                        gateA.await()
                        emptyList()
                    } catch (c: CancellationException) {
                        throw c
                    } finally {
                        activeWaitersA.decrementAndGet()
                    }
                }
            }

            val activeWaitersB = AtomicInteger(0)
            val maxWaitersB = AtomicInteger(0)
            val waitCallsB = AtomicInteger(0)
            val gateB = CompletableDeferred<Unit>()
            val baseB = FakeAccount(accountAddress = "bob@teapot.com")
            val accountB = object : SocialAccount by baseB {
                override suspend fun waitUpdates(afterSeq: Long, timeoutMs: Int): List<AccountDelta> {
                    val concurrent = activeWaitersB.incrementAndGet()
                    waitCallsB.incrementAndGet()
                    maxWaitersB.accumulateAndGet(concurrent, ::maxOf)
                    return try {
                        gateB.await()
                        emptyList()
                    } catch (c: CancellationException) {
                        throw c
                    } finally {
                        activeWaitersB.decrementAndGet()
                    }
                }
            }

            val appState = AppState(store = store, initialAccount = accountA)
            runComposeUiTest {
                setContent {
                    Box(modifier = Modifier.size(1200.dp, 800.dp)) {
                        SocialAppRoot(
                            state = appState,
                            backend = FakeBackend(resumedAccount = accountA),
                            useCustomFont = false,
                        )
                    }
                }
                waitUntil(timeoutMillis = 5_000) { waitCallsA.get() >= 1 }

                // Switch across all 5 tabs repeatedly — must NOT spawn duplicate update pollers.
                for (tabLabel in listOf("Inbox", "Boards", "Contacts", "More", "Chats", "Inbox", "Chats")) {
                    onNodeWithText(tabLabel).performClick()
                    waitForIdle()
                }
                assertEquals(1, maxWaitersA.get(), "Detected duplicated waitUpdates polling on account A")

                // Switch active account cleanly to B — A's poller must cancel and B must start exactly 1 poller.
                appState.account = accountB
                waitUntil(timeoutMillis = 5_000) { waitCallsB.get() >= 1 && activeWaitersA.get() == 0 }
                assertEquals(1, maxWaitersB.get(), "Detected duplicated waitUpdates polling on account B")

                // Close application cleanly via closeAndWait — B's poller must stop and disconnect must run.
                runBlocking { appState.closeAndWait() }
                waitUntil(timeoutMillis = 5_000) { activeWaitersB.get() == 0 }
            }

            assertEquals(0, activeWaitersA.get(), "Leaked waitUpdates coroutine on account A")
            assertEquals(0, activeWaitersB.get(), "Leaked waitUpdates coroutine on account B")
            assertEquals(1, baseB.disconnectCalls, "closeAndWait should disconnect the active account once")

            println(
                "[BENCHMARK:soak-audit] media_file_peak_mb=%.1f media_img_peak_mb=%.1f max_waiters_a=%d max_waiters_b=%d leaked_waiters=%d"
                    .format(
                        maxFileHeld / (1024.0 * 1024.0),
                        maxImageHeld / (1024.0 * 1024.0),
                        maxWaitersA.get(),
                        maxWaitersB.get(),
                        activeWaitersA.get() + activeWaitersB.get(),
                    ),
            )
        } finally {
            dir.deleteRecursively()
        }
    }
}
