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

package net.cdahmedeh.poetwrite.pronunciation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Builds the pronunciation of a word the dictionary doesn't have out of
 * pieces it does have: "fakeness" is "fake" + "-ness", "pricetag" is
 * "price" + "tag", "redistributes" is "re-" + "distributes".
 *
 * Also maps British and Canadian spellings to the American ones CMU lists:
 * "colour" to "color", "organised" to "organized".
 *
 * Every way of splitting a word gets a cost, and the cheapest wins. A whole
 * dictionary word is free, an affix costs 1, a compound costs 2, and pieces
 * of three letters or fewer cost one more, since short pieces are often
 * accidental ("the" + "rapist").
 *
 * On a sample of 138 real words missing from CMU, adding this step took
 * syllable counts from about 90% to about 96% correct.
 * See docs/decisions.md.
 */
final class Decomposer {

    private static final int MAX_DEPTH = 3;

    private record Suffix(String spelling, UnaryOperator<String[]> build) {}
    private record Prefix(String spelling, String[] phonemes) {}
    private record Option(int cost, String[] phonemes) {}

    // Longest first, so "-ness" is tried before "-s".
    private static final List<Suffix> SUFFIXES = List.of(
            add("ingly", "IH0 NG L IY0"), add("nesses", "N AH0 S IH0 Z"),
            add("ments", "M AH0 N T S"), add("ities", "AH0 T IY0 Z"),
            add("ness", "N AH0 S"), add("less", "L AH0 S"), add("ment", "M AH0 N T"),
            add("able", "AH0 B AH0 L"), add("ably", "AH0 B L IY0"), add("ible", "AH0 B AH0 L"),
            add("isms", "IH0 Z AH0 M Z"), add("ists", "IH0 S T S"), add("hood", "HH UH2 D"),
            add("ship", "SH IH2 P"), add("ward", "W ER0 D"), add("like", "L AY2 K"),
            add("ity", "AH0 T IY0"), add("ism", "IH0 Z AH0 M"), add("ist", "IH0 S T"),
            add("ish", "IH0 SH"), add("ful", "F AH0 L"), add("ing", "IH0 NG"),
            add("est", "AH0 S T"), add("ize", "AY2 Z"), add("ise", "AY2 Z"), add("dom", "D AH0 M"),
            add("ers", "ER0 Z"),
            new Suffix("ies", Decomposer::plural), new Suffix("ied", Decomposer::past),
            add("ly", "L IY0"), add("er", "ER0"),
            new Suffix("ed", Decomposer::past), new Suffix("es", Decomposer::plural),
            new Suffix("s", Decomposer::plural), new Suffix("d", Decomposer::past),
            add("y", "IY0"));

    private static final List<Prefix> PREFIXES = List.of(
            prefix("micro", "M AY2 K R OW0"), prefix("multi", "M AH2 L T IY0"),
            prefix("super", "S UW2 P ER0"), prefix("hyper", "HH AY2 P ER0"),
            prefix("inter", "IH2 N T ER0"), prefix("under", "AH2 N D ER0"),
            prefix("over", "OW2 V ER0"), prefix("anti", "AE2 N T IY0"), prefix("auto", "AO2 T OW0"),
            prefix("tele", "T EH2 L AH0"), prefix("semi", "S EH2 M IY0"), prefix("mega", "M EH2 G AH0"),
            prefix("mini", "M IH2 N IY0"), prefix("post", "P OW2 S T"), prefix("pre", "P R IY2"),
            prefix("non", "N AA2 N"), prefix("mis", "M IH2 S"), prefix("dis", "D IH2 S"),
            prefix("out", "AW2 T"), prefix("sub", "S AH2 B"), prefix("tri", "T R AY2"),
            prefix("mid", "M IH2 D"), prefix("neo", "N IY2 OW0"), prefix("un", "AH2 N"),
            prefix("re", "R IY2"), prefix("de", "D IY2"), prefix("bi", "B AY2"), prefix("co", "K OW2"));

    // British and Canadian spellings, rewritten to American.
    private static final List<Map.Entry<Pattern, String>> SPELLINGS = List.of(
            Map.entry(Pattern.compile("our(?=s?$|ed$|ing$|ite|able|ful|less|er)"), "or"),
            Map.entry(Pattern.compile("is(e|es|ed|ing|ation|ations|er|ers)$"), "iz$1"),
            Map.entry(Pattern.compile("ys(e|es|ed|ing)$"), "yz$1"),
            Map.entry(Pattern.compile("([^aeiou])re(s?)$"), "$1er$2"),
            Map.entry(Pattern.compile("([aeiou])ll(ed|ing|er|ers|ous)$"), "$1l$2"),
            Map.entry(Pattern.compile("ellery"), "elry"),
            Map.entry(Pattern.compile("ogue"), "og"),
            Map.entry(Pattern.compile("ence$"), "ense"));

    private final CmuDictionary dictionary;
    // Synchronized: the AI assistant checks lines on its own thread.
    private final Map<String, Option> memo = java.util.Collections.synchronizedMap(new HashMap<>());

