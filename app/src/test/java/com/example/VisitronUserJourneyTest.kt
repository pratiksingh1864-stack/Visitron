package com.example

import com.example.ai.DailyCommandRefreshEngine
import com.example.ai.DefaultChatMatcher
import com.example.ai.EmotionClassifier
import com.example.ai.EmotionTone
import com.example.ai.OfflineDeviceSnapshot
import com.example.ai.OfflineSmartUtilities
import com.example.ai.VisitronCommand
import com.example.ai.VisitronPersonality
import com.example.data.local.ReplyPoolCodec
import com.example.model.AssistantState
import com.example.model.BuiltInCommandRefresh
import com.example.model.CustomDefaultChat
import com.example.model.LanguagePreference
import com.example.model.RomanticIntensity
import com.example.model.VisitronSettings
import com.example.service.WakeWordMatcher
import com.example.ui.components.AngelEmotion
import com.example.ui.components.AngelEmotionEngine
import com.example.voice.HinglishTransliterator
import com.example.voice.PronunciationNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * End-to-end user-journey simulation tests across Wake-Word -> Hinglish NLP -> Daily Refresh ->
 * TTS Pronunciation Normalization -> Angel Emotion & Lip-Sync -> Quick Prompt Curation.
 */
class VisitronUserJourneyTest {

    @Test
    fun fullUserJourney_wakeWordToSpeechToAngelLipSync() {
        val settings = VisitronSettings(
            preferredName = "Pratik",
            languagePreference = LanguagePreference.HINGLISH,
            romanticIntensity = RomanticIntensity.BALANCED,
            dailyRefreshEnabled = true
        )

        // 1. User wakes Visitron up with trailing Hinglish command
        val wakeResult = WakeWordMatcher.evaluate("Visitron kya kar rahi ho")
        assertTrue(wakeResult.matched)
        assertEquals("kya kar rahi ho", wakeResult.trailingCommand)

        // 2. Built-in command matches with refreshed daily response first
        val refreshed = listOf(
            BuiltInCommandRefresh(
                intentKey = DefaultChatMatcher.ChatIntent.WHAT_ARE_YOU_DOING.name,
                primaryReply = "Aaj subah se aapka intezaar kar rahi thi Pratik ❤️ Boliye kya plan hai?",
                replyPool = listOf("Bas aapke liye nayi shayari aur jawab ready rakh rahi thi Pratik!"),
                lastRefreshedDate = "2026-12-09"
            )
        )
        val reply1 = DefaultChatMatcher.match(
            rawInput = wakeResult.trailingCommand,
            settings = settings,
            lastReply = "",
            builtInRefreshes = refreshed
        )
        assertNotNull(reply1)
        assertTrue(reply1!!.contains("Pratik"))

        // 3. Repeating same command avoids repeating the exact previous sentence
        val reply2 = DefaultChatMatcher.match(
            rawInput = "kya kr rhi ho",
            settings = settings,
            lastReply = reply1,
            builtInRefreshes = refreshed
        )
        assertNotNull(reply2)
        assertNotEquals(reply1, reply2)

        // 4. Pronunciation normalizer converts reply cleanly for TTS without emojis breaking speech
        val spokenForm = PronunciationNormalizer.prepareForSpeech(reply1, isHindiVoice = false)
        assertFalse(spokenForm.contains("❤️"))
        assertTrue(PronunciationNormalizer.splitIntoExpressiveClauses(spokenForm).isNotEmpty())

        // 5. Emotion classifier (AI domain) + Angel UI mapper react smoothly during speech
        val domainTone = EmotionClassifier.classify(
            assistantState = AssistantState.SPEAKING,
            spokenText = reply1,
            liveTranscript = wakeResult.trailingCommand
        )
        assertEquals(EmotionTone.LOVE_HEART, domainTone)
        assertEquals(AngelEmotion.LOVE_HEART, AngelEmotion.fromTone(domainTone))

        val lipFrame = AngelEmotionEngine.computeLipSync(
            isSpeaking = true,
            activeWord = "intezaar",
            audioLevel = 0.8f,
            syllablePhase = 1.2f
        )
        assertTrue(lipFrame.openness > 0.25f)

        // 6. User asks offline device utility question then ends session with Good Night
        val snap = OfflineDeviceSnapshot(
            nowMillis = 1765290000000L,
            batteryPercent = 91,
            isCharging = false,
            isOnline = true,
            connectionType = "Wi-Fi",
            mediaVolumePercent = 65
        )
        val battery = OfflineSmartUtilities.tryResolve("Battery kitni hai?", settings, snap)
        assertTrue(battery!!.contains("91%"))

        assertEquals(VisitronCommand.GoodNight, VisitronPersonality.detectVoiceCommand("Visitron good night"))
    }

