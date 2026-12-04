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

import net.cdahmedeh.poetwrite.generate.WordBank.Entry;
import net.cdahmedeh.poetwrite.lexicon.Lexicon;
import net.cdahmedeh.poetwrite.lexicon.Lexicon.Link;
import net.cdahmedeh.poetwrite.search.WordFinder;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The words a generator draws from, in up to three tiers: a preferred set
 * (a poem's words), the usual set (the evocative bank, or all words), and
 * the whole dictionary bank as a last resort. A slot is filled from the
 * preferred set most of the time when it can be, so lines lean on the
 * poem's words without being made only of them. The whole bank is only
 * used when the usual set has no word of that kind at all (a rhyme for
 * "orange"): a slot the usual set just can't fit this time fails, and the
 * line is tried again, so prosaic words ("brochure") don't creep in.
 */
public final class Vocabulary {

    /** Where the words come from. */
    public enum Source {
        /** The hand-picked evocative words: moon, salt, kneel, hollow. */
        EVOCATIVE,
        /** Any common word of the dictionary: wilder, often surreal. */
        ANY,
        /** Mostly the poem's own words, in any form: "river" brings "rivers". */
        POEM,
        /** Mostly the poem's words and words linked to them: similar, associated, kinds, parts. */
        AROUND_POEM
    }

    // With a preferred set, how often a slot is filled from it when it can be.
    private static final double PREFERENCE = 0.85;
    private static final int LINKED_PER_WORD = 6;
    private static final List<Link> AROUND = List.of(Link.SAME_MEANING, Link.ASSOCIATED, Link.NARROWER, Link.BROADER, Link.PARTS);

    private final WordBank all;
    private final WordBank usual;
    private final WordBank preferred;   // null without one

    private Vocabulary(WordBank all, WordBank usual, WordBank preferred) {
        this.all = all;
        this.usual = usual == null || usual.isEmpty() ? all : usual;
        this.preferred = preferred == null || preferred.isEmpty() ? null : preferred;
    }

    /** Any word of a bank, for tests. */
    public static Vocabulary any(WordBank bank) {
        return new Vocabulary(bank, bank, null);
    }

    /**
     * Words from a source.
     *
     * @param all       the dictionary bank
     * @param evocative the evocative bank
     * @param poemWords the poem's words, in any form, for POEM and AROUND_POEM
     * @param lexicon   for dictionary forms and links; may be null
     */
    public static Vocabulary of(Source source, WordBank all, WordBank evocative, Collection<String> poemWords,
                                Lexicon lexicon) {
        return switch (source) {
            case ANY -> new Vocabulary(all, all, null);
            case EVOCATIVE -> new Vocabulary(all, evocative, null);
            case POEM, AROUND_POEM -> new Vocabulary(all, evocative, poemBank(source, all, evocative, poemWords, lexicon));
        };
    }

    private static WordBank poemBank(Source source, WordBank all, WordBank evocative, Collection<String> poemWords,
                                     Lexicon lexicon) {
        Set<String> lemmas = new HashSet<>();
        for (String word : poemWords) {
            String lower = word.toLowerCase();
            lemmas.add(lower);
            if (lexicon != null) lemmas.add(WordFinder.dictionaryForm(lower, lexicon));
        }
        if (source == Source.AROUND_POEM && lexicon != null) {
            Set<String> around = new HashSet<>(lemmas);
            for (String lemma : lemmas) {
                for (Link link : AROUND) {
                    for (Lexicon.Linked linked : lexicon.linked(lemma, link, LINKED_PER_WORD)) around.add(linked.word());
                }
            }
            lemmas = around;
        }
        Set<String> keep = lemmas;
        List<Entry> entries = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (WordBank bank : List.of(evocative, all)) {
            for (Entry e : bank.entries()) {
                if ((keep.contains(e.lemma()) || keep.contains(e.word())) && seen.add(e.word() + "/" + e.tag())) entries.add(e);
            }
        }
        return WordBank.of(entries);
    }

    /** The whole dictionary bank. */
    public WordBank bank() {
        return all;
    }

    /** The usual set: what a slot is filled from without a preferred one. */
    public WordBank usual() {
        return usual;
    }

    /** The preferred set, or null. */
    public WordBank preferred() {
        return preferred;
    }

    /**
     * A random entry for a slot: from the preferred set most of the time
     * when one fits, else the usual set, else the whole bank; or null.
     */
    public Entry draw(String tag, Random random, Predicate<Entry> fits) {
        if (preferred != null && random.nextDouble() < PREFERENCE) {
            Entry e = preferred.draw(tag, random, fits);
            if (e != null) return e;
        }
        Entry e = usual.draw(tag, random, fits);
        if (e != null || usual == all || !usual.withTag(tag).isEmpty()) return e;
        return all.draw(tag, random, fits);
    }

    /** The entries rhyming with a rhyme, tier by tier, the same way. */
    public Entry drawRhyme(String rhyme, Random random, Predicate<Entry> fits) {
        if (preferred != null && random.nextDouble() < PREFERENCE) {
            Entry e = WordBank.draw(preferred.rhymingWith(rhyme), random, fits);
            if (e != null) return e;
        }
        Entry e = WordBank.draw(usual.rhymingWith(rhyme), random, fits);
        if (e != null || usual == all || !usual.rhymingWith(rhyme).isEmpty()) return e;
        return WordBank.draw(all.rhymingWith(rhyme), random, fits);
    }
}
