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

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Random sentence structures: a small grammar that plans a line as a row
 * of slots, either words it writes itself ("the", "beneath", "is", ",") or
 * parts of speech for the word bank to fill ("adjective", "plural noun").
 *
 * <pre>
 *   statement  the [adjective] [noun] [verb] beneath the [noun]
 *   image      a [noun] of [adjective] [plural noun]
 *   command    carry the [noun] into the [noun]
 *   question   why does the [noun] [verb]?
 *   address    O [adjective] [noun], [verb] the [noun]
 * </pre>
 *
 * Every choice is weighted at random: which kind of sentence, whether a
 * noun gets an adjective or an "of" phrase, singular or plural, present or
 * past, which preposition. The grammar keeps the verb agreeing with its
 * subject ("the river burns", "the rivers burn", "I burn") and the tense
 * the same through a line.
 *
 * Tags are Penn Treebank, lowercase: nn, nns, jj, rb, vb, vbz, vbd, vbg.
 */
public final class LineGrammar {
    private LineGrammar() {}

    /** What kind of sentence. */
    public enum Mood {
        ANY, STATEMENT, IMAGE, COMMAND, QUESTION, ADDRESS,
        /** A word or two, for lines of one to three syllables: "pale stars", "kneeling". */
        SHORT
    }

    public enum Tense { PRESENT, PAST }

    /**
     * One place in a planned line: a word the grammar wrote ({@code text}),
     * or a part of speech to fill ({@code tag}). Punctuation is written text.
     */
    public record Slot(String text, String tag) {
        static Slot word(String text) { return new Slot(text, null); }
        static Slot open(String tag) { return new Slot(null, tag); }

        public boolean isOpen() { return tag != null; }

        public boolean isPunctuation() {
            return text != null && !text.isEmpty() && !Character.isLetter(text.charAt(0));
        }
    }

    // Who the subject is, for agreement.
    private enum Person { FIRST, SECOND, THIRD_SINGULAR, PLURAL }

    private static final String[] SINGULAR_DETERMINERS = {
            "the", "the", "the", "the", "the", "a", "a", "a", "every", "no", "this", "that", "my", "your", "her",
            "his", "our", "their", "each"};
    private static final String[] PLURAL_DETERMINERS = {
            "the", "the", "the", "the", "these", "those", "my", "your", "our", "their", "all the", "some", "no"};
    private static final String[] PREPOSITIONS = {
            "in", "in", "into", "beneath", "under", "over", "through", "across", "against", "toward", "beyond",
            "behind", "along", "around", "without", "inside", "below", "above", "upon", "after", "before",
            "from", "with", "by", "near", "past", "within", "on", "at"};
    private static final String[] SUBORDINATORS = {"when", "while", "until", "as", "because", "if", "though", "before"};
    private static final String[] CONJUNCTIONS = {"and", "and", "but", "yet", "so", "or"};
    private static final String[] QUESTION_WORDS = {"why", "how", "where", "when"};
    private static final String[] MODALS = {"will", "can", "must", "would", "could", "might", "should", "cannot"};
    private static final String[] SUBJECT_PRONOUNS = {"I", "you", "we", "they", "she", "he", "it"};
    private static final String[] OBJECT_PRONOUNS = {"me", "you", "us", "them", "her", "him", "it"};
    // Adverbs that read well anywhere, beside the bank's -ly words.
    private static final String[] ADVERBS = {
            "still", "again", "always", "never", "slowly", "softly", "alone", "away", "forever", "once", "together",
            "almost", "already", "only", "tonight", "here"};

    /** Plans a line of a kind and tense. */
    public static List<Slot> plan(Mood mood, Tense tense, Random random) {
        Builder b = new Builder(random, tense);
        Mood kind = mood == Mood.ANY ? pickMood(random) : mood;
        switch (kind) {
            case IMAGE -> b.image();
            case COMMAND -> b.command();
            case QUESTION -> b.question();
            case ADDRESS -> b.address();
            case SHORT -> b.shortLine();
            default -> b.statement();
        }
        return b.slots;
    }

