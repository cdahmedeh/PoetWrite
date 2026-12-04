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

import net.cdahmedeh.poetwrite.analysis.FunctionWords;
import net.cdahmedeh.poetwrite.lexicon.Lexicon;
import net.cdahmedeh.poetwrite.pronunciation.Phonemes;
import net.cdahmedeh.poetwrite.pronunciation.Pronouncer;
import net.cdahmedeh.poetwrite.pronunciation.Pronunciation;
import net.cdahmedeh.poetwrite.pronunciation.Pronunciation.Source;
import net.cdahmedeh.poetwrite.search.WordFinder;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * The words generated lines are made of, by part of speech, with what's
 * needed to fit them to a line: syllables, stress, rhyme and first sound.
 *
 * Two banks are built:
 * <ul>
 *   <li>{@link #build}: RiTa's dictionary, which tags each word with the
 *       parts of speech it can be ("abandoned": past tense, past
 *       participle, adjective), kept to words common enough to read
 *       naturally (Zipf 3 or more). A word counts as a noun or a plain verb
 *       only if that's its first, most common tag, so "course" isn't a
 *       verb. About 20,000 words, many of them prosaic ("voucher").</li>
 *   <li>{@link #evocative}: a hand-picked register, {@code
 *       generate/evocative.txt}: concrete, sensory, elemental words (moon,
 *       salt, kneel, hollow), about 1,500. The generators' default.</li>
 * </ul>
 * Both only keep words the pronunciation dictionary knows, so syllables
 * and stresses match the gutter's. Each word and tag is an entry:
 * "abandoned" is three. RiTa's dictionary lists plain forms, so plurals and
 * verb forms are made with RiTa's inflections and kept when they're real,
 * common words ("leaves", "sang"; not "flied"). A slot is then filled with
 * a word already in the right form.
 *
 * Small grammatical words (the, of, is) and helping verbs aren't entries:
 * the line grammar writes those itself.
 *
 * Immutable; {@link #only} gives a smaller bank, for the words of a poem.
 */
public final class WordBank {

    /** Where the words and their tags come from: RiTa's dictionary. */
    public interface TaggedWords {
        /** Each word with its Penn Treebank tags, most common first. */
        void forEach(BiConsumer<String, List<String>> action);
    }

    /** Word forms: RiTa's inflections. */
    public interface Inflector {
        String plural(String noun);
        String thirdPerson(String verb);
        String past(String verb);
        String gerund(String verb);
    }

    /**
     * A word as one part of speech.
     *
     * @param tag        nn, nns, jj, rb, vb (base and present), vbz, vbd, vbn, vbg
     * @param stress     one mark per syllable: "/" stressed, "x" not, "\" secondary
     * @param rhyme      its sounds from the last stressed vowel, without stress
     *                   marks: two words with the same rhyme rhyme exactly
     * @param startSound its first consonant, or "vowel", for alliteration
     * @param lemma      its dictionary form: "rivers" is "river"
     */
    public record Entry(String word, String tag, int syllables, String stress, String rhyme, String startSound,
                        String lemma, double zipf) {}

    // Word frequency floor: "river" and "lantern" are in, "supra" and "quicksands" out.
    private static final double MIN_ZIPF = 3.0;
    // A made form has to be at least this common to be real: "leaves", not "flied".
    private static final double MIN_FORM_ZIPF = 2.2;
    private static final String EVOCATIVE = "/generate/evocative.txt";
    private static final Set<String> TAGS = Set.of("nn", "nns", "jj", "rb", "vb", "vbp", "vbz", "vbd", "vbn", "vbg");
    // Helping and linking verbs, which the grammar places itself.
    private static final Set<String> AUXILIARIES = Set.of(
            "be", "am", "is", "are", "was", "were", "been", "being", "have", "has", "had", "having",
            "do", "does", "did", "doing", "done", "will", "would", "shall", "should", "can", "could",
            "may", "might", "must", "ought", "get", "gets", "got", "let", "lets");

    // Prepositions and place adverbs, which RiTa also tags as adjectives
    // ("above"): the grammar writes them.
    private static final Set<String> PLACE_WORDS = Set.of(
            "above", "below", "beneath", "under", "over", "through", "across", "against", "toward", "towards",
            "beyond", "behind", "along", "around", "without", "within", "inside", "outside", "upon", "after",
            "before", "near", "past", "between", "among", "down", "up", "out", "off", "away", "beside", "underneath");

    private final List<Entry> all;
    private final Map<String, List<Entry>> byTag = new HashMap<>();
    private final Map<String, List<Entry>> byRhyme = new HashMap<>();
    private final Map<String, Entry> byWord = new HashMap<>();

    private WordBank(List<Entry> entries) {
        this.all = List.copyOf(entries);
        for (Entry e : all) {
            byTag.computeIfAbsent(e.tag(), t -> new ArrayList<>()).add(e);
            if (e.rhyme() != null) byRhyme.computeIfAbsent(e.rhyme(), r -> new ArrayList<>()).add(e);
            byWord.putIfAbsent(e.word(), e);
        }
    }

    /**
     * The bank of RiTa's dictionary. Takes about half a second; call off the
     * UI thread.
     */
    public static WordBank build(TaggedWords source, Inflector inflector, Pronouncer pronouncer, Lexicon lexicon) {
        Builder builder = new Builder(inflector, pronouncer, lexicon);
        source.forEach((word, tags) -> {
            if (!isPlainWord(word) || tags.isEmpty()) return;
            if (lexicon != null && lexicon.frequency(word) < MIN_ZIPF) return;
            String first = normal(tags.get(0));
            for (String raw : tags) {
                String tag = normal(raw);
                // A noun or plain verb only as the word's main use.
                if ((tag.equals("nn") || tag.equals("vb")) && !tag.equals(first)) continue;
                builder.add(word, tag);
            }
        });
        return new WordBank(builder.entries);
    }

    /**
     * The evocative bank: {@code generate/evocative.txt}, with plurals and
     * verb forms. Call off the UI thread.
     */
    public static WordBank evocative(Inflector inflector, Pronouncer pronouncer, Lexicon lexicon) throws IOException {
        Builder builder = new Builder(inflector, pronouncer, lexicon);
        InputStream stream = WordBank.class.getResourceAsStream(EVOCATIVE);
        if (stream == null) throw new IOException("Missing resource " + EVOCATIVE);
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String partsOfSpeech = "";
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.strip();
                if (line.isEmpty() || line.startsWith("#")) continue;
                if (line.startsWith("@")) {
                    partsOfSpeech = line.substring(1);
                    continue;
                }
                for (String word : line.split("\\s+")) {
                    for (String pos : partsOfSpeech.split("\\s+")) {
                        switch (pos) {
                            case "n" -> builder.add(word, "nn");
                            case "v" -> builder.add(word, "vb");
                            case "a" -> builder.add(word, "jj");
                            case "r" -> builder.add(word, "rb");
                            default -> { }
                        }
                    }
                }
            }
        }
        return new WordBank(builder.entries);
    }

    /** Collects entries, making the forms of nouns and verbs, each word and tag once. */
    private static final class Builder {
        final Inflector inflector;
        final Pronouncer pronouncer;
        final Lexicon lexicon;
        final List<Entry> entries = new ArrayList<>();
        final Set<String> seen = new HashSet<>();

        Builder(Inflector inflector, Pronouncer pronouncer, Lexicon lexicon) {
            this.inflector = inflector;
            this.pronouncer = pronouncer;
            this.lexicon = lexicon;
        }

        void add(String word, String tag) {
            if (!TAGS.contains(tag) || !isPlainWord(word)) return;
            if (FunctionWords.contains(word) || AUXILIARIES.contains(word) || PLACE_WORDS.contains(word)) return;
            String lemma = tag.equals("nn") || tag.equals("vb") || tag.equals("jj") || tag.equals("rb") || lexicon == null
                    ? word : WordFinder.dictionaryForm(word, lexicon);
            put(word, tag, lemma, false);
            if (inflector == null) return;
            if (tag.equals("nn")) {
                put(inflector.plural(word), "nns", word, true);
            } else if (tag.equals("vb")) {
                put(inflector.thirdPerson(word), "vbz", word, true);
                put(inflector.past(word), "vbd", word, true);
                put(inflector.gerund(word), "vbg", word, true);
            }
        }

        private void put(String word, String tag, String lemma, boolean made) {
            if (word == null || !isPlainWord(word) || !seen.add(word + "/" + tag)) return;
            if (!made && !looksLike(word, tag)) return;
            if (made && word.equals(lemma)) return;     // no plural: "grief"
            double zipf = lexicon == null ? MIN_ZIPF : lexicon.frequency(word);
            if (made && zipf < MIN_FORM_ZIPF) return;
            Pronunciation p = pronouncer.pronounce(word);
            if (p == null || p.source() == Source.PREDICTED || p.syllables() == 0) return;
            entries.add(entry(word, tag, p.phonemes(), lemma, zipf));
        }
    }

    /**
     * Whether a word from RiTa's dictionary has its tag's ending: the
     * dictionary has a few slips ("preferred" as a gerund, "marsh" as a
     * plural). Forms RiTa makes aren't checked: "mice" has no "s".
     */
    private static boolean looksLike(String word, String tag) {
        return switch (tag) {
            case "vbg" -> word.endsWith("ing");
            case "vbz", "nns" -> word.endsWith("s");
            default -> true;
        };
    }

    private static boolean isPlainWord(String word) {
        return word.length() >= 2 && word.chars().allMatch(c -> c >= 'a' && c <= 'z');
    }

    private static String normal(String tag) {
        String t = tag.toLowerCase();
        return t.equals("vbp") ? "vb" : t;
    }

    /** A bank of given entries, for tests. */
    public static WordBank of(Collection<Entry> entries) {
        return new WordBank(new ArrayList<>(entries));
    }

    /** An entry for a word as a part of speech, from its sounds. */
    public static Entry entry(String word, String tag, List<String> phonemes, String lemma, double zipf) {
        return new Entry(word, tag, (int) phonemes.stream().filter(Phonemes::isVowel).count(),
                WordFinder.stressShape(phonemes), rhyme(phonemes), WordFinder.startSound(phonemes), lemma, zipf);
    }

    /** The bank's entries that pass a test: a poem's words, say. */
    public WordBank only(Predicate<Entry> keep) {
        return new WordBank(all.stream().filter(keep).toList());
    }

    public int size() {
        return all.size();
    }

    public boolean isEmpty() {
        return all.isEmpty();
    }

    public List<Entry> entries() {
        return all;
    }

    /** The entries with this tag; empty if none. */
    public List<Entry> withTag(String tag) {
        return byTag.getOrDefault(tag, List.of());
    }

    /** The entries that rhyme exactly with this rhyme. */
    public List<Entry> rhymingWith(String rhyme) {
        return byRhyme.getOrDefault(rhyme, List.of());
    }

    /** Some entry for the word, or null. */
    public Entry entry(String word) {
        return byWord.get(word.toLowerCase());
    }

    /**
     * A random entry with this tag that passes a test, or null. Starts at a
     * random place and takes the first that fits, so every fitting entry
     * has much the same chance.
     */
    public Entry draw(String tag, Random random, Predicate<Entry> fits) {
        return draw(withTag(tag), random, fits);
    }

    /** A random entry of these that passes a test, or null. */
    public static Entry draw(List<Entry> entries, Random random, Predicate<Entry> fits) {
        int n = entries.size();
        if (n == 0) return null;
        int start = random.nextInt(n);
        // Stepping by a random stride coprime with n visits every entry once,
        // in an order that differs from draw to draw.
        int stride = coprimeStride(n, random);
        for (int i = 0, at = start; i < n; i++, at = (at + stride) % n) {
            Entry e = entries.get(at);
            if (fits.test(e)) return e;
        }
        return null;
    }

    private static int coprimeStride(int n, Random random) {
        if (n <= 2) return 1;
        for (int tries = 0; tries < 8; tries++) {
            int stride = 1 + random.nextInt(n - 1);
            if (gcd(stride, n) == 1) return stride;
        }
        return 1;
    }

    private static int gcd(int a, int b) {
        return b == 0 ? a : gcd(b, a % b);
    }

    /**
     * A word's rhyme: its sounds from the last stressed vowel (the last
     * vowel, if none is stressed), without stress marks. "tonight" and
     * "light" are both "AY T".
     */
    public static String rhyme(List<String> phonemes) {
        int from = -1;
        for (int i = phonemes.size() - 1; i >= 0; i--) {
            String p = phonemes.get(i);
            if (Phonemes.isVowel(p)) {
                if (from < 0) from = i;
                if (Phonemes.stress(p) == 1) {
                    from = i;
                    break;
                }
            }
        }
        if (from < 0) return null;
        StringBuilder key = new StringBuilder();
        for (int i = from; i < phonemes.size(); i++) {
            if (!key.isEmpty()) key.append(' ');
            key.append(Phonemes.base(phonemes.get(i)));
        }
        return key.toString();
    }
}
