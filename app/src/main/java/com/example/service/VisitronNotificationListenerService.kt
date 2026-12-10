package com.example.service

import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import com.example.ai.AutoReplyGuard
import com.example.ai.PersonalStyleEngine
import com.example.ai.VisitronAiEngine
import com.example.ai.configureAppCheck
import com.example.data.local.SettingsDataStore
import com.example.model.AutoReplyRecord
import com.example.model.IncomingNotificationPreview
import com.example.model.MessagingChannel
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "VisitronNotifService"

private data class ActiveReplyAction(
    val preview: IncomingNotificationPreview,
    val replyAction: Notification.Action?,
    val remoteInput: RemoteInput?
)

/**
 * In-memory notification bridge connecting system notifications from WhatsApp, Instagram DM,
 * SMS Messages, and Gmail to Visitron's Smart Inbox, Direct-Reply dispatcher, and Auto-Reply feed.
 */
object NotificationInboxBus {

    private val entries = ConcurrentHashMap<String, ActiveReplyAction>()

    private val _notifications = MutableStateFlow<List<IncomingNotificationPreview>>(emptyList())
    val notifications: StateFlow<List<IncomingNotificationPreview>> = _notifications.asStateFlow()

    private val _listenerConnected = MutableStateFlow(false)
    val listenerConnected: StateFlow<Boolean> = _listenerConnected.asStateFlow()

    private val _lastAutoReply = MutableStateFlow<AutoReplyRecord?>(null)
    val lastAutoReply: StateFlow<AutoReplyRecord?> = _lastAutoReply.asStateFlow()

    internal fun setConnected(connected: Boolean) {
        _listenerConnected.value = connected
    }

    internal fun recordAutoReply(record: AutoReplyRecord) {
        _lastAutoReply.value = record
    }

    internal fun upsert(
        preview: IncomingNotificationPreview,
        replyAction: Notification.Action?,
        remoteInput: RemoteInput?
    ) {
        entries[preview.key] = ActiveReplyAction(preview, replyAction, remoteInput)
        publishSorted()
    }

    internal fun removeByKey(key: String) {
        if (entries.remove(key) != null) {
            publishSorted()
        }
    }

    fun dismissPreview(key: String) {
        removeByKey(key)
    }

