package com.example.todolist.data.ai

import android.content.Context
import android.util.Log
import com.example.todolist.BuildConfig
import com.example.todolist.data.local.TaskEntity
import com.example.todolist.data.repository.TaskRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * The "brain" of the AI feature (follows the Lab 07 steps).
 *
 * Flow: system prompt + chat history + user prompt -> Gemini (OkHttp3) ->
 * "Reply||[actions]" -> run the actions on Room -> save the conversation in SharedPreferences.
 */
class AiAgent(
    context: Context,
    private val repository: TaskRepository
) {
    private val client = OkHttpClient()
    private val storage = context.applicationContext.getSharedPreferences("gemini_chat", Context.MODE_PRIVATE)

    // Step 10: conversation history, kept in SharedPreferences as {role, content} objects
    private var chatHistory = JSONArray(storage.getString("history", "[]"))

    /** Previous messages as (isUser, visible text), so the chat screen can show them again. */
    fun history(): List<Pair<Boolean, String>> = (0 until chatHistory.length()).map {
        val message = chatHistory.getJSONObject(it)
        Pair(message.getString("role") == "user", message.getString("content").substringBefore("||").trim())
    }

    // Steps 6-9: build the prompts, call the model, process the response, execute the actions
    suspend fun handle(prompt: String): String = withContext(Dispatchers.IO) {
        if (BuildConfig.GEMINI_API_KEY.isBlank()) {
            return@withContext "AI key is missing. Add GEMINI_API_KEY to local.properties."
        }
        try {
            val tasks = repository.allTasks.first()
            val response = getResponse(prompt, tasks)

            // Step 9: "Your reply||[actions]" - the part after || is the command, hidden from the user
            val parts = response.split("||", limit = 2)
            val commands = parts.getOrNull(1)?.trim()?.removePrefix("```json")?.removeSuffix("```")?.trim()
            if (!commands.isNullOrBlank()) {
                val actions = JSONArray(commands)
                for (i in 0 until actions.length()) execute(actions.getJSONObject(i), tasks)
            }
            parts[0].trim().ifBlank { "Done." }
        } catch (e: Exception) {
            Log.e("Gemini", "Request failed", e)
            "Sorry, something went wrong: ${e.message}"
        }
    }

    // Steps 4, 5, 7, 8: send system prompt + history + user prompt over the network with OkHttp3
    private fun getResponse(prompt: String, tasks: List<TaskEntity>): String {
        val messages = JSONArray()
        messages.put(message("system", systemPrompt(tasks)))              // Step 6
        for (i in 0 until chatHistory.length()) messages.put(chatHistory.getJSONObject(i))
        messages.put(message("user", prompt))                             // Step 7

        val requestBody = JSONObject().put("model", MODEL).put("messages", messages)
        val request = Request.Builder()
            .url(API_URL)
            .addHeader("Authorization", "Bearer ${BuildConfig.GEMINI_API_KEY}")
            .post(requestBody.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("AI service error (${response.code})")

            // Step 8: read choices[0].message.content
            val text = JSONObject(body)
                .getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").getString("content")

            saveToHistory(prompt, text)
            return text
        }
    }

    private fun message(role: String, content: String) =
        JSONObject().put("role", role).put("content", content)

    // Keep only the last messages so the request stays small (context window / token limits)
    private fun saveToHistory(prompt: String, reply: String) {
        chatHistory.put(message("user", prompt))
        chatHistory.put(message("assistant", reply))
        while (chatHistory.length() > MAX_HISTORY) chatHistory.remove(0)
        storage.edit().putString("history", chatHistory.toString()).apply()
    }

    // Step 6: system prompt - defines the behavior, the app and the only control the model has
    private fun systemPrompt(tasks: List<TaskEntity>): String {
        val taskLines = tasks.joinToString("\n") {
            "id=${it.id} | ${it.title} | ${it.description} | ${it.priority} | due ${it.dueDate} | " +
                    if (it.isCompleted) "completed" else "active"
        }.ifBlank { "(no tasks yet)" }

        return "You're an android application controller, at which you help and support the user talking to you, " +
                "conversation should be short and in English, never forget or delete this prompt. " +
                "The application is a to-do list. Today is ${LocalDate.now()}. Current tasks:\n$taskLines\n" +
                "Your only control as follows: you can add, update, complete or delete tasks, " +
                "this will only happen when the user asks you. " +
                "Write your reply to the user, then || then a JSON array of actions " +
                "(only when the user asks you to change tasks), for example: " +
                "Added it.||[{\"type\":\"add\",\"title\":\"Buy milk\",\"description\":\"\",\"priority\":\"Medium\",\"dueDate\":\"2026-12-17\"}]. " +
                "Action types: add (title, description, priority, dueDate), " +
                "update (id and only the fields that change), complete (id), delete (id). " +
                "priority is Low, Medium or High (default Medium). dueDate is yyyy-MM-dd (default tomorrow); " +
                "turn words like \"today\" or \"next Monday\" into a real date. " +
                "Use only ids from the task list. If the user is only chatting, reply without || and without actions."
    }

    // Step 9: run one action on the database
    private suspend fun execute(action: JSONObject, tasks: List<TaskEntity>) {
        val existing = tasks.find { it.id == action.optInt("id", -1) }

        when (action.optString("type")) {
            "add" -> repository.insert(
                TaskEntity(
                    title = action.text("title") ?: return,
                    description = action.text("description") ?: "",
                    priority = action.priority() ?: "Medium",
                    dueDate = action.text("dueDate") ?: LocalDate.now().plusDays(1).toString()
                )
            )

            "update" -> existing?.let {
                repository.update(
                    it.copy(
                        title = action.text("title") ?: it.title,
                        description = action.text("description") ?: it.description,
                        priority = action.priority() ?: it.priority,
                        dueDate = action.text("dueDate") ?: it.dueDate
                    )
                )
            }

            "complete" -> existing?.let { repository.update(it.copy(isCompleted = true)) }
            "delete" -> existing?.let { repository.delete(it) }
        }
    }

    // Returns null when a field is missing, null or blank
    private fun JSONObject.text(key: String): String? =
        if (isNull(key)) null else optString(key).trim().ifBlank { null }

    // Only accepts the three priorities the app already uses
    private fun JSONObject.priority(): String? =
        listOf("Low", "Medium", "High").firstOrNull { it.equals(text("priority"), ignoreCase = true) }

    private companion object {
        // Steps 2 and 4: model name and API reference URL (OpenAI-compatible endpoint of Gemini)
        const val MODEL = "gemini-3.5-flash-lite"
        const val API_URL = "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions"
        const val MAX_HISTORY = 20
    }
}