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

import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.WordAnalysis;
import net.cdahmedeh.poetwrite.pronunciation.Phonemes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Scans a line: which syllables carry the beat, and which regular meter, if
 * any, the line follows. "The city sleeps beneath the rain" is
 * "the CI·ty SLEEPS be·NEATH the RAIN", iambic tetrameter.
 *
 * Each syllable gets a weight from its word:
 * <ul>
 *   <li>in a word of two or more syllables, the dictionary's stress: primary
 *       is strong, unstressed is weak, secondary can go either way;</li>
 *   <li>a one-syllable word can go either way too, leaning strong for
 *       nouns, verbs and the like ("sleeps"), weak for small grammatical
 *       words ("the", "of", see {@link FunctionWords}).</li>
 * </ul>
 * Then each meter is tried: iambs (x/), trochees (/x), anapests (xx/) and
 * dactyls (/xx), one to eight feet, plus a line ending on an extra weak
 * syllable ("feminine ending") or one weak syllable short ("catalectic").
 * Each syllable in the wrong kind of position costs: a lot for a word's
 * stressed or unstressed syllable, a little for one that could go either
 * way. The cheapest meter wins if the line fits it well enough; otherwise
 * the line has no regular meter and keeps its natural stresses.
 *
 * A line of short words can fit two meters equally: "Half a league, half a
 * league" reads as anapests or dactyls. {@link #inStanza} settles it by the
 * meter most of its stanza follows (dactyls, in Tennyson's).
 */
public final class Meter {
    private Meter() {}

    /**
     * A scanned line.
     *
     * @param syllables the written syllables, in order: "the", "ci", "ty"...
     * @param stressed  whether each carries the beat
     * @param name      the meter, "iambic tetrameter", or null if the line has
     *                  no regular one
     * @param foot      the meter's foot, "iambic", or null with no meter
     * @param cost      how badly the line fits it: 0 is perfectly
     */
    public record Scansion(List<String> syllables, List<Boolean> stressed, String name, String foot, double cost) {
        public Scansion {
            syllables = List.copyOf(syllables);
            stressed = List.copyOf(stressed);
        }

        /** "x / x / x / x /". */
        public String marks() {
            StringBuilder marks = new StringBuilder();
            for (boolean s : stressed) marks.append(marks.isEmpty() ? "" : " ").append(s ? '/' : 'x');
            return marks.toString();
        }

        /** "the CI·ty SLEEPS be·NEATH the RAIN": stressed syllables in capitals, words apart. */
        public String reading(List<Integer> wordSizes) {
            StringBuilder text = new StringBuilder();
            int i = 0;
            for (int size : wordSizes) {
                if (!text.isEmpty()) text.append(' ');
                for (int j = 0; j < size; j++, i++) {
                    if (j > 0) text.append('·');
                    String syllable = syllables.get(i);
                    // "I" stays a capital either way.
                    text.append(stressed.get(i) || syllable.equals("I") ? syllable.toUpperCase() : syllable.toLowerCase());
                }
            }
            return text.toString();
        }
    }

    private enum Weight { STRONG, EITHER, LEANS_STRONG, LEANS_WEAK, WEAK }

    private enum Foot {
        IAMB("iambic", "x/"), TROCHEE("trochaic", "/x"), ANAPEST("anapestic", "xx/"), DACTYL("dactylic", "/xx");

        final String adjective;
        final String pattern;

        Foot(String adjective, String pattern) {
            this.adjective = adjective;
            this.pattern = pattern;
        }
    }

    private static final String[] LENGTHS = {
            "monometer", "dimeter", "trimeter", "tetrameter", "pentameter", "hexameter", "heptameter", "octameter"};

    // What a syllable costs in a position it doesn't suit.
    private static final double HARD_MISMATCH = 1.0;      // "CI-ty" read "ci-TY"
    private static final double EITHER_MISMATCH = 0.3;    // a secondary stress
    private static final double LEANING_MISMATCH = 0.5;   // "sleeps" weak, "the" strong
    // A meter with an extra or missing syllable costs this much more, so the
    // plain meter wins ties.
    private static final double VARIANT_COST = 0.1;
    // A line fits a meter if it costs at most this much per syllable.
    private static final double MAX_COST_PER_SYLLABLE = 0.2;
    // A line takes its stanza's meter instead of its own if that costs at
    // most this much more: half a one-syllable word read the other way.
    private static final double STANZA_TOLERANCE = 0.5;

    /** Scans a line's words. Null if they have no syllables. */
    public static Scansion scan(List<WordAnalysis> words) {
        return scan(words, null);
    }

    /**
     * Scans a stanza's lines, each by itself first. Then the foot most of
     * them follow, if any, is tried again on the others, which take it if it
     * fits nearly as well. Lines without words scan as null.
     */
    public static List<Scansion> inStanza(List<List<WordAnalysis>> lines) {
        List<Scansion> result = new ArrayList<>();
        Map<String, Integer> feet = new HashMap<>();
        for (List<WordAnalysis> words : lines) {
            Scansion scansion = words.isEmpty() ? null : scan(words, null);
            result.add(scansion);
            if (scansion != null && scansion.foot() != null) feet.merge(scansion.foot(), 1, Integer::sum);
        }
        String common = null;
        int most = 1;
        for (Map.Entry<String, Integer> entry : feet.entrySet()) {
            if (entry.getValue() > most) {
                common = entry.getKey();
                most = entry.getValue();
            }
        }
        if (common == null) return result;
        for (int i = 0; i < result.size(); i++) {
            Scansion own = result.get(i);
            if (own == null || common.equals(own.foot())) continue;
            Scansion alike = scan(lines.get(i), common);
            double ownCost = own.foot() == null ? Double.MAX_VALUE / 2 : own.cost();
            if (alike != null && alike.foot() != null && alike.cost() <= ownCost + STANZA_TOLERANCE) result.set(i, alike);
        }
        return result;
    }

    /** Scans with any foot, or only {@code onlyFoot} ("dactylic") if given. */
    private static Scansion scan(List<WordAnalysis> words, String onlyFoot) {
        List<String> syllables = new ArrayList<>();
        List<Weight> weights = new ArrayList<>();
        for (WordAnalysis word : words) {
            List<Integer> stresses = new ArrayList<>();
            for (String p : word.phonemes()) {
                if (Phonemes.isVowel(p)) stresses.add(Phonemes.stress(p));
            }
            if (stresses.isEmpty()) continue;
            List<String> written = word.written().size() == stresses.size() ? word.written() : null;
            for (int i = 0; i < stresses.size(); i++) {
                syllables.add(written != null ? written.get(i) : (i == 0 ? word.text() : ""));
                weights.add(weight(word.text(), stresses.size(), stresses.get(i)));
            }
        }
        if (syllables.isEmpty()) return null;

        String bestPattern = null, bestName = null;
        double bestCost = Double.MAX_VALUE;
        String bestFoot = null;
        for (Foot foot : Foot.values()) {
            if (onlyFoot != null && !foot.adjective.equals(onlyFoot)) continue;
            for (int feet = 1; feet <= LENGTHS.length; feet++) {
                String plain = foot.pattern.repeat(feet);
                List<String[]> variants = new ArrayList<>();
                variants.add(new String[] {plain, ""});
                if (foot == Foot.IAMB || foot == Foot.ANAPEST) variants.add(new String[] {plain + "x", ", feminine ending"});
                if (foot == Foot.TROCHEE) variants.add(new String[] {plain.substring(0, plain.length() - 1), ", catalectic"});
                if (foot == Foot.DACTYL) {
                    variants.add(new String[] {plain.substring(0, plain.length() - 1), ", catalectic"});
                    variants.add(new String[] {plain.substring(0, plain.length() - 2), ", catalectic"});
                }
                for (String[] variant : variants) {
                    if (variant[0].length() != syllables.size()) continue;
                    double cost = cost(variant[0], weights) + (variant[1].isEmpty() ? 0 : VARIANT_COST);
                    if (cost < bestCost) {
                        bestCost = cost;
                        bestPattern = variant[0];
                        bestName = foot.adjective + " " + LENGTHS[feet - 1] + variant[1];
                        bestFoot = foot.adjective;
                    }
                }
            }
        }

        List<Boolean> stressed = new ArrayList<>();
        if (bestPattern != null && bestCost <= MAX_COST_PER_SYLLABLE * syllables.size()) {
            for (char c : bestPattern.toCharArray()) stressed.add(c == '/');
            return new Scansion(syllables, stressed, bestName, bestFoot, bestCost);
        }
        for (Weight w : weights) stressed.add(w == Weight.STRONG || w == Weight.LEANS_STRONG);
        return new Scansion(syllables, stressed, null, null, bestCost);
    }

    private static Weight weight(String word, int syllables, int stress) {
        if (syllables == 1) return FunctionWords.contains(word) ? Weight.LEANS_WEAK : Weight.LEANS_STRONG;
        return switch (stress) {
            case 1 -> Weight.STRONG;
            case 2 -> Weight.EITHER;
            default -> Weight.WEAK;
        };
    }

    private static double cost(String pattern, List<Weight> weights) {
        double cost = 0;
        for (int i = 0; i < weights.size(); i++) {
            boolean beat = pattern.charAt(i) == '/';
            cost += switch (weights.get(i)) {
                case STRONG -> beat ? 0 : HARD_MISMATCH;
                case WEAK -> beat ? HARD_MISMATCH : 0;
                case EITHER -> beat ? 0 : EITHER_MISMATCH;
                case LEANS_STRONG -> beat ? 0 : LEANING_MISMATCH;
                case LEANS_WEAK -> beat ? LEANING_MISMATCH : 0;
            };
        }
        return cost;
    }
}
