package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Brain Tickler", appName)
  }

  @Test
  fun `json roundtrip preserves single reminders and categories`() {
    val single = ReminderGroup(
      id = "single-1",
      name = "Drink water",
      items = listOf("Drink water"),
      intervalValue = 30,
      intervalUnit = IntervalUnit.MINUTES,
      enabled = true,
      currentIndex = 0,
    )
    val category = ReminderGroup(
      id = "cat-1",
      name = "Posture",
      items = listOf("Drop shoulders", "Unclench jaw", "Sit tall"),
      intervalValue = 2,
      intervalUnit = IntervalUnit.HOURS,
      enabled = false,
      currentIndex = 2,
    )

    val decoded = ReminderStore.decode(ReminderStore.encode(listOf(single, category)))
    assertEquals(2, decoded.size)
    assertTrue(decoded[0].isSingle)
    assertEquals("Every 30 min", decoded[0].formattedFrequency())
    assertFalse(decoded[1].isSingle)
    assertEquals("Every 2 hours", decoded[1].formattedFrequency())
    assertEquals(2, decoded[1].currentIndex)
    assertFalse(decoded[1].enabled)
  }

  @Test
  fun `popNextItemAndAdvance wraps around category items in order`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val group = ReminderGroup(
      id = "rotate-test",
      name = "Breaks",
      items = listOf("One", "Two", "Three"),
      intervalValue = 15,
      intervalUnit = IntervalUnit.MINUTES,
    )
    ReminderStore.save(context, group)

    assertEquals("One", ReminderStore.popNextItemAndAdvance(context, group.id)?.second)
    assertEquals("Two", ReminderStore.popNextItemAndAdvance(context, group.id)?.second)
    assertEquals("Three", ReminderStore.popNextItemAndAdvance(context, group.id)?.second)
    assertEquals("One", ReminderStore.popNextItemAndAdvance(context, group.id)?.second)

    val persisted = ReminderStore.observeAll(context).first().first { it.id == group.id }
    assertEquals(1, persisted.currentIndex)
    assertNotNull(ReminderStore.setEnabled(context, group.id, false))
    ReminderStore.delete(context, group.id)
  }

  @Test
  fun `decode clamps sub-15 minute intervals`() {
    val raw = """
      [{"id":"x","name":"Stretch","items":["Stretch"],"intervalValue":5,"intervalUnit":"MINUTES","enabled":true,"currentIndex":0}]
    """.trimIndent()
    val decoded = ReminderStore.decode(raw)
    assertEquals(15, decoded.first().intervalValue)
    assertEquals(15L, decoded.first().intervalMinutes)
  }

  @Test
  fun `notes persist newest first without touching reminders`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val reminder = ReminderGroup(
      id = "keep-me",
      name = "Hydrate",
      items = listOf("Hydrate"),
      intervalValue = 60,
      intervalUnit = IntervalUnit.MINUTES,
    )
    ReminderStore.save(context, reminder)

    val older = Note(id = "n1", title = "First", body = "Line one\nLine two", updatedAt = 1_000L)
    val newer = Note(id = "n2", title = "Second", body = "Latest thought", updatedAt = 2_000L)
    ReminderStore.saveNote(context, older)
    Thread.sleep(5)
    ReminderStore.saveNote(context, newer)

    val notes = ReminderStore.observeNotes(context).first()
    assertEquals(2, notes.size)
    assertEquals("n2", notes[0].id)
    assertEquals("Line one", notes[1].previewLine())

    ReminderStore.deleteNote(context, "n2")
    assertEquals(1, ReminderStore.observeNotes(context).first().size)
    assertTrue(ReminderStore.observeAll(context).first().any { it.id == "keep-me" })

    ReminderStore.deleteNote(context, "n1")
    ReminderStore.delete(context, "keep-me")
  }
}
