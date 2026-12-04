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

package net.cdahmedeh.poetwrite.analysis;

import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.LineAnalysis;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.LineRhyme;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.Partner;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.WordAnalysis;
import net.cdahmedeh.poetwrite.pronunciation.Pronunciation.Source;
import net.cdahmedeh.poetwrite.poem.PoemParser;
import net.cdahmedeh.poetwrite.pronunciation.Pronouncer;
import net.cdahmedeh.poetwrite.grammar.PartOfSpeechTagger;
import net.cdahmedeh.poetwrite.lexicon.Lexicon;
import net.cdahmedeh.poetwrite.spelling.SpellChecker;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class PoemAnalyzerTest {

    static final Pronouncer PRONOUNCER = load();

    private static Pronouncer load() {
        try {
            return Pronouncer.load();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static PoemAnalysis analyze(String resource) throws IOException {
        try (InputStream in = PoemAnalyzerTest.class.getResourceAsStream("/poems/" + resource)) {
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            return PoemAnalyzer.analyze(PoemParser.parse(text), PRONOUNCER);
        }
    }

    /** Only lines with text, as "number:syllables:letter", "~" marking a slant rhyme. */
    private static String summary(PoemAnalysis analysis) {
        return analysis.lines().stream()
                .filter(l -> l.number() > 0)
                .map(l -> l.number() + ":" + l.syllables() + ":" + l.letter() + (l.slant() ? "~" : ""))
                .collect(Collectors.joining(" "));
    }

    /**
     * The demo poem from the first PoetWrite. Syllables checked by hand.
     * The -tions, -able and -ness lines group as slant rhymes; the rest
     * don't rhyme within their stanzas.
     */
    @Test
    void fixated() throws IOException {
        assertEquals(
                "1:9:A~ 2:11:A~ 3:9:A~ 4:8: "
                        + "5:4: 6:11:B~ 7:9:B~ 8:8:B~ "
                        + "9:10:C~ 10:11:C~ 11:9:C~ 12:9:C~ "
                        + "13:6: 14:12: 15:7: "
                        + "16:5: 17:17: 18:7: 19:8: "
                        + "20:10: 21:11:",
                summary(analyze("fixated.poem")));
    }

    @Test
    void frostIsAabaBbcb() throws IOException {
        String letters = analyze("frost.poem").lines().stream()
                .filter(l -> l.number() > 0)
                .map(l -> l.letter().isEmpty() ? "-" : l.letter())
                .collect(Collectors.joining());
        assertEquals("AABABB-B", letters);
    }

    /** Each rhyming line's letter, as the gutter shows it ("A", "A~", "A="), "-" for none. */
    private static String scheme(PoemAnalysis analysis) {
        StringBuilder out = new StringBuilder();
        for (LineAnalysis line : analysis.lines()) {
            if (line.number() == 0) continue;
            if (out.length() > 0) out.append(' ');
            String mark = !line.slant() ? "" : line.rhyme().kind() == RhymeMatcher.Kind.ENDING ? "=" : "~";
            out.append(line.hasRhyme() ? line.letter() + mark : "-");
        }
        return out.toString();
    }

    @Test
    void exactAndSlantRhymes() throws IOException {
        // A worked example: every pair exact except dream / seems.
        assertEquals("A B A B C D~ C D~ E F E F G H G H", scheme(analyze("hours.poem")));
        // "=": only the unstressed ending is the same (soulless / powerlessness).
        assertEquals("A= A= A= B~ B~ C C", scheme(analyze("ness.poem")));
    }

    @Test
    void marksMisspelledWords() throws IOException {
        PoemAnalysis analysis = PoemAnalyzer.analyze(PoemParser.parse(
                "The moon was wierd and silver bright,\nWith Juliet o'er the nite [a note with typos: teh]\n"),
                PRONOUNCER, null, null, SpellChecker.load());
        List<String> misspelled = analysis.lines().stream().flatMap(line -> line.words().stream())
                .filter(WordAnalysis::misspelled).map(WordAnalysis::text).toList();
        // Names and poetic forms are fine; notes aren't the poem, so aren't checked.
        assertEquals(List.of("wierd", "nite"), misspelled);
    }

    @Test
    void linesAreDescribedByTheirOwnStanzaFirst() {
        // love and comes rhyme exactly with above and drums, a stanza away,
        // but with each other only slantly: that's what they show.
        PoemAnalysis analysis = PoemAnalyzer.analyze(PoemParser.parse(
                "The stars above\nThey beat like drums\n\n"
                + "I know this isn't love.\nIt's more like a race.\nWhen morning comes.\nHe disappears without a trace\n"),
                PRONOUNCER);
        assertEquals("A~ A~ A~ B A~ B", scheme(analysis));
    }

    @Test
    void dickinsonMixesSlantAndPerfect() throws IOException {
        List<LineAnalysis> lines = analyze("dickinson.poem").lines();
        assertEquals("A", lines.get(1).letter());   // soul
        assertTrue(lines.get(1).slant());
        assertEquals("A", lines.get(3).letter());   // all
        assertEquals("B", lines.get(5).letter());   // heard
        assertFalse(lines.get(5).slant());
        assertEquals("B", lines.get(7).letter());   // bird
    }

    @Test
    void freeVerseHasNoRhymes() throws IOException {
        assertTrue(analyze("free.poem").lines().stream().noneMatch(LineAnalysis::hasRhyme));
    }

    /** The letters each line rhymes on, as underlined in the editor. */
    private static List<String> endings(PoemAnalysis analysis) {
        return analysis.lines().stream()
                .filter(LineAnalysis::hasRhyme)
                .map(l -> l.text().substring(l.rhyme().start(), l.rhyme().end()))
                .toList();
    }

    @Test
    void rhymingLettersArePrecise() throws IOException {
        // soulless rhymes with the others on "ess"; powerlessness and vastness share "ness".
        // heard and word rhyme fully, on differently spelled endings.
        // grey and name share their vowel: a slant rhyme.
        assertEquals(List.of("ess", "ness", "ness", "ey", "ame", "eard", "ord"), endings(analyze("ness.poem")));
        assertEquals(List.of("ow", "ough", "ere", "ow", "eer", "ear", "ear"), endings(analyze("frost.poem")));
    }

    @Test
    void slantRhymesUnderlineWhatTheGroupShares() throws IOException {
        // darkness and harshness share a vowel and blackness shares "kness"
        // with darkness, but the whole group rhymes on "ness".
        // Double consonants split: "table", "sions", not "ttable", "ssions".
        assertEquals(List.of("tions", "tions", "sions", "table", "table", "table", "ness", "ness", "ness", "ness"),
                endings(analyze("fixated.poem")));
    }

    @Test
    void partnersAndKinds() throws IOException {
        LineRhyme vastness = analyze("ness.poem").lines().get(2).rhyme();
        assertEquals("A", vastness.letter());
        assertEquals(RhymeMatcher.Kind.ENDING, vastness.kind());
        assertEquals(List.of(new Partner(1, "soulless"), new Partner(2, "powerlessness")), vastness.partners());

        LineRhyme word = analyze("ness.poem").lines().get(7).rhyme();
        assertEquals(RhymeMatcher.Kind.FULL, word.kind());
        assertEquals(List.of(new Partner(6, "heard")), word.partners());
    }

    /** What the word hover shows. */
    @Test
    void wordsCarryPronunciationAndSyllables() {
        LineAnalysis line = PoemAnalyzer.analyze(
                PoemParser.parse("Petrified, (really) by depletable dreams"), PRONOUNCER).lines().get(0);

        // Asides aren't words of the poem.
        assertEquals(List.of("Petrified", "by", "depletable", "dreams"),
                line.words().stream().map(WordAnalysis::text).toList());

        WordAnalysis petrified = line.wordAt(3);
        assertEquals("PET-ruh-fyde", petrified.respelling());
        assertEquals(List.of("Pet", "ri", "fied"), petrified.written());
        assertEquals(3, petrified.syllables());
        assertEquals(Source.DICTIONARY, petrified.source());

        WordAnalysis depletable = line.wordAt(line.text().indexOf("depletable"));
        assertEquals(Source.DERIVED, depletable.source());
        assertEquals(4, depletable.written().size());

        assertNull(line.wordAt(line.text().indexOf("really")));
        assertNull(line.wordAt(9));     // the comma
    }

    @Test
    void numberingWithoutTheDictionary() {
        PoemAnalysis numbered = PoemAnalyzer.number(PoemParser.parse("[Title]\nfirst\n\n(aside)\nsecond"));
        assertEquals(List.of(0, 1, 0, 0, 2), numbered.lines().stream().map(LineAnalysis::number).toList());
        assertEquals(-1, numbered.lines().get(1).syllables());
    }

    @Test
    void findCopesWithAStaleAnalysis() {
        PoemAnalysis old = PoemAnalyzer.analyze(PoemParser.parse("one line\nanother line"), PRONOUNCER);
        // Enter pressed above: "another line" moved from index 1 to 2.
        assertEquals("another line", old.find(2, "another line").text());
        // Line 0 being typed: its old values stay until the new ones arrive.
        assertEquals("one line", old.find(0, "one line!").text());
        assertNull(old.find(5, "nowhere"));
    }

    private static Lexicon lexicon;

    private static Lexicon lexicon() {
        try {
            if (lexicon == null) lexicon = Lexicon.load();
            return lexicon;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Tags every word the way it's told, by text; the rest nouns. */
    private static PartOfSpeechTagger fakeTagger(Map<String, String> tags) {
        return new PartOfSpeechTagger(new PartOfSpeechTagger.Backend() {
            @Override public String[] pos(String[] tokens) {
                return Arrays.stream(tokens).map(t -> tags.getOrDefault(t, "nn")).toArray(String[]::new);
            }
            @Override public boolean isNoun(String word) { return true; }
            @Override public boolean isVerb(String word) { return false; }
            @Override public boolean isAdjective(String word) { return false; }
        });
    }

    @Test
    void wordsCarryPartOfSpeechBaseFormAndMeanings() {
        PartOfSpeechTagger tagger = fakeTagger(Map.of("Petrified", "jj", "by", "in", "my", "prp$",
                "reflections", "nns", "gone", "vbn", "to", "to", "fight", "vb", ",", ","));
        PoemAnalysis analysis = PoemAnalyzer.analyze(
                PoemParser.parse("Petrified by my mind's reflections,\ngone to fight\n"),
                PRONOUNCER, tagger, lexicon());

        WordAnalysis petrified = analysis.lines().get(0).words().get(0);
        assertEquals("jj", petrified.tag());
        assertEquals("adjective", petrified.partOfSpeech());
        assertEquals("petrify", petrified.baseForm());      // the verb's meanings stand in
        assertFalse(petrified.meanings().isEmpty());

        WordAnalysis minds = analysis.lines().get(0).words().get(3);
        assertEquals("mind's", minds.text());
        assertEquals("noun, possessive", minds.partOfSpeech());
        assertNull(minds.baseForm());                       // "mind" is no news
        assertFalse(minds.meanings().isEmpty());

        WordAnalysis reflections = analysis.lines().get(0).words().get(4);
        assertEquals("noun, plural", reflections.partOfSpeech());
        assertEquals("reflection", reflections.baseForm());

        WordAnalysis gone = analysis.lines().get(1).words().get(0);
        assertEquals("verb, past participle", gone.partOfSpeech());
        assertEquals("go", gone.baseForm());

        WordAnalysis to = analysis.lines().get(1).words().get(1);
        assertEquals("infinitive marker", to.partOfSpeech());   // the tag after it crosses no line
        assertTrue(to.meanings().isEmpty());
    }

    @Test
    void withoutTaggerWordsHaveNoPartOfSpeech() throws IOException {
        WordAnalysis word = analyze("fixated.poem").lines().stream()
                .flatMap(l -> l.words().stream()).findFirst().orElseThrow();
        assertNull(word.tag());
        assertNull(word.partOfSpeech());
        assertTrue(word.meanings().isEmpty());
    }

    @Test
    void wordsCarryHomophonesAndOpposites() {
        PartOfSpeechTagger tagger = fakeTagger(Map.of("dark", "jj", "is", "vbz"));
        PoemAnalysis analysis = PoemAnalyzer.analyze(PoemParser.parse("night is dark\n"), PRONOUNCER, tagger, lexicon());
        List<WordAnalysis> words = analysis.lines().get(0).words();
        assertEquals(List.of("knight"), words.get(0).homophones());
        assertEquals(List.of("light"), words.get(2).opposites());
        assertEquals("night", words.get(0).key());
        // night, a noun by default here: parts, similar words, and nothing hyphenated.
        assertTrue(words.get(0).related(Lexicon.Link.PARTS).contains("midnight"));
        assertTrue(words.get(0).related(Lexicon.Link.SAME_MEANING).contains("nighttime"));
        assertTrue(words.get(0).related(Lexicon.Link.PARTS).stream().noneMatch(w -> w.contains("-")));
    }

    @Test
    void stanzas() throws IOException {
        PoemAnalysis analysis = analyze("fixated.poem");
        LineAnalysis sky = analysis.lines().stream().filter(l -> l.text().startsWith("The sky")).findFirst().orElseThrow();
        assertEquals(new PoemAnalysis.Stanza(3, 1, 4, "Verse 3 - Rap"), sky.stanza());
        LineAnalysis vies = analysis.lines().stream().filter(l -> l.text().startsWith("vies")).findFirst().orElseThrow();
        assertEquals(new PoemAnalysis.Stanza(3, 4, 4, "Verse 3 - Rap"), vies.stanza());
        // Lines without text, like a lone [note], aren't in a stanza.
        assertNull(analysis.lines().get(0).stanza());
    }

    @Test
    void stanzaWithoutTitle() {
        PoemAnalysis analysis = PoemAnalyzer.analyze(PoemParser.parse("one line\n\ntwo lines\nhere\n"), PRONOUNCER);
        assertEquals(new PoemAnalysis.Stanza(2, 2, 2, null), analysis.lines().get(3).stanza());
    }
}
