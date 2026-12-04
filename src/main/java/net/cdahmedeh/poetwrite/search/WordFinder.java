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

import net.cdahmedeh.poetwrite.analysis.RhymeMatcher;
import net.cdahmedeh.poetwrite.lexicon.Lexicon;
import net.cdahmedeh.poetwrite.lexicon.Lexicon.Link;
import net.cdahmedeh.poetwrite.lexicon.Lexicon.Linked;
import net.cdahmedeh.poetwrite.lexicon.Lexicon.PartOfSpeech;
import net.cdahmedeh.poetwrite.lexicon.Lexicon.Related;
import net.cdahmedeh.poetwrite.lexicon.Lexicon.Sense;
import net.cdahmedeh.poetwrite.pronunciation.Phonemes;
import net.cdahmedeh.poetwrite.pronunciation.Pronouncer;
import net.cdahmedeh.poetwrite.pronunciation.Pronunciation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Finds words by how they relate to another word, in meaning or in sound:
 * <ul>
 *   <li>by meaning, through the dictionary's links ({@link Lexicon.Link}):
 *       same meaning, opposite, broader, narrower, parts, wholes,
 *       associated;</li>
 *   <li>by sound: words pronounced the same ("knight" for "night") and
 *       words that sound nearly the same, one sound apart ("bright",
 *       "nice", "knit" for "night");</li>
 *   <li>alliteration: words meaning something like one word that start with
 *       the same sound as another ("shadow", "shade" meaning "dark", like
 *       "shiver").</li>
 * </ul>
 * Each word also comes with its stress shape ({@link #stressShape}), so a
 * poet can see whether it fits the meter.
 */
public final class WordFinder {
    private WordFinder() {}

    /** The ways to find words, in the order the wizard lists them. */
    public enum Kind {
        SAME_MEANING(Link.SAME_MEANING), SHORTER(null), LONGER(null), OPPOSITE(Link.OPPOSITE), BROADER(Link.BROADER),
        NARROWER(Link.NARROWER), PARTS(Link.PARTS), WHOLES(Link.WHOLES), ASSOCIATED(Link.ASSOCIATED),
        SOUNDS_THE_SAME(null), SOUNDS_LIKE(null), SAME_VOWEL(null), SAME_CONSONANTS(null),
        FORMS(null), ANAGRAMS(null), HIDDEN(null);

        /** The dictionary link, or null for the kinds found by sound. */
        public final Link link;

        Kind(Link link) {
            this.link = link;
        }
    }

    /**
     * A word found.
     *
     * @param word     the word
     * @param phonemes how it's pronounced
     * @param sense    for words found by meaning, its meaning that makes the
     *                 link; otherwise its most common meaning, or null
     * @param from     for words found by meaning, the searched word's meaning
     *                 it links from; otherwise null
     */
    public record Found(String word, List<String> phonemes, Sense sense, Sense from) {}

    /**
     * A word that alliterates and fits a meaning.
     *
     * @param related how it relates to the meaning searched
     * @param through for words found one step further, the related word they
     *                were found through; otherwise null
     */
    public record Alliterating(String word, List<String> phonemes, Related related, String through, double score) {}

    // Words found by sound must be real words (Lexicon.isRealWord): the
    // pronunciation dictionary is full of names and rare spellings.

    // How far apart two pronunciations may be to "sound like" each other:
    // one sound swapped, added or dropped. Swapping a vowel changes a word
    // more than swapping a consonant: "night" is nearer "light" and "might"
    // than "not".
    private static final double MAX_SOUND_DISTANCE = 1.0;
    private static final double GAP_COST = 1.0;
    private static final double VOWEL_SWAP = 0.9;
    private static final double CONSONANT_SWAP = 0.8;
    private static final double SIMILAR_CONSONANT_SWAP = 0.4;   // same manner: N / M, T / K
    private static final double VOICING_SWAP = 0.25;            // T / D, S / Z

    // Alliteration: looking one step further when fewer than this share of
    // the limit turned up, through this many of the closest words.
    private static final double WIDEN_BELOW = 0.5;
    private static final int WIDEN_THROUGH = 8;
    private static final double WIDEN_MIN_WEIGHT = 0.6;
    private static final double WIDEN_WEIGHT = 0.4;
    private static final double CLOSE = 0.45;
    private static final double FREQUENCY_BONUS = 0.25;
    private static final double MAX_ZIPF = 7;
    // A word stressed on its first syllable makes the shared sound heard.
    private static final double STRESSED_START_BONUS = 0.15;

    /** Words related to {@code word} in one way, best first. */
    public static List<Found> find(String word, Kind kind, Lexicon lexicon, Pronouncer pronouncer, int limit) {
        return switch (kind) {
            case SOUNDS_THE_SAME -> soundsTheSame(word, lexicon, pronouncer, limit);
            case SOUNDS_LIKE -> soundsLike(word, lexicon, pronouncer, limit);
            case SHORTER -> WordPlay.sameMeaningLength(word, true, lexicon, pronouncer, limit);
            case LONGER -> WordPlay.sameMeaningLength(word, false, lexicon, pronouncer, limit);
            case SAME_VOWEL -> WordPlay.sameVowel(word, lexicon, pronouncer, limit);
            case SAME_CONSONANTS -> WordPlay.sameConsonants(word, lexicon, pronouncer, limit);
            case FORMS -> WordPlay.forms(word, lexicon, pronouncer, limit);
            case ANAGRAMS -> WordPlay.anagrams(word, lexicon, pronouncer, limit);
            case HIDDEN -> WordPlay.hidden(word, lexicon, pronouncer, limit);
            default -> byMeaning(word, kind.link, lexicon, pronouncer, limit);
        };
    }

    private static List<Found> byMeaning(String word, Link link, Lexicon lexicon, Pronouncer pronouncer, int limit) {
        List<Found> result = new ArrayList<>();
        // Hyphenated compounds ("light-colored") crowd the list; left out.
        for (Linked linked : lexicon.linked(dictionaryForm(word, lexicon), link, limit * 2)) {
            if (linked.word().indexOf('-') >= 0) continue;
            if (result.size() >= limit) break;
            Pronunciation pronunciation = pronouncer.pronounce(linked.word());
            if (pronunciation == null) continue;
            result.add(new Found(linked.word(), pronunciation.phonemes(), linked.sense(), linked.from()));
        }
        return result;
    }

    /** The word as the dictionary has it: "darker" is looked up as "dark". */
    public static String dictionaryForm(String word, Lexicon lexicon) {
        String lower = word.toLowerCase().replace('’', '\'');
        if (lexicon.contains(lower)) return lower;
        for (PartOfSpeech pos : PartOfSpeech.values()) {
            String base = lexicon.baseForm(lower, pos);
            if (base != null) return base;
        }
        return lower;
    }

    private static List<Found> soundsTheSame(String word, Lexicon lexicon, Pronouncer pronouncer, int limit) {
        List<Found> result = new ArrayList<>();
        for (String other : pronouncer.homophones(word)) {
            if (!realWord(other, lexicon)) continue;
            result.add(found(other, pronouncer.pronounce(other).phonemes(), lexicon));
        }
        result.sort(Comparator.comparingDouble((Found f) -> -lexicon.frequency(f.word())));
        return result.size() > limit ? List.copyOf(result.subList(0, limit)) : result;
    }

    private static List<Found> soundsLike(String word, Lexicon lexicon, Pronouncer pronouncer, int limit) {
        Pronunciation target = pronouncer.pronounce(word);
        if (target == null) return List.of();
        List<String> sounds = bases(target.phonemes());
        String self = word.toLowerCase();

        record Near(String word, List<String> phonemes, double distance, double zipf) {}
        List<Near> near = new ArrayList<>();
        pronouncer.forEachKnown((other, phonemes) -> {
            if (Math.abs(phonemes.size() - sounds.size()) > 1) return;
            if (other.equals(self) || !other.chars().allMatch(c -> c >= 'a' && c <= 'z')) return;
            if (RhymeSearch.builtOn(other, self)) return;
            if (!realWord(other, lexicon)) return;
            double zipf = lexicon.frequency(other);
            double distance = distance(sounds, bases(phonemes));
            if (distance > 0 && distance <= MAX_SOUND_DISTANCE) near.add(new Near(other, phonemes, distance, zipf));
        });
        near.sort(Comparator.comparingDouble(Near::distance).thenComparingDouble(n -> -n.zipf()));

        List<Found> result = new ArrayList<>();
        for (Near n : near) {
            if (result.size() >= limit) break;
            result.add(found(n.word(), n.phonemes(), lexicon));
        }
        return result;
    }

    private static boolean realWord(String word, Lexicon lexicon) {
        return lexicon.isRealWord(word);
    }

    private static Found found(String word, List<String> phonemes, Lexicon lexicon) {
        List<Sense> senses = lexicon.senses(word);
        return new Found(word, phonemes, senses.isEmpty() ? null : senses.get(0), null);
    }

    /**
     * How different two sound sequences are: an edit distance where swapping
     * similar consonants (T / D, N / M) costs less than swapping unlike ones,
     * swapping vowels costs most, and adding or dropping a sound costs 1.
     */
    static double distance(List<String> a, List<String> b) {
        int n = a.size(), m = b.size();
        double[][] cost = new double[n + 1][m + 1];
        for (int i = 1; i <= n; i++) cost[i][0] = i * GAP_COST;
        for (int j = 1; j <= m; j++) cost[0][j] = j * GAP_COST;
        for (int i = 1; i <= n; i++) {
            for (int j = 1; j <= m; j++) {
                double swap = cost[i - 1][j - 1] + swapCost(a.get(i - 1), b.get(j - 1));
                cost[i][j] = Math.min(swap, Math.min(cost[i - 1][j], cost[i][j - 1]) + GAP_COST);
            }
        }
        return cost[n][m];
    }

    private static double swapCost(String a, String b) {
        if (a.equals(b)) return 0;
        boolean vowelA = Phonemes.isVowel(a), vowelB = Phonemes.isVowel(b);
        if (vowelA && vowelB) return VOWEL_SWAP;
        if (vowelA || vowelB) return 2 * GAP_COST;      // never: drop one, add the other
        double similarity = RhymeMatcher.soundSimilarity(a, b);
        if (similarity >= 0.8) return VOICING_SWAP;
        if (similarity > 0) return SIMILAR_CONSONANT_SWAP;
        return CONSONANT_SWAP;
    }

    private static List<String> bases(List<String> phonemes) {
        return phonemes.stream().map(Phonemes::base).toList();
    }

    // -------------------------------------------------------------------------
    // Alliteration

    /**
     * Words meaning something like {@code meaning} that start with the same
     * sound as {@code soundOf}. A word starting with a vowel alliterates with
     * any other that does. Ranked by how close the meaning is, how common the
     * word is, and a little for being stressed on its first syllable.
     */
    public static List<Alliterating> alliterating(String soundOf, String meaning,
                                                  Lexicon lexicon, Pronouncer pronouncer, int limit) {
        Pronunciation sound = pronouncer.pronounce(soundOf);
        if (sound == null) return List.of();
        String start = startSound(sound.phonemes());
        String self = soundOf.toLowerCase();

        Map<String, Alliterating> found = new LinkedHashMap<>();
        List<Related> related = lexicon.related(meaning);
        for (Related candidate : related) {
            consider(found, candidate, null, 1, start, self, meaning, lexicon, pronouncer);
        }
        if (found.size() < limit * WIDEN_BELOW) {
            int widened = 0;
            for (Related close : related) {
                if (widened >= WIDEN_THROUGH || close.weight() < WIDEN_MIN_WEIGHT) break;
                widened++;
                for (Related further : lexicon.related(close.word())) {
                    if (further.weight() < CLOSE) continue;
                    consider(found, further, close.word(), WIDEN_WEIGHT * close.weight(), start, self, meaning, lexicon, pronouncer);
                }
            }
        }
        List<Alliterating> result = new ArrayList<>(found.values());
        result.sort(Comparator.comparingDouble(Alliterating::score).reversed());
        return result.size() > limit ? List.copyOf(result.subList(0, limit)) : result;
    }

    private static void consider(Map<String, Alliterating> found, Related related, String through, double scale,
                                 String start, String self, String meaning, Lexicon lexicon, Pronouncer pronouncer) {
        String word = related.word();
        if (word.indexOf('-') >= 0 || word.equals(self) || word.equalsIgnoreCase(meaning)) return;
        if (!directLink(related)) return;
        double zipf = lexicon.frequency(word);
        if (zipf == 0 && related.relation() != Lexicon.Relation.SYNONYM) return;
        Pronunciation pronunciation = pronouncer.pronounce(word);
        if (pronunciation == null || !start.equals(startSound(pronunciation.phonemes()))) return;

        double score = scale * related.weight()
                + FREQUENCY_BONUS * Math.min(zipf, MAX_ZIPF) / MAX_ZIPF
                + (stressedStart(pronunciation.phonemes()) ? STRESSED_START_BONUS * scale : 0);
        Alliterating existing = found.get(word);
        if (existing != null && existing.score() >= score) return;
        found.put(word, new Alliterating(word, pronunciation.phonemes(), related, through, score));
    }

    // How closely related a word must be to be offered for alliteration.
    private static final double MIN_WEIGHT = 0.3;

    /**
     * Only words linked to the meaning directly: same meaning, similar,
     * broader, narrower, a related form. Other kinds of the same broader
     * thing bring in opposites ("fear" for "love", both feelings), and words
     * from definitions bring in noise ("season" for "dark").
     */
    private static boolean directLink(Related related) {
        return related.weight() >= MIN_WEIGHT
                && related.relation() != Lexicon.Relation.NEIGHBOUR
                && related.relation() != Lexicon.Relation.DEFINITION;
    }

    /** A word's first sound for alliteration: its first consonant, or "vowel". */
    public static String startSound(List<String> phonemes) {
        String first = phonemes.get(0);
        return Phonemes.isVowel(first) ? "vowel" : Phonemes.base(first);
    }

    private static boolean stressedStart(List<String> phonemes) {
        for (String p : phonemes) {
            if (Phonemes.isVowel(p)) return Phonemes.stress(p) == 1 || phonemes.stream().filter(Phonemes::isVowel).count() == 1;
        }
        return false;
    }

    // -------------------------------------------------------------------------

    /**
     * A word's stress, one mark per syllable, as poets scan it: "/" stressed,
     * "x" unstressed, "\\" a lighter secondary stress. "away" is "x/",
     * "darkness" "/x", "understand" "\\x/". A one-syllable word is "/".
     */
    public static String stressShape(List<String> phonemes) {
        StringBuilder shape = new StringBuilder();
        long vowels = phonemes.stream().filter(Phonemes::isVowel).count();
        for (String p : phonemes) {
            if (!Phonemes.isVowel(p)) continue;
            if (vowels == 1) shape.append('/');
            else shape.append(switch (Phonemes.stress(p)) {
                case 1 -> '/';
                case 2 -> '\\';
                default -> 'x';
            });
        }
        return shape.toString();
    }
}
