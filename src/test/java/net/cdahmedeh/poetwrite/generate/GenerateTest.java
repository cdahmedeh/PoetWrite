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


package net.cdahmedeh.poetwrite.generate;

import net.cdahmedeh.poetwrite.analysis.PoemAnalysis;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.LineAnalysis;
import net.cdahmedeh.poetwrite.analysis.PoemAnalyzer;
import net.cdahmedeh.poetwrite.analysis.RhymeMatcher;
import net.cdahmedeh.poetwrite.generate.LineMaker.Line;
import net.cdahmedeh.poetwrite.generate.LineMaker.Target;
import net.cdahmedeh.poetwrite.generate.Remixer.Change;
import net.cdahmedeh.poetwrite.generate.Remixer.Remix;
import net.cdahmedeh.poetwrite.generate.Stanzas.Form;
import net.cdahmedeh.poetwrite.generate.Stanzas.Stanza;
import net.cdahmedeh.poetwrite.generate.WordBank.Entry;
import net.cdahmedeh.poetwrite.grammar.Inflections;
import net.cdahmedeh.poetwrite.grammar.PartOfSpeechTagger;
import net.cdahmedeh.poetwrite.lexicon.Lexicon;
import net.cdahmedeh.poetwrite.poem.PoemParser;
import net.cdahmedeh.poetwrite.pronunciation.Pronouncer;
import net.cdahmedeh.poetwrite.search.WordFinder;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** The generators, with RiTa's real dictionary and inflections. */
class GenerateTest {

    private static final Pronouncer PRONOUNCER;
    private static final Lexicon LEXICON;
    private static final WordBank ALL;
    private static final WordBank EVOCATIVE;