    @Test
    fun dailyRefreshEngine_triggerConditionsAndJsonParsingWorkReliably() {
        val today = "2026-12-09"
        val yesterday = "2026-12-08"

        // Offline -> must not auto-refresh
        assertFalse(DailyCommandRefreshEngine.shouldAutoRefresh(false, true, yesterday, today))
        // Disabled in settings -> must not auto-refresh
        assertFalse(DailyCommandRefreshEngine.shouldAutoRefresh(true, false, yesterday, today))
        // Already refreshed today -> must skip
        assertFalse(DailyCommandRefreshEngine.shouldAutoRefresh(true, true, today, today))
        // Online + enabled + new day -> must trigger!
        assertTrue(DailyCommandRefreshEngine.shouldAutoRefresh(true, true, yesterday, today))
        assertTrue(DailyCommandRefreshEngine.shouldAutoRefresh(true, true, "", today))

        // Valid structured JSON batch parsing
        val sampleJson = """
            {
              "items": [
                {
                  "key": "SHAYARI_ROMANTIC",
                  "replies": [
                    "Chand bhi sharma jaye aapki muskaan dekhkar Boss ❤️",
                    "Aap paas ho toh har lamha jashn lagta hai."
                  ]
                },
                {
                  "key": "CUSTOM_42",
                  "replies": [
                    "Masala chai aur aapki baatein, dono best combination hain Boss!"
                  ]
                }
              ]
            }
        """.trimIndent()

        val parsed = DailyCommandRefreshEngine.parseBatchJson(sampleJson)
        assertEquals(2, parsed.size)
        assertEquals(2, parsed["SHAYARI_ROMANTIC"]?.size)
        assertEquals(1, parsed["CUSTOM_42"]?.size)

        // Graceful error resilience on blank or invalid JSON
        assertTrue(DailyCommandRefreshEngine.parseBatchJson("").isEmpty())
        assertTrue(DailyCommandRefreshEngine.parseBatchJson("{bad json").isEmpty())
    }

    @Test
    fun replyPoolMerge_respectsPinnedVsUnpinnedAndCapsHistory() {
        // Unpinned command rotates to fresh primary while preserving old primary in pool
        val (unpinnedPrimary, unpinnedPool) = ReplyPoolCodec.mergeReplies(
            currentPrimary = "Purana jawab Boss",
            currentPool = listOf("Ek aur purana jawab"),
            freshReplies = listOf("Aaj ka bilkul naya jawab!", "Second fresh variation"),
            isPinned = false
        )
        assertEquals("Aaj ka bilkul naya jawab!", unpinnedPrimary)
        assertTrue(unpinnedPool.contains("Purana jawab Boss"))
        assertTrue(unpinnedPool.contains("Second fresh variation"))

        // Pinned command NEVER overwrites primary reply, only grows secondary pool safely
        val (pinnedPrimary, pinnedPool) = ReplyPoolCodec.mergeReplies(
            currentPrimary = "Mera favorite fixed reply ❤️",
            currentPool = emptyList(),
            freshReplies = listOf("Naya variation #1", "Naya variation #2"),
            isPinned = true
        )
        assertEquals("Mera favorite fixed reply ❤️", pinnedPrimary)
        assertEquals(2, pinnedPool.size)
        assertTrue(pinnedPool.contains("Naya variation #1"))

        // JSON codec round-trip preserves order and filters blanks
        val encoded = ReplyPoolCodec.encode(pinnedPool)
        val decoded = ReplyPoolCodec.decode(encoded)
        assertEquals(pinnedPool, decoded)

        // Custom default chat matcher honors pinned primary first, then rotates variants
        val pinnedChat = CustomDefaultChat(
            id = 7L,
            triggerPhrase = "Chai pilo",
            variations = "chai time",
            replyText = pinnedPrimary,
            replyPool = pinnedPool,
            lastRefreshedDate = "2026-12-09",
            isPinned = true
        )
        val firstPick = DefaultChatMatcher.pickReplyFromCustomChat(pinnedChat, lastReply = "")
        assertEquals(pinnedPrimary, firstPick)
        val secondPick = DefaultChatMatcher.pickReplyFromCustomChat(pinnedChat, lastReply = pinnedPrimary)
        assertNotEquals(pinnedPrimary, secondPick)
    }