    private static Mood pickMood(Random random) {
        int roll = random.nextInt(100);
        if (roll < 55) return Mood.STATEMENT;
        if (roll < 75) return Mood.IMAGE;
        if (roll < 85) return Mood.COMMAND;
        if (roll < 95) return Mood.QUESTION;
        return Mood.ADDRESS;
    }

    /** An adverb the grammar can write, for slots that need one. */
    public static String adverb(Random random) {
        return pick(ADVERBS, random);
    }

    private static String pick(String[] options, Random random) {
        return options[random.nextInt(options.length)];
    }

    private static final class Builder {
        final Random random;
        final Tense tense;
        final List<Slot> slots = new ArrayList<>();

        Builder(Random random, Tense tense) {
            this.random = random;
            this.tense = tense;
        }

        boolean chance(int percent) {
            return random.nextInt(100) < percent;
        }

        void word(String text) {
            for (String part : text.split(" ")) slots.add(Slot.word(part));
        }

        void open(String tag) {
            slots.add(Slot.open(tag));
        }

        // ---- Sentences ------------------------------------------------------

        void statement() {
            int roll = random.nextInt(100);
            if (roll < 30) { Person p = subject(); predicate(p); }
            else if (roll < 48) { Person p = subject(); predicate(p); prepositional(); }
            else if (roll < 56) { prepositional(); word(","); Person p = subject(); predicate(p); }
            else if (roll < 61) { adverb(); word(","); Person p = subject(); predicate(p); }
            else if (roll < 70) { Person p = subject(); copula(p); open("jj"); if (chance(40)) prepositional(); }
            else if (roll < 79) { Person p = subject(); copula(p); objectPhrase(false); }
            else if (roll < 85) { word(pick(CONJUNCTIONS, random)); Person p = subject(); predicate(p); }
            else if (roll < 91) { Person p = subject(); predicate(p); word("and"); verbPhrase(p); }
            else if (roll < 95) { word("there"); copula(chance(50) ? Person.THIRD_SINGULAR : Person.PLURAL, true); prepositional(); }
            else { word(pick(SUBORDINATORS, random)); Person p = subject(); predicate(p); }
        }

        void image() {
            int roll = random.nextInt(100);
            if (roll < 30) { objectPhrase(false); prepositional(); }
            else if (roll < 50) { word(chance(60) ? "the" : "a"); maybeAdjective(50); open("nn"); word("of"); if (chance(40)) word("the"); maybeAdjective(40); open(chance(50) ? "nns" : "nn"); }
            else if (roll < 65) { maybeAdjective(70); open("nns"); open("vbg"); if (chance(50)) prepositional(); }
            else if (roll < 78) { open("nns"); word("and"); open("nns"); if (chance(40)) prepositional(); }
            else if (roll < 90) { open("vbg"); prepositional(); }
            else { open("jj"); word("as"); word(chance(50) ? "a" : "the"); open("nn"); }
        }

        void command() {
            int roll = random.nextInt(100);
            if (roll < 35) { open("vb"); objectPhrase(true); }
            else if (roll < 60) { open("vb"); objectPhrase(true); prepositional(); }
            else if (roll < 72) { open("vb"); prepositional(); }
            else if (roll < 86) { word("let"); objectPhrase(true); open("vb"); if (chance(40)) prepositional(); }
            else { word("do not"); open("vb"); objectPhrase(true); }
        }

        void question() {
            int roll = random.nextInt(100);
            if (roll < 45) {
                word(pick(QUESTION_WORDS, random));
                Person p = subjectPeek();
                word(doForm(p));
                subjectFor(p);
                open("vb");
                if (chance(40)) prepositional();
            } else if (roll < 65) {
                word("who"); open(tense == Tense.PAST ? "vbd" : "vbz"); objectPhrase(true);
            } else if (roll < 80) {
                word("what"); open(tense == Tense.PAST ? "vbd" : "vbz"); prepositional();
            } else {
                Person p = subjectPeek();
                word(beForm(p));
                subjectFor(p);
                open("jj");
            }
            word("?");
        }

        void shortLine() {
            switch (random.nextInt(7)) {
                case 0 -> open("nn");
                case 1 -> open("nns");
                case 2 -> { open("jj"); open("nns"); }
                case 3 -> { word("the"); open("nn"); }
                case 4 -> open("vbg");
                case 5 -> open("jj");
                default -> { open("jj"); open("nn"); }
            }
        }

