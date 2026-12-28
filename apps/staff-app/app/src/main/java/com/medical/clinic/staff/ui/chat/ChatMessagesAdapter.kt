package com.medical.clinic.staff.ui.chat

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.medical.clinic.staff.R
import com.medical.clinic.staff.data.models.ChatMessage
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class ChatMessagesAdapter(
    private val patientName: String = "المريض"
) : RecyclerView.Adapter<ChatMessagesAdapter.MessageViewHolder>() {

    private val messages = mutableListOf<ChatMessage>()

    fun setMessages(newMessages: List<ChatMessage>) {
        messages.clear()
        messages.addAll(newMessages.filter { ChatRetentionUtils.isRecent(it.createdAt) })
        notifyDataSetChanged()
    }

    fun addMessage(message: ChatMessage) {
        if (!ChatRetentionUtils.isRecent(message.createdAt)) return
        messages.add(message)
        notifyItemInserted(messages.size - 1)
    }

    fun removeExpiredMessages() {
        val now = System.currentTimeMillis()
        val expiredIndexes = messages.indices.filterNot { index ->
            ChatRetentionUtils.isRecent(messages[index].createdAt, now)
        }
        expiredIndexes.asReversed().forEach { index ->
            messages.removeAt(index)
            notifyItemRemoved(index)
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MessageViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_chat_message, parent, false)
        return MessageViewHolder(view)
    }

    override fun onBindViewHolder(holder: MessageViewHolder, position: Int) {
        holder.bind(messages[position])
    }

    override fun getItemCount(): Int = messages.size

    inner class MessageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val layoutSent: LinearLayout = itemView.findViewById(R.id.layoutSentMessage)
        private val tvSentText: TextView = itemView.findViewById(R.id.tvSentText)
        private val tvSentTime: TextView = itemView.findViewById(R.id.tvSentTime)

        private val layoutReceived: LinearLayout = itemView.findViewById(R.id.layoutReceivedMessage)
        private val tvReceivedSender: TextView = itemView.findViewById(R.id.tvReceivedSender)
        private val tvReceivedText: TextView = itemView.findViewById(R.id.tvReceivedText)
        private val tvReceivedTime: TextView = itemView.findViewById(R.id.tvReceivedTime)

        fun bind(msg: ChatMessage) {
            val isSentByMe = msg.senderType == "doctor" || msg.senderType == "secretary"
            val formattedTime = formatTime(msg.createdAt)

            if (isSentByMe) {
                layoutSent.visibility = View.VISIBLE
                layoutReceived.visibility = View.GONE
                tvSentText.text = msg.messageText
                tvSentTime.text = formattedTime
                bindAttachmentClick(layoutSent, msg.attachmentUrl)
            } else {
                layoutSent.visibility = View.GONE
                layoutReceived.visibility = View.VISIBLE
                tvReceivedText.text = msg.messageText
                tvReceivedTime.text = formattedTime
                tvReceivedSender.text = patientName
                bindAttachmentClick(layoutReceived, msg.attachmentUrl)
            }
        }

        private fun bindAttachmentClick(container: View, rawUrl: String?) {
            if (!rawUrl.isNullOrBlank()) {
                container.isClickable = true
                container.setOnClickListener {
                    val fullUrl = if (rawUrl.startsWith("http")) rawUrl else "https://tabeebak-admin-phi.vercel.app$rawUrl"
                    try {
                        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(fullUrl))
                        container.context.startActivity(intent)
                    } catch (_: Exception) {
                        android.widget.Toast.makeText(container.context, "تعذر فتح المرفق", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            } else {
                container.setOnClickListener(null)
                container.isClickable = false
            }
        }

        private fun formatTime(dateStr: String?): String {
            if (dateStr.isNullOrBlank()) return ""
            return try {
                val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
                inputFormat.timeZone = TimeZone.getTimeZone("UTC")
                val date = inputFormat.parse(dateStr)
                if (date != null) {
                    val outputFormat = SimpleDateFormat("h:mm a", Locale.forLanguageTag("ar"))
                    outputFormat.format(date)
                } else {
                    dateStr.takeLast(8)
                }
            } catch (e: Exception) {
                try {
                    val inputFormat2 = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                    val date2 = inputFormat2.parse(dateStr)
                    if (date2 != null) {
                        val outputFormat = SimpleDateFormat("h:mm a", Locale.forLanguageTag("ar"))
                        outputFormat.format(date2)
                    } else {
                        ""
                    }
                } catch (e2: Exception) {
                    ""
                }
            }
        }
    }
}
