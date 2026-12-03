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

package net.cdahmedeh.poetwrite.lexicon;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;

/**
 * The dictionary: WordNet 3.1's meanings and definitions, and how common
 * each word is (from wordfreq).
 *
 * WordNet groups words by meaning. Each meaning ("sense") has a definition,
 * the words that share it, and links to other meanings: broader ("dark" is
 * a kind of "illumination"), narrower, similar, and related forms ("dark"
 * and "darkness").
 *
 * Built by tools/export_lexicon.py. Thread-safe once loaded.
 */
public final class Lexicon {
    private static final String WORDNET = "/lexicon/wordnet.tsv.gz";
    private static final String FREQUENCY = "/lexicon/frequency.tsv.gz";
    private static final String IRREGULAR = "/lexicon/irregular.tsv";

    // WordNet's rules for undoing inflections ("morphy"): ending, replacement.
    private static final String[][] NOUN_ENDINGS = {
            {"s", ""}, {"ses", "s"}, {"xes", "x"}, {"zes", "z"}, {"ches", "ch"}, {"shes", "sh"},
            {"men", "man"}, {"ies", "y"}};
    private static final String[][] VERB_ENDINGS = {
            {"s", ""}, {"ies", "y"}, {"es", "e"}, {"es", ""}, {"ied", "y"}, {"ed", "e"}, {"ed", ""}, {"ing", "e"}, {"ing", ""}};
    private static final String[][] ADJECTIVE_ENDINGS = {
            {"er", ""}, {"est", ""}, {"er", "e"}, {"est", "e"}, {"ier", "y"}, {"iest", "y"}};
    private static final Map<String, String> IRREGULAR_ADJECTIVES = Map.of(
            "better", "good", "best", "good", "worse", "bad", "worst", "bad",
            "further", "far", "furthest", "far", "farther", "far", "farthest", "far");

    /** One meaning of a word. */
    public record Sense(int id, PartOfSpeech partOfSpeech, List<String> words, String definition) {}

    public enum PartOfSpeech {
        NOUN("noun"), VERB("verb"), ADJECTIVE("adjective"), ADVERB("adverb");

        public final String label;

        PartOfSpeech(String label) {
            this.label = label;
        }

        static PartOfSpeech of(String code) {
            return switch (code) {
                case "n" -> NOUN;
                case "v" -> VERB;
                case "a", "s" -> ADJECTIVE;
                default -> ADVERB;
            };
        }
    }

    /** How a word is related in meaning to the one searched for. */
    public enum Relation {
        SYNONYM, SIMILAR, BROADER, NARROWER, FORM, NEIGHBOUR, DEFINITION,
        // Only through linked(): related() doesn't offer these.
        OPPOSITE, PART, WHOLE, ASSOCIATED
    }

    /**
     * A word related in meaning to another.
     *
     * @param word     the related word
     * @param weight   how closely related, from 0 to 1
     * @param relation how it's related
     * @param sense    the related word's meaning that makes the link
     * @param from     the searched word's meaning it links from
     */
    public record Related(String word, double weight, Relation relation, Sense sense, Sense from) {}

    /** The ways one word leads to others, as the word finder offers them. */
    public enum Link {
        /** Synonyms, and similar adjectives: dark → dim, shadowy. */
        SAME_MEANING,
        /** Antonyms: dark → light. Adjectives without one borrow their head's: gloomy → light. */
        OPPOSITE,
        /** What it's a kind of: oak → tree. */
        BROADER,
        /** Kinds of it: tree → oak, willow. */
        NARROWER,
        /** Its parts, members and substances: tree → trunk, crown. */
        PARTS,
        /** What it's part of: petal → flower. */
        WHOLES,
        /** Related forms, attributes, what it causes or entails: dark → darkness, darken. */
        ASSOCIATED
    }

    /**
     * A word reached through a {@link Link}.
     *
     * @param word  the word found
     * @param sense its meaning that makes the link
     * @param from  the searched word's meaning it links from
     */
    public record Linked(String word, Sense sense, Sense from) {}

