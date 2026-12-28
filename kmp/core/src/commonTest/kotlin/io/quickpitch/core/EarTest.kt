package io.quickpitch.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class EarTest {
    private fun Ear.fix(text: String) = fix(text.split(' ')).joinToString(" ")

    @Test
    fun wordsFromTheTopicWinOverOnesThatSoundTheSame() {
        val ear = Ear("Voting should be mandatory")
        assertEquals(
            "I believe voting should be mandatory. When everyone votes, every voter counts. A forced vote",
            ear.fix("I believe boating should be mandatory. When everyone boats, every boater counts. A forced boat"),
        )
        assertEquals("Voting, voting", ear.fix("Boating, boating"))
        assertEquals("a small fee to fix", Ear("A repair club that fixes appliances").fix("a small pee to fix"))
    }

    @Test
    fun whatBelongsInThePitchStays() {
        assertEquals("our boat and the boating club", Ear("Boating trips for families").fix("our boat and the boating club"))
        assertEquals("the boat vote", Ear("A boat for every vote").fix("the boat vote"))
        assertEquals("the best boat I ever had", Ear("Business pitch").fix("the best boat I ever had"))
        // Said for real, and too common to change without a second sign.
        assertEquals("in the past we wore fast fashion", Ear("Fast fashion should be taxed").fix("in the past we wore past passion"))
    }

    @Test
    fun scriptsCountAsMuchAsTheTopic() {
        assertEquals("the vet will visit the village", Ear("My pitch", "Our vet visits every village.").fix("the bet will bisit the billage"))
    }

    @Test
    fun aFewCluesAreEnoughWithoutTheTopic() {
        assertEquals("the election is near so vote for a new mayor", Ear("My pitch").fix("the election is near so boat for a new mayor"))
        assertEquals("take the boat to the island", Ear("My pitch").fix("take the boat to the island"))
    }

    @Test
    fun wordsThatDoNotExistAreSpelledOut() {
        assertEquals("Forty families, first of all, have very few", Ear("My pitch").fix("Porty pamilies, pirst of all, have bery pew"))
    }

    @Test
    fun namesAreLeftAlone() {
        assertEquals("Few people know. According to Pew Research, few do", Ear("My pitch").fix("Pew people know. According to Pew Research, pew do"))
    }

    @Test
    fun numbersAreCounted() {
        assertEquals("three weeks and five hundred pesos at three in the morning", Ear("My pitch").fix("tree weeks and pipe hundred pesos at tree in the morning"))
        assertEquals("poor people under a tree in the park", Ear("My pitch").fix("poor people under a tree in the park"))
        assertEquals("one tree years ago", Ear("Plant a tree").fix("one tree years ago"))
    }

    @Test
    fun timesStayAndNothingIsWorkedOutTwice() {
        val ear = Ear("Voting should be mandatory")
        val heard = Heard(listOf(Word("My", 0f, .2f), Word("boat.", .3f, .6f)), "Um, boating is")
        val fixed = ear.hear(heard)
        assertEquals(listOf(Word("My", 0f, .2f), Word("vote.", .3f, .6f)), fixed.words)
        assertEquals("Um, voting is", fixed.partial)
        assertSame(fixed.words, ear.hear(heard.copy(levels = listOf(50))).words)
    }

    @Test
    fun piecesBecomeWords() {
        val reader = PieceReader()
        assertEquals(listOf(Word("I", 1f, 1.24f)), reader.read(listOf(" I", " ", "vo"), floatArrayOf(.25f, .5f, .5f), from = 1f))
        assertEquals("vo", reader.partial)
        val all = listOf(" I", " ", "vo", "ting", ",", "▁um", ".")
        assertEquals(listOf(Word("voting,", 1.25f, 1.74f)), reader.read(all, floatArrayOf(.25f, .5f, .5f, .75f, 1f, 2.25f, 2.5f), from = 1f))
        assertEquals(Word("um.", 3f, 3.24f), reader.endPhrase())
        assertEquals(null, reader.endPhrase())
        assertEquals(emptyList(), reader.read(listOf(" New"), floatArrayOf(.1f), from = 5f))
        assertEquals("New", reader.endPhrase()?.text)
    }
}
