package com.example

import com.example.toni.ai.AiMode
import com.example.toni.ai.Candidate
import com.example.toni.ai.CircuitBreaker
import com.example.toni.ai.Endpoints
import com.example.toni.ai.RoutePolicy
import com.example.toni.ai.SseParser
import com.example.toni.ai.TaskKind
import com.example.toni.device.ScreenItem
import com.example.toni.device.SensitiveActions
import com.example.toni.device.YouTubeAction
import com.example.toni.network.ToniDestinations
import com.example.toni.persona.ConversationLanguage
import com.example.toni.persona.ToniLanguagePolicy
import com.example.toni.persona.ToniPersona
import com.example.toni.voice.SentenceChunker
import com.example.toni.voice.WakePhrase
import com.example.toni.voice.voiceThreads
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ToniBackendUnitTest {

    @Test
    fun persona_usesToniIdentity() {
        assertEquals("TONI", ToniPersona.ASSISTANT_NAME)
        assertTrue(ToniPersona.systemPrompt("Rahul").contains("TONI"))
        assertTrue(ToniPersona.greeting(9, "Rahul").contains("TONI"))
    }

    @Test
    fun endpoints_distinguishesLocalAndCloudUrls() {
        assertTrue(Endpoints.isLoopback("http://127.0.0.1:8080/v1"))
        assertTrue(Endpoints.isLocal("http://192.168.1.5:11434/v1"))
        assertFalse(Endpoints.isLocal("https://api.openai.com/v1"))
        assertTrue(Endpoints.isSafeCloudUrl("https://api.openai.com/v1"))
        assertFalse(Endpoints.isSafeCloudUrl("http://api.openai.com/v1"))
        assertFalse(Endpoints.isSafeCloudUrl("https://user:pass@api.openai.com/v1"))
    }

    @Test
    fun routePolicy_handlesOfflinePrivacyAndHinglish() {
        val candidates = listOf(Candidate("cloud", local = false), Candidate("local", local = true))
        val offlineOrder = RoutePolicy.order(candidates, AiMode.AUTO, online = false, TaskKind.CHAT, "hello")
        assertEquals("local", offlineOrder.first().id)

        val privacyOrder = RoutePolicy.order(
            candidates, AiMode.ONLINE, online = true, TaskKind.CHAT, "my otp is 1234", privacyLocalOnly = true
        )
        assertEquals("local", privacyOrder.first().id)

        assertFalse(RoutePolicy.preferLocalForChat("aaj ka mausam kya hai bhai"))
        assertTrue(RoutePolicy.preferLocalForChat("good morning"))
    }

    @Test
    fun circuitBreaker_demotesFailedProviderUntilSuccess() {
        var now = 1_000L
        val cb = CircuitBreaker(now = { now }, baseMs = 10_000L)
        cb.failure("openai")
        assertTrue(cb.isOpen("openai"))
        val ordered = RoutePolicy.order(
            listOf(Candidate("openai", false), Candidate("groq", false)),
            AiMode.ONLINE, online = true, TaskKind.CHAT, "hi", breaker = cb
        )
        assertEquals("groq", ordered.first().id)
        cb.success("openai")
        assertFalse(cb.isOpen("openai"))
    }

    @Test
    fun sseParser_parsesDeltaEscapesAndDone() {
        val text = SseParser.parseLine("""data: {"choices":[{"delta":{"content":"Hi \"TONI\"\n"}}]}""")
        assertEquals(SseParser.Event.Text("Hi \"TONI\"\n"), text)
        assertEquals(SseParser.Event.Done, SseParser.parseLine("data: [DONE]"))
        assertEquals(SseParser.Event.Other, SseParser.parseLine("event: ping"))
    }

    @Test
    fun sentenceChunker_splitsCleanlyAndStripsMarkdown() {
        val chunker = SentenceChunker(minLength = 10, maxLength = 120)
        val out = chunker.feed("**Hello there**. How are you today? ")
        assertEquals(listOf("Hello there.", "How are you today?"), out)
        assertNull(chunker.flush())
    }

    @Test
    fun sensitiveActions_flagsRiskyButtonsAndHinglishAffirmation() {
        assertTrue(SensitiveActions.needsConfirmation("Send message"))
        assertTrue(SensitiveActions.needsConfirmation("Delete chat"))
        assertFalse(SensitiveActions.needsConfirmation("Search"))
        assertTrue(SensitiveActions.isYes("kar do"))
        assertTrue(SensitiveActions.isYes("haan"))
        assertFalse(SensitiveActions.isYes("no, cancel"))
    }

    @Test
    fun youTubeAction_skipsSponsoredAndSelectsOrganicVideo() {
        val items = listOf(
            ScreenItem(1, "Sponsored - Cool App - 2 minutes - play video", true),
            ScreenItem(2, "Kotlin Tutorial - 12 minutes, 5 seconds - Dev - 10K views - play video", true)
        )
        val picked = YouTubeAction.pickResult(items)
        assertEquals(2, picked?.id)
        assertEquals("despacito", YouTubeAction.cleanQuery("despacito on youtube"))
        assertEquals("despacito", YouTubeAction.cleanQuery("despacito song"))
    }

    @Test
    fun voiceThreads_picksFastCoresBetweenTwoAndFour() {
        assertEquals(2, voiceThreads(listOf(2800, 2800, 1800, 1800, 1800, 1800), 6))
        assertEquals(4, voiceThreads(emptyList(), 8))
    }

    @Test
    fun languagePolicy_detectsSwitchRequestsAndConfirmations() {
        assertEquals(ConversationLanguage.HINDI, ToniLanguagePolicy.detectSwitchRequest("Hindi mein baat karo"))
        assertEquals(ConversationLanguage.ENGLISH, ToniLanguagePolicy.detectSwitchRequest("Please switch to English"))
        assertEquals(ConversationLanguage.HINGLISH, ToniLanguagePolicy.detectSwitchRequest("Hinglish me bolo"))
        assertNull(ToniLanguagePolicy.detectSwitchRequest("What is the weather today"))
        assertTrue(ToniLanguagePolicy.isAffirmative("haan kar do"))
        assertTrue(ToniLanguagePolicy.isAffirmative("Yes"))
        assertTrue(ToniLanguagePolicy.isNegative("nahi mat karo"))
        assertFalse(ToniLanguagePolicy.isAffirmative("no"))
    }

    @Test
    fun wakePhrase_matchesTonyAndToniVariants() {
        val hit1 = WakePhrase.match("hey Tony")
        assertTrue(hit1.matched)
        assertEquals("", hit1.remainder)
        val hit2 = WakePhrase.match("Hey Toni, what time is it")
        assertTrue(hit2.matched)
        assertEquals("what time is it", hit2.remainder)
        val hit3 = WakePhrase.match("हे टोनी समय बताओ")
        assertTrue(hit3.matched)
        assertEquals("समय बताओ", hit3.remainder)
        assertFalse(WakePhrase.match("open youtube").matched)
    }

    @Test
    fun destinations_allowsSignedQueriesOnlyWhenOptedIn() {
        val hfSigned = "https://us.aws.cdn.hf.co/xet-bridge-us/model.gguf?Expires=1798121210&Signature=abc123&Key-Pair-Id=01KX"
        assertEquals("us.aws.cdn.hf.co", ToniDestinations.url(hfSigned, allowQuery = true).host)
        val blockedByDefault = runCatching { ToniDestinations.url(hfSigned, allowQuery = false) }
        assertTrue(blockedByDefault.isFailure)
        val blockedHttp = runCatching { ToniDestinations.url("http://example.com/a.gguf?x=1", allowQuery = true) }
        assertTrue(blockedHttp.isFailure)
    }
}