    // How much each kind of link counts.
    private static final double SYNONYM_WEIGHT = 1.0;
    private static final double SIMILAR_WEIGHT = 0.8;
    private static final double BROADER_WEIGHT = 0.6;
    private static final double NARROWER_WEIGHT = 0.55;
    private static final double FORM_WEIGHT = 0.5;
    private static final double NEIGHBOUR_WEIGHT = 0.35;
    private static final double DEFINITION_WEIGHT = 0.3;

    // Later meanings of a word count less: the first is the most common.
    private static final double SENSE_DECAY = 0.5;
    private static final int MAX_SENSES = 8;

    // The WordNet pointer symbols kept by tools/export_lexicon.py. New ones
    // go at the end: a link's type is its index here.
    private static final List<String> SYMBOLS = List.of("@", "@i", "~", "~i", "&", "^", "+", "=", "\\", "<",
            "!", "%p", "%m", "%s", "#p", "#m", "#s", "*", ">");

    // WordNet pointer symbols, grouped.
    private static final Set<String> SIMILAR = Set.of("&", "^");
    private static final Set<String> BROADER = Set.of("@", "@i");
    private static final Set<String> NARROWER = Set.of("~", "~i");
    private static final Set<String> FORMS = Set.of("+", "=", "\\", "<");
    private static final Set<String> OPPOSITES = Set.of("!");
    private static final Set<String> PARTS = Set.of("%p", "%m", "%s");
    private static final Set<String> WHOLES = Set.of("#p", "#m", "#s");
    private static final Set<String> ASSOCIATED = Set.of("^", "=", "+", "\\", "<", "*", ">");

    // Words too common to tell anything about a meaning, skipped in definitions.
    private static final Set<String> STOP_WORDS = Set.of(
            "the", "and", "for", "that", "with", "from", "into", "onto", "this", "which", "who", "whom",
            "whose", "are", "was", "were", "been", "being", "has", "have", "had", "its", "not", "but",
            "any", "all", "one", "some", "such", "other", "than", "then", "very", "more", "most",
            "less", "something", "someone", "somebody", "thing", "things", "used", "make", "made",
            "especially", "usually", "often", "etc", "e.g", "having", "characterized", "lacking",
            "state", "quality", "act", "process", "relating", "pertaining", "manner", "way", "place",
            "person", "people", "time", "part", "kind", "form", "consisting", "esp");

    private final PartOfSpeech[] partOfSpeech;
    private final String[][] words;
    private final String[] definitions;
    // Each meaning's links, packed: the link's type (an index into SYMBOLS)
    // in the top 8 bits, the target meaning in the low 24.
    private final int[][] links;
    private final Map<String, int[]> senses;
    private final Map<String, Integer> frequency;
    private final Map<String, String> irregularVerbs;
    private final String[] byFrequency;

    private Lexicon(PartOfSpeech[] partOfSpeech, String[][] words, String[] definitions,
                    int[][] links, Map<String, int[]> senses, Map<String, Integer> frequency,
                    Map<String, String> irregularVerbs) {
        this.partOfSpeech = partOfSpeech;
        this.words = words;
        this.definitions = definitions;
        this.links = links;
        this.senses = senses;
        this.frequency = frequency;
        this.irregularVerbs = irregularVerbs;
        this.byFrequency = senses.keySet().stream()
                .filter(Lexicon::isSingleWord)
                .sorted(Comparator.comparingInt((String w) -> -frequency.getOrDefault(w, 0))
                        .thenComparing(Comparator.naturalOrder()))
                .toArray(String[]::new);
    }