    Decomposer(CmuDictionary dictionary) {
        this.dictionary = dictionary;
    }

    /**
     * The dictionary pronunciation of a word or of its American spelling,
     * or null.
     */
    String[] known(String word) {
        String[] phonemes = dictionary.get(word);
        if (phonemes != null) return phonemes;
        for (Map.Entry<Pattern, String> spelling : SPELLINGS) {
            Matcher m = spelling.getKey().matcher(word);
            if (m.find()) {
                phonemes = dictionary.get(m.replaceAll(spelling.getValue()));
                if (phonemes != null) return phonemes;
            }
        }
        return null;
    }

    /** The cheapest pronunciation built from dictionary pieces, or null. */
    String[] decompose(String word) {
        Option best = best(word, 0);
        return best == null ? null : best.phonemes;
    }

    private Option best(String word, int depth) {
        String key = depth + ":" + word;
        if (memo.containsKey(key)) return memo.get(key);

        Option result = search(word, depth);
        memo.put(key, result);
        return result;
    }

    private Option search(String word, int depth) {
        String[] known = known(word);
        if (known != null) return new Option(0, known);
        if (depth >= MAX_DEPTH) return null;

        List<Option> options = new ArrayList<>();

        for (Suffix suffix : SUFFIXES) {
            String s = suffix.spelling;
            if (!word.endsWith(s) || word.length() - s.length() < 3) continue;
            String stem = word.substring(0, word.length() - s.length());
            List<String> candidates = s.equals("ies") || s.equals("ied")
                    ? List.of(stem + "y")
                    : stemCandidates(stem, s);
            for (String candidate : candidates) {
                Option option = best(candidate, depth + 1);
                if (option != null) {
                    options.add(new Option(option.cost + 1, suffix.build.apply(option.phonemes)));
                }
            }
        }

        for (Prefix prefix : PREFIXES) {
            String rest = word.substring(Math.min(word.length(), prefix.spelling.length()));
            if (word.startsWith(prefix.spelling) && rest.length() >= 4) {
                Option option = best(rest, depth + 1);
                if (option != null) {
                    options.add(new Option(option.cost + 1, concat(prefix.phonemes, option.phonemes)));
                }
            }
        }

        for (int i = 3; i < word.length() - 2; i++) {
            String[] first = known(word.substring(0, i));
            String[] second = known(word.substring(i));
            if (first != null && second != null) {
                int cost = 2 + (i <= 3 ? 1 : 0) + (word.length() - i <= 3 ? 1 : 0);
                options.add(new Option(cost, concat(first, second)));
            }
        }

        // Cheapest wins; on a tie, the first found (suffixes, then prefixes, then compounds).
        Option best = null;
        for (Option option : options) {
            if (best == null || option.cost < best.cost) best = option;
        }
        return best;
    }

    /** Spellings the stem may have had before the suffix was added. */
    private static List<String> stemCandidates(String stem, String suffix) {
        List<String> candidates = new ArrayList<>();
        candidates.add(stem);
        if ("aeiouy".indexOf(suffix.charAt(0)) >= 0 || suffix.equals("d")) {
            candidates.add(stem + "e");                        // strip(e)+ing, remov(e)+ed
        }
        int n = stem.length();
        if (n > 2 && stem.charAt(n - 1) == stem.charAt(n - 2) && "aeiouslz".indexOf(stem.charAt(n - 1)) < 0) {
            candidates.add(stem.substring(0, n - 1));          // stopp+ed
        }
        if (stem.endsWith("i")) {
            candidates.add(stem.substring(0, n - 1) + "y");    // happi+ness
        }
        if (suffix.equals("ly") && stem.endsWith("l")) {
            candidates.add(stem + "e");
        }
        return candidates;
    }

    // -------------------------------------------------------------------------
    // How suffixes sound

    /** -s and -es: "cats" adds S, "dogs" adds Z, "horses" adds a syllable. */
    static String[] plural(String[] stem) {
        String last = stem[stem.length - 1];
        if (Phonemes.isSibilant(last)) return concat(stem, new String[]{"IH0", "Z"});
        if (Phonemes.isVoiceless(last)) return concat(stem, new String[]{"S"});
        return concat(stem, new String[]{"Z"});
    }

    /** -ed: "walked" adds T, "played" adds D, "wanted" adds a syllable. */
    static String[] past(String[] stem) {
        String base = Phonemes.base(stem[stem.length - 1]);
        if (base.equals("T") || base.equals("D")) return concat(stem, new String[]{"IH0", "D"});
        if (Phonemes.isVoiceless(base) || base.equals("S") || base.equals("SH") || base.equals("CH")) {
            return concat(stem, new String[]{"T"});
        }
        return concat(stem, new String[]{"D"});
    }

    private static Suffix add(String spelling, String phonemes) {
        String[] added = phonemes.split(" ");
        return new Suffix(spelling, stem -> concat(stem, added));
    }

    private static Prefix prefix(String spelling, String phonemes) {
        return new Prefix(spelling, phonemes.split(" "));
    }

    static String[] concat(String[] a, String[] b) {
        String[] result = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, result, a.length, b.length);
        return result;
    }
}
