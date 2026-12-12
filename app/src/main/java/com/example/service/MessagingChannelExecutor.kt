package com.example.service

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.model.MessagingChannel
import com.example.model.PendingOutboundDraft

data class MessagingDispatchResult(
    val dispatched: Boolean,
    val sentViaDirectReply: Boolean,
    val announcement: String
)

object MessagingChannelExecutor {

    private const val WHATSAPP_PKG = "com.whatsapp"
    private const val WHATSAPP_BIZ_PKG = "com.whatsapp.w4b"
    private const val INSTAGRAM_PKG = "com.instagram.android"
    private const val GMAIL_PKG = "com.google.android.gm"

    fun installedChannelsSnapshot(context: Context): Map<MessagingChannel, Boolean> {
        val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))
        return mapOf(
            MessagingChannel.WHATSAPP to (isPackageInstalled(context, WHATSAPP_PKG) || isPackageInstalled(context, WHATSAPP_BIZ_PKG)),
            MessagingChannel.INSTAGRAM to isPackageInstalled(context, INSTAGRAM_PKG),
            MessagingChannel.SMS to (smsIntent.resolveActivity(context.packageManager) != null),
            MessagingChannel.GMAIL to isPackageInstalled(context, GMAIL_PKG)
        )
    }

    fun openChannelApp(
        context: Context,
        channel: MessagingChannel,
        preferDirectInbox: Boolean = false
    ): Boolean {
        return when (channel) {
            MessagingChannel.WHATSAPP -> {
                val pkg = if (isPackageInstalled(context, WHATSAPP_PKG)) WHATSAPP_PKG else WHATSAPP_BIZ_PKG
                val launch = context.packageManager.getLaunchIntentForPackage(pkg)
                launch != null && startActivitySafely(context, launch)
            }
            MessagingChannel.INSTAGRAM -> {
                val igInstalled = isPackageInstalled(context, INSTAGRAM_PKG)
                if (preferDirectInbox) {
                    val directWebPackage = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com/direct/inbox/")).apply {
                        if (igInstalled) setPackage(INSTAGRAM_PKG)
                    }
                    val directScheme = Intent(Intent.ACTION_VIEW, Uri.parse("instagram://direct-inbox")).apply {
                        if (igInstalled) setPackage(INSTAGRAM_PKG)
                    }
                    val launch = if (igInstalled) context.packageManager.getLaunchIntentForPackage(INSTAGRAM_PKG) else null
                    startActivitySafely(context, directWebPackage) ||
                        startActivitySafely(context, directScheme) ||
                        (launch != null && startActivitySafely(context, launch)) ||
                        startActivitySafely(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com/direct/inbox/")))
                } else {
                    val launch = if (igInstalled) context.packageManager.getLaunchIntentForPackage(INSTAGRAM_PKG) else null
                    (launch != null && startActivitySafely(context, launch)) ||
                        startActivitySafely(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com/direct/inbox/")))
                }
            }
            MessagingChannel.SMS -> {
                startActivitySafely(context, Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")))
            }
            MessagingChannel.GMAIL -> {
                val launch = context.packageManager.getLaunchIntentForPackage(GMAIL_PKG)
                (launch != null && startActivitySafely(context, launch)) ||
                    startActivitySafely(context, Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")))
            }
        }
    }

    fun sendDraft(
        context: Context,
        draft: PendingOutboundDraft,
        ownerName: String
    ): MessagingDispatchResult {
        val cleanOwner = ownerName.ifBlank { "Boss" }
        val messageBody = draft.draftedBody.trim()
        if (messageBody.isBlank()) {
            return MessagingDispatchResult(
                dispatched = false,
                sentViaDirectReply = false,
                announcement = "$cleanOwner, reply message khali hai — pehle kuch likh dijiye!"
            )
        }

        // 1. Direct RemoteInput Notification Reply when replying to an incoming notification
        if (!draft.sourceNotificationKey.isNullOrBlank() && draft.canDirectReply) {
            val directSent = NotificationInboxBus.sendDirectReply(
                context = context,
                notificationKey = draft.sourceNotificationKey,
                replyText = messageBody
            )
            if (directSent) {
                return MessagingDispatchResult(
                    dispatched = true,
                    sentViaDirectReply = true,
                    announcement = "Done $cleanOwner! ${draft.channel.displayName} par ${draft.recipientName} ko aapki style me direct reply bhej diya hai!"
                )
            }
        }

        // 2. App-specific Play-safe intent dispatch
        return when (draft.channel) {
            MessagingChannel.WHATSAPP -> dispatchWhatsApp(context, draft, messageBody, cleanOwner)
            MessagingChannel.SMS -> dispatchSms(context, draft, messageBody, cleanOwner)
            MessagingChannel.INSTAGRAM -> dispatchInstagram(context, draft, messageBody, cleanOwner)
            MessagingChannel.GMAIL -> dispatchGmail(context, draft, messageBody, cleanOwner)
        }
    }

    private fun dispatchWhatsApp(
        context: Context,
        draft: PendingOutboundDraft,
        body: String,
        ownerName: String
    ): MessagingDispatchResult {
        val phoneDigits = ContactsLookupHelper.normalizePhoneDigits(draft.recipientHandle)
        val pkg = when {
            isPackageInstalled(context, WHATSAPP_PKG) -> WHATSAPP_PKG
            isPackageInstalled(context, WHATSAPP_BIZ_PKG) -> WHATSAPP_BIZ_PKG
            else -> null
        }

        if (phoneDigits.length >= 10) {
            val uri = Uri.parse("https://wa.me/$phoneDigits?text=${Uri.encode(body)}")
            val deepLink = Intent(Intent.ACTION_VIEW, uri).apply {
                if (pkg != null) setPackage(pkg)
            }
            if (startActivitySafely(context, deepLink)) {
                return MessagingDispatchResult(
                    dispatched = true,
                    sentViaDirectReply = false,
                    announcement = "Ji $ownerName, WhatsApp chat ${draft.recipientName} ke liye aapki style message ke saath open kar di hai!"
                )
            }
        }

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, body)
            if (pkg != null) setPackage(pkg)
        }
        val opened = startActivitySafely(context, shareIntent) ||
            startActivitySafely(
                context,
                Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?text=${Uri.encode(body)}"))
            )
        return if (opened) {
            MessagingDispatchResult(
                dispatched = true,
                sentViaDirectReply = false,
                announcement = "Ji $ownerName, WhatsApp open kar diya hai — contact select karke Send dabaiye!"
            )
        } else {
            MessagingDispatchResult(
                dispatched = false,
                sentViaDirectReply = false,
                announcement = "$ownerName, device par WhatsApp app nahi mila."
            )
        }
    }

    private fun dispatchSms(
        context: Context,
        draft: PendingOutboundDraft,
        body: String,
        ownerName: String
    ): MessagingDispatchResult {
        val phone = draft.recipientHandle.takeIf { h -> h.any { it.isDigit() } }.orEmpty()
        val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(phone)}")).apply {
            putExtra("sms_body", body)
        }
        val launched = startActivitySafely(context, smsIntent)
        return if (launched) {
            MessagingDispatchResult(
                dispatched = true,
                sentViaDirectReply = false,
                announcement = "Ji $ownerName, Messages app me ${draft.recipientName.ifBlank { "SMS" }} ke liye draft khol diya hai!"
            )
        } else {
            MessagingDispatchResult(
                dispatched = false,
                sentViaDirectReply = false,
                announcement = "$ownerName, Messages app open nahi ho paya."
            )
        }
    }

    private fun dispatchInstagram(
        context: Context,
        draft: PendingOutboundDraft,
        body: String,
        ownerName: String
    ): MessagingDispatchResult {
        copyToClipboard(context, body)
        val igInstalled = isPackageInstalled(context, INSTAGRAM_PKG)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, body)
            if (igInstalled) setPackage(INSTAGRAM_PKG)
        }
        val dmWebIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com/direct/inbox/")).apply {
            if (igInstalled) setPackage(INSTAGRAM_PKG)
        }
        val launchIntent = if (igInstalled) context.packageManager.getLaunchIntentForPackage(INSTAGRAM_PKG) else null

        val opened = startActivitySafely(context, shareIntent) ||
            startActivitySafely(context, dmWebIntent) ||
            (launchIntent != null && startActivitySafely(context, launchIntent)) ||
            startActivitySafely(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com/direct/inbox/")))

        return if (opened) {
            MessagingDispatchResult(
                dispatched = true,
                sentViaDirectReply = false,
                announcement = "Ji $ownerName, aapki style ka DM clipboard par copy kar diya hai aur Instagram khol diya hai!"
            )
        } else {
            MessagingDispatchResult(
                dispatched = false,
                sentViaDirectReply = false,
                announcement = "$ownerName, DM clipboard par copy ho gaya hai par Instagram open nahi ho paya."
            )
        }
    }

    private fun dispatchGmail(
        context: Context,
        draft: PendingOutboundDraft,
        body: String,
        ownerName: String
    ): MessagingDispatchResult {
        val email = draft.recipientHandle.takeIf { it.contains("@") }.orEmpty()
        val gmailInstalled = isPackageInstalled(context, GMAIL_PKG)
        val subject = draft.subject.ifBlank { "Quick Note" }

        val gmailIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(email)}")).apply {
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            if (email.isNotBlank()) {
                putExtra(Intent.EXTRA_EMAIL, arrayOf(email))
            }
            if (gmailInstalled) setPackage(GMAIL_PKG)
        }
        val fallbackMailIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(email)}")).apply {
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }

        val launched = startActivitySafely(context, gmailIntent) ||
            startActivitySafely(context, fallbackMailIntent)
        return if (launched) {
            MessagingDispatchResult(
                dispatched = true,
                sentViaDirectReply = false,
                announcement = "Ji $ownerName, Gmail compose aapki style aur subject ke saath khol diya hai!"
            )
        } else {
            MessagingDispatchResult(
                dispatched = false,
                sentViaDirectReply = false,
                announcement = "$ownerName, Gmail ya koi email app nahi mila."
            )
        }
    }

    private fun copyToClipboard(context: Context, text: String) {
        try {
            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cb.setPrimaryClip(ClipData.newPlainText("Visitron Draft", text))
        } catch (_: Exception) {
        }
    }

    private fun isPackageInstalled(context: Context, packageName: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun startActivitySafely(context: Context, intent: Intent): Boolean {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }
}
