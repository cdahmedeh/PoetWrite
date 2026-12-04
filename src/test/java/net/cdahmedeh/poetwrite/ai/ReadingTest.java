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

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Reading what the model finds in a poem, and placing it. */
class ReadingTest {

    private static final String POEM = """
            // About this poem
            The lanterns sway above the street,
            And somewhere past the hollow moon""";

    @Test
    void parsesOneFindingPerLine() {
        List<Reading.Finding> found = Reading.parse("""
                Here's what I found:
                1. **Metaphor** | "the hollow moon" | the moon as an empty shell
                imagery (sight) | The lanterns sway | a moving, lit street
                not a finding at all
                turn | And somewhere past | the poem looks""", false);
        assertEquals(2, found.size(), "the last line may still be being written");
        assertEquals("metaphor", found.get(0).device());
        assertEquals("the hollow moon", found.get(0).quote());
        assertEquals(Reading.Category.COMPARISON, found.get(0).category());
        assertEquals(Reading.Category.IMAGERY, found.get(1).category());
        assertEquals(3, Reading.parse("metaphor | a | b\nimagery | c | d\nturn | e | f", true).size());
    }

    @Test
    void categories() {
        assertEquals(Reading.Category.PERSON, Reading.category("personification"));
        assertEquals(Reading.Category.CONTRAST, Reading.category("oxymoron"));
        assertEquals(Reading.Category.EMPHASIS, Reading.category("hyperbole"));
        assertEquals(Reading.Category.SOUND, Reading.category("alliteration"));
        assertEquals(Reading.Category.SYMBOL, Reading.category("symbol"));
        assertEquals(Reading.Category.TURN, Reading.category("volta"));
        assertEquals(Reading.Category.OTHER, Reading.category("zeugma"));
    }

    @Test
    void findsQuotesIgnoringCaseSpacingAndPunctuation() {
        int[] at = Reading.locate(POEM, "The Hollow  Moon!");
        assertNotNull(at);
        assertEquals("the hollow moon", POEM.substring(at[0], at[1]));
        // Whole words only: "moo" isn't in "moon".
        assertNull(Reading.locate(POEM, "hollow moo"));
        // Across a comma.
        assertEquals("street,\nAnd", POEM.substring(Reading.locate(POEM, "street and")[0], Reading.locate(POEM, "street and")[1]));
    }

    @Test
    void aMisquoteIsPlacedByItsLongestRunOfWords() {
        int[] at = Reading.locate(POEM, "the lanterns sway above the city");
        assertNotNull(at);
        assertEquals("The lanterns sway above the", POEM.substring(at[0], at[1]));
        assertNull(Reading.locate(POEM, "the windows burn"), "words that aren't there aren't placed anywhere");
    }

    @Test
    void explanationLinesInOrder() {
        List<String> lines = Reading.explanation("""
                Sure! Here it is:
                **Subject:** a night street
                Themes: absence, distance
                - Tone: wistful
                Mood:
                Something else: ignored
                Sentiment: mixed""");
        assertEquals(List.of("Subject: a night street", "Themes: absence, distance", "Tone: wistful", "Sentiment: mixed"), lines);
    }
}
