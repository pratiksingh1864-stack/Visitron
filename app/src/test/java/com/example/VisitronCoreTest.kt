package com.example

import com.example.ai.DefaultChatMatcher
import com.example.ai.OfflineDeviceSnapshot
import com.example.ai.OfflineSmartUtilities
import com.example.ai.VisitronCommand
import com.example.ai.VisitronPersonality
import com.example.model.AssistantState
import com.example.model.CustomDefaultChat
import com.example.model.VisitronSettings
import com.example.service.WakeWordMatcher
import com.example.voice.PronunciationNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VisitronCoreTest {

    @Test
    fun wakeWordMatcher_acceptsVisitronAndVariants() {
        assertTrue(WakeWordMatcher.evaluate("Visitron").matched)
        assertTrue(WakeWordMatcher.evaluate("hey visit tron suno").matched)
        assertEquals("suno", WakeWordMatcher.evaluate("hey visit tron suno").trailingCommand)
        assertTrue(WakeWordMatcher.evaluate("vizitron good night").matched)
    }

    @Test
    fun wakeWordMatcher_rejectsSimilarWords() {
        assertFalse(WakeWordMatcher.evaluate("visitor").matched)
        assertFalse(WakeWordMatcher.evaluate("visiting").matched)
        assertFalse(WakeWordMatcher.evaluate("vision").matched)
        assertFalse(WakeWordMatcher.evaluate("vitamin").matched)
        assertFalse(WakeWordMatcher.evaluate("positron").matched)
    }

    @Test
    fun personality_avoidsRepeatingSameGreeting() {
        val lastIdx = 0
        repeat(10) {
            val (nextIdx, text) = VisitronPersonality.pickNextGreeting(
                lastIndex = lastIdx,
                favoriteIndex = -1,
                preferredName = "Boss"
            )
            assertNotEquals(lastIdx, nextIdx)
            assertTrue(text.contains("Boss"))
        }
    }

    @Test
    fun personality_parsesVoiceCommandsAndVariations() {
        assertEquals(VisitronCommand.ListenPrompt, VisitronPersonality.detectVoiceCommand("Visitron, suno"))
        assertEquals(VisitronCommand.ListenPrompt, VisitronPersonality.detectVoiceCommand("meri baat suno"))
        assertEquals(VisitronCommand.StopSpeaking, VisitronPersonality.detectVoiceCommand("Visitron stop"))
        assertEquals(VisitronCommand.StopSpeaking, VisitronPersonality.detectVoiceCommand("chup ho jao"))
        assertEquals(VisitronCommand.RepeatLast, VisitronPersonality.detectVoiceCommand("Visitron repeat karo"))
        assertEquals(VisitronCommand.RepeatLast, VisitronPersonality.detectVoiceCommand("phir se kaho"))
        assertEquals(VisitronCommand.LowerVolume, VisitronPersonality.detectVoiceCommand("Visitron, volume kam karo"))
        assertEquals(VisitronCommand.LowerVolume, VisitronPersonality.detectVoiceCommand("awaaz dheemi karo"))
        assertEquals(VisitronCommand.GoodNight, VisitronPersonality.detectVoiceCommand("Visitron good night"))
        assertEquals(VisitronCommand.GoodNight, VisitronPersonality.detectVoiceCommand("shubh ratri"))
    }

    @Test
    fun defaultChatMatcher_handlesRequestedChatsAndVariations() {
        val settings = VisitronSettings(preferredName = "Boss")

        // Greetings & variations
        assertNotNull(DefaultChatMatcher.match("Hii", settings))
        assertNotNull(DefaultChatMatcher.match("Hiiii Visitron!", settings))
        assertNotNull(DefaultChatMatcher.match("Helo", settings))
        assertNotNull(DefaultChatMatcher.match("Good morning", settings))

        // Kya haal hai & variations
        assertNotNull(DefaultChatMatcher.match("kya hal hai", settings))
        assertNotNull(DefaultChatMatcher.match("Kaisi ho?", settings))
        assertNotNull(DefaultChatMatcher.match("How are you", settings))

        // Kya kar rahi ho & variations
        assertNotNull(DefaultChatMatcher.match("kya kar rahi ho", settings))
        assertNotNull(DefaultChatMatcher.match("kya kr rhi ho?", settings))
        assertNotNull(DefaultChatMatcher.match("What are you doing", settings))

        // Tumhara naam kya hai & variations
        assertNotNull(DefaultChatMatcher.match("tumhara naame kya hai", settings))
        assertNotNull(DefaultChatMatcher.match("What is your name", settings))
        assertNotNull(DefaultChatMatcher.match("tum kaun ho", settings))

        // Tum kya kar sakti ho & variations
        assertNotNull(DefaultChatMatcher.match("tum kya kar sakti ho", settings))
        assertNotNull(DefaultChatMatcher.match("tum kya kr skti ho?", settings))
        assertNotNull(DefaultChatMatcher.match("What can you do", settings))

        // Romantic, mood, shayari, jokes, daily companion
        assertNotNull(DefaultChatMatcher.match("Ek shayari sunao", settings))
        assertNotNull(DefaultChatMatcher.match("Mood off hai", settings))
        assertNotNull(DefaultChatMatcher.match("Joke sunao", settings))
        assertNotNull(DefaultChatMatcher.match("Khana khaya?", settings))
        assertNotNull(DefaultChatMatcher.match("Shukriya", settings))
        assertNotNull(DefaultChatMatcher.match("Sorry", settings))
        assertNotNull(DefaultChatMatcher.match("Bye", settings))

        // Complex queries still route to Gemini AI
        assertNull(DefaultChatMatcher.match("Hi, please explain Kotlin coroutines and Flow in detail for Android", settings))
    }

    @Test
    fun customDefaultChats_matchesExactVariationsAndFuzzy() {
        val saved = listOf(
            CustomDefaultChat(
                id = 1L,
                triggerPhrase = "Chai pilo",
                variations = "chai pi lo, tea time, garam chai",
                replyText = "Arey Boss! Chai ready hai, saath baithkar peete hain."
            )
        )

        assertEquals(1L, DefaultChatMatcher.matchCustomDefault("Chai pilo", saved)?.id)
        assertEquals(1L, DefaultChatMatcher.matchCustomDefault("tea time Visitron!", saved)?.id)
        assertEquals(1L, DefaultChatMatcher.matchCustomDefault("garam chai", saved)?.id)
        assertNull(DefaultChatMatcher.matchCustomDefault("weather kaisa hai", saved))
    }

    @Test
    fun pronunciationNormalizer_convertsHinglishForHindiAndEnglishVoices() {
        val sample = "Jiiii Boss... ❤️ kya haal hai? Visitron hukm intezaar!"

        val hindiSpoken = PronunciationNormalizer.prepareForSpeech(sample, isHindiVoice = true)
        assertTrue(hindiSpoken.contains("जी"))
        assertTrue(hindiSpoken.contains("विज़िट्रॉन"))
        assertTrue(hindiSpoken.contains("हुक्म"))
        assertTrue(hindiSpoken.contains("इंतज़ार"))
        assertFalse(hindiSpoken.contains("❤️"))

        val englishSpoken = PronunciationNormalizer.prepareForSpeech(sample, isHindiVoice = false)
        assertTrue(englishSpoken.contains("jee"))
        assertTrue(englishSpoken.contains("Vizi-tron"))
        assertTrue(englishSpoken.contains("hukum"))
        assertTrue(englishSpoken.contains("in-te-zaar"))

        val clauses = PronunciationNormalizer.splitIntoExpressiveClauses(
            "Jiiii Boss! Aap kaise hain? Main bilkul mast hoon."
        )
        assertEquals(3, clauses.size)
        assertEquals("Jiiii Boss!", clauses[0])
        assertEquals("Aap kaise hain?", clauses[1])
    }

    @Test
    fun offlineSmartUtilities_handlesTimeDateBatteryAndMath() {
        val settings = VisitronSettings(preferredName = "Boss")
        val snap = OfflineDeviceSnapshot(
            nowMillis = 1765289700000L,
            batteryPercent = 82,
            isCharging = true,
            isOnline = false,
            connectionType = "Offline",
            mediaVolumePercent = 70
        )

        val timeReply = OfflineSmartUtilities.tryResolve("Time kya hua hai?", settings, snap)
        assertNotNull(timeReply)
        assertTrue(timeReply!!.contains("Boss"))

        val dateReply = OfflineSmartUtilities.tryResolve("Aaj date kya hai", settings, snap)
        assertNotNull(dateReply)

        val batteryReply = OfflineSmartUtilities.tryResolve("Battery kitni hai?", settings, snap)
        assertNotNull(batteryReply)
        assertTrue(batteryReply!!.contains("82%"))
        assertTrue(batteryReply.contains("charging"))

        val volReply = OfflineSmartUtilities.tryResolve("volume kitna hai", settings, snap)
        assertNotNull(volReply)
        assertTrue(volReply!!.contains("70%"))

        val addReply = OfflineSmartUtilities.tryResolve("25 + 17", settings, snap)
        assertTrue(addReply!!.contains("42"))

        val pctReply = OfflineSmartUtilities.tryResolve("1500 ka 20 percent", settings, snap)
        assertTrue(pctReply!!.contains("300"))

        val sqrtReply = OfflineSmartUtilities.tryResolve("square root of 144", settings, snap)
        assertTrue(sqrtReply!!.contains("12"))

        val mulReply = OfflineSmartUtilities.tryResolve("45 guna 6", settings, snap)
        assertTrue(mulReply!!.contains("270"))

        assertNotNull(DefaultChatMatcher.match("himmat badhao", settings))
        assertNotNull(DefaultChatMatcher.match("kahan rehti ho", settings))
    }

    @Test
    fun hinglishTraining_understandsDevanagariAndPhoneticVariants() {
        val settings = VisitronSettings(preferredName = "Boss")

        // Wake word in Devanagari & Indian-English STT slips
        assertTrue(WakeWordMatcher.evaluate("विज़िट्रॉन").matched)
        assertTrue(WakeWordMatcher.evaluate("विजिट्रॉन सुनो").matched)
        assertEquals("suno", WakeWordMatcher.evaluate("विजिट्रॉन सुनो").trailingCommand)
        assertTrue(WakeWordMatcher.evaluate("wijitron").matched)
        assertTrue(WakeWordMatcher.evaluate("vigitron").matched)

        // Trained Hinglish phrases in Devanagari & phonetic spellings
        assertNotNull(DefaultChatMatcher.match("क्या कर रही हो", settings))
        assertNotNull(DefaultChatMatcher.match("care kar rahi ho", settings))
        assertNotNull(DefaultChatMatcher.match("तुम्हारा नाम क्या है", settings))
        assertNotNull(DefaultChatMatcher.match("tumhara name kya hai", settings))
        assertNotNull(DefaultChatMatcher.match("Visitron tumhara naam kya hai", settings))

        // N-best hypothesis ranking chooses clear Hinglish match over English mishearing
        val best = com.example.voice.HinglishTransliterator.pickBestHypothesis(
            candidates = listOf("car rahi ho", "kya kar rahi ho", "key kar rahi"),
            intentScorer = { DefaultChatMatcher.scoreHinglishRecognition(it) }
        )
        assertEquals("kya kar rahi ho", best)

        // Acoustic spectral DTW sanity check: identical sine tone contour gives high similarity
        val sampleRate = 16000
        val toneA = ShortArray(sampleRate / 2) { i ->
            (8000.0 * kotlin.math.sin(2.0 * kotlin.math.PI * 440.0 * i / sampleRate)).toInt().toShort()
        }
        val framesA = com.example.voice.AcousticWakeWordEngine.extractSpectralFrames(toneA)
        assertTrue(framesA.isNotEmpty())
        val selfSim = com.example.voice.AcousticWakeWordEngine.dtwCosineSimilarity(framesA, framesA)
        assertTrue(selfSim > 0.98f)
    }

    @Test
    fun angelEmotionEngine_resolvesDynamicEmotionsAndLipSync() {
        val loveEmo = com.example.ui.components.AngelEmotionEngine.resolveEmotion(
            assistantState = AssistantState.SPEAKING,
            spokenText = "Jiiii Boss... ❤️ main aapse bahut pyaar karti hoon",
            liveTranscript = ""
        )
        assertEquals(com.example.ui.components.AngelEmotion.LOVE_HEART, loveEmo)

        val curiousEmo = com.example.ui.components.AngelEmotionEngine.resolveEmotion(
            assistantState = AssistantState.SPEAKING,
            spokenText = "Kya hua Boss, aap kaise hain?",
            liveTranscript = ""
        )
        assertEquals(com.example.ui.components.AngelEmotion.CURIOUS, curiousEmo)

        val sleepyEmo = com.example.ui.components.AngelEmotionEngine.resolveEmotion(
            assistantState = AssistantState.SLEEPING,
            spokenText = "",
            liveTranscript = ""
        )
        assertEquals(com.example.ui.components.AngelEmotion.SLEEPY, sleepyEmo)

        val openLip = com.example.ui.components.AngelEmotionEngine.computeLipSync(
            isSpeaking = true,
            activeWord = "kyaaa",
            audioLevel = 0.85f,
            syllablePhase = 1.5f
        )
        assertTrue(openLip.openness > 0.5f)

        val idleLip = com.example.ui.components.AngelEmotionEngine.computeLipSync(
            isSpeaking = false,
            activeWord = "kyaaa",
            audioLevel = 0.85f,
            syllablePhase = 1.5f
        )
        assertEquals(0f, idleLip.openness, 0.001f)
    }

    @Test
    fun aiErrorHelper_classifiesUnknownNetworkVsAppCheckErrorsProperly() {
        val ctor = com.google.firebase.ai.type.UnknownException::class.java
            .getDeclaredConstructor(String::class.java, Throwable::class.java)
            .apply { isAccessible = true }

        val networkUnknown = ctor.newInstance(
            "Something unexpected happened.",
            java.net.UnknownHostException("Unable to resolve host")
        )
        assertTrue(com.example.ai.AiErrorHelper.isTransientAiFailure(networkUnknown))
        assertTrue(com.example.ai.AiErrorHelper.describeFailure(networkUnknown).contains("Network connection"))

        val opaqueUnknown = ctor.newInstance(
            "Something unexpected happened.",
            IllegalStateException("Stream interrupted")
        )
        assertTrue(com.example.ai.AiErrorHelper.isTransientAiFailure(opaqueUnknown))

        val appCheckUnknown = ctor.newInstance(
            "Something unexpected happened.",
            RuntimeException("App Check token failed with HTTP 403")
        )
        assertFalse(com.example.ai.AiErrorHelper.isTransientAiFailure(appCheckUnknown))
        assertTrue(com.example.ai.AiErrorHelper.describeFailure(appCheckUnknown).contains("App Check"))
    }

    @Test
    fun deviceActionCommandEngine_parsesKeyboardTypingCommands() {
        val explicit = com.example.ai.DeviceActionCommandEngine.parse("Visitron type karo Main 5 minute me aa raha hoon")
        assertTrue(explicit is com.example.ai.DeviceActionIntent.TypeOnKeyboard)
        val cmd = explicit as com.example.ai.DeviceActionIntent.TypeOnKeyboard
        assertEquals("Main 5 minute me aa raha hoon", cmd.textToType)
        assertFalse(cmd.useLastReplyIfBlank)

        val reuseLast = com.example.ai.DeviceActionCommandEngine.parse("ye type kar do")
        assertTrue(reuseLast is com.example.ai.DeviceActionIntent.TypeOnKeyboard)
        assertTrue((reuseLast as com.example.ai.DeviceActionIntent.TypeOnKeyboard).useLastReplyIfBlank)
    }

    @Test
    fun autoReplyGuard_enforcesLoopCooldownAndFreshMessageRules() {
        val guard = com.example.ai.AutoReplyGuard(senderCooldownMs = 10_000L, echoWindowMs = 90_000L)
        val enabledAt = 1_000_000L
        val enabledProfile = com.example.model.PersonalStyleProfile(
            autoReplyEnabled = true,
            autoReplyEnabledAt = enabledAt,
            whatsappEnabled = true,
            instagramEnabled = false
        )
        val disabledProfile = enabledProfile.copy(autoReplyEnabled = false)

        val freshWhatsApp = com.example.model.IncomingNotificationPreview(
            key = "0|com.whatsapp|101",
            channel = com.example.model.MessagingChannel.WHATSAPP,
            senderName = "Rahul",
            messageText = "Bhai kab tak aayega?",
            timestamp = enabledAt + 2_000L,
            canDirectReply = true
        )

        // Blocks initial scan, disabled mode, old pre-toggle notifications, and disabled channels
        assertFalse(guard.shouldAutoReply(freshWhatsApp, enabledProfile, isInitialScan = true, nowMs = enabledAt + 2_500L))
        assertFalse(guard.shouldAutoReply(freshWhatsApp, disabledProfile, isInitialScan = false, nowMs = enabledAt + 2_500L))
        assertFalse(
            guard.shouldAutoReply(
                freshWhatsApp.copy(timestamp = enabledAt - 5_000L),
                enabledProfile,
                isInitialScan = false,
                nowMs = enabledAt + 2_500L
            )
        )
        assertFalse(
            guard.shouldAutoReply(
                freshWhatsApp.copy(channel = com.example.model.MessagingChannel.INSTAGRAM),
                enabledProfile,
                isInitialScan = false,
                nowMs = enabledAt + 2_500L
            )
        )
        assertFalse(
            guard.shouldAutoReply(
                freshWhatsApp.copy(messageText = "Missed voice call"),
                enabledProfile,
                isInitialScan = false,
                nowMs = enabledAt + 2_500L
            )
        )

        // Fresh valid message passes
        assertTrue(guard.shouldAutoReply(freshWhatsApp, enabledProfile, isInitialScan = false, nowMs = enabledAt + 2_500L))

        val sentText = "Haan Rahul, bas 10 min me aaya 👍"
        guard.recordAutoReplySent(freshWhatsApp, sentText, nowMs = enabledAt + 2_600L)

        // Same fingerprint or echo of own reply or within cooldown is blocked
        assertFalse(guard.shouldAutoReply(freshWhatsApp, enabledProfile, isInitialScan = false, nowMs = enabledAt + 3_000L))
        assertFalse(
            guard.shouldAutoReply(
                freshWhatsApp.copy(key = "0|com.whatsapp|102", messageText = sentText, timestamp = enabledAt + 20_000L),
                enabledProfile,
                isInitialScan = false,
                nowMs = enabledAt + 20_000L
            )
        )
        assertFalse(
            guard.shouldAutoReply(
                freshWhatsApp.copy(messageText = "Ok jaldi aana", timestamp = enabledAt + 6_000L),
                enabledProfile,
                isInitialScan = false,
                nowMs = enabledAt + 6_000L
            )
        )

        // New genuine message after cooldown passes
        assertTrue(
            guard.shouldAutoReply(
                freshWhatsApp.copy(messageText = "Ok jaldi aana", timestamp = enabledAt + 15_000L),
                enabledProfile,
                isInitialScan = false,
                nowMs = enabledAt + 15_000L
            )
        )
    }

    @Test
    fun messagingCommandEngine_parsesAutoReplyToggles() {
        assertEquals(
            com.example.ai.MessagingIntent.SetAutoReply(true),
            com.example.ai.MessagingCommandEngine.parse("Visitron auto reply chalu karo")
        )
        assertEquals(
            com.example.ai.MessagingIntent.SetAutoReply(false),
            com.example.ai.MessagingCommandEngine.parse("auto reply band kar do")
        )
    }

    @Test
    fun softGlassSoundEngine_synthesizesValidChimesForAllTypes() {
        com.example.model.UiSfxType.entries.forEach { type ->
            val pcm = com.example.voice.SoftGlassSoundEngine.synthesizeChimePcm(type)
            assertTrue("PCM should not be empty for $type", pcm.size > 256)
            val peak = pcm.maxOf { kotlin.math.abs(it.toInt()) }
            assertTrue("Chime $type should have audible amplitude", peak > 500)
        }
    }

    @Test
    fun handsFreeLoopGuard_managesContinuousLoopSilenceAndStop() {
        val guard = com.example.voice.HandsFreeLoopGuard(maxConsecutiveSilenceErrors = 2)

        // Start continuous loop -> re-listens after reply when active and not sleeping
        guard.onUserStartedVoice(continuousEnabled = true)
        assertTrue(guard.isLoopActive)
        assertTrue(
            guard.shouldAutoRelistenAfterReply(
                completedFully = true,
                isSleeping = false,
                hasActiveSurface = true
            )
        )

        // 1st brief silence -> retries silently, transcript resets counter
        assertEquals(
            com.example.voice.LoopErrorAction.RETRY_SILENTLY,
            guard.onRecognizerError(isSilenceOrNoMatch = true)
        )
        assertTrue(guard.isLoopActive)
        guard.onTranscriptReceived()
        assertEquals(0, guard.consecutiveSilenceErrors)

        // Two consecutive silences -> exits loop cleanly
        assertEquals(
            com.example.voice.LoopErrorAction.RETRY_SILENTLY,
            guard.onRecognizerError(isSilenceOrNoMatch = true)
        )
        assertEquals(
            com.example.voice.LoopErrorAction.STOP_ON_SILENCE_LIMIT,
            guard.onRecognizerError(isSilenceOrNoMatch = true)
        )
        assertFalse(guard.isLoopActive)

        // Wake word re-activates loop; sleeping or explicit stop halts auto-relisten
        guard.onWakeWordActivated(continuousEnabled = true)
        assertFalse(
            guard.shouldAutoRelistenAfterReply(
                completedFully = true,
                isSleeping = true,
                hasActiveSurface = true
            )
        )
        guard.onExplicitStop()
        assertFalse(guard.isLoopActive)
    }

    @Test
    fun deviceActionCommandEngine_parsesScreenGesturesAndSearchQueries() {
        assertEquals(
            com.example.ai.DeviceActionIntent.ScreenGesture(com.example.ai.ScreenGestureAction.SWIPE_LEFT),
            com.example.ai.DeviceActionCommandEngine.parse("Visitron swipe left")
        )
        assertEquals(
            com.example.ai.DeviceActionIntent.ScreenGesture(com.example.ai.ScreenGestureAction.SWIPE_RIGHT),
            com.example.ai.DeviceActionCommandEngine.parse("swipe right karo")
        )
        assertEquals(
            com.example.ai.DeviceActionIntent.ScreenGesture(com.example.ai.ScreenGestureAction.SLIDE_DOWN),
            com.example.ai.DeviceActionCommandEngine.parse("slide down")
        )
        assertEquals(
            com.example.ai.DeviceActionIntent.ScreenGesture(com.example.ai.ScreenGestureAction.SLIDE_UP),
            com.example.ai.DeviceActionCommandEngine.parse("slide up")
        )
        assertEquals(
            com.example.ai.DeviceActionIntent.ScreenGesture(com.example.ai.ScreenGestureAction.SCROLL_DOWN),
            com.example.ai.DeviceActionCommandEngine.parse("scroll down")
        )
        assertEquals(
            com.example.ai.DeviceActionIntent.ScreenGesture(com.example.ai.ScreenGestureAction.SCROLL_UP),
            com.example.ai.DeviceActionCommandEngine.parse("scroll up")
        )
        assertEquals(
            com.example.ai.DeviceActionIntent.ScreenGesture(com.example.ai.ScreenGestureAction.CLOSE_CURRENT_APP),
            com.example.ai.DeviceActionCommandEngine.parse("close application")
        )

        val ytSearch = com.example.ai.DeviceActionCommandEngine.parse("open YouTube and search AI")
        assertTrue(ytSearch is com.example.ai.DeviceActionIntent.SearchInApp)
        val parsedYt = ytSearch as com.example.ai.DeviceActionIntent.SearchInApp
        assertEquals(com.example.ai.SearchAppTarget.YOUTUBE, parsedYt.appTarget)
        assertEquals("ai", parsedYt.query)
    }

    @Test
    fun messagingCommandEngine_parsesInstagramDmAndReplyThisPerson() {
        assertEquals(
            com.example.ai.MessagingIntent.OpenMessagingApp(
                channel = com.example.model.MessagingChannel.INSTAGRAM,
                preferDirectInbox = true
            ),
            com.example.ai.MessagingCommandEngine.parse("open Instagram DM")
        )

        val replyThis = com.example.ai.MessagingCommandEngine.parse("reply this person")
        assertTrue(replyThis is com.example.ai.MessagingIntent.ReplyToLatestIncoming)
        assertNull((replyThis as com.example.ai.MessagingIntent.ReplyToLatestIncoming).channel)

        val hintedReply = com.example.ai.MessagingCommandEngine.parse("isko reply karo ki main 5 min me call karunga")
        assertTrue(hintedReply is com.example.ai.MessagingIntent.ReplyToLatestIncoming)
        assertTrue((hintedReply as com.example.ai.MessagingIntent.ReplyToLatestIncoming).instructionHint.contains("5 min"))
    }
}