    @Test
    fun curatedPrompts_rotateDailyAndIncludeSavedCommands() {
        val custom = listOf(
            CustomDefaultChat(
                id = 1L,
                triggerPhrase = "Subah ki chai",
                replyText = "Ready Boss!"
            )
        )
        val homeDay1 = DefaultChatMatcher.curateHomeQuickPrompts(custom, "2026-12-09")
        val homeDay2 = DefaultChatMatcher.curateHomeQuickPrompts(custom, "2026-12-10")
        assertTrue(homeDay1.contains("Subah ki chai"))
        assertTrue(homeDay2.contains("Subah ki chai"))
        assertEquals(6, homeDay1.size)

        val chatPrompts = DefaultChatMatcher.curateChatStarterPrompts(custom, "2026-12-09")
        assertTrue(chatPrompts.first() == "Subah ki chai")
        assertTrue(chatPrompts.contains("Kya kar rahi ho?"))

        // Pleading & Hinglish transliteration smoke test
        val pleaseTone = EmotionClassifier.classify(
            assistantState = AssistantState.SPEAKING,
            spokenText = "Please Boss mann jao na!",
            liveTranscript = ""
        )
        assertEquals(EmotionTone.PLEADING, pleaseTone)
        assertEquals("kya kar rahi ho", HinglishTransliterator.toHinglish("क्या कर रही हो"))
    }

