/**
 * PoetWrite - A Poetry Writing Application
 * Copyright (C) 2026 Ahmed El-Hajjar
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */


package net.cdahmedeh.poetwrite.ai;

import net.cdahmedeh.poetwrite.analysis.PoemAnalyzer;
import net.cdahmedeh.poetwrite.lexicon.Lexicon;
import net.cdahmedeh.poetwrite.poem.PoemParser;
import net.cdahmedeh.poetwrite.pronunciation.Pronouncer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

/** The writing assistant, with a scripted stand-in for the model. */
class AssistantTest {

    private static final Pronouncer PRONOUNCER;
    private static final Lexicon LEXICON;

    static {
        try {
            PRONOUNCER = Pronouncer.load();
            LEXICON = Lexicon.load();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Replies from a script, in order, and keeps what it was asked. */
    private static final class Scripted implements Chat {
        final Deque<String> replies = new ArrayDeque<>();
        final List<String> prompts = new ArrayList<>();

        Scripted(String... replies) {
            this.replies.addAll(List.of(replies));
        }

        @Override
        public String reply(List<Message> messages, Options options, Consumer<String> onText, BooleanSupplier cancelled) {
            prompts.add(messages.get(messages.size() - 1).content());
            String reply = replies.isEmpty() ? "" : replies.removeFirst();
            onText.accept(reply);
            return reply;
        }
    }

    private static final String CITY = """
            The city sleeps beneath the rain,
            And every window holds a flame.
            I walked the river's edge again
            To hear the water speak your name.

            The bridges hum a quiet tune,
            The lanterns sway above the street,
            And somewhere past the hollow moon""";

    private static PoemShape shape(String poem) {
        return PoemShape.of(PoemAnalyzer.analyze(PoemParser.parse(poem), PRONOUNCER));
    }

    private static Assistant assistant(Chat chat) {
        return new Assistant(chat, new Checks(PRONOUNCER, LEXICON, null, null), new Random(1));
    }

    // ---- Reading replies ---------------------------------------------------------

    @Test
    void cleanupKeepsTheVerseAndDropsTheChatter() {
        assertEquals("A stranger listens for your feet",
                Cleanup.line("Here's the next line:\n\n**\"A stranger listens for your feet\"** (8 syllables)"));
        assertEquals("The tide comes in", Cleanup.line("1. The tide comes in"));
        List<List<String>> stanzas = Cleanup.stanzas("""
                Sure! Here is a new verse:

                Chorus:
                We sing it loud
                We sing it proud

                I hope you like it!""");
        assertEquals(List.of(List.of("[Chorus]", "We sing it loud", "We sing it proud")), stanzas);
        assertEquals("The Salt Road", Cleanup.title("**Title: The Salt Road**\n\nline"));
        assertEquals(List.of("ember", "lantern", "coal"), Cleanup.items("ember\n- lantern\n2. coal\n", 10));
        assertEquals(List.of("ember", "lantern"), Cleanup.items("ember, lantern", 10));
    }

    // ---- Forms -------------------------------------------------------------------------

    @Test
    void typedFormsAreUnderstood() {
        Form song = Form.parse("free verse with chorus and rhyming scheme aabb");
        assertEquals("song", song.name());
        assertEquals("[Chorus]", song.sections().get(1).title());
        assertEquals("AABB", Form.scheme(song.sections().get(0).lines()));
        assertEquals(1, song.sections().get(3).repeats());
        assertTrue(song.extra().contains("free verse with chorus"));

        Form sonnet = Form.parse("a sonnet about the sea");
        assertEquals(14, sonnet.lineCount());
        assertEquals("iambic pentameter", sonnet.sections().get(0).lines().get(0).meter());

        Form quatrains = Form.parse("4 stanzas, abab, iambic tetrameter");
        assertEquals(4, quatrains.sections().size());
        assertEquals("ABAB", Form.scheme(quatrains.sections().get(0).lines()));
        assertEquals(8, quatrains.sections().get(0).lines().get(0).syllables());

        assertEquals("free verse", Form.parse("whatever feels right").name());
        assertFalse(Form.parse("an episode at the beach").name().equals("ode"));
    }

    @Test
    void formsDescribeTheirRhymesLineByLine() {
        String described = Form.describeLines(Form.PRESETS.get(1).sections().get(0).lines());
        assertTrue(described.contains("ABAB"), described);
        assertTrue(described.contains("line 1 with line 3, line 2 with line 4"), described);
        assertTrue(described.contains("8 syllables"), described);
    }

    // ---- The poem's shape --------------------------------------------------------------

    @Test
    void theNextLineRhymesWhereThePatternSays() {
        PoemShape shape = shape(CITY);
        assertTrue(shape.rhymed());
        assertTrue(shape.describe().contains("ABAB"), shape.describe());
        PoemShape.Expect next = shape.nextLine(1);
        assertEquals("street", next.rhymesWith());     // line 4 of an ABAB stanza rhymes with line 2
        assertEquals(8, next.syllables());
    }

    @Test
    void aLineInTheMiddleOfAStanzaFollowsTheLinesAboveIt() {
        PoemShape shape = shape(CITY + "\nA stranger listens for your feet.");
        // After "The lanterns sway above the street," (line 2 of the stanza): line 3 of ABAB rhymes with line 1.
        assertEquals("tune", shape.nextLine(1, 2).rhymesWith());
        // After line 1: line 2 starts the B rhyme.
        assertNull(shape.nextLine(1, 1).rhymesWith());
        // After a whole ABAB stanza, a fifth line starts the pattern over.
        assertNull(shape.nextLine(1, 4).rhymesWith());
    }

    @Test
    void freeVerseHasNoRhymeToKeep() {
        PoemShape shape = shape("I keep the window open\nfor the birds that never come\nand the radio low\n");
        assertFalse(shape.rhymed());
        assertNull(shape.nextLine(0).rhymesWith());
        assertTrue(shape.describe().contains("free verse"), shape.describe());
    }

    @Test
    void findsALineThatMissesItsRhyme() {
        PoemShape shape = shape(CITY + "\nA stranger listens for your bread.\n\nThe lamps go dark along the shore,\nThe boats are knocking at the pier,\nI do not know you anymore,\nAnd still I wait for you right here.");
        List<PoemShape.Problem> problems = shape.problems();
        assertTrue(problems.stream().anyMatch(p -> p.says().contains("line 8 doesn't rhyme with line 6 (street)")),
                problems.stream().map(PoemShape.Problem::says).toList().toString());
    }

    // ---- Writing -------------------------------------------------------------------------

    @Test
    void aNextLineIsCheckedForItsRhymeAndLength() throws IOException {
        Scripted chat = new Scripted("A stranger listens for your feet.");
        PoemShape shape = shape(CITY);
        Assistant.Suggestion s = assistant(chat).nextLine(shape, shape.nextLine(1), "darker", text -> { }, () -> false);
        assertEquals(List.of("A stranger listens for your feet."), s.lines());
        assertTrue(s.notes().contains("feet rhymes with street ✓"), s.notes().toString());
        assertTrue(s.notes().contains("8 syllables ✓"), s.notes().toString());
        assertTrue(chat.prompts.get(0).contains("rhymes with \"street\""));
        assertTrue(chat.prompts.get(0).contains("Direction from the poet: darker"));
        assertTrue(chat.prompts.get(0).contains("The bridges hum a quiet tune"));
    }

    @Test
    void aLineThatMissesItsRhymeIsSentBack() throws IOException {
        // The stanza's line 4 should rhyme with line 2, and doesn't; the second try does.
        Scripted chat = new Scripted("""
                Here is the next stanza:

                The ferry calls across the bay,
                The gulls are crying overhead,
                The morning takes the dark away,
                And no one hears a word I say.""",
                "And all the windows burn with red.");
        PoemShape shape = shape(CITY + "\nA stranger listens for your feet.");
        List<Form.Line> form = shape.nextStanza(1);
        Assistant.Suggestion s = assistant(chat).stanza(shape, form, "the next stanza", null, null, text -> { }, () -> false);
        assertEquals("And all the windows burn with red.", s.lines().get(3));
        assertTrue(s.notes().contains("rhymes ABAB ✓"), s.notes().toString());
        assertTrue(s.notes().stream().anyMatch(n -> n.contains("rewritten for the rhyme")), s.notes().toString());
        assertTrue(chat.prompts.get(1).contains("rhymes with \"overhead\""), chat.prompts.get(1));
    }

    @Test
    void aSongsChorusRepeatsWordForWord() throws IOException {
        Form song = Form.parse("song with chorus, aabb");
        Scripted chat = new Scripted("""
                Title: Paper Boats

                [Verse 1]
                We folded boats from yesterday,
                And sent them down the gutter's way,
                The rain kept every word we said,
                And carried it from bed to bed.

                [Chorus]
                Sail, sail, the street's a sea,
                Sail, sail, come back to me,
                The night is long, the water's deep,
                And paper boats don't go to sleep.

                [Verse 2]
                The corner store has closed its door,
                The puddles hold the sky and more,
                I watch the little fleet go by,
                Beneath a borrowed, open sky.

                [Chorus]
                Sail, sail, something else entirely""");
        Assistant.Suggestion s = assistant(chat).newPoem("childhood rain", song, "wistful", text -> { }, () -> false);
        assertEquals("Paper Boats", s.title());
        List<String> lines = s.lines();
        int first = lines.indexOf("[Chorus]"), second = lines.lastIndexOf("[Chorus]");
        assertTrue(second > first);
        assertEquals(lines.subList(first + 1, first + 5), lines.subList(second + 1, second + 5));
        assertTrue(chat.prompts.get(0).contains("[Verse 1]"));
        assertTrue(chat.prompts.get(0).contains("Topic: childhood rain"));
    }

    @Test
    void wordsComeBackWithTheirSyllables() throws IOException {
        Scripted chat = new Scripted("ember\nlantern — a light you carry\n3. torch\nflame");
        List<Assistant.Word> words = assistant(chat).words(CITY, "And every window holds a flame.", "flame", "something older", t -> { }, () -> false);
        assertEquals(List.of("ember", "lantern", "torch"), words.stream().map(Assistant.Word::text).toList());
        assertEquals(2, words.get(0).syllables());
    }

    @Test
    void answersComeBackAsProse() throws IOException {
        Scripted chat = new Scripted("**What's working:**\n- The rain and the flame\n- The turn in line 3");
        String answer = assistant(chat).answer(CITY, "What's working?", t -> { }, () -> false);
        assertEquals("What's working:\n• The rain and the flame\n• The turn in line 3", answer);
    }

    @Test
    void whatWasAskedLeavesOutThePoem() {
        String instruction = Assistant.instruction(Prompts.nextLine(shape(CITY), shape(CITY).nextLine(1), List.of(), null));
        assertFalse(instruction.contains("The city sleeps"));
        assertTrue(instruction.startsWith("2 stanzas so far"), instruction);
    }

    // -------------------------------------------------------------------------
    // How long

    @Test
    void formsTakeALength() {
        Form quatrains = Form.PRESETS.stream().filter(f -> f.name().equals("rhymed quatrains")).findFirst().orElseThrow();
        assertEquals(5, quatrains.withStanzas(5).stanzaCount());
        assertEquals(20, quatrains.withStanzas(5).lineCount());
        Form sonnet = Form.PRESETS.stream().filter(f -> f.name().equals("sonnet")).findFirst().orElseThrow();
        assertTrue(sonnet.fixedLength());
        assertSame(sonnet, sonnet.withStanzas(8), "a sonnet keeps its 14 lines");
        // A song: a verse and its chorus each time, the chorus repeated word for word.
        Form song = Form.PRESETS.stream().filter(f -> f.name().equals("song")).findFirst().orElseThrow().withStanzas(3);
        assertEquals(6, song.sections().size());
        assertEquals(1, song.sections().get(3).repeats());
        assertEquals("[Verse 3]", song.sections().get(4).title());
    }

    @Test
    void nextFewLinesKeepThePattern() {
        // ABAB quatrains, caret after the first two lines of a stanza: the next
        // two rhyme with the two above.
        PoemShape s = shape(CITY);
        PoemShape.Continuation next = s.nextLines(0, 2, 2);
        assertEquals(2, next.lines().size());
        assertEquals("rain", next.rhymesWith().get(0).endWord());
        assertEquals("flame", next.rhymesWith().get(1).endWord());
        // After a whole stanza, four more start the pattern over: new rhymes among themselves.
        PoemShape.Continuation fresh = s.nextLines(0, 4, 4);
        assertTrue(fresh.rhymesWith().isEmpty());
        assertEquals("ABAB", Form.scheme(fresh.lines()));
    }
}
