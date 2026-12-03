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

package net.cdahmedeh.poetwrite.search;

import net.cdahmedeh.poetwrite.analysis.RhymeMatcher.Kind;
import net.cdahmedeh.poetwrite.lexicon.Lexicon;
import net.cdahmedeh.poetwrite.pronunciation.Pronouncer;
import net.cdahmedeh.poetwrite.search.RhymeSearch.Suggestion;
import net.cdahmedeh.poetwrite.search.RhymeSearch.Target;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RhymeSearchTest {

    static final Lexicon LEXICON;
    static final Pronouncer PRONOUNCER;

    static {
        try {
            LEXICON = Lexicon.load();
            PRONOUNCER = Pronouncer.load();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<Suggestion> search(String rhymeWith, String meaning) {
        Target target = new Target(rhymeWith, PRONOUNCER.pronounce(rhymeWith).phonemes());
        return RhymeSearch.search(List.of(target), meaning, LEXICON, PRONOUNCER, 30);
    }

    private static List<String> words(List<Suggestion> suggestions) {
        return suggestions.stream().map(Suggestion::word).toList();
    }

    @Test
    void rhymesThatMeanSomething() {
        List<Suggestion> fear = search("night", "fear");
        assertEquals("fright", fear.get(0).word());
        assertEquals(Kind.FULL, fear.get(0).kind());
        assertEquals("ight", fear.get(0).ending());

        assertTrue(words(search("forget", "sorrow")).contains("regret"));
        assertTrue(words(search("sky", "cry")).contains("sigh"));
    }

    @Test
    void fullRhymesComeFirst() {
        List<Suggestion> suggestions = search("heart", "pain");
        boolean seenSlant = false;
        for (Suggestion s : suggestions) {
            if (!s.full()) seenSlant = true;
            else assertFalse(seenSlant, "full rhyme after a slant one: " + words(suggestions));
        }
    }

    @Test
    void strongestRhymesFirst() {
        // Full, then slant on more syllables, then by kind.
        List<Suggestion> suggestions = search("heart", "pain");
        for (int i = 1; i < suggestions.size(); i++) {
            Suggestion before = suggestions.get(i - 1), after = suggestions.get(i);
            if (before.full() != after.full()) continue;
            if (!before.full()) assertTrue(before.syllables() >= after.syllables(), words(suggestions).toString());
        }
    }

    @Test
    void countsTheSyllablesThatRhyme() {
        assertEquals(1, search("night", "fear").get(0).syllables());             // fright
        Suggestion apprehension = search("obsessions", "fear").stream()
                .filter(s -> s.word().equals("apprehension")).findFirst().orElseThrow();
        assertEquals(Kind.VOWEL, apprehension.kind());
        assertEquals(2, apprehension.syllables());                             // -hension / -sessions
        assertEquals(1, RhymeSearch.syllablesFrom(List.of("L", "AH1", "V"), 2)); // "-v" of love
        assertEquals(2, RhymeSearch.syllablesFrom(
                List.of("D", "IH0", "P", "L", "IY1", "T", "AH0", "B", "AH0", "L"), 5)); // "-table"
    }

    @Test
    void slantRhymesNeedADirectLinkInMeaning() {
        // joyfulness is another feeling, like fear, and only shares "-ness".
        List<String> fear = words(search("numbness", "fear"));
        assertTrue(fear.contains("fearfulness"));
        assertFalse(fear.contains("joyfulness"));
    }

    @Test
    void leavesOutTheTargetAndWordsBuiltOnIt() {
        assertFalse(words(search("time", "end")).contains("showtime"));
        assertFalse(words(search("ambitions", "dream")).contains("ambition"));
        assertTrue(RhymeSearch.builtOn("showtime", "time"));
        assertTrue(RhymeSearch.builtOn("ambition", "ambitions"));
        assertFalse(RhymeSearch.builtOn("fright", "night"));
    }

    @Test
    void rhymesWithAnyOfSeveralTargets() {
        Target night = new Target("night", PRONOUNCER.pronounce("night").phonemes());
        Target day = new Target("day", PRONOUNCER.pronounce("day").phonemes());
        List<Suggestion> suggestions = RhymeSearch.search(List.of(night, day), "happy", LEXICON, PRONOUNCER, 30);
        assertTrue(words(suggestions).contains("gay"));
        assertEquals("day", suggestions.get(words(suggestions).indexOf("gay")).target().word());
    }

    @Test
    void leavesOutLooseRhymes() {
        // numbness shares only "-us" with curious and suspicious, and only
        // its stressed vowel with rummy. The "-ness" words stay.
        List<String> funny = words(search("numbness", "funny"));
        assertFalse(funny.contains("curious"));
        assertFalse(funny.contains("suspicious"));
        assertFalse(funny.contains("humorous"));
        assertFalse(funny.contains("rummy"));
        assertTrue(funny.contains("funniness"));
    }

    @Test
    void nothingFoundIsEmpty() {
        assertEquals(List.of(), search("refuge", "blorptastic"));
    }

    private static List<Target> rhymeWith(String word) {
        return List.of(new Target(word, PRONOUNCER.pronounce(word).phonemes()));
    }

    @Test
    void linkedSearches() {
        List<String> opposite = words(RhymeSearch.searchLinked(rhymeWith("night"), "dark", Lexicon.Link.OPPOSITE,
                LEXICON, PRONOUNCER, 20));
        assertTrue(opposite.contains("light"), opposite.toString());
        List<String> kinds = words(RhymeSearch.searchLinked(rhymeWith("night"), "light", Lexicon.Link.NARROWER,
                LEXICON, PRONOUNCER, 20));
        assertTrue(kinds.containsAll(List.of("moonlight", "starlight", "candlelight")), kinds.toString());
        List<String> parts = words(RhymeSearch.searchLinked(rhymeWith("night"), "day", Lexicon.Link.PARTS,
                LEXICON, PRONOUNCER, 20));
        assertTrue(parts.contains("daylight"), parts.toString());
    }

    @Test
    void anyWord() {
        List<Suggestion> night = RhymeSearch.searchAny(rhymeWith("night"), LEXICON, PRONOUNCER, 30);
        List<String> words = words(night);
        assertTrue(words.containsAll(List.of("right", "light", "bright")), words.toString());
        assertTrue(night.stream().allMatch(Suggestion::full));
        assertTrue(words.stream().allMatch(w -> w.length() > 1 && !w.contains("-")), words.toString());
        assertFalse(words.contains("nights"));

        // Plurals count as dictionary words; full rhymes come before same-ending ones.
        List<Suggestion> reflections = RhymeSearch.searchAny(rhymeWith("reflections"), LEXICON, PRONOUNCER, 30);
        assertTrue(words(reflections).contains("directions"), words(reflections).toString());
        boolean seenSlant = false;
        for (Suggestion s : reflections) {
            if (!s.full()) seenSlant = true;
            else assertFalse(seenSlant, "full rhyme after a slant one");
            assertTrue(s.full() || s.kind() == Kind.ENDING);
        }
    }
}
