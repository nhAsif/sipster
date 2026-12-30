package org.sipster.ui.icons

import kotlin.test.Test
import kotlin.test.assertEquals

class SipIconsTest {
    @Test
    fun exposesAll32RequiredVectorIcons() {
        val expectedNames = setOf(
            "add",
            "arrow_back",
            "backspace",
            "bar_chart",
            "bluetooth_audio",
            "call",
            "call_end",
            "call_made",
            "call_received",
            "chat_bubble_outline",
            "check",
            "chevron_right",
            "circle",
            "close",
            "cloud_upload",
            "content_paste",
            "dialpad",
            "expand_more",
            "graphic_eq",
            "headset_mic",
            "keyboard",
            "lock",
            "mic",
            "mic_off",
            "notifications",
            "notifications_off",
            "pause",
            "person",
            "phone_forwarded",
            "radio_button_checked",
            "refresh",
            "schedule",
            "search",
            "settings",
            "volume_up",
            "wifi",
        )
        assertEquals(36, SipIcons.all.size)
        assertEquals(expectedNames, SipIcons.all.keys)
    }
}
