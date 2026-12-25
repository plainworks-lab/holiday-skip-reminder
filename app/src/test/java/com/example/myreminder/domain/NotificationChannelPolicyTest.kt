package com.example.myreminder.domain

import org.junit.Assert.*
import org.junit.Test

class NotificationChannelPolicyTest {
    @Test fun detectsTitleAndCategoryDescriptionChanges() {
        val desc = NotificationChannelPolicy.description("服薬")
        assertFalse(NotificationChannelPolicy.needsUpdate("朝の薬", desc, "朝の薬", "服薬"))
        assertTrue(NotificationChannelPolicy.needsUpdate("旧名称", desc, "新名称", "服薬"))
        assertTrue(NotificationChannelPolicy.needsUpdate("朝の薬", desc, "朝の薬", "健康管理"))
        assertTrue(NotificationChannelPolicy.needsUpdate(null, null, "朝の薬", "服薬"))
    }
}
