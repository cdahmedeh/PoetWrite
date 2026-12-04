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

import net.cdahmedeh.poetwrite.analysis.Meter.Scansion;
import net.cdahmedeh.poetwrite.analysis.RhymeMatcher.Kind;
import net.cdahmedeh.poetwrite.analysis.SoundDevices.Echo;
import net.cdahmedeh.poetwrite.lexicon.Lexicon.Link;
import net.cdahmedeh.poetwrite.lexicon.Lexicon.Sense;
import net.cdahmedeh.poetwrite.pronunciation.Phonemes;
import net.cdahmedeh.poetwrite.pronunciation.Pronunciation.Source;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Everything the gutter, the underlines and the hover popups show, for one
 * version of the poem. Immutable: a new one is made whenever the poem is
 * analysed again.
 */
public record PoemAnalysis(List<LineAnalysis> lines) {

    public static final PoemAnalysis EMPTY = new PoemAnalysis(List.of());

    /**
     * One line of the document.
     *
     * @param text      the line's text when it was analysed
     * @param number    its number among lines with text, from 1; 0 for lines without text
     * @param syllables syllables in its words; -1 if not worked out (yet)
     * @param rhyme     how its last word rhymes, or null if it doesn't
     * @param words     each word of the poem on the line, in order; empty if
     *                  not worked out (yet)
     * @param meter     its stresses and meter, or null if not worked out (yet)
     * @param echoes    its alliteration, assonance and internal rhymes
     * @param stanza    which stanza it's in, or null for lines without text
     */
    public record LineAnalysis(String text, int number, int syllables, LineRhyme rhyme, List<WordAnalysis> words,
                               Scansion meter, List<Echo> echoes, Stanza stanza) {
        public LineAnalysis {
            words = List.copyOf(words);
            echoes = List.copyOf(echoes);
        }
        public boolean hasSyllables() {
            return syllables > 0;
        }

        public boolean hasRhyme() {
            return rhyme != null;
        }

        /** The rhyme scheme letter, or "" if the line doesn't rhyme. */
        public String letter() {
            return rhyme == null ? "" : rhyme.letter();
        }

        /** Whether its rhyme is slant rather than full. */
        public boolean slant() {
            return rhyme != null && rhyme.kind().isSlant();
        }

        /** The word covering a position in the line's text, or null. */
        public WordAnalysis wordAt(int column) {
            for (WordAnalysis word : words) {
                if (column >= word.start() && column < word.end()) return word;
            }
            return null;
        }
    }

    /**
     * One word: how it sounds, how it splits into syllables, and what it is.
     *
     * @param text         as typed
     * @param start        where it starts in the line's text
     * @param end          where it ends (exclusive)
     * @param phonemes     its pronunciation in ARPAbet
     * @param source       where the pronunciation came from
     * @param written      the word cut into written syllables: pet, ri, fied
     * @param respelling   a readable respelling: PET-ruh-fyde
     * @param tag          its part-of-speech tag in context ("vbd"), or null
     * @param partOfSpeech that tag in plain words ("verb, past tense"), or null
     * @param baseForm     its dictionary form if different ("walked" -> "walk"), or null
     * @param meanings     its meanings as that part of speech, most common first; may be empty
     * @param homophones   other words that sound the same ("knight" for "night")
     * @param related      a few words linked to it in each way, for the meanings
     *                     shown: similar, opposite, broader... Links without any
     *                     are left out.
     * @param misspelled   whether the spell checker doesn't know it; false if
     *                     spelling wasn't checked
     */
    /**
     * Where a line sits among the poem's stanzas.
     *
     * @param number which stanza, counting from 1
     * @param line   which line of the stanza, counting from 1
     * @param lines  how many lines the stanza has
     * @param title  the [note] on the line just above the stanza, without its
     *               brackets ("Verse 3 - Rap"), or null
     */
    public record Stanza(int number, int line, int lines, String title) {}

    public record WordAnalysis(String text, int start, int end, List<String> phonemes, Source source,
                               List<String> written, String respelling,
                               String tag, String partOfSpeech, String baseForm, List<Sense> meanings,
                               List<String> homophones, Map<Link, List<String>> related, boolean misspelled) {
        public WordAnalysis {
            phonemes = List.copyOf(phonemes);
            written = List.copyOf(written);
            meanings = List.copyOf(meanings);
            homophones = List.copyOf(homophones);
            Map<Link, List<String>> copy = new EnumMap<>(Link.class);
            related.forEach((link, words) -> copy.put(link, List.copyOf(words)));
            related = Collections.unmodifiableMap(copy);
        }

        /** Words linked to this one in a way, for the meanings shown; empty if none. */
        public List<String> related(Link link) {
            return related.getOrDefault(link, List.of());
        }

        public List<String> opposites() {
            return related(Link.OPPOSITE);
        }

        /** What the word counts as when looking for repeats: its dictionary form, lowercase, without 's. */
        public String key() {
            if (baseForm != null) return baseForm;
            String plain = text.toLowerCase().replace('\u2019', '\'');
            return plain.endsWith("'s") ? plain.substring(0, plain.length() - 2) : plain;
        }

        public int syllables() {
            return (int) phonemes.stream().filter(Phonemes::isVowel).count();
        }
    }

    /**
     * How a line rhymes.
     *
     * @param letter   its group's letter
     * @param kind     full, or which kind of slant rhyme, with its best partner
     * @param start    where the rhyming letters start in the line's text
     * @param end      where they end (exclusive): the end of the last word
     * @param partners the other lines in its group, in order
     */
    public record LineRhyme(String letter, Kind kind, int start, int end, List<Partner> partners) {
        public LineRhyme {
            partners = List.copyOf(partners);
        }
    }

    /**
     * Another line in the same rhyme group.
     *
     * @param number its line number among lines with text
     * @param word   its last word, as typed
     */
    public record Partner(int number, String word) {}

    public PoemAnalysis {
        lines = List.copyOf(lines);
    }

    /**
     * The analysis that best fits a line of the editor right now. Analysis
     * runs in the background, so the editor is usually a keystroke or two
     * ahead of it:
     * <ol>
     *   <li>Same position, same text: up to date.</li>
     *   <li>Same text elsewhere: the line moved, say after pressing Enter
     *       above it. A line's syllables depend only on its text.</li>
     *   <li>Same position, different text: the line being typed. Its old
     *       values stay up until the new ones arrive, so nothing flickers.</li>
     * </ol>
     * Returns null if nothing fits.
     */
    public LineAnalysis find(int index, String text) {
        if (index < lines.size() && lines.get(index).text().equals(text)) {
            return lines.get(index);
        }
        LineAnalysis moved = nearestWithText(index, text);
        if (moved != null) return moved;
        return index < lines.size() ? lines.get(index) : null;
    }

    /**
     * The analysis of a line, only if it's for exactly this text: the line
     * may have moved, but not changed. For things that point at characters,
     * like underlines, where a stale position would mark the wrong letters.
     */
    public LineAnalysis findExact(int index, String text) {
        if (index < lines.size() && lines.get(index).text().equals(text)) {
            return lines.get(index);
        }
        return nearestWithText(index, text);
    }

    private LineAnalysis nearestWithText(int index, String text) {
        LineAnalysis best = null;
        int bestDistance = Integer.MAX_VALUE;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).text().equals(text) && Math.abs(i - index) < bestDistance) {
                best = lines.get(i);
                bestDistance = Math.abs(i - index);
            }
        }
        return best;
    }
}