    @Test
    fun studioGestures_swipeLeftRightCyclesPersonasAndUpDownCyclesGeminiBackdrops() {
        val allAvatars = com.example.model.AvatarStyle.entries
        val allBackdrops = com.example.model.BackdropTheme.entries

        // Verify all 4 new Gemini-inspired backgrounds exist
        assertEquals(8, allBackdrops.size)
        assertEquals(com.example.model.BackdropTheme.GEMINI_AURORA, com.example.model.BackdropTheme.fromId("gemini_aurora"))
        assertEquals(com.example.model.BackdropTheme.PRISM_WAVE, com.example.model.BackdropTheme.fromId("prism_wave"))
        assertEquals(com.example.model.BackdropTheme.NEURAL_STARFIELD, com.example.model.BackdropTheme.fromId("neural_starfield"))
        assertEquals(com.example.model.BackdropTheme.NEBULA_DRIFT, com.example.model.BackdropTheme.fromId("nebula_drift"))

        // Axis-locked drag resolution
        assertEquals(
            com.example.model.StudioSwipeAction.NEXT_AVATAR,
            com.example.model.StudioNavigator.resolveSwipeAction(totalDx = -120f, totalDy = 25f, thresholdPx = 70f)
        )
        assertEquals(
            com.example.model.StudioSwipeAction.PREVIOUS_AVATAR,
            com.example.model.StudioNavigator.resolveSwipeAction(totalDx = 120f, totalDy = -18f, thresholdPx = 70f)
        )
        assertEquals(
            com.example.model.StudioSwipeAction.NEXT_BACKDROP,
            com.example.model.StudioNavigator.resolveSwipeAction(totalDx = 12f, totalDy = -130f, thresholdPx = 70f)
        )
        assertEquals(
            com.example.model.StudioSwipeAction.PREVIOUS_BACKDROP,
            com.example.model.StudioNavigator.resolveSwipeAction(totalDx = -14f, totalDy = 130f, thresholdPx = 70f)
        )
        assertEquals(
            null,
            com.example.model.StudioNavigator.resolveSwipeAction(totalDx = 20f, totalDy = 25f, thresholdPx = 70f)
        )

        // Wrap-around cycling across all personas & backdrops
        val wrappedBackAvatar = com.example.model.StudioNavigator.stepAvatarStyle(allAvatars.first(), -1)
        assertEquals(allAvatars.last(), wrappedBackAvatar)
        val wrappedForwardAvatar = com.example.model.StudioNavigator.stepAvatarStyle(allAvatars.last(), +1)
        assertEquals(allAvatars.first(), wrappedForwardAvatar)

        val wrappedBackBackdrop = com.example.model.StudioNavigator.stepBackdropTheme(allBackdrops.first(), -1)
        assertEquals(allBackdrops.last(), wrappedBackBackdrop)
        val wrappedForwardBackdrop = com.example.model.StudioNavigator.stepBackdropTheme(allBackdrops.last(), +1)
        assertEquals(allBackdrops.first(), wrappedForwardBackdrop)

        // Domain-driven waveform & greetings stay outside UI composables
        val speakingLevel = com.example.model.StudioNavigator.previewAudioLevel(AssistantState.SPEAKING, 1.2f)
        assertTrue(speakingLevel in 0.4f..0.95f)
        val greetings = VisitronPersonality.greetingTemplates("Pratik")
        assertTrue(greetings.isNotEmpty() && greetings.all { it.contains("Pratik") })
    }

