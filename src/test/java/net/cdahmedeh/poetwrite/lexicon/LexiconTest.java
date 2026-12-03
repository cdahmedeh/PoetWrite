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

package net.cdahmedeh.poetwrite.lexicon;

import net.cdahmedeh.poetwrite.lexicon.Lexicon.PartOfSpeech;
import net.cdahmedeh.poetwrite.lexicon.Lexicon.Related;
import net.cdahmedeh.poetwrite.lexicon.Lexicon.Relation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LexiconTest {

    static final Lexicon LEXICON = load();

    static Lexicon load() {
        try {
            return Lexicon.load();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void sensesComeMostCommonFirst() {
        Lexicon.Sense first = LEXICON.senses("dark").get(0);
        assertEquals(PartOfSpeech.ADJECTIVE, first.partOfSpeech());
        assertTrue(first.definition().contains("light"), first.definition());
        assertEquals(List.of(), LEXICON.senses("blorptastic"));
    }

    @Test
    void completionIsByFrequency() {
        assertEquals("dark", LEXICON.complete("dar", 5).get(0));
        assertTrue(LEXICON.complete("Dar", 5).contains("dare"));
        assertEquals(List.of(), LEXICON.complete("", 5));
    }

    @Test
    void frequency() {
        assertTrue(LEXICON.frequency("night") > LEXICON.frequency("gloaming"));
        assertTrue(LEXICON.frequency("gloaming") > 0);
        assertEquals(0.0, LEXICON.frequency("blorptastic"));
    }

    @Test
    void relatedWords() {
        List<Related> related = LEXICON.related("fear");
        Related fright = related.stream().filter(r -> r.word().equals("fright")).findFirst().orElseThrow();
        assertEquals(Relation.SYNONYM, fright.relation());
        assertTrue(related.stream().noneMatch(r -> r.word().equals("fear")));
        assertTrue(related.stream().allMatch(r -> Lexicon.isSingleWord(r.word())));
        // Best first.
        for (int i = 1; i < related.size(); i++) {
            assertTrue(related.get(i - 1).weight() >= related.get(i).weight());
        }
    }

    @Test
    void baseForms() {
        assertEquals("walk", LEXICON.baseForm("walked", PartOfSpeech.VERB));
        assertEquals("run", LEXICON.baseForm("ran", PartOfSpeech.VERB));       // irregular table
        assertEquals("go", LEXICON.baseForm("gone", PartOfSpeech.VERB));
        assertEquals("vie", LEXICON.baseForm("vies", PartOfSpeech.VERB));
        assertEquals("petrify", LEXICON.baseForm("Petrified", PartOfSpeech.VERB));
        assertEquals("melt", LEXICON.baseForm("melting", PartOfSpeech.VERB));
        assertEquals("dim", LEXICON.baseForm("dimmest", PartOfSpeech.ADJECTIVE));  // undoubled
        assertEquals("happy", LEXICON.baseForm("happiest", PartOfSpeech.ADJECTIVE));
        assertEquals("good", LEXICON.baseForm("better", PartOfSpeech.ADJECTIVE));
        assertEquals("reflection", LEXICON.baseForm("reflections", PartOfSpeech.NOUN));
        assertEquals("mind", LEXICON.baseForm("mind's", PartOfSpeech.NOUN));
        assertEquals("night", LEXICON.baseForm("night", PartOfSpeech.NOUN));
        assertNull(LEXICON.baseForm("blorptastic", PartOfSpeech.NOUN));
        assertNull(LEXICON.baseForm("quickly", PartOfSpeech.VERB));
    }

    @Test
    void meaningsOnlyForThePartOfSpeech() {
        var verb = LEXICON.meanings("fight", PartOfSpeech.VERB);
        assertFalse(verb.isEmpty());
        assertTrue(verb.stream().allMatch(s -> s.partOfSpeech() == PartOfSpeech.VERB));
        var noun = LEXICON.meanings("fight", PartOfSpeech.NOUN);
        assertFalse(noun.isEmpty());
        assertTrue(noun.stream().allMatch(s -> s.partOfSpeech() == PartOfSpeech.NOUN));
    }

    @Test
    void linkedWords() {
        assertTrue(words(LEXICON.linked("dark", Lexicon.Link.OPPOSITE, 20)).contains("light"));
        assertTrue(words(LEXICON.linked("love", Lexicon.Link.OPPOSITE, 20)).contains("hate"));
        assertTrue(words(LEXICON.linked("tree", Lexicon.Link.PARTS, 20)).contains("trunk"));
        assertTrue(words(LEXICON.linked("tree", Lexicon.Link.WHOLES, 20)).contains("forest"));
        assertEquals(List.of(), LEXICON.linked("blorptastic", Lexicon.Link.SAME_MEANING, 20));
        assertFalse(words(LEXICON.linked("dark", Lexicon.Link.SAME_MEANING, 20)).contains("dark"));
        // Words whose main meaning is the link come first: kinds of tree are
        // willow and elm before coffee (first of all a drink).
        List<String> trees = words(LEXICON.linked("tree", Lexicon.Link.NARROWER, 40));
        assertTrue(trees.indexOf("willow") >= 0 && trees.indexOf("willow") < 12, trees.toString());
        assertTrue(!trees.contains("coffee") || trees.indexOf("coffee") > trees.indexOf("willow"));
    }

    @Test
    void realWords() {
        assertTrue(LEXICON.isRealWord("knight"));
        assertTrue(LEXICON.isRealWord("their"));     // not in WordNet, but very common
        assertFalse(LEXICON.isRealWord("nite"));
        assertTrue(LEXICON.isRealWord("directions"));  // a form of "direction"
    }

    private static List<String> words(List<Lexicon.Linked> linked) {
        return linked.stream().map(Lexicon.Linked::word).toList();
    }
}
