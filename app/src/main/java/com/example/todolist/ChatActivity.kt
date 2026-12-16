package com.example.todolist

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.todolist.ui.chat.ChatScreen
import com.example.todolist.ui.settings.SettingsViewModel
import com.example.todolist.ui.theme.ToDoListTheme
import com.example.todolist.viewmodel.ChatViewModel

class ChatActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settingsViewModel: SettingsViewModel = viewModel()
            val settings by settingsViewModel.settings.collectAsStateWithLifecycle()
            val chatViewModel: ChatViewModel = viewModel()

            ToDoListTheme(darkTheme = settings.darkMode) {
                ChatScreen(viewModel = chatViewModel, onBack = { finish() })
            }
        }
    }
}