    @Test
    fun deviceActionEngine_recognizesHinglishAlarmsTimersRemindersSpotifyAndAccessibility() {
        // 1. Alarm parsing in multiple Hinglish & English styles
        val a1 = com.example.ai.DeviceActionCommandEngine.parse("alarm set kar")
        assertTrue(a1 is com.example.ai.DeviceActionIntent.SetAlarm)

        val a2 = com.example.ai.DeviceActionCommandEngine.parse("subah 6:30 baje ka alarm set karo")
        assertTrue(a2 is com.example.ai.DeviceActionIntent.SetAlarm)
        assertEquals(6, (a2 as com.example.ai.DeviceActionIntent.SetAlarm).hour24)
        assertEquals(30, a2.minute)

        val a3 = com.example.ai.DeviceActionCommandEngine.parse("raat 10 baje ka alarm laga do")
        assertTrue(a3 is com.example.ai.DeviceActionIntent.SetAlarm)
        assertEquals(22, (a3 as com.example.ai.DeviceActionIntent.SetAlarm).hour24)
        assertEquals(0, a3.minute)

        // 2. Timer & Stopwatch
        val t1 = com.example.ai.DeviceActionCommandEngine.parse("5 minute ka timer lagao")
        assertTrue(t1 is com.example.ai.DeviceActionIntent.SetTimer)
        assertEquals(300, (t1 as com.example.ai.DeviceActionIntent.SetTimer).durationSeconds)

        val t2 = com.example.ai.DeviceActionCommandEngine.parse("timer set karo")
        assertTrue(t2 is com.example.ai.DeviceActionIntent.SetTimer)

        val sw = com.example.ai.DeviceActionCommandEngine.parse("Visitron stopwatch chalu karo")
        assertEquals(com.example.ai.DeviceActionIntent.OpenStopwatch, sw)

        // 3. Reminder styles ("reminder set karo", "mujhe bata dena", "mujhe yaad dila dena")
        val r1 = com.example.ai.DeviceActionCommandEngine.parse("10 minute baad paani peene ka mujhe yaad dila dena")
        assertTrue(r1 is com.example.ai.DeviceActionIntent.SetReminder)
        assertEquals(600, (r1 as com.example.ai.DeviceActionIntent.SetReminder).delaySeconds)
        assertTrue(r1.title.lowercase().contains("paani"))

        val r2 = com.example.ai.DeviceActionCommandEngine.parse("mujhe bata dena shaam 5 baje meeting hai")
        assertTrue(r2 is com.example.ai.DeviceActionIntent.SetReminder)
        assertEquals(17, (r2 as com.example.ai.DeviceActionIntent.SetReminder).scheduledHour24)

        val r3 = com.example.ai.DeviceActionCommandEngine.parse("reminder set karo kal gym jana hai")
        assertTrue(r3 is com.example.ai.DeviceActionIntent.SetReminder)

        // Ensure "Time kya hua hai?" stays a clock readout, NOT swallowed as reminder
        assertEquals(null, com.example.ai.DeviceActionCommandEngine.parse("Time kya hua hai?"))

        // 4. Spotify voice commands & transport
        val sp1 = com.example.ai.DeviceActionCommandEngine.parse("Spotify par Kesariya gana bajao")
        assertTrue(sp1 is com.example.ai.DeviceActionIntent.SpotifyCommand)
        assertEquals(com.example.ai.SpotifyAction.PLAY_QUERY, (sp1 as com.example.ai.DeviceActionIntent.SpotifyCommand).action)
        assertTrue(sp1.query.contains("kesariya"))

        val sp2 = com.example.ai.DeviceActionCommandEngine.parse("Spotify kholo")
        assertEquals(
            com.example.ai.DeviceActionIntent.SpotifyCommand(com.example.ai.SpotifyAction.OPEN_APP),
            sp2
        )

        val sp3 = com.example.ai.DeviceActionCommandEngine.parse("agla gana bajao")
        assertEquals(
            com.example.ai.DeviceActionIntent.SpotifyCommand(com.example.ai.SpotifyAction.NEXT),
            sp3
        )

        // 5. Accessibility navigation & device tools
        val nav1 = com.example.ai.DeviceActionCommandEngine.parse("Screenshot lo")
        assertEquals(
            com.example.ai.DeviceActionIntent.AccessibilityNav(com.example.ai.AccessibilityNavTarget.SCREENSHOT),
            nav1
        )
        val torch = com.example.ai.DeviceActionCommandEngine.parse("Torch on karo")
        assertEquals(
            com.example.ai.DeviceActionIntent.ShortcutTool(com.example.ai.QuickDeviceTool.TORCH_ON),
            torch
        )

        // 6. Fast default presets exist and every preset trigger parses cleanly
        val presets = com.example.ai.DeviceActionCommandEngine.defaultQuickActionPresets()
        assertTrue(presets.size >= 8)
        presets.forEach { preset ->
            assertNotNull("Preset failed to parse: ${preset.triggerPhrase}", com.example.ai.DeviceActionCommandEngine.parse(preset.triggerPhrase))
        }
    }

