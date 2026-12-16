package com.example.todolist.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.todolist.data.ai.AiAgent
import com.example.todolist.data.local.AppDatabase
import com.example.todolist.data.repository.TaskRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatMessage(val text: String, val fromUser: Boolean)

class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val agent = AiAgent(
        application,
        TaskRepository(AppDatabase.getDatabase(application).taskDao())
    )

    // Welcome message + the conversation saved from earlier sessions
    private val _messages = MutableStateFlow(
        listOf(ChatMessage("Hi! Tell me what to do with your tasks, e.g. \"Add buy milk tomorrow\".", false)) +
                agent.history().map { (isUser, text) -> ChatMessage(text, isUser) }
    )
    val messages: StateFlow<List<ChatMessage>> = _messages

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    fun send(text: String) {
        if (text.isBlank() || _isLoading.value) return
        _messages.update { it + ChatMessage(text.trim(), fromUser = true) }
        _isLoading.value = true

        viewModelScope.launch {
            val reply = agent.handle(text.trim())
            _messages.update { it + ChatMessage(reply, fromUser = false) }
            _isLoading.value = false
        }
    }
}