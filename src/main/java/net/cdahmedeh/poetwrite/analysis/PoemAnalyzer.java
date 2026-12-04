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

import net.cdahmedeh.poetwrite.analysis.Meter.Scansion;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.LineAnalysis;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.Stanza;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.LineRhyme;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.Partner;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.WordAnalysis;
import net.cdahmedeh.poetwrite.analysis.RhymeScheme.Ending;
import net.cdahmedeh.poetwrite.analysis.RhymeScheme.Placement;
import net.cdahmedeh.poetwrite.grammar.PartOfSpeechTagger;
import net.cdahmedeh.poetwrite.grammar.Tag;
import net.cdahmedeh.poetwrite.lexicon.Lexicon;
import net.cdahmedeh.poetwrite.lexicon.Lexicon.Link;
import net.cdahmedeh.poetwrite.lexicon.Lexicon.PartOfSpeech;
import net.cdahmedeh.poetwrite.lexicon.Lexicon.Sense;
import net.cdahmedeh.poetwrite.poem.PoemLexer;
import net.cdahmedeh.poetwrite.poem.Poem;
import net.cdahmedeh.poetwrite.poem.Poem.Line;
import net.cdahmedeh.poetwrite.poem.Poem.Word;
import net.cdahmedeh.poetwrite.pronunciation.Pronouncer;
import net.cdahmedeh.poetwrite.spelling.SpellChecker;
import net.cdahmedeh.poetwrite.pronunciation.Pronunciation;
import net.cdahmedeh.poetwrite.pronunciation.SpellingAligner;
import net.cdahmedeh.poetwrite.pronunciation.Syllables;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Produces a {@link PoemAnalysis} from a {@link Poem}: line numbers,
 * syllable counts, the rhyme scheme (including exactly which letters of
 * each line's last word rhyme), and for each word its pronunciation,
 * syllables, part of speech and meanings.
 *
 * One pass over the whole poem. Fast once the pronunciations are cached,
 * but the first look at an unknown word runs the neural model, so call
 * this off the UI thread. The exception is numbering only (no pronouncer),
 * which is cheap enough to run on every keystroke.
 */
public final class PoemAnalyzer {
    private PoemAnalyzer() {}

    /** Line numbers only. Needs no dictionary. */
    public static PoemAnalysis number(Poem poem) {
        return analyze(poem, null);
    }

    /**
     * @param pronouncer null to number lines only, for when the dictionary
     *                   hasn't loaded yet
     */
    public static PoemAnalysis analyze(Poem poem, Pronouncer pronouncer) {
        return analyze(poem, pronouncer, null, null);
    }

    // Meanings kept per word, for the hover popup.
    private static final int MAX_MEANINGS = 2;
    private static final int MAX_HOMOPHONES = 4;
    private static final int MAX_RELATED = 4;

    /**
     * @param pronouncer null to number lines only
     * @param tagger     null to leave out parts of speech
     * @param lexicon    null to leave out meanings
     */
    public static PoemAnalysis analyze(Poem poem, Pronouncer pronouncer, PartOfSpeechTagger tagger, Lexicon lexicon) {
        return analyze(poem, pronouncer, tagger, lexicon, null);
    }

    /**
     * @param pronouncer null to number lines only
     * @param tagger     null to leave out parts of speech
     * @param lexicon    null to leave out meanings
     * @param spelling   null to leave out spell checking
     */
    public static PoemAnalysis analyze(Poem poem, Pronouncer pronouncer, PartOfSpeechTagger tagger, Lexicon lexicon,
                                       SpellChecker spelling) {
        Map<String, String[]> tags = tagger == null ? Map.of() : tag(poem, tagger);
        List<Ending> endings = new ArrayList<>();
        int[] syllables = new int[poem.lines().size()];
        List<List<WordAnalysis>> words = new ArrayList<>();
        for (int i = 0; i < poem.lines().size(); i++) words.add(new ArrayList<>());

        if (pronouncer != null) {
            for (Line line : poem.lines()) {
                int count = 0;
                for (int w = 0; w < line.words().size(); w++) {
                    Word word = line.words().get(w);
                    Pronunciation p = pronouncer.pronounce(word.text());
                    if (p == null) continue;
                    count += p.syllables();
                    String[] tag = tags.get(line.index() + ":" + w);
                    boolean misspelled = spelling != null && !spelling.isCorrectInPoem(word.text(), w == 0, pronouncer, lexicon);
                    words.get(line.index()).add(describe(word, p, tag, lexicon, pronouncer, misspelled));
                }
                syllables[line.index()] = count;

                Word last = line.lastWord();
                Pronunciation ending = last == null ? null : pronouncer.pronounce(last.text());
                if (ending != null && ending.syllables() > 0) {
                    endings.add(new Ending(line.index(), line.stanza(), ending.phonemes()));
                }
            }
        }

        Map<Integer, Placement> placements = RhymeScheme.assign(endings);

        int[] numbers = new int[poem.lines().size()];
        int number = 0;
        for (Line line : poem.lines()) {
            numbers[line.index()] = line.hasText() ? ++number : 0;
        }

        Map<Integer, Scansion> meters = meters(poem, words);
        Map<Integer, Stanza> stanzas = stanzas(poem, numbers);
        List<LineAnalysis> lines = new ArrayList<>(poem.lines().size());
        for (Line line : poem.lines()) {
            Placement placement = placements.get(line.index());
            List<WordAnalysis> lineWords = words.get(line.index());
            lines.add(new LineAnalysis(
                    line.text(),
                    numbers[line.index()],
                    pronouncer == null ? -1 : syllables[line.index()],
                    placement == null ? null : describe(line, placement, poem, numbers, pronouncer),
                    lineWords,
                    meters.get(line.index()),
                    SoundDevices.find(lineWords),
                    stanzas.get(line.index())));
        }
        return new PoemAnalysis(lines);
    }

    /**
     * A word's pronunciation cut into syllables two ways, and, when tagged,
     * its part of speech, dictionary form and meanings.
     *
     * @param tag its tag and the next token's, or null
     */
    private static WordAnalysis describe(Word word, Pronunciation pronunciation, String[] tag, Lexicon lexicon,
                                         Pronouncer pronouncer, boolean misspelled) {
        List<List<String>> split = Syllables.split(pronunciation.phonemes());

        String code = tag == null ? null : tag[0];
        String label = tag == null ? null : Tag.label(tag[0], word.text(), tag[1]);
        String baseForm = null;
        List<Sense> meanings = List.of();
        Map<Link, List<String>> related = Map.of();
        PartOfSpeech partOfSpeech = partOfSpeech(Tag.category(code));
        if (lexicon != null && partOfSpeech != null) {
            String base = lexicon.baseForm(word.text(), partOfSpeech);
            // An adjective made from a verb ("petrified", "glistening") that
            // the dictionary only lists as a verb: use the verb's meanings.
            String lower = word.text().toLowerCase();
            if (base == null && partOfSpeech == PartOfSpeech.ADJECTIVE && (lower.endsWith("ed") || lower.endsWith("ing"))) {
                partOfSpeech = PartOfSpeech.VERB;
                base = lexicon.baseForm(word.text(), partOfSpeech);
            }
            if (base != null) {
                String plain = word.text().toLowerCase().replace('\u2019', '\'');
                if (!base.equals(plain) && !(base + "'s").equals(plain)) baseForm = base;
                List<Sense> all = lexicon.meanings(base, partOfSpeech);
                meanings = all.subList(0, Math.min(MAX_MEANINGS, all.size()));
                related = related(word.text(), base, meanings, lexicon);
            }
        }

        // Words that sound the same: real words only, not names or odd spellings.
        List<String> homophones = new ArrayList<>();
        if (lexicon != null) {
            for (String other : pronouncer.homophones(word.text())) {
                if (homophones.size() < MAX_HOMOPHONES && lexicon.isRealWord(other)) homophones.add(other);
            }
        }

        return new WordAnalysis(word.text(), word.start(), word.end(),
                pronunciation.phonemes(), pronunciation.source(),
                Syllables.written(word.text(), pronunciation.phonemes(), split),
                Syllables.respell(split),
                code, label, baseForm, meanings, homophones, related, misspelled);
    }

    /**
     * Up to a few words linked to the word in each way, through the meanings
     * shown for it: "dark" as an adjective is opposite "light", but not
     * "blonde", which opposes a meaning further down the list (hair colour).
     * Leaves out the word itself and hyphenated compounds.
     */
    private static Map<Link, List<String>> related(String text, String base, List<Sense> meanings, Lexicon lexicon) {
        return lexicon.linkedThrough(base, meanings, MAX_RELATED, text.toLowerCase().replace('\u2019', '\''));
    }

    private static PartOfSpeech partOfSpeech(Tag.Category category) {
        return switch (category) {
            case NOUN -> PartOfSpeech.NOUN;
            case VERB -> PartOfSpeech.VERB;
            case ADJECTIVE -> PartOfSpeech.ADJECTIVE;
            case ADVERB -> PartOfSpeech.ADVERB;
            case OTHER -> null;
        };
    }

    /**
     * Tags every word of the poem, a stanza at a time so the tagger sees
     * each word's neighbours, line breaks included. Punctuation goes in
     * too, as context; notes and asides don't.
     *
     * @return by "line:word index", the word's tag and the next token's (or null)
     */
    private static Map<String, String[]> tag(Poem poem, PartOfSpeechTagger tagger) {
        Map<String, String[]> result = new HashMap<>();
        List<String> tokens = new ArrayList<>();
        List<String> keys = new ArrayList<>();      // null for punctuation
        int stanza = -1;

        for (Line line : poem.lines()) {
            if (!line.hasText()) continue;
            if (line.stanza() != stanza) {
                tagStanza(tagger, tokens, keys, result);
                stanza = line.stanza();
            }
            int word = 0;
            for (PoemLexer.Token token : PoemLexer.lex(line.text())) {
                if (token.region() != PoemLexer.Region.TEXT) continue;
                String text = token.text(line.text());
                if (token.kind() == PoemLexer.Kind.WORD && text.chars().anyMatch(Character::isLetter)) {
                    tokens.add(text);
                    keys.add(line.index() + ":" + word++);
                } else if (token.kind() == PoemLexer.Kind.PUNCTUATION) {
                    tokens.add(text);
                    keys.add(null);
                }
            }
        }
        tagStanza(tagger, tokens, keys, result);
        return result;
    }

    private static void tagStanza(PartOfSpeechTagger tagger, List<String> tokens, List<String> keys,
                                  Map<String, String[]> result) {
        if (tokens.isEmpty()) return;
        List<String> tags = tagger.tag(tokens);
        for (int i = 0; i < tokens.size(); i++) {
            if (keys.get(i) != null) {
                result.put(keys.get(i), new String[]{tags.get(i), i + 1 < tags.size() ? tags.get(i + 1) : null});
            }
        }
        tokens.clear();
        keys.clear();
    }

    /**
     * Turns a line's place in the scheme into what the editor shows: the
     * rhyming letters' position in the line, and the other lines' numbers
     * and words.
     */
    /**
     * Where each numbered line sits among the stanzas, by line index. A
     * stanza's title is a line of just a [note] directly above its first
     * line: "[Verse 3 - Rap]".
     */
    private static Map<Integer, Stanza> stanzas(Poem poem, int[] numbers) {
        Map<Integer, List<Line>> byStanza = new LinkedHashMap<>();
        for (Line line : poem.lines()) {
            if (line.stanza() >= 0 && numbers[line.index()] > 0) {
                byStanza.computeIfAbsent(line.stanza(), k -> new ArrayList<>()).add(line);
            }
        }
        Map<Integer, Stanza> result = new HashMap<>();
        int number = 0;
        for (List<Line> lines : byStanza.values()) {
            number++;
            String title = title(poem, lines.get(0).index());
            for (int i = 0; i < lines.size(); i++) {
                result.put(lines.get(i).index(), new Stanza(number, i + 1, lines.size(), title));
            }
        }
        return result;
    }

    private static String title(Poem poem, int firstLine) {
        if (firstLine == 0) return null;
        String above = poem.lines().get(firstLine - 1).text().strip();
        if (above.length() < 3 || !above.startsWith("[") || !above.endsWith("]")) return null;
        String inside = above.substring(1, above.length() - 1).strip();
        return inside.isEmpty() || inside.contains("[") || inside.contains("]") ? null : inside;
    }

    /** Each line's meter, by line index, scanned a stanza at a time ({@link Meter#inStanza}). */
    private static Map<Integer, Scansion> meters(Poem poem, List<List<WordAnalysis>> words) {
        Map<Integer, Scansion> result = new HashMap<>();
        List<Line> stanza = new ArrayList<>();
        Runnable flush = () -> {
            List<List<WordAnalysis>> stanzaWords = new ArrayList<>();
            for (Line line : stanza) stanzaWords.add(words.get(line.index()));
            List<Scansion> scanned = Meter.inStanza(stanzaWords);
            for (int i = 0; i < stanza.size(); i++) {
                if (scanned.get(i) != null) result.put(stanza.get(i).index(), scanned.get(i));
            }
            stanza.clear();
        };
        for (Line line : poem.lines()) {
            if (!stanza.isEmpty() && stanza.get(0).stanza() != line.stanza()) flush.run();
            stanza.add(line);
        }
        flush.run();
        return result;
    }

    private static LineRhyme describe(Line line, Placement placement, Poem poem, int[] numbers, Pronouncer pronouncer) {
        Word last = line.lastWord();
        List<String> phonemes = pronouncer.pronounce(last.text()).phonemes();
        int letter = SpellingAligner.letterStart(last.text(), phonemes, placement.start());
        // Start at the second of a double consonant, "unforget-table", not "-ttable".
        String text = last.text().toLowerCase();
        if (letter > 0 && letter + 1 < text.length() && text.charAt(letter) == text.charAt(letter + 1)
                && "aeiouy".indexOf(text.charAt(letter)) < 0) {
            letter++;
        }

        List<Partner> partners = new ArrayList<>();
        for (int other : placement.partners()) {
            Line partner = poem.lines().get(other);
            partners.add(new Partner(numbers[other], partner.lastWord().text()));
        }
        return new LineRhyme(placement.letter(), placement.kind(),
                last.start() + letter, last.end(), partners);
    }
}
