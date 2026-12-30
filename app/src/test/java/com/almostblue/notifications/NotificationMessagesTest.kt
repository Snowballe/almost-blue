package com.almostblue.notifications

import com.almostblue.domain.Orientation
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationMessagesTest {

    @Test
    fun `une face sèche, tutoiement`() {
        val body = buildNotificationBody(listOf(GoodOrientation(Orientation.S, "Face sud", null)), totalOrientations = 2)
        assertEquals("La face Sud est sèche. Tu peux aller sur Face sud.", body)
    }

    @Test
    fun `plusieurs faces sèches, tutoiement`() {
        val body = buildNotificationBody(
            listOf(
                GoodOrientation(Orientation.S, "Face sud", null),
                GoodOrientation(Orientation.E, "Face est", null),
            ),
            totalOrientations = 3,
        )
        assertEquals("Les faces Sud et Est sont sèches. Tu peux aller sur Face sud.", body)
    }
}