    fun sendDirectReply(context: Context, notificationKey: String, replyText: String): Boolean {
        val entry = entries[notificationKey] ?: return false
        val action = entry.replyAction ?: return false
        val remoteInput = entry.remoteInput ?: return false
        return try {
            val intent = Intent()
            val results = Bundle().apply {
                putCharSequence(remoteInput.resultKey, replyText)
            }
            RemoteInput.addResultsToIntent(arrayOf(remoteInput), intent, results)
            action.actionIntent.send(context, 0, intent)
            removeByKey(notificationKey)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun publishSorted() {
        _notifications.value = entries.values
            .map { it.preview }
            .sortedByDescending { it.timestamp }
            .take(15)
    }
}

class VisitronNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val autoReplyGuard = AutoReplyGuard()
    private val inFlightKeys = ConcurrentHashMap.newKeySet<String>()
    private val aiEngine by lazy { VisitronAiEngine() }
    private val settingsStore by lazy { SettingsDataStore(applicationContext) }

    override fun onListenerConnected() {
        super.onListenerConnected()
        NotificationInboxBus.setConnected(true)
        try {
            activeNotifications?.forEach { processNotification(it, isInitialScan = true) }
        } catch (_: Exception) {
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        NotificationInboxBus.setConnected(false)
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn != null) {
            processNotification(sbn, isInitialScan = false)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        if (sbn != null) {
            NotificationInboxBus.removeByKey(sbn.key)
        }
    }

    private fun processNotification(sbn: StatusBarNotification, isInitialScan: Boolean) {
        if (sbn.packageName == packageName) return
        val notif = sbn.notification ?: return
        if ((notif.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((notif.flags and Notification.FLAG_ONGOING_EVENT) != 0) return

        val channel = mapPackageToChannel(sbn.packageName) ?: return
        val extras = notif.extras ?: return
        val sender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val body = bigText.ifBlank {
            extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        }
        if (sender.isBlank() || body.isBlank()) return
        // Ignore generic WhatsApp/Gmail sync banners like "Checking for new messages"
        val lowerBody = body.lowercase()
        if (lowerBody.contains("checking for") || lowerBody.contains("messages from")) return

        val directReplyPair = findDirectReplyAction(notif)
        val preview = IncomingNotificationPreview(
            key = sbn.key,
            channel = channel,
            senderName = sender,
            messageText = body,
            timestamp = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis(),
            canDirectReply = directReplyPair != null,
            suggestedSubject = if (channel == MessagingChannel.GMAIL) {
                extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
            } else ""
        )
        NotificationInboxBus.upsert(
            preview = preview,
            replyAction = directReplyPair?.first,
            remoteInput = directReplyPair?.second
        )

        if (!isInitialScan && preview.canDirectReply) {
            maybeAutoReply(preview)
        }
    }

    private fun maybeAutoReply(preview: IncomingNotificationPreview) {
        val lockKey = "${preview.key}|${preview.messageText.hashCode()}"
        if (!inFlightKeys.add(lockKey)) return

        serviceScope.launch {
            try {
                // Brief settle delay lets grouped bursts coalesce and ignores instant-dismissed alerts.
                delay(700L)
                val profile = settingsStore.personalStyleFlow.first()
                if (!autoReplyGuard.shouldAutoReply(preview, profile, isInitialScan = false)) {
                    return@launch
                }

                val settings = settingsStore.settingsFlow.first()
                val ownerName = settings.preferredName.ifBlank { "Boss" }

                val draft = try {
                    if (BatteryAndPermissionHelper.isDeviceOnline(applicationContext)) {
                        if (FirebaseApp.getApps(applicationContext).isEmpty()) {
                            configureAppCheck(applicationContext, null)
                        }
                        aiEngine.generateStyledMessageDraft(
                            profile = profile,
                            ownerName = ownerName,
                            channel = preview.channel,
                            recipientName = preview.senderName,
                            instructionOrTopic = "",
                            incomingMessage = preview.messageText
                        )
                    } else {
                        PersonalStyleEngine.buildOfflineFallbackDraft(
                            profile = profile,
                            ownerName = ownerName,
                            channel = preview.channel,
                            recipientName = preview.senderName,
                            instructionOrTopic = "",
                            incomingMessage = preview.messageText
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Auto-reply AI fallback triggered", e)
                    PersonalStyleEngine.buildOfflineFallbackDraft(
                        profile = profile,
                        ownerName = ownerName,
                        channel = preview.channel,
                        recipientName = preview.senderName,
                        instructionOrTopic = "",
                        incomingMessage = preview.messageText
                    )
                }

                // Re-verify Auto Reply was not turned OFF while generating.
                val latestProfile = settingsStore.personalStyleFlow.first()
                if (!latestProfile.autoReplyEnabled) return@launch

                val replyText = draft.body.trim()
                if (replyText.isBlank()) return@launch

                val sent = NotificationInboxBus.sendDirectReply(
                    context = applicationContext,
                    notificationKey = preview.key,
                    replyText = replyText
                )
                if (sent) {
                    autoReplyGuard.recordAutoReplySent(preview, replyText)
                    VisitronKeyboardBus.updateLatestDraft(replyText)
                    NotificationInboxBus.recordAutoReply(
                        AutoReplyRecord(
                            channel = preview.channel,
                            senderName = preview.senderName,
                            incomingPreview = preview.messageText.take(60),
                            sentReply = replyText
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Background auto-reply failed cleanly", e)
            } finally {
                inFlightKeys.remove(lockKey)
            }
        }
    }

    private fun findDirectReplyAction(notification: Notification): Pair<Notification.Action, RemoteInput>? {
        val actions = notification.actions ?: return null
        for (action in actions) {
            val inputs = action.remoteInputs ?: continue
            val firstInput = inputs.firstOrNull() ?: continue
            if (action.actionIntent != null) {
                return action to firstInput
            }
        }
        return null
    }

    private fun mapPackageToChannel(pkg: String): MessagingChannel? {
        return when (pkg) {
            "com.whatsapp", "com.whatsapp.w4b" -> MessagingChannel.WHATSAPP
            "com.instagram.android" -> MessagingChannel.INSTAGRAM
            "com.google.android.gm" -> MessagingChannel.GMAIL
            "com.google.android.apps.messaging",
            "com.android.mms",
            "com.samsung.android.messaging",
            "com.oneplus.mms" -> MessagingChannel.SMS
            else -> null
        }
    }

    companion object {
        fun isNotificationAccessEnabled(context: Context): Boolean {
            return try {
                NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName) ||
                    NotificationInboxBus.listenerConnected.value
            } catch (_: Exception) {
                NotificationInboxBus.listenerConnected.value
            }
        }

        fun openNotificationAccessSettings(context: Context): Boolean {
            return try {
                val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            } catch (_: Exception) {
                false
            }
        }
    }
}
