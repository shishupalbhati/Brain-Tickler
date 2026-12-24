package com.example

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Looper
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReminderSchedulingTest {

  private lateinit var app: Application
  private lateinit var context: Context
  private lateinit var workManager: WorkManager
  private lateinit var notificationManager: NotificationManager
  private val createdIds = mutableListOf<String>()

  @Before
  fun setUp() {
    app = ApplicationProvider.getApplicationContext()
    context = app
    Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    notificationManager = context.getSystemService(NotificationManager::class.java)
    notificationManager.cancelAll()

    val config = Configuration.Builder()
      .setMinimumLoggingLevel(Log.DEBUG)
      .setExecutor(SynchronousExecutor())
      .build()
    WorkManagerTestInitHelper.initializeTestWorkManager(context, config)
    workManager = WorkManager.getInstance(context)
    ReminderWorker.createNotificationChannel(context)
  }

  @After
  fun tearDown() = runBlocking {
    createdIds.forEach { id ->
      ReminderWorker.cancel(context, id)
      ReminderStore.delete(context, id)
    }
    createdIds.clear()
    notificationManager.cancelAll()
    Shadows.shadowOf(Looper.getMainLooper()).idle()
  }

  private fun track(group: ReminderGroup): ReminderGroup {
    createdIds.add(group.id)
    return group
  }

  private fun getUniqueWork(id: String): WorkInfo {
    val list = workManager.getWorkInfosForUniqueWork(ReminderWorker.workName(id)).get()
    assertEquals("Expected exactly one unique WorkInfo for $id", 1, list.size)
    return list.first()
  }

  private suspend fun currentStoredIndex(id: String): Int =
    ReminderStore.observeAll(context).first().first { it.id == id }.currentIndex

  private suspend fun awaitWorkerTurn(id: String, previousIndex: Int, trigger: (WorkInfo) -> Unit) {
    val infoBefore = getUniqueWork(id)
    trigger(infoBefore)

    // CoroutineWorker dispatches DataStore.edit on Dispatchers.IO, so wait briefly for completion.
    val deadline = System.currentTimeMillis() + 3_000L
    while (System.currentTimeMillis() < deadline) {
      Shadows.shadowOf(Looper.getMainLooper()).idle()
      val state = getUniqueWork(id).state
      val active = notificationManager.activeNotifications
      val nowIndex = currentStoredIndex(id)
      val indexChanged = nowIndex != previousIndex
      val singleItemGroup = ReminderStore.observeAll(context).first().first { it.id == id }.items.size == 1
      if (state == WorkInfo.State.ENQUEUED && active.isNotEmpty() && (indexChanged || singleItemGroup)) {
        return
      }
      withContext(Dispatchers.Default) { Thread.sleep(15) }
    }
    throw AssertionError("Timed out waiting for ReminderWorker turn for $id (previousIndex=$previousIndex)")
  }

  private suspend fun triggerInitial(id: String) {
    val prevIdx = currentStoredIndex(id)
    awaitWorkerTurn(id, prevIdx) { info ->
      WorkManagerTestInitHelper.getTestDriver(context)!!.setInitialDelayMet(info.id)
    }
  }

  private suspend fun triggerNextPeriod(id: String) {
    val prevIdx = currentStoredIndex(id)
    awaitWorkerTurn(id, prevIdx) { info ->
      WorkManagerTestInitHelper.getTestDriver(context)!!.setPeriodDelayMet(info.id)
    }
  }

  private fun latestNotificationText(): String {
    Shadows.shadowOf(Looper.getMainLooper()).idle()
    val active = notificationManager.activeNotifications
    assertEquals("Expected only 1 visible notification at a time", 1, active.size)
    assertEquals(ReminderWorker.NOTIFICATION_ID, active.first().id)
    return active.first().notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
  }

  @Test
  fun `periodic category cycles A B C A and replaces single notification`() = runTest {
    val category = track(
      ReminderGroup(
        id = "cat-abc-${System.nanoTime()}",
        name = "Focus",
        items = listOf("A", "B", "C"),
        intervalValue = 15,
        intervalUnit = IntervalUnit.MINUTES,
      )
    )
    ReminderStore.save(context, category)
    ReminderWorker.schedule(context, category, replaceExisting = true)

    val observed = mutableListOf<String>()

    triggerInitial(category.id)
    observed.add(latestNotificationText())
    assertEquals(WorkInfo.State.ENQUEUED, getUniqueWork(category.id).state)

    repeat(3) {
      triggerNextPeriod(category.id)
      observed.add(latestNotificationText())
      assertEquals(WorkInfo.State.ENQUEUED, getUniqueWork(category.id).state)
    }

    assertEquals(listOf("A", "B", "C", "A"), observed)
    assertEquals(1, currentStoredIndex(category.id))
  }

  @Test
  fun `category resumes sequence after simulated restart without resetting schedule`() = runTest {
    val category = track(
      ReminderGroup(
        id = "cat-restart-${System.nanoTime()}",
        name = "Posture",
        items = listOf("A", "B", "C"),
        intervalValue = 15,
        intervalUnit = IntervalUnit.MINUTES,
      )
    )
    ReminderStore.save(context, category)
    ReminderWorker.schedule(context, category, replaceExisting = true)

    triggerInitial(category.id)
    assertEquals("A", latestNotificationText())
    triggerNextPeriod(category.id)
    assertEquals("B", latestNotificationText())

    val persistedAfterTwo = ReminderStore.observeAll(context).first().first { it.id == category.id }
    assertEquals(2, persistedAfterTwo.currentIndex)
    val originalWorkId = getUniqueWork(category.id).id

    // Simulate opening the app again with KEEP policy — must not cancel or reset the existing schedule.
    ReminderWorker.schedule(context, persistedAfterTwo, replaceExisting = false)
    assertEquals(originalWorkId, getUniqueWork(category.id).id)

    // Verify raw JSON decode round-trip preserves exact position across restarts.
    val decoded = ReminderStore.decode(ReminderStore.encode(listOf(persistedAfterTwo))).first()
    assertEquals(2, decoded.currentIndex)

    triggerNextPeriod(category.id)
    assertEquals("C", latestNotificationText())
    triggerNextPeriod(category.id)
    assertEquals("A", latestNotificationText())
  }

  @Test
  fun `two active categories keep separate schedules while sharing one notification id`() = runTest {
    val cat1 = track(
      ReminderGroup(
        id = "cat-one-${System.nanoTime()}",
        name = "Breath",
        items = listOf("A", "B"),
        intervalValue = 15,
        intervalUnit = IntervalUnit.MINUTES,
      )
    )
    val cat2 = track(
      ReminderGroup(
        id = "cat-two-${System.nanoTime()}",
        name = "Eyes",
        items = listOf("X", "Y"),
        intervalValue = 30,
        intervalUnit = IntervalUnit.MINUTES,
      )
    )

    ReminderStore.save(context, cat1)
    ReminderStore.save(context, cat2)
    ReminderWorker.schedule(context, cat1, replaceExisting = true)
    ReminderWorker.schedule(context, cat2, replaceExisting = true)

    val workId1 = getUniqueWork(cat1.id).id
    val workId2 = getUniqueWork(cat2.id).id
    assertNotEquals(workId1, workId2)

    triggerInitial(cat1.id)
    assertEquals("A", latestNotificationText())
    assertEquals(WorkInfo.State.ENQUEUED, getUniqueWork(cat2.id).state)
    assertEquals(workId2, getUniqueWork(cat2.id).id)

    triggerInitial(cat2.id)
    assertEquals("X", latestNotificationText())
    assertEquals(WorkInfo.State.ENQUEUED, getUniqueWork(cat1.id).state)
    assertEquals(workId1, getUniqueWork(cat1.id).id)

    triggerNextPeriod(cat1.id)
    assertEquals("B", latestNotificationText())
    assertEquals(WorkInfo.State.ENQUEUED, getUniqueWork(cat2.id).state)

    triggerNextPeriod(cat2.id)
    assertEquals("Y", latestNotificationText())
    assertEquals(WorkInfo.State.ENQUEUED, getUniqueWork(cat1.id).state)
  }

  @Test
  fun `adding deleting and editing items preserves latest position and active schedule`() = runTest {
    val category = track(
      ReminderGroup(
        id = "cat-edit-${System.nanoTime()}",
        name = "Stretch",
        items = listOf("A", "B", "C"),
        intervalValue = 15,
        intervalUnit = IntervalUnit.MINUTES,
      )
    )
    ReminderStore.save(context, category)
    ReminderWorker.schedule(context, category, replaceExisting = true)
    val originalWorkId = getUniqueWork(category.id).id

    // Trigger A -> stored currentIndex is now 1 (B).
    triggerInitial(category.id)
    assertEquals("A", latestNotificationText())

    // Simulate editing while holding stale currentIndex = 0 and adding D (same interval).
    val staleEditAddD = category.copy(
      name = "Stretch+",
      items = listOf("A", "B", "C", "D"),
      currentIndex = 0,
    )
    val (prev, saved) = ReminderStore.save(context, staleEditAddD)
    assertEquals(1, saved.currentIndex)
    val needsReschedule = prev == null ||
      prev.intervalMinutes != saved.intervalMinutes ||
      prev.enabled != saved.enabled
    assertTrue("Editing items/name alone should not reschedule", !needsReschedule)
    ReminderWorker.schedule(context, saved, replaceExisting = needsReschedule)

    assertEquals(originalWorkId, getUniqueWork(category.id).id)

    val afterAdd = mutableListOf<String>()
    repeat(4) {
      triggerNextPeriod(category.id)
      afterAdd.add(latestNotificationText())
    }
    assertEquals(listOf("B", "C", "D", "A"), afterAdd)

    // Delete items down to 2 items [A, C] when currentIndex is 1 -> wraps safely and stays alive.
    val shrunk = saved.copy(items = listOf("A", "C"))
    val (prev2, saved2) = ReminderStore.save(context, shrunk)
    ReminderWorker.schedule(
      context,
      saved2,
      replaceExisting = prev2 == null ||
        prev2.intervalMinutes != saved2.intervalMinutes ||
        prev2.enabled != saved2.enabled,
    )
    assertEquals(originalWorkId, getUniqueWork(category.id).id)

    triggerNextPeriod(category.id)
    assertEquals("C", latestNotificationText())
    triggerNextPeriod(category.id)
    assertEquals("A", latestNotificationText())
  }

  @Test
  fun `turning category off cancels only that category and turning on resumes position`() = runTest {
    val cat1 = track(
      ReminderGroup(
        id = "cat-toggle-${System.nanoTime()}",
        name = "Mindful",
        items = listOf("A", "B", "C"),
        intervalValue = 15,
        intervalUnit = IntervalUnit.MINUTES,
      )
    )
    val cat2 = track(
      ReminderGroup(
        id = "cat-other-${System.nanoTime()}",
        name = "Water",
        items = listOf("Sip"),
        intervalValue = 15,
        intervalUnit = IntervalUnit.MINUTES,
      )
    )
    ReminderStore.save(context, cat1)
    ReminderStore.save(context, cat2)
    ReminderWorker.schedule(context, cat1, replaceExisting = true)
    ReminderWorker.schedule(context, cat2, replaceExisting = true)

    triggerInitial(cat1.id)
    assertEquals("A", latestNotificationText())

    // Turn off cat1 only.
    val (_, disabledCat1) = ReminderStore.setEnabled(context, cat1.id, false)!!
    ReminderWorker.schedule(context, disabledCat1, replaceExisting = true)
    assertEquals(WorkInfo.State.CANCELLED, getUniqueWork(cat1.id).state)
    assertEquals(WorkInfo.State.ENQUEUED, getUniqueWork(cat2.id).state)

    // Cat2 continues working normally.
    triggerInitial(cat2.id)
    assertEquals("Sip", latestNotificationText())

    // Turn cat1 back on -> resumes at B, then C.
    val (_, reenabledCat1) = ReminderStore.setEnabled(context, cat1.id, true)!!
    ReminderWorker.schedule(context, reenabledCat1, replaceExisting = true)
    assertEquals(WorkInfo.State.ENQUEUED, getUniqueWork(cat1.id).state)

    triggerInitial(cat1.id)
    assertEquals("B", latestNotificationText())
    triggerNextPeriod(cat1.id)
    assertEquals("C", latestNotificationText())
  }
}
