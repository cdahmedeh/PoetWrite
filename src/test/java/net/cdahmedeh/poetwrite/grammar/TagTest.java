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

package net.cdahmedeh.poetwrite.grammar;

import net.cdahmedeh.poetwrite.grammar.Tag.Category;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TagTest {

    @Test
    void plainLabels() {
        assertEquals("noun", Tag.label("nn", "night", null));
        assertEquals("noun, plural", Tag.label("nns", "nights", null));
        assertEquals("verb, past tense", Tag.label("vbd", "walked", null));
        assertEquals("verb, past participle", Tag.label("vbn", "gone", null));
        assertEquals("adjective, superlative", Tag.label("jjs", "dimmest", null));
        assertEquals("possessive pronoun", Tag.label("prp$", "my", null));
    }

    @Test
    void prepositionOrConjunction() {
        assertEquals("preposition", Tag.label("in", "by", "prp$"));
        assertEquals("conjunction", Tag.label("in", "While", "prp"));
    }

    @Test
    void toBeforeVerbIsInfinitiveMarker() {
        assertEquals("infinitive marker", Tag.label("to", "to", "vb"));
        assertEquals("preposition", Tag.label("to", "to", "dt"));
        assertEquals("preposition", Tag.label("to", "to", null));
    }

    @Test
    void possessive() {
        assertEquals("noun, possessive", Tag.label("nn+pos", "mind's", null));
    }

    @Test
    void punctuationAndUnknownHaveNoLabel() {
        assertNull(Tag.label(".", ".", null));
        assertNull(Tag.label(null, "x", null));
    }

    @Test
    void categories() {
        assertEquals(Category.NOUN, Tag.category("nns"));
        assertEquals(Category.NOUN, Tag.category("nn+pos"));
        assertEquals(Category.VERB, Tag.category("vbg"));
        assertEquals(Category.ADJECTIVE, Tag.category("jjr"));
        assertEquals(Category.ADVERB, Tag.category("rb"));
        assertEquals(Category.OTHER, Tag.category("dt"));
        assertEquals(Category.OTHER, Tag.category(null));
    }
}