    /** Reads the dictionary. Takes a second or two. Call off the UI thread. */
    public static Lexicon load() throws IOException {
        List<PartOfSpeech> partOfSpeech = new ArrayList<>(120_000);
        List<String[]> words = new ArrayList<>(120_000);
        List<String> definitions = new ArrayList<>(120_000);
        List<int[]> links = new ArrayList<>(120_000);
        Map<String, int[]> senses = new HashMap<>(200_000);

        try (BufferedReader reader = open(WORDNET)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("#")) continue;
                String[] parts = line.split("\t", -1);
                if (parts[0].equals("S")) {
                    partOfSpeech.add(PartOfSpeech.of(parts[1]));
                    words.add(parts[2].split("\\|"));
                    definitions.add(parts[3]);
                    links.add(parseLinks(parts[4]));
                } else if (parts[0].equals("W")) {
                    senses.put(parts[1], Arrays.stream(parts[2].split(",")).mapToInt(Integer::parseInt).toArray());
                }
            }
        }

        Map<String, Integer> frequency = new HashMap<>(150_000);
        try (BufferedReader reader = open(FREQUENCY)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("#")) continue;
                int tab = line.indexOf('\t');
                frequency.put(line.substring(0, tab), Integer.parseInt(line.substring(tab + 1)));
            }
        }

        Map<String, String> irregularVerbs = new HashMap<>();
        InputStream irregular = Lexicon.class.getResourceAsStream(IRREGULAR);
        if (irregular == null) throw new IOException("Missing resource " + IRREGULAR);
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(irregular, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("#") || line.isBlank()) continue;
                int tab = line.indexOf('\t');
                irregularVerbs.put(line.substring(0, tab), line.substring(tab + 1).strip());
            }
        }

        return new Lexicon(
                partOfSpeech.toArray(PartOfSpeech[]::new),
                words.toArray(String[][]::new),
                definitions.toArray(String[]::new),
                links.toArray(int[][]::new),
                senses, frequency, irregularVerbs);
    }

    /**
     * Whether a word from the pronunciation dictionary is worth suggesting:
     * in this dictionary and not rare, or very common ("their", which WordNet
     * leaves out). Keeps out names and odd spellings: "nite", "raine".
     */
    public boolean isRealWord(String word) {
        double zipf = frequency(word);
        if (zipf >= COMMON_ZIPF) return true;
        if (zipf < REAL_WORD_ZIPF) return false;
        if (contains(word)) return true;
        // Another form of a dictionary word: "directions", "darker".
        for (PartOfSpeech pos : PartOfSpeech.values()) {
            if (baseForm(word, pos) != null) return true;
        }
        return false;
    }

    // Zipf frequencies for isRealWord.
    private static final double COMMON_ZIPF = 4.5;
    private static final double REAL_WORD_ZIPF = 2.5;

    /** Whether the dictionary has the word. */
    public boolean contains(String word) {
        return senses.containsKey(normalize(word));
    }

    /** The word's meanings, most common first. Empty if unknown. */
    public List<Sense> senses(String word) {
        int[] ids = senses.get(normalize(word));
        if (ids == null) return List.of();
        List<Sense> result = new ArrayList<>(ids.length);
        for (int id : ids) result.add(sense(id));
        return result;
    }

    /**
     * The dictionary form of a word used as a given part of speech:
     * "walked" as a verb is "walk", "ran" is "run", "darker" as an
     * adjective is "dark", "mind's" is "mind". Uses WordNet's rules for
     * undoing inflections, a table of irregular verbs, and the doubled
     * consonant of "stopped" or "bigger".
     *
     * @return the first form the dictionary has with that part of speech,
     *         the word itself if it already has it, or null
     */
    public String baseForm(String word, PartOfSpeech partOfSpeech) {
        String w = normalize(word);
        if (w.endsWith("'s")) w = w.substring(0, w.length() - 2);
        // "better" has meanings of its own, but "good" says more.
        if (partOfSpeech == PartOfSpeech.ADJECTIVE && IRREGULAR_ADJECTIVES.containsKey(w)) {
            return IRREGULAR_ADJECTIVES.get(w);
        }
        if (hasSense(w, partOfSpeech)) return w;

        List<String> candidates = new ArrayList<>();
        switch (partOfSpeech) {
            case NOUN -> addStems(candidates, w, NOUN_ENDINGS, false);
            case VERB -> {
                String irregular = irregularVerbs.get(w);
                if (irregular != null) candidates.add(irregular);
                addStems(candidates, w, VERB_ENDINGS, true);
            }
            case ADJECTIVE -> addStems(candidates, w, ADJECTIVE_ENDINGS, true);
            case ADVERB -> { }
        }
        for (String candidate : candidates) {
            if (hasSense(candidate, partOfSpeech)) return candidate;
        }
        return null;
    }

    /**
     * The meanings of a word used as a given part of speech, most common
     * first, looked up under its dictionary form. Empty if the dictionary
     * has none.
     */
    public List<Sense> meanings(String word, PartOfSpeech partOfSpeech) {
        String base = baseForm(word, partOfSpeech);
        if (base == null) return List.of();
        List<Sense> result = new ArrayList<>();
        for (Sense sense : senses(base)) {
            if (sense.partOfSpeech() == partOfSpeech) result.add(sense);
        }
        return result;
    }

    private boolean hasSense(String word, PartOfSpeech partOfSpeech) {
        int[] ids = senses.get(word);
        if (ids == null) return false;
        for (int id : ids) if (this.partOfSpeech[id] == partOfSpeech) return true;
        return false;
    }

    /** Stems from undoing each ending, plus "stopp" -> "stop" for doubled consonants. */
    private static void addStems(List<String> candidates, String word, String[][] endings, boolean undouble) {
        for (String[] ending : endings) {
            if (!word.endsWith(ending[0]) || word.length() <= ending[0].length() + 1) continue;
            String stem = word.substring(0, word.length() - ending[0].length()) + ending[1];
            candidates.add(stem);
            int n = stem.length();
            if (undouble && ending[1].isEmpty() && n > 2 && stem.charAt(n - 1) == stem.charAt(n - 2)
                    && "aeiou".indexOf(stem.charAt(n - 1)) < 0) {
                candidates.add(stem.substring(0, n - 1));
            }
        }
    }

    /**
     * How common a word is, on wordfreq's Zipf scale: about 7 for "the",
     * 5 for "night", 3 for "gloaming", 0 if unknown.
     */
    public double frequency(String word) {
        return frequency.getOrDefault(normalize(word), 0) / 100.0;
    }

    /**
     * Dictionary words starting with a prefix, most common first. Single
     * words only, without hyphenated compounds ("dark-blue"), which would
     * otherwise crowd out the plain words.
     */
    public List<String> complete(String prefix, int limit) {
        String start = normalize(prefix);
        List<String> result = new ArrayList<>();
        if (start.isEmpty()) return result;
        for (String word : byFrequency) {
            if (word.startsWith(start) && word.indexOf('-') < 0) {
                result.add(word);
                if (result.size() >= limit) break;
            }
        }
        return result;
    }

    /**
     * Words related in meaning to a word, best first: words sharing one of
     * its meanings, then similar ones, broader and narrower ones, related
     * forms, neighbours (other kinds of the same broader thing), and finally
     * words from its definitions. Earlier, more common meanings count more.
     * Single words only, without the word itself.
     */
    public List<Related> related(String word) {
        String seed = normalize(word);
        Map<String, Related> found = new LinkedHashMap<>();
        int[] ids = senses.get(seed);
        if (ids == null) return List.of();

        for (int rank = 0; rank < Math.min(ids.length, MAX_SENSES); rank++) {
            Sense from = sense(ids[rank]);
            double senseWeight = 1 / (1 + SENSE_DECAY * rank);

            offer(found, seed, from, from, SYNONYM_WEIGHT * senseWeight, Relation.SYNONYM);
            for (int target : linked(from.id(), SIMILAR)) {
                offer(found, seed, sense(target), from, SIMILAR_WEIGHT * senseWeight, Relation.SIMILAR);
                for (int further : linked(target, SIMILAR)) {
                    offer(found, seed, sense(further), from, NEIGHBOUR_WEIGHT * senseWeight, Relation.NEIGHBOUR);
                }
            }
            for (int target : linked(from.id(), BROADER)) {
                offer(found, seed, sense(target), from, BROADER_WEIGHT * senseWeight, Relation.BROADER);
                for (int sibling : linked(target, NARROWER)) {
                    offer(found, seed, sense(sibling), from, NEIGHBOUR_WEIGHT * senseWeight, Relation.NEIGHBOUR);
                }
            }
            for (int target : linked(from.id(), NARROWER)) {
                offer(found, seed, sense(target), from, NARROWER_WEIGHT * senseWeight, Relation.NARROWER);
            }
            for (int target : linked(from.id(), FORMS)) {
                offer(found, seed, sense(target), from, FORM_WEIGHT * senseWeight, Relation.FORM);
            }
            for (String defining : definitionWords(from.definition())) {
                int[] definingSenses = senses.get(defining);
                if (definingSenses == null || defining.equals(seed)) continue;
                Sense sense = sense(definingSenses[0]);
                offerWord(found, defining, sense, from, DEFINITION_WEIGHT * senseWeight, Relation.DEFINITION);
            }
        }

        List<Related> result = new ArrayList<>(found.values());
        result.sort(Comparator.comparingDouble(Related::weight).reversed());
        return result;
    }

    /**
     * Words linked to a word in one way, its most common meanings first.
     * Within a meaning: first common words for which it's their main
     * meaning ("oak" is first of all a tree; "coffee" a drink), then other
     * common words, then rare ones ("crepuscular"), each by frequency.
     * Single words only, without the word itself.
     */
    public List<Linked> linked(String word, Link link, int limit) {
        String seed = normalize(word);
        int[] ids = senses.get(seed);
        if (ids == null) return List.of();
        Map<String, Linked> found = new LinkedHashMap<>();
        for (int i = 0; i < Math.min(ids.length, MAX_SENSES) && found.size() < limit; i++) {
            Sense from = sense(ids[i]);
            List<Linked> batch = new ArrayList<>();
            for (int target : targets(ids[i], link)) {
                for (String w : words[target]) {
                    if (!w.equals(seed) && isSingleWord(w)) batch.add(new Linked(w, sense(target), from));
                }
            }
            batch.sort(Comparator.comparingInt((Linked l) -> tier(l))
                    .thenComparingDouble(l -> -frequency(l.word())));
            for (Linked l : batch) {
                if (found.size() < limit) found.putIfAbsent(l.word(), l);
            }
        }
        return List.copyOf(found.values());
    }

    // Below this Zipf frequency a word counts as rare when ranking links.
    private static final double RARE_ZIPF = 2.5;

    private int tier(Linked linked) {
        if (frequency(linked.word()) < RARE_ZIPF) return 2;
        return isMainMeaning(linked.word(), linked.sense().id()) ? 0 : 1;
    }

    private boolean isMainMeaning(String word, int id) {
        int[] ids = senses.get(word);
        return ids != null && ids.length > 0 && ids[0] == id;
    }

    /**
     * A few words linked to a word in each way, only through the given
     * meanings of it: "dark" through "devoid of light" is opposite "light",
     * but not "blonde", which opposes its hair-colour meaning. Leaves out
     * hyphenated compounds, the word itself and {@code exclude}. Ways that
     * find nothing are left out.
     */
    public Map<Link, List<String>> linkedThrough(String word, Collection<Sense> through, int perLink, String... exclude) {
        Set<String> skip = new HashSet<>(Arrays.asList(exclude));
        skip.add(normalize(word));
        Map<Link, List<String>> result = new EnumMap<>(Link.class);
        for (Link link : Link.values()) {
            List<String> words = new ArrayList<>();
            // Straight through the given meanings, however far down the
            // word's list they are ("light" as "emitting light" is its 20th).
            for (Sense from : through) {
                List<Linked> batch = new ArrayList<>();
                for (int target : targets(from.id(), link)) {
                    for (String w : this.words[target]) {
                        if (isSingleWord(w) && w.indexOf('-') < 0 && !skip.contains(w)) batch.add(new Linked(w, sense(target), from));
                    }
                }
                batch.sort(Comparator.comparingInt((Linked l) -> tier(l)).thenComparingDouble(l -> -frequency(l.word())));
                for (Linked l : batch) {
                    if (words.size() < perLink && !words.contains(l.word())) words.add(l.word());
                }
            }
            if (!words.isEmpty()) result.put(link, List.copyOf(words));
        }
        return result;
    }

    private int[] targets(int id, Link link) {
        return switch (link) {
            case SAME_MEANING -> {
                int[] similar = linked(id, Set.of("&"));
                int[] result = Arrays.copyOf(new int[] {id}, 1 + similar.length);
                System.arraycopy(similar, 0, result, 1, similar.length);
                yield result;
            }
            case OPPOSITE -> {
                int[] direct = linked(id, OPPOSITES);
                if (direct.length > 0 || partOfSpeech[id] != PartOfSpeech.ADJECTIVE) yield direct;
                // A satellite adjective ("gloomy") has no antonym of its own;
                // its head ("dark") does.
                yield Arrays.stream(linked(id, Set.of("&"))).flatMap(head -> Arrays.stream(linked(head, OPPOSITES))).toArray();
            }
            case BROADER -> linked(id, BROADER);
            case NARROWER -> linked(id, NARROWER);
            case PARTS -> linked(id, PARTS);
            case WHOLES -> linked(id, WHOLES);
            case ASSOCIATED -> linked(id, ASSOCIATED);
        };
    }

    // -------------------------------------------------------------------------

    private Sense sense(int id) {
        return new Sense(id, partOfSpeech[id], List.of(words[id]), definitions[id]);
    }

    private int[] linked(int id, Set<String> symbols) {
        int[] packed = links[id];
        int[] result = new int[packed.length];
        int count = 0;
        for (int link : packed) {
            if (symbols.contains(SYMBOLS.get(link >>> 24))) result[count++] = link & 0xFFFFFF;
        }
        return Arrays.copyOf(result, count);
    }

    private static void offer(Map<String, Related> found, String seed, Sense sense, Sense from,
                              double weight, Relation relation) {
        for (String word : sense.words()) {
            if (!word.equals(seed)) offerWord(found, word, sense, from, weight, relation);
        }
    }

    private static void offerWord(Map<String, Related> found, String word, Sense sense, Sense from,
                                  double weight, Relation relation) {
        if (!isSingleWord(word)) return;
        Related existing = found.get(word);
        if (existing == null || existing.weight() < weight) {
            found.put(word, new Related(word, weight, relation, sense, from));
        }
    }

    private static List<String> definitionWords(String definition) {
        List<String> result = new ArrayList<>();
        for (String token : definition.toLowerCase().split("[^a-z'-]+")) {
            if (token.length() >= 3 && !STOP_WORDS.contains(token)) result.add(token);
        }
        return result;
    }

    private static int[] parseLinks(String text) {
        if (text.isEmpty()) return new int[0];
        List<Integer> result = new ArrayList<>();
        for (String group : text.split(" ")) {
            int colon = group.lastIndexOf(':');
            int type = SYMBOLS.indexOf(group.substring(0, colon));
            if (type < 0) continue;
            for (String target : group.substring(colon + 1).split(",")) {
                result.add(type << 24 | Integer.parseInt(target));
            }
        }
        return result.stream().mapToInt(Integer::intValue).toArray();
    }

    static boolean isSingleWord(String word) {
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if (!(c >= 'a' && c <= 'z') && c != '\'' && c != '-') return false;
        }
        return !word.isEmpty();
    }

    private static String normalize(String word) {
        return word.toLowerCase().replace('’', '\'').strip().replace(' ', '_');
    }

    private static BufferedReader open(String resource) throws IOException {
        InputStream stream = Lexicon.class.getResourceAsStream(resource);
        if (stream == null) throw new IOException("Missing resource " + resource);
        return new BufferedReader(new InputStreamReader(new GZIPInputStream(stream), StandardCharsets.UTF_8));
    }
}
