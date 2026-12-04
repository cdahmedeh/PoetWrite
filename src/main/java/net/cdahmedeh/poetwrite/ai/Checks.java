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

import net.cdahmedeh.poetwrite.analysis.PoemAnalysis;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.LineAnalysis;
import net.cdahmedeh.poetwrite.analysis.PoemAnalyzer;
import net.cdahmedeh.poetwrite.analysis.RhymeMatcher;
import net.cdahmedeh.poetwrite.generate.WordBank;
import net.cdahmedeh.poetwrite.generate.WordBank.Entry;
import net.cdahmedeh.poetwrite.lexicon.Lexicon;
import net.cdahmedeh.poetwrite.poem.PoemParser;
import net.cdahmedeh.poetwrite.pronunciation.Pronouncer;
import net.cdahmedeh.poetwrite.pronunciation.Pronunciation;
import net.cdahmedeh.poetwrite.search.WordFinder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Measures what the model wrote with PoetWrite's own tools, the ones the
 * gutter uses: syllables, the last word's rhyme, meter. And finds rhymes
 * to suggest to it: a small model writes much better rhymes when it's
 * handed a few to choose from ("end with one of: feet, sweet, retreat")
 * than when it's only told to rhyme.
 */
public final class Checks {

    /** How a line's last word rhymes with another's: 1 exactly, 0.5 a slant rhyme, 0 not. */
    public enum Rhymes { EXACT, SLANT, NO }

    private static final Set<String> RHYME_TAGS = Set.of("nn", "nns", "jj", "vb", "vbd", "vbz", "vbg", "rb");

    private final Pronouncer pronouncer;
    private final Lexicon lexicon;
    private final WordBank evocative;
    private final WordBank all;

    /** The banks and lexicon may be null: no rhymes to suggest then. */
    public Checks(Pronouncer pronouncer, Lexicon lexicon, WordBank evocative, WordBank all) {
        this.pronouncer = pronouncer;
        this.lexicon = lexicon;
        this.evocative = evocative;
        this.all = all;
    }

    /** A line as the gutter reads it, or null for one without words. */
    public LineAnalysis read(String line) {
        PoemAnalysis analysis = PoemAnalyzer.analyze(PoemParser.parse(line), pronouncer);
        for (LineAnalysis l : analysis.lines()) if (!l.words().isEmpty()) return l;
        return null;
    }

    public int syllables(String line) {
        LineAnalysis l = read(line);
        return l == null ? 0 : l.syllables();
    }

    public String meter(String line) {
        LineAnalysis l = read(line);
        return l == null || l.meter() == null ? null : l.meter().name();
    }

    /** The last word of a line, or "". */
    public String endWord(String line) {
        LineAnalysis l = read(line);
        return l == null ? "" : l.words().get(l.words().size() - 1).text();
    }

    public List<String> endPhonemes(String line) {
        LineAnalysis l = read(line);
        if (l == null) return List.of();
        List<String> p = l.words().get(l.words().size() - 1).phonemes();
        return p == null ? List.of() : p;
    }

    /** How a line's end rhymes with sounds. The same word doesn't count. */
    public Rhymes rhymes(String line, String word, List<String> sounds) {
        String end = endWord(line);
        if (end.isEmpty() || sounds.isEmpty()) return Rhymes.NO;
        if (end.equalsIgnoreCase(word)) return Rhymes.NO;
        RhymeMatcher.Kind kind = RhymeMatcher.compare(sounds, endPhonemes(line)).kind();
        return kind == RhymeMatcher.Kind.FULL ? Rhymes.EXACT : kind == RhymeMatcher.Kind.NONE ? Rhymes.NO : Rhymes.SLANT;
    }

    /**
     * Words that rhyme exactly with one, to offer the model: common ones
     * from the evocative list first, then any common word, a few picked at
     * random from the best so each try gets different ones.
     */
    public List<String> rhymesFor(String word, List<String> sounds, int count, Random random) {
        if (sounds.isEmpty() || all == null) return List.of();
        String key = WordBank.rhyme(sounds);
        if (key == null) return List.of();
        String self = word.toLowerCase(Locale.ROOT);
        String lemma = lexicon == null ? self : WordFinder.dictionaryForm(self, lexicon);
        Map<String, Double> found = new LinkedHashMap<>();
        for (WordBank bank : new WordBank[]{evocative, all}) {
            if (bank == null) continue;
            for (Entry e : bank.rhymingWith(key)) {
                if (!RHYME_TAGS.contains(e.tag()) || e.word().equals(self) || e.lemma().equals(lemma)) continue;
                double bonus = bank == evocative ? 1.0 : 0;
                found.merge(e.word(), e.zipf() + bonus, Math::max);
            }
        }
        List<String> best = new ArrayList<>(found.keySet());
        best.sort(Comparator.comparingDouble((String w) -> -found.get(w)));
        List<String> pool = new ArrayList<>(best.subList(0, Math.min(best.size(), count * 3)));
        List<String> picked = new ArrayList<>();
        while (!pool.isEmpty() && picked.size() < count) picked.add(pool.remove(random.nextInt(Math.min(pool.size(), count + 2))));
        return picked;
    }

    /** A word's sounds, or empty. */
    public List<String> sounds(String word) {
        Pronunciation p = pronouncer.pronounce(word);
        return p == null ? List.of() : p.phonemes();
    }
}
