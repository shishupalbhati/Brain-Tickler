package com.example

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ReminderViewModel(application: Application) : AndroidViewModel(application) {

  private val appContext = application.applicationContext

  val reminders: StateFlow<List<ReminderGroup>> =
    ReminderStore.observeAll(appContext).stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = emptyList(),
    )

  val notes: StateFlow<List<Note>> =
    ReminderStore.observeNotes(appContext).stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = emptyList(),
    )

  fun save(group: ReminderGroup) {
    viewModelScope.launch {
      val (previous, saved) = ReminderStore.save(appContext, group)
      val needsReschedule = previous == null ||
        previous.intervalMinutes != saved.intervalMinutes ||
        previous.enabled != saved.enabled
      ReminderWorker.schedule(appContext, saved, replaceExisting = needsReschedule)
    }
  }

  fun setEnabled(id: String, enabled: Boolean) {
    viewModelScope.launch {
      val result = ReminderStore.setEnabled(appContext, id, enabled) ?: return@launch
      val (previousEnabled, updated) = result
      if (previousEnabled != updated.enabled) {
        ReminderWorker.schedule(appContext, updated, replaceExisting = true)
      }
    }
  }

  fun delete(id: String) {
    viewModelScope.launch {
      ReminderWorker.cancel(appContext, id)
      ReminderStore.delete(appContext, id)
    }
  }

  fun saveNote(note: Note) {
    viewModelScope.launch {
      ReminderStore.saveNote(appContext, note)
    }
  }

  fun deleteNote(id: String) {
    viewModelScope.launch {
      ReminderStore.deleteNote(appContext, id)
    }
  }
}
