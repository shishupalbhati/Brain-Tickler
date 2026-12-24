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

  fun save(group: ReminderGroup) {
    viewModelScope.launch {
      ReminderStore.save(appContext, group)
      ReminderWorker.schedule(appContext, group)
    }
  }

  fun setEnabled(id: String, enabled: Boolean) {
    viewModelScope.launch {
      val updated = ReminderStore.setEnabled(appContext, id, enabled)
      if (updated != null) {
        ReminderWorker.schedule(appContext, updated)
      }
    }
  }

  fun delete(id: String) {
    viewModelScope.launch {
      ReminderWorker.cancel(appContext, id)
      ReminderStore.delete(appContext, id)
    }
  }
}
