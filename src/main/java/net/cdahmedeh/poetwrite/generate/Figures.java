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

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Figures of speech, short phrases to build a line around, each from a few
 * patterns filled at random:
 * <pre>
 *   image            the pale hunger of rivers · rain-dark windows
 *   simile           as hollow as a bell · like moths burning
 *   metaphor         the heart is a lantern · grief, a house of salt
 *   kenning          bone-house · sky-road
 *   oxymoron         a loud silence (an adjective, and a noun for its opposite)
 *   personification the river forgives · the streetlights hesitate
 *   synesthesia      the bitter yellow of bells (one sense described by another)
 *   apostrophe       O patient river
 * </pre>
 */
public final class Figures {
    private Figures() {}

    public enum Kind {
        IMAGE("image", "a picture to see: the pale hunger of rivers"),
        SIMILE("simile", "a comparison with like or as: as hollow as a bell"),
        METAPHOR("metaphor", "one thing as another: the heart is a lantern"),
        KENNING("kenning", "two nouns made one name, the Old English way: bone-house for body"),
        OXYMORON("oxymoron", "words that contradict: a loud silence"),
        PERSONIFICATION("personification", "a thing doing what people do: the river forgives"),
        SYNESTHESIA("synesthesia", "one sense described by another: the bitter yellow of bells"),
        APOSTROPHE("apostrophe", "speaking to something absent: O patient river");

        public final String label;
        public final String description;

        Kind(String label, String description) {
            this.label = label;
            this.description = description;
        }
    }

    // Senses, for synesthesia.
    private static final String[] COLOURS = {
            "red", "crimson", "scarlet", "blue", "green", "yellow", "gold", "silver", "white", "black", "grey",
            "violet", "amber", "ivory", "rose", "copper", "indigo"};
    private static final String[] NOT_SIGHT = {
            "bitter", "sweet", "sour", "salty", "loud", "quiet", "hushed", "shrill", "soft", "rough", "smooth",
            "cold", "warm", "burning", "frozen", "velvet", "brittle", "heavy", "sharp", "humming", "silent"};
    // Things people do, said of things that can't: for personification.
    private static final String[][] HUMAN_VERBS = {
            {"remembers", "remember"}, {"forgives", "forgive"}, {"whispers", "whisper"}, {"waits", "wait"},
            {"weeps", "weep"}, {"hesitates", "hesitate"}, {"confesses", "confess"}, {"wonders", "wonder"},
            {"dreams", "dream"}, {"sings", "sing"}, {"grieves", "grieve"}, {"listens", "listen"},
            {"forgets", "forget"}, {"laughs", "laugh"}, {"prays", "pray"}, {"sleeps", "sleep"},
            {"refuses", "refuse"}, {"kneels", "kneel"}, {"sighs", "sigh"}, {"trembles", "tremble"},
            {"lies", "lie"}, {"mourns", "mourn"}, {"hopes", "hope"}, {"believes", "believe"}};
    private static final String[] PREPOSITIONS = {"in", "beneath", "under", "over", "through", "across", "behind"};

    private static final int ATTEMPTS_PER_RESULT = 30;
    // An adjective, and nouns for its opposite.
    private static final String[][] OXYMORONS = {
            {"loud", "silence hush stillness"}, {"bright", "darkness shadow midnight"}, {"dark", "light dawn radiance"},
            {"cold", "fire flame summer heat"}, {"warm", "frost ice winter snow"}, {"sweet", "sorrow poison grief"},
            {"bitter", "honey sweetness sugar"}, {"gentle", "violence storm rage"}, {"quiet", "thunder roar noise"},
            {"still", "motion storm flood"}, {"tender", "cruelty iron steel"}, {"living", "death grave ghost"},
            {"dying", "birth spring dawn"}, {"heavy", "feather breath air"}, {"weightless", "stone iron burden"},
            {"full", "absence hollow emptiness"}, {"empty", "plenty feast harvest"}, {"young", "age ruin dust"},
            {"ancient", "youth birth morning"}, {"holy", "sin curse devil"}, {"joyful", "grief sorrow mourning"},
            {"soft", "stone iron blade"}, {"sharp", "velvet silk feather"}, {"frozen", "flame fire blaze"},
            {"burning", "ice frost snow"}, {"silent", "song scream thunder music"}, {"slow", "lightning flight haste"},
            {"blind", "vision sight light"}, {"cruel", "kindness mercy tenderness"}, {"open", "secret lock wall"},
            {"wise", "folly madness"}, {"lonely", "crowd company"}, {"black", "light snow milk"},
            {"wounded", "healing mercy"}, {"patient", "hurry hunger"}, {"bright", "grief night"}};

    /** Up to {@code count} different figures of a kind. */
    public static List<String> make(Kind kind, Vocabulary words, Random random, int count) {
        Set<String> results = new LinkedHashSet<>();
        for (int i = 0; i < count * ATTEMPTS_PER_RESULT && results.size() < count; i++) {
            String figure = attempt(kind, words, random);
            // A pattern whose word couldn't be found writes "null": dropped.
            if (figure != null && !figure.contains("null")) results.add(figure.strip());
        }
        return new ArrayList<>(results);
    }

    private static String attempt(Kind kind, Vocabulary words, Random random) {
        return switch (kind) {
            case IMAGE -> image(words, random);
            case SIMILE -> simile(words, random);
            case METAPHOR -> metaphor(words, random);
            case KENNING -> kenning(words, random);
            case OXYMORON -> oxymoron(random);
            case PERSONIFICATION -> personification(words, random);
            case SYNESTHESIA -> synesthesia(words, random);
            case APOSTROPHE -> apostrophe(words, random);
        };
    }

