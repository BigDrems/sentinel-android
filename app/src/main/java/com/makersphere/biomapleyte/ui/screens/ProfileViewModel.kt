package com.makersphere.biomapleyte.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.makersphere.biomapleyte.SentinelApplication
import com.makersphere.biomapleyte.data.local.DraftRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/** Gives the Profile screen its real numbers. For now only the Draft count. */
class ProfileViewModel(repository: DraftRepository) : ViewModel() {

    /** The number of Drafts on this phone; null until the database first answers. */
    val draftCount: StateFlow<Int?> = repository.draftCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as SentinelApplication
                ProfileViewModel(app.draftRepository)
            }
        }
    }
}
