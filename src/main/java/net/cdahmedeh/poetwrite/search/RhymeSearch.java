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
import net.cdahmedeh.poetwrite.analysis.RhymeMatcher;
import net.cdahmedeh.poetwrite.analysis.RhymeMatcher.Kind;
import net.cdahmedeh.poetwrite.lexicon.Lexicon;
import net.cdahmedeh.poetwrite.lexicon.Lexicon.Related;
import net.cdahmedeh.poetwrite.pronunciation.Phonemes;
import net.cdahmedeh.poetwrite.pronunciation.Pronouncer;
import net.cdahmedeh.poetwrite.pronunciation.Pronunciation;
import net.cdahmedeh.poetwrite.pronunciation.SpellingAligner;
import net.cdahmedeh.poetwrite.pronunciation.Syllables;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Finds words that rhyme with one or more words and mean something like
 * another: "rhyme with obsessions, means fear" gives "depressions"...
 *
 * Takes every word related in meaning to the search word
 * ({@link Lexicon#related}), keeps those that rhyme with a target, and
 * ranks them by how strong the rhyme is:
 * <ol>
 *   <li>full rhymes first,</li>
 *   <li>then slant rhymes on more syllables before fewer ("apprehension"
 *       rhymes on three with "obsessions", "fearfulness" on one with
 *       "numbness"),</li>
 *   <li>then same vowel, same unstressed ending, same consonants,</li>
 *   <li>and among equals, by how close the meaning is (sharing a meaning
 *       beats appearing in a definition), plus a little for how common the
 *       word is, so "night" comes before "nightfall".</li>
 * </ol>
 *
 * When that finds few full rhymes, it looks one step further for more:
 * words closely related to the closest related words ("sad" to
 * "sorrowful" to its own synonyms). Those must rhyme fully; a slant rhyme
 * two steps away from the meaning is too loose to suggest, and so is one
 * whose link to the meaning is indirect (see {@link #closeEnoughForSlant}).
 *
 * Left out: the targets themselves and words built on them ("showtime" for
 * "time", "ambition" for "ambitions"), hyphenated compounds, and two kinds
 * of slant rhyme that are fine for spotting a poem's rhyme scheme but too
 * loose to suggest: a single shared consonant (hate / night), and a shared
 * unstressed ending without its consonant (curious / numbness share "-us",
 * but not "-ness").
 */
public final class RhymeSearch {
    private RhymeSearch() {}

    /** A word to rhyme with. */
    public record Target(String word, List<String> phonemes) {}

    /**
     * A word that rhymes and fits the meaning.
     *
     * @param word     the suggested word
     * @param phonemes how it's pronounced
     * @param kind     how it rhymes with its best target
     * @param syllables how many of its syllables rhyme: 1 for "fright" /
     *                 "night", 3 for "apprehension" / "obsessions"
     * @param target   the target it rhymes with best
     * @param ending   its letters that rhyme: "ight" in "fright"
     * @param related  how it relates in meaning to the search word, or to
     *                 {@code through}; null when searching any word
     * @param through  for words found one step further, the related word
     *                 they were found through; otherwise null
     * @param score    its rank, higher first
     */
    public record Suggestion(String word, List<String> phonemes, Kind kind, int syllables, Target target,
                             String ending, Related related, String through, double score) {

        public boolean full() {
            return kind == Kind.FULL;
        }
    }

    // Strongest rhyme first.
    private static int strength(Kind kind) {
        return switch (kind) {
            case FULL -> 4;
            case VOWEL -> 3;
            case ENDING -> 2;
            case CONSONANTS -> 1;
            case NONE -> 0;
        };
    }

    private static final Comparator<Suggestion> STRONGEST_FIRST =
            Comparator.comparing((Suggestion s) -> !s.full())
                    .thenComparing(Comparator.comparingInt(Suggestion::syllables).reversed())
                    .thenComparing(Comparator.comparingInt((Suggestion s) -> strength(s.kind())).reversed())
                    .thenComparing(Comparator.comparingDouble(Suggestion::score).reversed());

    // Looking one step further: only when fewer than this share of the limit
    // turned up, through this many of the closest words, at this weight.
    private static final double WIDEN_BELOW = 0.5;
    private static final int WIDEN_THROUGH = 8;
    private static final double WIDEN_MIN_WEIGHT = 0.6;
    private static final double WIDEN_WEIGHT = 0.4;

    // Linked searches: how many linked words to try, and how much less the
    // last counts than the first.
    private static final int MAX_LINKED = 300;
    // Below this Zipf frequency a word is too rare to be a real word (see Lexicon.isRealWord).
    private static final double ANY_WORD_MIN_ZIPF = 2.5;
    private static final double LINKED_FALLOFF = 0.5;

    // How closely related a word must be to be taken when widening.
    private static final double CLOSE = 0.45;

    // How closely related a word must be to be suggested as a slant rhyme,
    // on top of being linked directly (see closeEnoughForSlant).
    private static final double SLANT_MIN_WEIGHT = 0.3;

    // Up to this much is added for very common words.
    private static final double FREQUENCY_BONUS = 0.25;
    private static final double MAX_ZIPF = 7;

    public static List<Suggestion> search(List<Target> targets, String meaning,
                                          Lexicon lexicon, Pronouncer pronouncer, int limit) {
        Map<String, Suggestion> found = new LinkedHashMap<>();
        List<Related> related = lexicon.related(meaning);
        for (Related candidate : related) {
            consider(found, candidate, null, 1, meaning, targets, lexicon, pronouncer);
        }
        return widenAndRank(found, related, meaning, targets, lexicon, pronouncer, limit);
    }

    /**
     * Words that rhyme and are linked to {@code word} in one way: the
     * opposite of "dark", a kind of "tree", a part of "tree"... Every linked
     * word may rhyme slantly, since the link is direct. The dictionary lists
     * the words, its most common meanings first; earlier ones rank higher.
     */
    public static List<Suggestion> searchLinked(List<Target> targets, String word, Lexicon.Link link,
                                                Lexicon lexicon, Pronouncer pronouncer, int limit) {
        Map<String, Suggestion> found = new LinkedHashMap<>();
        List<Lexicon.Linked> linked = lexicon.linked(WordFinder.dictionaryForm(word, lexicon), link, MAX_LINKED);
        for (int i = 0; i < linked.size(); i++) {
            Lexicon.Linked l = linked.get(i);
            // From 1 for the first word down to 0.5 for the last.
            double weight = 1 - LINKED_FALLOFF * i / Math.max(1, linked.size() - 1);
            consider(found, new Related(l.word(), weight, relation(link), l.sense(), l.from()), null, 1, word,
                    targets, lexicon, pronouncer);
        }
        return rank(found, limit);
    }

    /**
     * Every word that rhymes, whatever it means: full rhymes, most common
     * first, then words with the same unstressed ending ("business",
     * "witness" for "darkness"). Other slant rhymes are left out: with no
     * meaning to go by, words that only share a vowel are most of the
     * dictionary ("market" for "darkness").
     *
     * Only dictionary words and small grammatical ones ("she"): not letters
     * ("d"), abbreviations ("tv"), foreign words ("de") or hyphenated ones.
     */
    public static List<Suggestion> searchAny(List<Target> targets, Lexicon lexicon, Pronouncer pronouncer, int limit) {
        Map<String, Suggestion> found = new LinkedHashMap<>();
        pronouncer.forEachKnown((word, phonemes) -> {
            // Cheap checks first; the dictionary-form lookup in
            // anyWordCandidate only for words that rhyme.
            if (lexicon.frequency(word) < ANY_WORD_MIN_ZIPF) return;
            for (Target target : targets) {
                if (word.equals(target.word().toLowerCase()) || builtOn(word, target.word().toLowerCase())) return;
            }
            Match best = bestRhyme(phonemes, targets);
            if (best == null || best.rhyme().kind() == Kind.NONE) return;
            if (!anyWordCandidate(word, lexicon)) return;
            int syllables = syllablesFrom(phonemes, best.rhyme().startA());
            if (best.rhyme().kind() != Kind.FULL
                    && (best.rhyme().kind() != Kind.ENDING || !acceptableSlant(phonemes, best.rhyme()))) return;
            double score = Math.min(lexicon.frequency(word), MAX_ZIPF) / MAX_ZIPF;
            add(found, word, phonemes, best, syllables, null, null, score);
        });
        return rank(found, limit);
    }

    private static boolean anyWordCandidate(String word, Lexicon lexicon) {
        if (word.length() < 2 || !word.chars().allMatch(c -> c >= 'a' && c <= 'z')) return false;
        if (word.chars().noneMatch(c -> "aeiouy".indexOf(c) >= 0)) return false;
        if (!lexicon.isRealWord(word)) return false;
        // "directions" counts: WordNet has "direction".
        return lexicon.contains(WordFinder.dictionaryForm(word, lexicon)) || FunctionWords.contains(word);
    }

    private static Lexicon.Relation relation(Lexicon.Link link) {
        return switch (link) {
            case SAME_MEANING -> Lexicon.Relation.SYNONYM;
            case OPPOSITE -> Lexicon.Relation.OPPOSITE;
            case BROADER -> Lexicon.Relation.BROADER;
            case NARROWER -> Lexicon.Relation.NARROWER;
            case PARTS -> Lexicon.Relation.PART;
            case WHOLES -> Lexicon.Relation.WHOLE;
            case ASSOCIATED -> Lexicon.Relation.ASSOCIATED;
        };
    }

    private static List<Suggestion> widenAndRank(Map<String, Suggestion> found, List<Related> related, String meaning,
                                                 List<Target> targets, Lexicon lexicon, Pronouncer pronouncer, int limit) {

        long full = found.values().stream().filter(Suggestion::full).count();
        if (full < limit * WIDEN_BELOW) {
            int widened = 0;
            for (Related close : related) {
                if (widened >= WIDEN_THROUGH || close.weight() < WIDEN_MIN_WEIGHT) break;
                widened++;
                for (Related further : lexicon.related(close.word())) {
                    if (further.weight() < CLOSE) continue;
                    consider(found, further, close.word(), WIDEN_WEIGHT * close.weight(), meaning, targets, lexicon, pronouncer);
                }
            }
        }

        return rank(found, limit);
    }

    private static List<Suggestion> rank(Map<String, Suggestion> found, int limit) {
        List<Suggestion> suggestions = new ArrayList<>(found.values());
        suggestions.sort(STRONGEST_FIRST);
        return suggestions.size() > limit ? List.copyOf(suggestions.subList(0, limit)) : suggestions;
    }

    /** The best rhyme of a pronunciation with any target, and which target. */
    private record Match(RhymeMatcher.Rhyme rhyme, Target target) {}

    private static Match bestRhyme(List<String> phonemes, List<Target> targets) {
        Match best = null;
        for (Target target : targets) {
            RhymeMatcher.Rhyme rhyme = RhymeMatcher.compare(phonemes, target.phonemes());
            if (best == null || strength(rhyme.kind()) > strength(best.rhyme().kind())) best = new Match(rhyme, target);
        }
        return best;
    }

    /** Slant rhymes too loose to suggest: one shared consonant, or an ending without its consonant. */
    private static boolean acceptableSlant(List<String> phonemes, RhymeMatcher.Rhyme rhyme) {
        int shared = phonemes.size() - rhyme.startA();
        if (rhyme.kind() == Kind.CONSONANTS && shared < 2) return false;
        return rhyme.kind() != Kind.ENDING || wholeSyllable(phonemes, rhyme.startA());
    }

    private static void add(Map<String, Suggestion> found, String word, List<String> phonemes, Match best,
                            int syllables, Related related, String through, double score) {
        Suggestion existing = found.get(word);
        if (existing != null && existing.score() >= score) return;
        int letter = SpellingAligner.letterStart(word, phonemes, best.rhyme().startA());
        found.put(word, new Suggestion(word, phonemes, best.rhyme().kind(), syllables, best.target(),
                word.substring(letter), related, through, score));
    }

    private static void consider(Map<String, Suggestion> found, Related related, String through, double scale,
                                 String meaning, List<Target> targets, Lexicon lexicon, Pronouncer pronouncer) {
        String word = related.word();
        if (word.indexOf('-') >= 0 || word.equalsIgnoreCase(meaning)) return;
        for (Target target : targets) {
            if (builtOn(word, target.word().toLowerCase())) return;
        }

        // Words wordfreq has never seen are usually too obscure, unless they
        // share a meaning outright.
        double zipf = lexicon.frequency(word);
        if (zipf == 0 && related.relation() != Lexicon.Relation.SYNONYM) return;

        Pronunciation pronunciation = pronouncer.pronounce(word);
        if (pronunciation == null) return;
        List<String> phonemes = pronunciation.phonemes();

        Match best = bestRhyme(phonemes, targets);
        if (best == null || best.rhyme().kind() == Kind.NONE) return;
        if (best.rhyme().kind() != Kind.FULL
                && (!acceptableSlant(phonemes, best.rhyme()) || !closeEnoughForSlant(related, through))) return;

        double score = scale * related.weight() + FREQUENCY_BONUS * Math.min(zipf, MAX_ZIPF) / MAX_ZIPF;
        add(found, word, phonemes, best, syllablesFrom(phonemes, best.rhyme().startA()), related, through, score);
    }

    /**
     * A slant rhyme only shares some sounds, so its meaning must make up for
     * it: linked directly to the search word ("throb" is a kind of pain),
     * not as another kind of the same broader thing, which brings in
     * opposites ("joyfulness" for "fear"), nor through a definition.
     */
    private static boolean closeEnoughForSlant(Related related, String through) {
        if (through != null || related.weight() < SLANT_MIN_WEIGHT) return false;
        return related.relation() != Lexicon.Relation.NEIGHBOUR && related.relation() != Lexicon.Relation.DEFINITION;
    }

    /** How many syllables the sounds from {@code start} on touch: "-ove" in "love" is one, "-table" two. */
    static int syllablesFrom(List<String> phonemes, int start) {
        List<List<String>> syllables = Syllables.split(phonemes);
        int position = 0;
        for (int i = 0; i < syllables.size(); i++) {
            position += syllables.get(i).size();
            if (start < position) return syllables.size() - i;
        }
        return 1;
    }

    /** The shared ending starts with a consonant (or the stressed vowel), so it's a whole syllable: "-ness", not "-ess". */
    private static boolean wholeSyllable(List<String> phonemes, int start) {
        if (start < 0 || start >= phonemes.size()) return false;
        String first = phonemes.get(start);
        return !Phonemes.isVowel(first) || Phonemes.stress(first) > 0;
    }

    /** One word is the other plus a beginning or an ending: showtime / time, ambition / ambitions. */
    static boolean builtOn(String a, String b) {
        if (a.equals(b)) return true;
        String shorter = a.length() < b.length() ? a : b;
        String longer = a.length() < b.length() ? b : a;
        return shorter.length() >= 3 && (longer.startsWith(shorter) || longer.endsWith(shorter));
    }
}