        void address() {
            word("O");
            int roll = random.nextInt(100);
            if (roll < 50) {
                maybeAdjective(80); open("nn"); word(","); open("vb"); objectPhrase(true);
            } else if (roll < 75) {
                open("nn"); word("of"); maybeAdjective(40); open("nns"); word("!");
            } else {
                maybeAdjective(60); open("nns"); word(","); open("vb"); prepositional();
            }
        }

        // ---- Phrases --------------------------------------------------------

        Person pending;

        /** Chooses a subject's person without writing it yet: questions put the verb first. */
        Person subjectPeek() {
            int roll = random.nextInt(100);
            pending = roll < 12 ? Person.FIRST : roll < 20 ? Person.SECOND : roll < 65 ? Person.THIRD_SINGULAR : Person.PLURAL;
            return pending;
        }

        void subjectFor(Person p) {
            switch (p) {
                case FIRST -> word("I");
                case SECOND -> word("you");
                case THIRD_SINGULAR -> singularPhrase();
                case PLURAL -> pluralPhrase();
            }
        }

        Person subject() {
            int roll = random.nextInt(100);
            if (roll < 14) {
                String pronoun = pick(SUBJECT_PRONOUNS, random);
                word(pronoun);
                return switch (pronoun) {
                    case "I" -> Person.FIRST;
                    case "you" -> Person.SECOND;
                    case "we", "they" -> Person.PLURAL;
                    default -> Person.THIRD_SINGULAR;
                };
            }
            if (roll < 60) { singularPhrase(); return Person.THIRD_SINGULAR; }
            pluralPhrase();
            return Person.PLURAL;
        }

        void singularPhrase() {
            word(pick(SINGULAR_DETERMINERS, random));
            maybeAdjective(45);
            open("nn");
            if (chance(15)) { word("of"); open(chance(50) ? "nn" : "nns"); }
        }

        void pluralPhrase() {
            if (chance(70)) word(pick(PLURAL_DETERMINERS, random));
            maybeAdjective(50);
            open("nns");
            if (chance(12)) { word("of"); open("nn"); }
        }

        void objectPhrase(boolean allowPronoun) {
            if (allowPronoun && chance(12)) { word(pick(OBJECT_PRONOUNS, random)); return; }
            if (chance(60)) singularPhrase();
            else pluralPhrase();
        }

        void maybeAdjective(int percent) {
            if (chance(percent)) open("jj");
        }

        void prepositional() {
            word(pick(PREPOSITIONS, random));
            objectPhrase(false);
        }

        void adverb() {
            if (chance(50)) open("rb");
            else word(pick(ADVERBS, random));
        }

        void predicate(Person p) {
            verbPhrase(p);
        }

        void verbPhrase(Person p) {
            int roll = random.nextInt(100);
            if (roll < 12) { word(pick(MODALS, random)); open("vb"); if (chance(50)) objectPhrase(true); return; }
            if (roll < 20) { word(beForm(p)); open("vbg"); if (chance(40)) prepositional(); return; }
            open(verbTag(p));
            int after = random.nextInt(100);
            if (after < 35) objectPhrase(true);
            else if (after < 50) adverb();
            else if (after < 58) { word("like"); objectPhrase(false); }
        }

        void copula(Person p) {
            copula(p, false);
        }

        void copula(Person p, boolean thereIs) {
            word(beForm(p));
            if (thereIs) {
                if (p == Person.PLURAL) pluralPhrase();
                else { word("a"); maybeAdjective(50); open("nn"); }
            }
        }

        String verbTag(Person p) {
            if (tense == Tense.PAST) return "vbd";
            return p == Person.THIRD_SINGULAR ? "vbz" : "vb";
        }

        String beForm(Person p) {
            boolean past = tense == Tense.PAST;
            return switch (p) {
                case FIRST -> past ? "was" : "am";
                case THIRD_SINGULAR -> past ? "was" : "is";
                default -> past ? "were" : "are";
            };
        }

        String doForm(Person p) {
            if (tense == Tense.PAST) return "did";
            return p == Person.THIRD_SINGULAR ? "does" : "do";
        }
    }
}