    static {
        try {
            PRONOUNCER = Pronouncer.load();
            LEXICON = Lexicon.load();
            WordBank.Inflector inflector = new WordBank.Inflector() {
                @Override public String plural(String noun) { return Inflections.plural(noun); }
                @Override public String thirdPerson(String verb) { return Inflections.thirdPerson(verb); }
                @Override public String past(String verb) { return Inflections.past(verb); }
                @Override public String gerund(String verb) { return Inflections.gerund(verb); }
            };
            ALL = WordBank.build(Inflections::forEachDictionaryWord, inflector, PRONOUNCER, LEXICON);
            EVOCATIVE = WordBank.evocative(inflector, PRONOUNCER, LEXICON);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static final String POEM = """
            The city sleeps beneath the rain,
            And every window holds a flame.
            I walked the river's edge again
            To hear the water speak your name.

            The bridges hum a quiet tune,
            The lanterns sway above the street,
            And somewhere past the hollow moon
            A stranger listens for your feet.
            """;

    private static LineMaker maker() {
        return new LineMaker(Vocabulary.of(Vocabulary.Source.EVOCATIVE, ALL, EVOCATIVE, List.of(), LEXICON), PRONOUNCER);
    }

    private static LineAnalysis scan(String line) {
        return PoemAnalyzer.analyze(PoemParser.parse(line), PRONOUNCER).lines().get(0);
    }

    private static Entry entry(WordBank bank, String word, String tag) {
        for (Entry e : bank.entries()) if (e.word().equals(word) && e.tag().equals(tag)) return e;
        return null;
    }

    // ---- Word banks --------------------------------------------------------

    @Test
    void banksHaveEveryFormOfAWord() {
        assertNotNull(entry(EVOCATIVE, "leaves", "nns"));
        assertEquals("leaf", entry(EVOCATIVE, "leaves", "nns").lemma());
        assertNotNull(entry(EVOCATIVE, "sings", "vbz"));
        assertNotNull(entry(EVOCATIVE, "sang", "vbd"));
        assertNotNull(entry(EVOCATIVE, "kneeling", "vbg"));
        assertNotNull(entry(ALL, "rivers", "nns"));
    }

    @Test
    void banksLeaveOutSlipsAndGrammarWords() {
        assertNull(entry(EVOCATIVE, "flied", "vbd"));          // RiTa's past of "fly"
        assertNull(entry(ALL, "preferred", "vbg"));            // a mistagged gerund
        assertNull(entry(ALL, "above", "jj"));                 // a preposition
        assertNull(entry(ALL, "is", "vbz"));
        assertNull(entry(ALL, "course", "vb"));                // a noun first
        assertNull(entry(EVOCATIVE, "grief", "nns"));          // no plural
    }

    @Test
    void entriesKnowTheirSound() {
        Entry river = entry(EVOCATIVE, "river", "nn");
        assertEquals(2, river.syllables());
        assertEquals("/x", river.stress());
        assertEquals("R", river.startSound());
        assertEquals(WordBank.rhyme(PRONOUNCER.pronounce("shiver").phonemes()), river.rhyme());
    }

    // ---- Lines -------------------------------------------------------------

    @Test
    void linesHaveTheSyllablesAsked() {
        Random random = new Random(1);
        for (int syllables : List.of(2, 5, 7, 8, 10)) {
            List<Line> lines = maker().make(Target.free().syllables(syllables), random, 5);
            assertFalse(lines.isEmpty(), "syllables " + syllables);
            for (Line line : lines) assertEquals(syllables, scan(line.text()).syllables(), line.text());
        }
    }

    @Test
    void linesScanInTheMeterAsked() {
        List<Line> lines = maker().make(Target.free().meter("x/x/x/x/", "iambic tetrameter"), new Random(2), 6);
        assertFalse(lines.isEmpty());
        for (Line line : lines) assertEquals("iambic tetrameter", scan(line.text()).meter().name(), line.text());
    }

    @Test
    void rhymingLinesEndOnAnExactRhyme() {
        List<String> night = PRONOUNCER.pronounce("night").phonemes();
        List<Line> lines = maker().make(Target.free().rhyme(WordBank.rhyme(night), Set.of("night")), new Random(3), 6);
        assertFalse(lines.isEmpty());
        for (Line line : lines) {
            String end = line.endWord();
            assertNotEquals("night", end);
            assertEquals(RhymeMatcher.Kind.FULL, RhymeMatcher.compare(night, PRONOUNCER.pronounce(end).phonemes()).kind(), line.text());
        }
    }

    @Test
    void alliteratingLinesStartEveryChosenWordAlike() {
        for (Line line : maker().make(Target.free().alliterating("S"), new Random(4), 5)) {
            for (LineMaker.Word word : line.words()) {
                if (word.tag() == null) continue;
                assertEquals("S", WordFinder.startSound(PRONOUNCER.pronounce(word.text()).phonemes()), line.text());
            }
        }
    }

    @Test
    void questionsEndWithAQuestionMark() {
        List<Line> lines = maker().make(Target.free().mood(LineGrammar.Mood.QUESTION), new Random(5), 5);
        assertFalse(lines.isEmpty());
        for (Line line : lines) assertTrue(line.text().endsWith("?"), line.text());
    }

    @Test
    void linesStartWithACapitalAndUseAnBeforeAVowel() {
        for (Line line : maker().make(Target.free(), new Random(6), 30)) {
            assertTrue(Character.isUpperCase(line.text().charAt(0)), line.text());
            assertFalse(line.text().matches(".*\\b[Aa] [aeiou].*"), line.text());
        }
    }

    // ---- Stanzas and others --------------------------------------------------

    @Test
    void stanzasRhymeInTheirScheme() {
        List<Stanza> stanzas = Stanzas.make(Form.QUATRAIN.lines, maker(), new Random(7), 2);
        assertFalse(stanzas.isEmpty());
        for (Stanza stanza : stanzas) {
            List<Line> lines = stanza.lines();
            assertEquals(4, lines.size());
            assertRhyme(lines.get(0), lines.get(2));
            assertRhyme(lines.get(1), lines.get(3));
            for (Line line : lines) assertEquals(8, line.syllables());
        }
    }

    private static void assertRhyme(Line a, Line b) {
        assertEquals(RhymeMatcher.Kind.FULL, RhymeMatcher.compare(PRONOUNCER.pronounce(a.endWord()).phonemes(),
                PRONOUNCER.pronounce(b.endWord()).phonemes()).kind(), a.text() + " / " + b.text());
        assertNotEquals(a.endWord(), b.endWord());
    }

    @Test
    void haikuAreFiveSevenFive() {
        for (Stanza haiku : Stanzas.make(Form.HAIKU.lines, maker(), new Random(8), 3)) {
            assertEquals(List.of(5, 7, 5), haiku.lines().stream().map(Line::syllables).toList());
        }
    }

    @Test
    void acrosticsSpellTheirWord() {
        for (List<String> lines : Extras.acrostics("moon", maker(), new Random(9), 2)) {
            StringBuilder initials = new StringBuilder();
            for (String line : lines) initials.append(Character.toLowerCase(line.charAt(0)));
            assertEquals("moon", initials.toString());
        }
    }

    @Test
    void everyFigureIsMadeWhole() {
        Vocabulary words = maker().vocabulary();
        for (Figures.Kind kind : Figures.Kind.values()) {
            List<String> figures = Figures.make(kind, words, new Random(10), 5);
            assertFalse(figures.isEmpty(), kind.label);
            for (String figure : figures) assertFalse(figure.contains("null") || figure.isBlank(), figure);
        }
    }

    @Test
    void titlesAreInTitleCase() {
        for (String title : Extras.titles(maker().vocabulary(), new Random(11), 10)) {
            assertTrue(Character.isUpperCase(title.charAt(0)), title);
            assertFalse(title.contains(" Of ") || title.contains(" The "), title);
        }
    }

    // ---- From the poem -------------------------------------------------------

    private static List<List<FromPoem.Word>> poemWords() {
        PoemAnalysis analysis = PoemAnalyzer.analyze(PoemParser.parse(POEM), PRONOUNCER, PartOfSpeechTagger.rita(), LEXICON);
        List<List<FromPoem.Word>> lines = new ArrayList<>();
        for (LineAnalysis line : analysis.lines()) {
            if (line.words().isEmpty()) continue;
            lines.add(line.words().stream().map(w -> new FromPoem.Word(w.text(), w.tag())).toList());
        }
        return lines;
    }

    @Test
    void fromThePoemUsesOnlyItsWordsAndNoneOfItsLines() {
        List<List<FromPoem.Word>> poem = poemWords();
        Set<String> words = new HashSet<>();
        Set<String> lines = new HashSet<>();
        for (List<FromPoem.Word> line : poem) {
            line.forEach(w -> words.add(w.text().toLowerCase()));
            lines.add(String.join(" ", line.stream().map(w -> w.text().toLowerCase()).toList()));
        }
        for (FromPoem.Kind kind : FromPoem.Kind.values()) {
            assertTrue(FromPoem.enough(kind, poem), kind.label);
            List<String> made = FromPoem.make(kind, poem, new Random(12), 5);
            assertFalse(made.isEmpty(), kind.label);
            for (String line : made) {
                assertFalse(lines.contains(line.toLowerCase()), line);
                for (String word : line.split(" ")) assertTrue(words.contains(word.toLowerCase()), kind.label + ": " + word);
            }
        }
    }

    @Test
    void poemWordsAreFavoured() {
        List<String> words = new ArrayList<>();
        for (List<FromPoem.Word> line : poemWords()) for (FromPoem.Word w : line) words.add(w.text());
        Vocabulary vocabulary = Vocabulary.of(Vocabulary.Source.POEM, ALL, EVOCATIVE, words, LEXICON);
        Set<String> lemmas = new HashSet<>();
        for (String w : words) lemmas.add(WordFinder.dictionaryForm(w, LEXICON));
        int fromPoem = 0, filled = 0;
        for (Line line : new LineMaker(vocabulary, PRONOUNCER).make(Target.free(), new Random(13), 20)) {
            for (LineMaker.Word word : line.words()) {
                if (word.tag() == null) continue;
                filled++;
                if (lemmas.contains(WordFinder.dictionaryForm(word.text(), LEXICON))) fromPoem++;
            }
        }
        assertTrue(fromPoem > filled / 2, fromPoem + " of " + filled);
    }

    // ---- Changing a line -----------------------------------------------------

    private static List<Remixer.Token> tokens(String line) {
        LineAnalysis analysis = PoemAnalyzer.analyze(PoemParser.parse(line), PRONOUNCER, PartOfSpeechTagger.rita(), LEXICON).lines().get(0);
        return analysis.words().stream().map(w -> new Remixer.Token(w.text(), w.start(), w.end(), w.tag())).toList();
    }

    @Test
    void changingNounsKeepsTheRestOfTheLine() {
        String line = "The city sleeps beneath the rain,";
        List<Remix> remixes = Remixer.remix(line, tokens(line), Change.NOUNS, maker().vocabulary(), PRONOUNCER, new Random(14), 4);
        assertFalse(remixes.isEmpty());
        for (Remix remix : remixes) {
            assertTrue(remix.text().startsWith("The "), remix.text());
            assertTrue(remix.text().endsWith(" sleeps beneath the rain,"), remix.text());
            assertEquals(List.of("city"), remix.from());
        }
    }

    @Test
    void keepingTheRhythmKeepsTheMeterAndTheRhyme() {
        String line = "The city sleeps beneath the rain,";
        for (Remix remix : Remixer.remix(line, tokens(line), Change.SAME_RHYTHM, maker().vocabulary(), PRONOUNCER, new Random(15), 4)) {
            assertEquals("iambic tetrameter", scan(remix.text()).meter().name(), remix.text());
            String end = remix.to().get(remix.to().size() - 1).toLowerCase();
            assertEquals(RhymeMatcher.Kind.FULL, RhymeMatcher.compare(PRONOUNCER.pronounce("rain").phonemes(),
                    PRONOUNCER.pronounce(end).phonemes()).kind(), remix.text());
        }
    }

    @Test
    void anArticleFollowsItsNewWord() {
        String line = "I saw a lantern in the dark";
        for (Remix remix : Remixer.remix(line, tokens(line), Change.NOUNS, maker().vocabulary(), PRONOUNCER, new Random(16), 8)) {
            assertFalse(remix.text().matches(".*\\ba [aeiou].*"), remix.text());
            assertFalse(remix.text().matches(".*\\ban [^aeiou].*"), remix.text());
        }
    }
}
