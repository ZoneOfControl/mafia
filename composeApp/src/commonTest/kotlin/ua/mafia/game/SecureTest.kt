package ua.mafia.game

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SecureTest {
    @Test fun openRoomHasNoSecureField() {
        // Правила 1.8.1 відхиляють невідомі поля: звичайна кімната має лишатися такою, як у старих версіях
        assertFalse("secure" in json.encodeToString(Room.serializer(), Room(host = "a", created = 1)))
        assertTrue("\"secure\":true" in json.encodeToString(Room.serializer(), Room(host = "a", created = 1, secure = true)))
    }

    @Test fun protectionIsOffByDefault() {
        assertEquals(Config(protect = false, key = ""), json.decodeFromString(Config.serializer(), "{}"))
    }
}
