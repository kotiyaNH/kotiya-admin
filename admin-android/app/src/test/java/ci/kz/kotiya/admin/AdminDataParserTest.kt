package ci.kz.kotiya.admin

import ci.kz.kotiya.admin.data.AdminDataParser
import ci.kz.kotiya.admin.data.GuestMessage
import ci.kz.kotiya.admin.data.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AdminDataParserTest {
    @Test
    fun parseMessages_handlesEmptyNameAndIsoDate() {
        val raw = """
            [
              {"id": 12, "name": "", "text": "你好 kotiya", "created_at": "2026-12-18T09:30:15.123Z"},
              {"id": 11, "name": "林深见鹿", "text": "界面很清爽", "created_at": "2026-12-17T21:15:00Z"}
            ]
        """.trimIndent()
        val list = AdminDataParser.parseMessages(raw)
        assertEquals(2, list.size)
        assertEquals("路过的人", list[0].displayName)
        assertEquals("2026-12-18 09:30", list[0].formattedTime)
        assertEquals("林深见鹿", list[1].displayName)
    }

    @Test
    fun filterMessages_matchesNameOrTextCaseInsensitively() {
        val msgs = listOf(
            GuestMessage(1, "Summer_01", "喜欢液态玻璃", "2026-12-18T10:00:00Z"),
            GuestMessage(2, "", "测试留言", "2026-12-18T10:05:00Z"),
        )
        assertEquals(1, AdminDataParser.filterMessages(msgs, "summer").size)
        assertEquals(1, AdminDataParser.filterMessages(msgs, "路过").size)
        assertEquals(2, AdminDataParser.filterMessages(msgs, "  ").size)
    }

    @Test
    fun parseAnnouncement_andSanitizeRespectsLimit() {
        assertEquals("欢迎光临", AdminDataParser.parseAnnouncement("""[{"value":"欢迎光临"}]"""))
        assertEquals("", AdminDataParser.parseAnnouncement("[]"))
        val tooLong = "a".repeat(250)
        assertEquals(200, AdminDataParser.sanitizeAnnouncement("  $tooLong  ").length)
    }

    @Test
    fun parseAccessToken_andThemeModeFallback() {
        assertEquals("tok_123", AdminDataParser.parseAccessToken("""{"access_token":"tok_123"}"""))
        assertNull(AdminDataParser.parseAccessToken("""{"access_token":""}"""))
        assertEquals(ThemeMode.DARK, ThemeMode.fromKey("dark"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey("unknown"))
    }

    @Test
    fun countTodayMessages_countsMatchingDatePrefix() {
        val msgs = listOf(
            GuestMessage(1, "A", "hello", "2026-12-18T08:00:00Z"),
            GuestMessage(2, "B", "world", "2026-12-18T11:30:00Z"),
            GuestMessage(3, "C", "old", "2026-12-17T23:59:59Z"),
        )
        assertEquals(2, AdminDataParser.countTodayMessages(msgs, "2026-12-18"))
        assertEquals(0, AdminDataParser.countTodayMessages(msgs, ""))
    }

    @Test
    fun parseMessages_handlesPlusZeroOffsetTimestamp() {
        val raw = """[{"id": 99, "name": "测试", "text": "offset", "created_at": "2026-12-23T08:15:30.456+00:00"}]"""
        val list = AdminDataParser.parseMessages(raw)
        assertEquals(1, list.size)
        assertEquals("2026-12-23 08:15", list[0].formattedTime)
    }

    @Test
    fun parseRegisteredUsers_extractsUid() {
        val raw = """[{"id":"abc-123","display_name":"小谷","account":"kotiya","is_admin":true}]"""
        val users = AdminDataParser.parseRegisteredUsers(raw)
        assertEquals(1, users.size)
        assertEquals("abc-123", users[0].uid)
    }
}