    private static String image(Vocabulary w, Random r) {
        return switch (r.nextInt(4)) {
            case 0 -> "the " + word(w, "jj", r) + " " + word(w, "nn", r) + " of " + word(w, "nns", r);
            case 1 -> article(word(w, "nn", r) + " of " + word(w, "jj", r) + " " + word(w, "nns", r));
            case 2 -> {
                // rain-dark windows: a one-syllable noun and adjective made one word
                String noun = word(w, "nn", r, e -> e.syllables() == 1);
                String adjective = word(w, "jj", r, e -> e.syllables() == 1);
                yield noun == null || adjective == null ? null : noun + "-" + adjective + " " + word(w, "nns", r);
            }
            default -> "the " + word(w, "nns", r) + " of the " + word(w, "nn", r);
        };
    }

    private static String simile(Vocabulary w, Random r) {
        return switch (r.nextInt(4)) {
            case 0 -> "as " + word(w, "jj", r) + " as " + article(word(w, "nn", r));
            case 1 -> "like " + word(w, "nns", r) + " " + word(w, "vbg", r);
            case 2 -> word(w, "jj", r) + " as " + word(w, "nns", r);
            default -> "the way " + article(word(w, "nn", r)) + " " + word(w, "vbz", r);
        };
    }

    private static String metaphor(Vocabulary w, Random r) {
        return switch (r.nextInt(4)) {
            case 0 -> "the " + word(w, "nn", r) + " is " + article(word(w, "nn", r));
            case 1 -> word(w, "nn", r) + ", " + article(word(w, "nn", r)) + " of " + word(w, "nn", r);
            case 2 -> "every " + word(w, "nn", r) + " " + article(word(w, "jj", r) + " " + word(w, "nn", r));
            default -> "my " + word(w, "nn", r) + ", that " + word(w, "jj", r) + " " + word(w, "nn", r);
        };
    }

    private static String kenning(Vocabulary w, Random r) {
        String first = word(w, "nn", r, e -> e.syllables() == 1);
        String second = word(w, "nn", r, e -> e.syllables() == 1);
        if (first == null || second == null || first.equals(second)) return null;
        return first + "-" + second;
    }

    /**
     * An adjective and a noun for its opposite: "a loud silence". From
     * hand-picked pairs, as WordNet's opposites, followed to nouns, wander
     * too far ("luminous brightness").
     */
    private static String oxymoron(Random r) {
        String[] pair = OXYMORONS[r.nextInt(OXYMORONS.length)];
        String[] nouns = pair[1].split(" ");
        String noun = nouns[r.nextInt(nouns.length)];
        return switch (r.nextInt(3)) {
            case 0 -> article(pair[0] + " " + noun);
            case 1 -> "the " + pair[0] + " " + noun;
            default -> pair[0] + " " + plural(noun);
        };
    }

    private static String personification(Vocabulary w, Random r) {
        String[] verb = HUMAN_VERBS[r.nextInt(HUMAN_VERBS.length)];
        boolean plural = r.nextBoolean();
        String subject = plural ? word(w, "nns", r) : word(w, "nn", r);
        String tail = switch (r.nextInt(3)) {
            case 0 -> "";
            case 1 -> " " + LineGrammar.adverb(r);
            default -> " " + PREPOSITIONS[r.nextInt(PREPOSITIONS.length)] + " the " + word(w, "nn", r);
        };
        return subject == null ? null : "the " + subject + " " + (plural ? verb[1] : verb[0]) + tail;
    }

    private static String synesthesia(Vocabulary w, Random r) {
        String sense = NOT_SIGHT[r.nextInt(NOT_SIGHT.length)];
        String colour = COLOURS[r.nextInt(COLOURS.length)];
        return switch (r.nextInt(3)) {
            case 0 -> "the " + sense + " " + colour + " of " + word(w, "nns", r);
            case 1 -> article(sense + " " + colour);
            default -> article(colour) + " that tastes of " + word(w, "nn", r);
        };
    }

    private static String apostrophe(Vocabulary w, Random r) {
        return switch (r.nextInt(3)) {
            case 0 -> "O " + word(w, "jj", r) + " " + word(w, "nn", r);
            case 1 -> "O " + word(w, "nn", r) + " of " + word(w, "nns", r);
            default -> "you, " + word(w, "jj", r) + " " + word(w, "nn", r);
        };
    }

    // -------------------------------------------------------------------------

    /** Nouns of an oxymoron that read as plurals: "bitter honeys" doesn't, so mass nouns stay as they are. */
    private static String plural(String noun) {
        return switch (noun) {
            case "feather", "flame", "blade", "ghost", "grave", "wall", "lock", "secret", "song", "scream", "devil" -> noun + "s";
            default -> noun;
        };
    }

    private static String word(Vocabulary w, String tag, Random r) {
        return word(w, tag, r, e -> true);
    }

    private static String word(Vocabulary w, String tag, Random r, Predicate<Entry> fits) {
        Entry e = w.draw(tag, r, fits);
        return e == null ? null : e.word();
    }

    /** "a" or "an" before a phrase, by its first letter. */
    static String article(String phrase) {
        if (phrase == null || phrase.contains("null")) return null;
        return ("aeiou".indexOf(phrase.charAt(0)) >= 0 ? "an " : "a ") + phrase;
    }
}
