package net.nosial.socialapp

import net.nosial.socialapp.model.NotificationDeduplicator
import net.nosial.socialapp.model.NotificationItem
import net.nosial.socialapp.platform.AccountPrefs
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.platform.DeviceKeychain
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NotificationDeduplicatorTest {
    private fun alert(
        id: String,
        chat: String = "#lounge@coffee.com",
        sender: String = "alice@coffee.com",
        text: String = "Secret message",
        isAlert: Boolean = true,
        read: Boolean = false,
    ) = NotificationItem(
        id = id,
        messageId = id,
        threadId = "t1",
        sender = sender,
        category = if (isAlert) "chats.mention" else "chats.invited",
        title = "Lounge Chat",
        text = text,
        targetChat = chat,
        read = read,
        verified = true,
        isAlert = isAlert,
    )

    @Test
    fun duplicateWakesProduceOneAlertAndVisibleChatSuppressesAndDismisses() {
        val dedupe = NotificationDeduplicator()
        val item1 = alert("a1", chat = "#lounge@coffee.com")
        val item2 = alert("a2", chat = "#visible@coffee.com")

        val (show1, dismiss1) = dedupe.planDeliveries(
            items = listOf(item1, item2),
            visibleChatId = "#visible@coffee.com",
            accountSlotId = "slot1",
            accountAddress = "bob@coffee.com",
            notificationsEnabled = true,
            redactPreviews = false,
        )
        assertEquals(listOf("a1"), show1.map { it.id })
        assertEquals("Lounge Chat", show1.single().title)
        assertEquals("Secret message", show1.single().body)
        assertFalse(show1.single().redacted)
        assertEquals(listOf("a2"), dismiss1)

        // Second wake carrying the same alert produces zero duplicate OS notifications.
        val (show2, dismiss2) = dedupe.planDeliveries(
            items = listOf(item1),
            visibleChatId = null,
            accountSlotId = "slot1",
            accountAddress = "bob@coffee.com",
            notificationsEnabled = true,
            redactPreviews = false,
        )
        assertTrue(show2.isEmpty())
        assertTrue(dismiss2.isEmpty())
    }

    @Test
    fun mutedThreadsAndRedactionRespectLockAndPrefs() {
        val dedupe = NotificationDeduplicator()
        val mutedItem = alert("m1", sender = "bot@coffee.com", chat = "", isAlert = false)
        val activeItem = alert("n1", sender = "host@coffee.com", chat = "", text = "Private notice", isAlert = false)

        val (shown, _) = dedupe.planDeliveries(
            items = listOf(mutedItem, activeItem),
            mutedKeys = setOf("bot@coffee.com/t1"),
            accountSlotId = "slot1",
            accountAddress = "bob@coffee.com",
            notificationsEnabled = true,
            redactPreviews = false,
            accountLocked = true,
        )
        assertEquals(listOf("n1"), shown.map { it.id })
        assertTrue(shown.single().redacted)
        assertFalse(shown.single().body.contains("Private notice"))
        assertEquals("New notification", shown.single().body)
    }

    @Test
    fun notificationAndTrayPrefsPersistPerAccount() {
        val root = Files.createTempDirectory("socialapp-notif-prefs-").toFile()
        try {
            val noKeychain: (String) -> DeviceKeychain = {
                object : DeviceKeychain {
                    override fun key(create: Boolean): String? = null
                }
            }
            val store = AccountStore(root.absolutePath, noKeychain)
            val alice = store.registerAccount("alice@coffee.com")
            val bob = store.registerAccount("bob@coffee.com")

            store.savePrefs(
                alice.slotId,
                AccountPrefs(
                    notificationsEnabled = false,
                    redactPreviews = false,
                    pushEndpoint = "https://push.coffee.com/alice",
                    stayRunningInTray = true,
                ),
            )
            store.savePrefs(
                bob.slotId,
                AccountPrefs(
                    notificationsEnabled = true,
                    redactPreviews = true,
                    pushEndpoint = "",
                    stayRunningInTray = false,
                ),
            )

            val reloaded = AccountStore(root.absolutePath, noKeychain)
            val alicePrefs = reloaded.prefsFor(alice.slotId)
            val bobPrefs = reloaded.prefsFor(bob.slotId)
            assertFalse(alicePrefs.notificationsEnabled)
            assertFalse(alicePrefs.redactPreviews)
            assertEquals("https://push.coffee.com/alice", alicePrefs.pushEndpoint)
            assertTrue(alicePrefs.stayRunningInTray)
            assertTrue(bobPrefs.notificationsEnabled)
            assertTrue(bobPrefs.redactPreviews)
            assertEquals("", bobPrefs.pushEndpoint)
            assertFalse(bobPrefs.stayRunningInTray)
        } finally {
            root.deleteRecursively()
        }
    }
}
