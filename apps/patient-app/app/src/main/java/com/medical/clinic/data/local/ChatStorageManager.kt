package com.medical.clinic.data.local

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.medical.clinic.data.api.ChatMessage
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * مدير تخزين واسترجاع سجل رسائل الدردشة محلياً
 * يطبّق مدة إخفاء الرسائل القادمة من إعدادات الأدمن ديناميكياً.
 */
object ChatStorageManager {

    private const val PREFS_NAME = "tabeebak_chat_storage"
    private const val KEY_PREFIX_MSGS = "chat_msgs_conv_"
    private const val KEY_RETENTION_HOURS = "admin_retention_hours"
    private const val DEFAULT_RETENTION_HOURS = 48

    private val gson = Gson()

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun setRetentionHours(context: Context, hours: Int) {
        getPrefs(context).edit().putInt(KEY_RETENTION_HOURS, hours).apply()
    }

    fun getRetentionHours(context: Context): Int {
        return getPrefs(context).getInt(KEY_RETENTION_HOURS, DEFAULT_RETENTION_HOURS)
    }

    fun isConversationVisible(context: Context, lastMessageAt: String?): Boolean {
        val hours = getRetentionHours(context)
        if (hours <= 0) return true
        return lastMessageAt.isNullOrBlank() || isRecent(lastMessageAt, hours)
    }

    fun isConversationVisible(lastMessageAt: String?): Boolean =
        lastMessageAt.isNullOrBlank() || isRecent(lastMessageAt, DEFAULT_RETENTION_HOURS)

    fun saveMessages(context: Context, conversationId: Int, messages: List<ChatMessage>) {
        if (conversationId <= 0) return
        val filtered = filterRecentMessages(context, messages)
        val json = gson.toJson(filtered)
        getPrefs(context).edit().putString("$KEY_PREFIX_MSGS$conversationId", json).apply()
    }

    fun getMessages(context: Context, conversationId: Int): List<ChatMessage> {
        if (conversationId <= 0) return emptyList()
        val json = getPrefs(context).getString("$KEY_PREFIX_MSGS$conversationId", null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<ChatMessage>>() {}.type
            val list: List<ChatMessage> = gson.fromJson(json, type) ?: emptyList()
            val recentMessages = filterRecentMessages(context, list)
            if (recentMessages.size != list.size) {
                saveMessages(context, conversationId, recentMessages)
            }
            recentMessages
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun addMessage(context: Context, conversationId: Int, message: ChatMessage) {
        if (conversationId <= 0) return
        val current = getMessages(context, conversationId).toMutableList()
        val exists = current.any { it.id > 0 && it.id == message.id }
        if (!exists) {
            current.add(message)
            saveMessages(context, conversationId, current)
        }
    }

    fun filterRecentMessages(context: Context, messages: List<ChatMessage>): List<ChatMessage> {
        val hours = getRetentionHours(context)
        if (hours <= 0) return messages
        return messages.filter { msg -> isRecent(msg.created_at, hours) }
    }

    fun filterRecentMessages(messages: List<ChatMessage>): List<ChatMessage> {
        return messages.filter { msg -> isRecent(msg.created_at, DEFAULT_RETENTION_HOURS) }
    }

    fun getRetentionDisplayText(hours: Int = DEFAULT_RETENTION_HOURS): String {
        return when {
            hours <= 0 -> "الرسائل محفوظة"
            hours == 1 -> "تختفي الرسائل بعد ساعة"
            hours == 2 -> "تختفي الرسائل بعد ساعتين"
            hours == 24 -> "تختفي الرسائل بعد 24 ساعة"
            hours == 48 -> "تختفي الرسائل بعد 48 ساعة"
            hours % 24 == 0 -> "تختفي الرسائل بعد ${hours / 24} أيام"
            else -> "تختفي الرسائل بعد $hours ساعة"
        }
    }

    private fun isRecent(timestamp: String, retentionHours: Int): Boolean {
        val messageTime = parseTimestamp(timestamp) ?: return false
        val retentionMillis = retentionHours.toLong() * 60L * 60L * 1000L
        return messageTime >= System.currentTimeMillis() - retentionMillis
    }

    private fun parseTimestamp(timestamp: String): Long? {
        val formats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd HH:mm:ss"
        )

        for (pattern in formats) {
            val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                if (!pattern.contains("XXX")) {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
            }
            val pos = ParsePosition(0)
            val date = sdf.parse(timestamp.trim(), pos)
            if (date != null && pos.index == timestamp.trim().length) {
                return date.time
            }
        }
        return null
    }
}
