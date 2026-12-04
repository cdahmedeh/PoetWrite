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

import net.cdahmedeh.poetwrite.analysis.FunctionWords;
import net.cdahmedeh.poetwrite.grammar.Inflections;
import net.cdahmedeh.poetwrite.lexicon.Lexicon;
import net.cdahmedeh.poetwrite.lexicon.Lexicon.Link;
import net.cdahmedeh.poetwrite.lexicon.Lexicon.PartOfSpeech;
import net.cdahmedeh.poetwrite.lexicon.Lexicon.Related;
import net.cdahmedeh.poetwrite.lexicon.Lexicon.Sense;
import net.cdahmedeh.poetwrite.pronunciation.Phonemes;
import net.cdahmedeh.poetwrite.pronunciation.Pronouncer;
import net.cdahmedeh.poetwrite.pronunciation.Pronunciation;
import net.cdahmedeh.poetwrite.search.WordFinder.Found;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The word finder's ways of finding words by sound, spelling and form, as
 * opposed to meaning ({@link WordFinder} has those):
 * <ul>
 *   <li><b>Same vowel:</b> assonance, words whose stressed vowel sounds
 *       the same, "moon" and "bloom"... but also "food", "truth".</li>
 *   <li><b>Same consonants:</b> consonance, the same consonant sounds in
 *       the same order with any vowels: "moon", "mine", "man", "omen".</li>
 *   <li><b>Other forms:</b> plural, past, -ing, -er, and words built on
 *       it: "moon", "moons", "moonlight", "moonlit", "honeymoon".</li>
 *   <li><b>Anagrams</b> and <b>words hidden inside it</b>.</li>
 *   <li><b>Shorter</b> and <b>longer:</b> the same meaning in fewer or
 *       more syllables, to fit a line.</li>
 *   <li><b>A stress shape:</b> common words that scan "x/", or that mean
 *       something like a word and scan that way.</li>
 * </ul>
 * All of them scan the pronouncing dictionary at most once per search, and
 * keep to real words ({@link Lexicon#isRealWord}).
 */
public final class WordPlay {

    private WordPlay() {}

    // Below this Zipf frequency, a word is too rare to offer for its sound alone.
    private static final double COMMON_ZIPF = 3.0;
    // Words built on another: at least this many letters for the shared part.
    private static final int MIN_BUILT_ON = 3;
    private static final int MIN_HIDDEN = 3;

    // -------------------------------------------------------------------------
    // Sound

    /** Words with the same stressed vowel sound, that don't rhyme with it: assonance. */
    public static List<Found> sameVowel(String word, Lexicon lexicon, Pronouncer pronouncer, int limit) {
        Pronunciation target = pronouncer.pronounce(word);
        if (target == null) return List.of();
        int at = stressedVowel(target.phonemes());
        if (at < 0) return List.of();
        String vowel = Phonemes.base(target.phonemes().get(at));
        List<String> rhyme = bases(target.phonemes().subList(at, target.phonemes().size()));
        int syllables = syllables(target.phonemes());
        String self = word.toLowerCase(Locale.ROOT);
        List<Scored> found = new ArrayList<>();
        pronouncer.forEachKnown((other, phonemes) -> {
            if (other.equals(self) || !plain(other)) return;
            int v = stressedVowel(phonemes);
            if (v < 0 || !Phonemes.base(phonemes.get(v)).equals(vowel)) return;
            if (bases(phonemes.subList(v, phonemes.size())).equals(rhyme)) return;     // a rhyme, not assonance
            if (FunctionWords.contains(other) || RhymeSearch.builtOn(other, self) || !meaningful(other, lexicon)) return;
            double zipf = lexicon.frequency(other);
            if (zipf < COMMON_ZIPF) return;
            found.add(new Scored(other, phonemes, zipf - 1.0 * Math.abs(syllables(phonemes) - syllables)));
        });
        return best(found, lexicon, limit);
    }

    /** Words with the same consonant sounds in the same order, any vowels: consonance. */
    public static List<Found> sameConsonants(String word, Lexicon lexicon, Pronouncer pronouncer, int limit) {
        Pronunciation target = pronouncer.pronounce(word);
        if (target == null) return List.of();
        List<String> skeleton = consonants(target.phonemes());
        if (skeleton.size() < 2) return List.of();
        List<String> vowels = vowels(target.phonemes());
        String self = word.toLowerCase(Locale.ROOT);
        List<Scored> found = new ArrayList<>();
        pronouncer.forEachKnown((other, phonemes) -> {
            if (other.equals(self) || !plain(other)) return;
            if (!consonants(phonemes).equals(skeleton)) return;
            if (vowels(phonemes).equals(vowels)) return;                                 // sounds the same
            if (FunctionWords.contains(other) || RhymeSearch.builtOn(other, self) || !meaningful(other, lexicon)) return;
            double zipf = lexicon.frequency(other);
            if (zipf < COMMON_ZIPF - 0.5) return;
            found.add(new Scored(other, phonemes, zipf - 0.7 * Math.abs(vowels(phonemes).size() - vowels.size())));
        });
        return best(found, lexicon, limit);
    }

    // -------------------------------------------------------------------------
    // Form and spelling

    /**
     * Its other forms: as a noun, its plural; as a verb, -s, past and -ing;
     * as a short adjective, -er and -est. Then words built on it, by
     * spelling and in the dictionary's related forms ("dark": darkness,
     * darken, darkly), most common first.
     */
    public static List<Found> forms(String word, Lexicon lexicon, Pronouncer pronouncer, int limit) {
        String base = WordFinder.dictionaryForm(word, lexicon);
        String self = word.toLowerCase(Locale.ROOT);
        Set<String> words = new LinkedHashSet<>();
        if (!base.equals(self)) words.add(base);
        boolean noun = has(lexicon, base, PartOfSpeech.NOUN), verb = has(lexicon, base, PartOfSpeech.VERB);
        boolean adjective = has(lexicon, base, PartOfSpeech.ADJECTIVE);
        try {
            if (noun) words.add(Inflections.plural(base));
            if (verb) {
                words.add(Inflections.thirdPerson(base));
                words.add(Inflections.past(base));
                words.add(Inflections.gerund(base));
            }
        } catch (RuntimeException e) {
            // RiTa can't inflect it; the rest still help.
        }
        if (adjective && syllablesOf(base, pronouncer) <= 2) {
            String stem = base.endsWith("e") ? base.substring(0, base.length() - 1) : base;
            words.add(stem + "er");
            words.add(stem + "est");
        }
        // Related forms the dictionary knows that share most of the spelling.
        for (Lexicon.Linked linked : lexicon.linked(base, Link.ASSOCIATED, 60)) {
            String w = linked.word();
            if (plain(w) && sharedStart(w, base) >= Math.min(base.length(), Math.max(MIN_BUILT_ON, base.length() - 2))) words.add(w);
        }
        // Compounds: words starting or ending with it.
        List<Scored> compounds = new ArrayList<>();
        if (base.length() >= MIN_BUILT_ON) {
            pronouncer.forEachKnown((other, phonemes) -> {
                if (other.length() < base.length() + MIN_BUILT_ON || !plain(other)) return;
                if (!other.startsWith(base) && !other.endsWith(base)) return;
                if (!lexicon.isRealWord(other)) return;
                compounds.add(new Scored(other, phonemes, lexicon.frequency(other)));
            });
        }
        compounds.sort(Comparator.comparingDouble(Scored::score).reversed());
        for (Scored c : compounds) words.add(c.word());

        List<Found> out = new ArrayList<>();
        for (String w : words) {
            if (out.size() >= limit) break;
            if (w == null || w.equals(self) || !lexicon.isRealWord(w)) continue;
            Pronunciation p = pronouncer.pronounce(w);
            if (p != null) out.add(found(w, p.phonemes(), lexicon));
        }
        return out;
    }

    /** Words with the same letters in another order. */
    public static List<Found> anagrams(String word, Lexicon lexicon, Pronouncer pronouncer, int limit) {
        String self = word.toLowerCase(Locale.ROOT);
        if (!plain(self)) return List.of();
        String letters = sorted(self);
        List<Scored> found = new ArrayList<>();
        pronouncer.forEachKnown((other, phonemes) -> {
            if (other.length() != self.length() || other.equals(self) || !plain(other)) return;
            if (!sorted(other).equals(letters) || !lexicon.isRealWord(other)) return;
            found.add(new Scored(other, phonemes, lexicon.frequency(other)));
        });
        return best(found, lexicon, limit);
    }

    /** Real words hidden inside it, in the order they appear: "moonlight": moon, light. */
    public static List<Found> hidden(String word, Lexicon lexicon, Pronouncer pronouncer, int limit) {
        String self = word.toLowerCase(Locale.ROOT);
        Map<String, Integer> found = new LinkedHashMap<>();
        for (int start = 0; start < self.length(); start++) {
            for (int end = start + MIN_HIDDEN; end <= self.length(); end++) {
                if (end - start == self.length()) continue;
                String inside = self.substring(start, end);
                if (plain(inside) && meaningful(inside, lexicon) && lexicon.frequency(inside) >= COMMON_ZIPF + 0.3) {
                    found.putIfAbsent(inside, start);
                }
            }
        }
        List<Found> out = new ArrayList<>();
        for (String w : found.keySet()) {
            if (out.size() >= limit) break;
            Pronunciation p = pronouncer.pronounce(w);
            if (p != null) out.add(found(w, p.phonemes(), lexicon));
        }
        return out;
    }

    // -------------------------------------------------------------------------
    // Length and stress

    /** The same meaning in fewer syllables ({@code shorter}) or more. */
    public static List<Found> sameMeaningLength(String word, boolean shorter, Lexicon lexicon, Pronouncer pronouncer, int limit) {
        Pronunciation target = pronouncer.pronounce(word);
        if (target == null) return List.of();
        int syllables = syllables(target.phonemes());
        Set<String> candidates = new LinkedHashSet<>();
        String base = WordFinder.dictionaryForm(word, lexicon);
        for (Lexicon.Linked linked : lexicon.linked(base, Link.SAME_MEANING, 80)) candidates.add(linked.word());
        for (Related related : lexicon.related(base)) {
            if (related.relation() == Lexicon.Relation.SYNONYM || related.relation() == Lexicon.Relation.SIMILAR) {
                candidates.add(related.word());
            }
        }
        List<Found> out = new ArrayList<>();
        for (String w : candidates) {
            if (out.size() >= limit) break;
            if (!plain(w) || w.equalsIgnoreCase(word)) continue;
            Pronunciation p = pronouncer.pronounce(w);
            if (p == null) continue;
            int n = syllables(p.phonemes());
            if (shorter ? n < syllables : n > syllables) out.add(found(w, p.phonemes(), lexicon));
        }
        return out;
    }

    /**
     * Words that scan as {@code shape}: one mark per syllable, "/" stressed,
     * "x" unstressed, "?" either. A secondary stress fits either. With a
     * meaning, words related to it; without, the most common words.
     */
    public static List<Found> withShape(String shape, String meaning, Lexicon lexicon, Pronouncer pronouncer, int limit) {
        List<Scored> found = new ArrayList<>();
        if (meaning != null && !meaning.isBlank()) {
            Set<String> candidates = new LinkedHashSet<>();
            String base = WordFinder.dictionaryForm(meaning.strip(), lexicon);
            for (Lexicon.Linked linked : lexicon.linked(base, Link.SAME_MEANING, 80)) candidates.add(linked.word());
            List<Related> related = new ArrayList<>(lexicon.related(base));
            related.sort(Comparator.comparingDouble(Related::weight).reversed());
            for (Related r : related) candidates.add(r.word());
            for (Link link : new Link[]{Link.NARROWER, Link.PARTS, Link.ASSOCIATED, Link.BROADER}) {
                for (Lexicon.Linked linked : lexicon.linked(base, link, 60)) candidates.add(linked.word());
            }
            int rank = 0;
            for (String w : candidates) {
                rank++;
                if (!plain(w) || !meaningful(w, lexicon) || lexicon.frequency(w) < 2.0) continue;
                Pronunciation p = pronouncer.pronounce(w);
                if (p != null && fits(WordFinder.stressShape(p.phonemes()), shape)) {
                    found.add(new Scored(w, p.phonemes(), -rank));
                }
            }
        } else {
            pronouncer.forEachKnown((w, phonemes) -> {
                if (!plain(w) || syllables(phonemes) != shape.length()) return;
                if (!fits(WordFinder.stressShape(phonemes), shape) || !lexicon.isRealWord(w)) return;
                double zipf = lexicon.frequency(w);
                if (zipf >= COMMON_ZIPF + 0.5) found.add(new Scored(w, phonemes, zipf));
            });
        }
        return best(found, lexicon, limit);
    }

    /** Whether a word's stress shape fits a wanted one. */
    public static boolean fits(String shape, String wanted) {
        if (shape.length() != wanted.length()) return false;
        for (int i = 0; i < shape.length(); i++) {
            char have = shape.charAt(i), want = wanted.charAt(i);
            if (want == '?' || have == '\\' || have == want) continue;
            return false;
        }
        return true;
    }

    // -------------------------------------------------------------------------

    private record Scored(String word, List<String> phonemes, double score) {}

    private static List<Found> best(List<Scored> found, Lexicon lexicon, int limit) {
        found.sort(Comparator.comparingDouble(Scored::score).reversed());
        List<Found> out = new ArrayList<>();
        for (Scored s : found) {
            if (out.size() >= limit) break;
            out.add(found(s.word(), s.phonemes(), lexicon));
        }
        return out;
    }

    private static Found found(String word, List<String> phonemes, Lexicon lexicon) {
        List<Sense> senses = lexicon.senses(word);
        return new Found(word, phonemes, senses.isEmpty() ? null : senses.get(0), null);
    }

    /**
     * A real word with a meaning in the dictionary: not an abbreviation, not
     * only a name. A word all of whose meanings name a person or a place
     * ("lausanne": "a city in western Switzerland") is a name: each of its
     * definitions has a capitalised word in it.
     */
    private static boolean meaningful(String word, Lexicon lexicon) {
        if (!lexicon.isRealWord(word) || word.chars().noneMatch(c -> "aeiouy".indexOf(c) >= 0)) return false;
        List<Sense> senses = lexicon.senses(word);
        if (senses.isEmpty()) return false;
        for (Sense s : senses) {
            if (!names(s.definition())) return true;
        }
        return false;
    }

    private static boolean names(String definition) {
        for (int i = 1; i < definition.length(); i++) {
            if (Character.isUpperCase(definition.charAt(i)) && definition.charAt(i - 1) == ' ') return true;
        }
        return false;
    }

    private static boolean has(Lexicon lexicon, String word, PartOfSpeech pos) {
        return !lexicon.meanings(word, pos).isEmpty();
    }

    /** Lower-case letters only: no names with capitals, no abbreviations. */
    private static boolean plain(String word) {
        if (word == null || word.isEmpty()) return false;
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if (c < 'a' || c > 'z') return false;
        }
        return true;
    }

    private static int stressedVowel(List<String> phonemes) {
        int only = -1, vowels = 0;
        for (int i = 0; i < phonemes.size(); i++) {
            if (!Phonemes.isVowel(phonemes.get(i))) continue;
            vowels++;
            only = i;
            if (Phonemes.stress(phonemes.get(i)) == 1) return i;
        }
        return vowels == 1 ? only : -1;
    }

    private static List<String> bases(List<String> phonemes) {
        return phonemes.stream().map(Phonemes::base).toList();
    }

    private static List<String> consonants(List<String> phonemes) {
        return phonemes.stream().filter(p -> !Phonemes.isVowel(p)).map(Phonemes::base).toList();
    }

    private static List<String> vowels(List<String> phonemes) {
        return phonemes.stream().filter(Phonemes::isVowel).map(Phonemes::base).toList();
    }

    private static int syllables(List<String> phonemes) {
        return (int) phonemes.stream().filter(Phonemes::isVowel).count();
    }

    private static int syllablesOf(String word, Pronouncer pronouncer) {
        Pronunciation p = pronouncer.pronounce(word);
        return p == null ? 0 : syllables(p.phonemes());
    }

    private static int sharedStart(String a, String b) {
        int n = 0;
        while (n < a.length() && n < b.length() && a.charAt(n) == b.charAt(n)) n++;
        return n;
    }

    private static String sorted(String word) {
        char[] letters = word.toCharArray();
        Arrays.sort(letters);
        return new String(letters);
    }
}
