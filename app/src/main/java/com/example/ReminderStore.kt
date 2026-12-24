package com.example

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

val Context.reminderDataStore: DataStore<Preferences> by preferencesDataStore(name = "nudge_reminders")

private val REMINDERS_JSON_KEY = stringPreferencesKey("reminders_json")

enum class IntervalUnit {
  MINUTES,
  HOURS,
  DAYS;

  fun toMinutes(value: Int): Long = when (this) {
    MINUTES -> value.toLong()
    HOURS -> value.toLong() * 60L
    DAYS -> value.toLong() * 60L * 24L
  }

  companion object {
    fun fromName(name: String): IntervalUnit =
      entries.firstOrNull { it.name == name } ?: MINUTES
  }
}

/**
 * Unified model: a single reminder is simply a ReminderGroup with exactly one item.
 */
data class ReminderGroup(
  val id: String = UUID.randomUUID().toString(),
  val name: String,
  val items: List<String>,
  val intervalValue: Int,
  val intervalUnit: IntervalUnit,
  val enabled: Boolean = true,
  val currentIndex: Int = 0,
) {
  val isSingle: Boolean get() = items.size <= 1

  val intervalMinutes: Long
    get() = intervalUnit.toMinutes(intervalValue).coerceAtLeast(MIN_INTERVAL_MINUTES)

  fun normalizedIndex(): Int =
    if (items.isEmpty()) 0 else ((currentIndex % items.size) + items.size) % items.size

  fun formattedFrequency(): String {
    val unitLabel = when (intervalUnit) {
      IntervalUnit.MINUTES -> "min"
      IntervalUnit.HOURS -> if (intervalValue == 1) "hour" else "hours"
      IntervalUnit.DAYS -> if (intervalValue == 1) "day" else "days"
    }
    return "Every $intervalValue $unitLabel"
  }

  companion object {
    const val MIN_INTERVAL_MINUTES = 15L
  }
}

object ReminderStore {

  fun observeAll(context: Context): Flow<List<ReminderGroup>> =
    context.reminderDataStore.data.map { prefs ->
      decode(prefs[REMINDERS_JSON_KEY])
    }

  suspend fun save(context: Context, group: ReminderGroup) {
    context.reminderDataStore.edit { prefs ->
      val current = decode(prefs[REMINDERS_JSON_KEY]).toMutableList()
      val existingIdx = current.indexOfFirst { it.id == group.id }
      if (existingIdx >= 0) {
        current[existingIdx] = group.copy(currentIndex = group.normalizedIndex())
      } else {
        current.add(group.copy(currentIndex = 0))
      }
      prefs[REMINDERS_JSON_KEY] = encode(current)
    }
  }

  suspend fun delete(context: Context, id: String) {
    context.reminderDataStore.edit { prefs ->
      val updated = decode(prefs[REMINDERS_JSON_KEY]).filterNot { it.id == id }
      prefs[REMINDERS_JSON_KEY] = encode(updated)
    }
  }

  suspend fun setEnabled(context: Context, id: String, enabled: Boolean): ReminderGroup? {
    var updatedGroup: ReminderGroup? = null
    context.reminderDataStore.edit { prefs ->
      val current = decode(prefs[REMINDERS_JSON_KEY]).toMutableList()
      val idx = current.indexOfFirst { it.id == id }
      if (idx >= 0) {
        val next = current[idx].copy(enabled = enabled)
        current[idx] = next
        updatedGroup = next
        prefs[REMINDERS_JSON_KEY] = encode(current)
      }
    }
    return updatedGroup
  }

  /**
   * Atomically reads the next item in order for [id] and advances its stored position,
   * wrapping back to index 0 after the last item.
   */
  suspend fun popNextItemAndAdvance(
    context: Context,
    id: String,
  ): Pair<ReminderGroup, String>? {
    var result: Pair<ReminderGroup, String>? = null
    context.reminderDataStore.edit { prefs ->
      val current = decode(prefs[REMINDERS_JSON_KEY]).toMutableList()
      val idx = current.indexOfFirst { it.id == id }
      if (idx < 0) return@edit

      val group = current[idx]
      if (!group.enabled || group.items.isEmpty()) return@edit

      val showIndex = group.normalizedIndex()
      val text = group.items[showIndex]
      val nextIndex = (showIndex + 1) % group.items.size
      val updated = group.copy(currentIndex = nextIndex)
      current[idx] = updated
      prefs[REMINDERS_JSON_KEY] = encode(current)
      result = updated to text
    }
    return result
  }

  internal fun encode(groups: List<ReminderGroup>): String {
    val array = JSONArray()
    groups.forEach { group ->
      val obj = JSONObject().apply {
        put("id", group.id)
        put("name", group.name)
        put("intervalValue", group.intervalValue)
        put("intervalUnit", group.intervalUnit.name)
        put("enabled", group.enabled)
        put("currentIndex", group.normalizedIndex())
        put("items", JSONArray(group.items))
      }
      array.put(obj)
    }
    return array.toString()
  }

  internal fun decode(rawJson: String?): List<ReminderGroup> {
    if (rawJson.isNullOrBlank()) return emptyList()
    return try {
      val array = JSONArray(rawJson)
      buildList {
        for (i in 0 until array.length()) {
          val obj = array.optJSONObject(i) ?: continue
          val id = obj.optString("id").ifBlank { continue }
          val name = obj.optString("name").trim()
          val itemsArray = obj.optJSONArray("items") ?: JSONArray()
          val items = buildList {
            for (j in 0 until itemsArray.length()) {
              val text = itemsArray.optString(j).trim()
              if (text.isNotEmpty()) add(text)
            }
          }
          if (items.isEmpty()) continue
          val resolvedName = name.ifBlank { items.first() }
          val unit = IntervalUnit.fromName(obj.optString("intervalUnit"))
          val rawValue = obj.optInt("intervalValue", 15).coerceAtLeast(1)
          val safeValue = if (unit == IntervalUnit.MINUTES) rawValue.coerceAtLeast(15) else rawValue
          add(
            ReminderGroup(
              id = id,
              name = resolvedName,
              items = items,
              intervalValue = safeValue,
              intervalUnit = unit,
              enabled = obj.optBoolean("enabled", true),
              currentIndex = obj.optInt("currentIndex", 0),
            )
          )
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }
}