    @Test
    fun messagingAndPersonalStyleEngine_parsesWhatsAppInstagramSmsGmailAndClonesStyle() {
        // 1. WhatsApp compose with Hinglish recipient + topic
        val wa = com.example.ai.MessagingCommandEngine.parse("Rahul ko watsapp par message bhejo ki main 10 min me aa raha hoon")
        assertTrue(wa is com.example.ai.MessagingIntent.ComposeMessage)
        val waCmd = wa as com.example.ai.MessagingIntent.ComposeMessage
        assertEquals(com.example.model.MessagingChannel.WHATSAPP, waCmd.channel)
        assertEquals("Rahul", waCmd.recipientQuery)
        assertTrue(waCmd.messageTopicOrText.contains("10 min"))

        // 2. Instagram DM compose & reply
        val ig = com.example.ai.MessagingCommandEngine.parse("Priya ko instagram dm karo hello bol do")
        assertTrue(ig is com.example.ai.MessagingIntent.ComposeMessage)
        assertEquals(com.example.model.MessagingChannel.INSTAGRAM, (ig as com.example.ai.MessagingIntent.ComposeMessage).channel)
        assertEquals("Priya", ig.recipientQuery)

        val igReply = com.example.ai.MessagingCommandEngine.parse("Instagram DM ka reply meri style me do")
        assertTrue(igReply is com.example.ai.MessagingIntent.ReplyToLatestIncoming)
        assertEquals(com.example.model.MessagingChannel.INSTAGRAM, (igReply as com.example.ai.MessagingIntent.ReplyToLatestIncoming).channel)

        // 3. SMS / "massage" typo variant & Gmail
        val sms = com.example.ai.MessagingCommandEngine.parse("Mom ko massage bhejo ki main ghar pahunch gaya")
        assertTrue(sms is com.example.ai.MessagingIntent.ComposeMessage)
        assertEquals(com.example.model.MessagingChannel.SMS, (sms as com.example.ai.MessagingIntent.ComposeMessage).channel)

        val gmail = com.example.ai.MessagingCommandEngine.parse("Boss ko gmail bhejo aaj leave chahiye")
        assertTrue(gmail is com.example.ai.MessagingIntent.ComposeMessage)
        assertEquals(com.example.model.MessagingChannel.GMAIL, (gmail as com.example.ai.MessagingIntent.ComposeMessage).channel)

        // 4. Read inbox & direct open
        assertEquals(
            com.example.ai.MessagingIntent.ReadIncomingInbox,
            com.example.ai.MessagingCommandEngine.parse("Naye messages padh ke sunao")
        )
        assertEquals(
            com.example.ai.MessagingIntent.OpenMessagingApp(com.example.model.MessagingChannel.WHATSAPP),
            com.example.ai.MessagingCommandEngine.parse("WhatsApp kholo")
        )

        // 5. All messaging default presets parse cleanly
        val msgPresets = com.example.ai.MessagingCommandEngine.defaultMessagingPresets()
        assertTrue(msgPresets.size >= 5)
        msgPresets.forEach { spec ->
            assertNotNull("Messaging preset failed: ${spec.triggerPhrase}", com.example.ai.MessagingCommandEngine.parse(spec.triggerPhrase))
        }

        // 6. PersonalStyleEngine clones user's samples & respects NONE emoji policy
        val style = com.example.model.PersonalStyleProfile(
            stylePreset = com.example.model.StylePreset.CASUAL_HINGLISH,
            emojiDensity = com.example.model.EmojiDensity.NONE,
            greetingStyle = "Arre bhai",
            signOffStyle = "Thanks, Pratik",
            sampleMessages = listOf("Bas 5 min me nikal raha hoon bro")
        )
        val systemPrompt = com.example.ai.PersonalStyleEngine.buildSystemInstruction(
            profile = style,
            ownerName = "Pratik",
            channel = com.example.model.MessagingChannel.WHATSAPP
        )
        assertTrue(systemPrompt.contains("Bas 5 min me nikal raha hoon bro"))
        assertTrue(systemPrompt.contains("NEVER speak as \"Visitron\""))

        val offlineGmail = com.example.ai.PersonalStyleEngine.buildOfflineFallbackDraft(
            profile = style,
            ownerName = "Pratik",
            channel = com.example.model.MessagingChannel.GMAIL,
            recipientName = "HR Team",
            instructionOrTopic = "Applying for one day leave tomorrow"
        )
        assertTrue(offlineGmail.subject.isNotBlank())
        assertTrue(offlineGmail.body.contains("Thanks, Pratik"))

        // 7. Phone normalization for WhatsApp deep links
        assertEquals("919876543210", com.example.service.ContactsLookupHelper.normalizePhoneDigits("9876543210"))
        assertEquals("14155552671", com.example.service.ContactsLookupHelper.normalizePhoneDigits("+1 415 555 2671"))
    }
}
