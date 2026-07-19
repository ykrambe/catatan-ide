package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.database.AppDatabase
import com.example.data.model.Idea
import com.example.data.repository.IdeaRepository
import com.example.reminder.ReminderManager
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class IdeaViewModel(private val repository: IdeaRepository) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow("Semua")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    private val _editingIdea = MutableStateFlow<Idea?>(null)
    val editingIdea: StateFlow<Idea?> = _editingIdea.asStateFlow()

    private val _showAddEditDialog = MutableStateFlow(false)
    val showAddEditDialog: StateFlow<Boolean> = _showAddEditDialog.asStateFlow()

    // Default static categories in Indonesian
    val defaultCategories = listOf("Inspirasi", "Kerja", "Pribadi", "Kreatif", "Belajar", "Lainnya")

    // Dynamically retrieve all unique categories written by the user and combine them with defaults
    val categories: StateFlow<List<String>> = repository.allIdeas
        .map { ideas ->
            val dynamic = ideas.map { it.category }.filter { it.isNotBlank() && it !in defaultCategories }.distinct()
            listOf("Semua") + defaultCategories + dynamic
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = listOf("Semua") + defaultCategories
        )

    // Reactively filter ideas by category and search query
    val filteredIdeas: StateFlow<List<Idea>> = combine(
        repository.allIdeas,
        _searchQuery,
        _selectedCategory
    ) { ideas, query, category ->
        ideas.filter { idea ->
            val matchesQuery = idea.title.contains(query, ignoreCase = true) ||
                    idea.content.contains(query, ignoreCase = true)
            val matchesCategory = category == "Semua" || idea.category.equals(category, ignoreCase = true)
            matchesQuery && matchesCategory
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSelectedCategory(category: String) {
        _selectedCategory.value = category
    }

    fun openAddDialog() {
        _editingIdea.value = null
        _showAddEditDialog.value = true
    }

    fun openEditDialog(idea: Idea) {
        _editingIdea.value = idea
        _showAddEditDialog.value = true
    }

    fun closeDialog() {
        _showAddEditDialog.value = false
        _editingIdea.value = null
    }

    fun saveIdea(
        context: Context,
        title: String,
        content: String,
        category: String,
        reminderTime: Long? = null
    ) {
        viewModelScope.launch {
            val trimmedTitle = title.trim()
            val trimmedContent = content.trim()
            val trimmedCategory = if (category.trim().isBlank()) "Lainnya" else category.trim()

            val currentEditing = _editingIdea.value
            val isNew = currentEditing == null

            val ideaToSave = if (isNew) {
                Idea(
                    title = trimmedTitle,
                    content = trimmedContent,
                    category = trimmedCategory,
                    reminderTime = reminderTime,
                    isReminderActive = reminderTime != null && reminderTime > System.currentTimeMillis()
                )
            } else {
                currentEditing!!.copy(
                    title = trimmedTitle,
                    content = trimmedContent,
                    category = trimmedCategory,
                    reminderTime = reminderTime,
                    isReminderActive = reminderTime != null && reminderTime > System.currentTimeMillis()
                )
            }

            val savedId = if (isNew) {
                repository.insertIdea(ideaToSave).toInt()
            } else {
                repository.updateIdea(ideaToSave)
                ideaToSave.id
            }

            // Always clear preceding alarms for safety
            ReminderManager.cancelReminder(context, savedId)

            // Schedule a new one if specified and active
            if (reminderTime != null && reminderTime > System.currentTimeMillis()) {
                ReminderManager.scheduleReminder(
                    context = context,
                    ideaId = savedId,
                    title = trimmedTitle,
                    content = trimmedContent,
                    triggerTimeMs = reminderTime
                )
            }
            
            closeDialog()
        }
    }

    fun deleteIdea(context: Context, idea: Idea) {
        viewModelScope.launch {
            ReminderManager.cancelReminder(context, idea.id)
            repository.deleteIdea(idea)
        }
    }

    fun toggleReminderActive(context: Context, idea: Idea) {
        viewModelScope.launch {
            val newStatus = !idea.isReminderActive
            val updatedIdea = idea.copy(isReminderActive = newStatus)
            repository.updateIdea(updatedIdea)

            if (newStatus) {
                val reminderTime = idea.reminderTime
                if (reminderTime != null && reminderTime > System.currentTimeMillis()) {
                    ReminderManager.scheduleReminder(
                        context = context,
                        ideaId = idea.id,
                        title = idea.title,
                        content = idea.content,
                        triggerTimeMs = reminderTime
                    )
                }
            } else {
                ReminderManager.cancelReminder(context, idea.id)
            }
        }
    }

    companion object {
        fun provideFactory(context: Context): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val database = AppDatabase.getDatabase(context.applicationContext)
                val repository = IdeaRepository(database.ideaDao())
                return IdeaViewModel(repository) as T
            }
        }
    }
}
