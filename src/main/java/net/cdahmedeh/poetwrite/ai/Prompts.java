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


package net.cdahmedeh.poetwrite.ai;

import java.util.List;

/**
 * The words PoetWrite says to the model. Written for a small model: short,
 * concrete, the poem first and the instruction last, its shape spelled out
 * ("line 1 rhymes with line 3"), and exactly what the reply should be.
 */
public final class Prompts {
    private Prompts() {}

    /** Who it's being, and how to write. */
    static final String VOICE = """
            You are a skilled poet helping someone write in PoetWrite, a poetry editor.
            Write like a real contemporary poet: concrete, surprising images; plain, exact words; natural rhythm.
            Avoid clichés (no "tapestry", "symphony", "whispers of", "dance of", "embrace", "heart's desire", "soul") \
            and don't explain feelings, show them.""";

    static String poem(String text) {
        return "Here is the poem so far:\n\n<poem>\n" + text.strip() + "\n</poem>\n";
    }

    static String direction(String direction) {
        return direction == null || direction.isBlank() ? "" : "Direction from the poet: " + direction.strip() + "\n";
    }

    static String rhymeHint(String word, List<String> hints) {
        if (word == null) return "";
        String s = "It must end with a word that rhymes with \"" + word + "\"";
        if (!hints.isEmpty()) s += ", for example: " + String.join(", ", hints);
        return s + ".\n";
    }

    static String nextLine(PoemShape shape, PoemShape.Expect expect, List<String> hints, String direction) {
        StringBuilder p = new StringBuilder(VOICE).append("\n\n").append(poem(shape.text()));
        p.append(shape.describe()).append("\n\n");
        p.append("Write the next line of the poem, continuing from the last line.\n");
        if (expect.syllables() > 0) p.append("It should have about ").append(expect.syllables()).append(" syllables");
        if (expect.meter() != null) p.append(", in ").append(expect.meter());
        if (expect.syllables() > 0) p.append(".\n");
        p.append(rhymeHint(expect.rhymesWith(), hints));
        p.append(direction(direction));
        p.append("Reply with the one new line only: no title, no quotes, no explanation.");
        return p.toString();
    }

    static String nextStanza(PoemShape shape, List<Form.Line> form, String label, String what, String direction) {
        StringBuilder p = new StringBuilder(VOICE).append("\n\n").append(poem(shape.text()));
        p.append(shape.describe()).append("\n\n");
        p.append("Write ").append(what).append(".\n");
        p.append("Its shape: ").append(Form.describeLines(form)).append('\n');
        if (form.stream().anyMatch(l -> l.rhyme() != ' ')) {
            p.append("Use new rhyme sounds, and make the rhymes exact.\n");
        }
        if (label != null) p.append("Start it with the label ").append(label).append(" on its own line, like the poem's other sections.\n");
        p.append(direction(direction));
        p.append("Reply with the stanza only: no title, no quotes, no explanation.");
        return p.toString();
    }

    static String newPoem(String topic, Form form, String mood) {
        StringBuilder p = new StringBuilder(VOICE).append("\n\n");
        p.append("Write a new poem.\n");
        p.append("Topic: ").append(topic == null || topic.isBlank() ? "your choice: something small and specific" : topic.strip()).append('\n');
        if (mood != null && !mood.isBlank()) p.append("Mood: ").append(mood.strip()).append('\n');
        p.append("Form: ").append(form.name()).append(".\n").append(form.describe()).append('\n');
        if (form.sections().stream().anyMatch(s -> s.title() != null)) {
            p.append("Put each section's label on its own line in square brackets, like [Verse 1] and [Chorus].\n");
        }
        p.append("\nOn the first line write the title as \"Title: ...\", then a blank line, then the poem, "
                + "with a blank line between stanzas. Nothing else: no notes, no explanation.");
        return p.toString();
    }

    static String rewriteLine(PoemShape shape, PoemShape.Line line, PoemShape.Expect keep, List<String> hints, String how) {
        StringBuilder p = new StringBuilder(VOICE).append("\n\n").append(poem(shape.text()));
        p.append("\nRewrite line ").append(line.number()).append(": \"").append(line.text().strip()).append("\"\n");
        p.append("How: ").append(how == null || how.isBlank() ? "make it stronger and fresher" : how.strip()).append('\n');
        p.append("Keep its place in the poem: it should still follow the line before it and lead into the next.\n");
        if (keep.syllables() > 0) p.append("Keep it about ").append(keep.syllables()).append(" syllables long.\n");
        if (keep.rhymesWith() != null) {
            p.append("It must still rhyme with line ").append(keep.partner().number()).append(" (\"")
                    .append(keep.rhymesWith()).append("\")");
            if (!hints.isEmpty()) p.append(", ending with a word like ").append(String.join(", ", hints));
            p.append(".\n");
        }
        p.append("Reply with the rewritten line only: no quotes, no explanation.");
        return p.toString();
    }

    static String rewriteStanza(PoemShape shape, PoemShape.Stanza stanza, int number, String how) {
        StringBuilder p = new StringBuilder(VOICE).append("\n\n").append(poem(shape.text()));
        p.append("\nRewrite stanza ").append(number).append(":\n").append(stanza.text()).append("\n\n");
        p.append("How: ").append(how == null || how.isBlank() ? "make it stronger and fresher" : how.strip()).append('\n');
        p.append("Keep its shape: ").append(Form.describeLines(stanza.form())).append('\n');
        if (stanza.title() != null) p.append("Keep its label [").append(stanza.title()).append("] on the first line.\n");
        p.append("Reply with the rewritten stanza only: no quotes, no explanation.");
        return p.toString();
    }

    static String repairLine(List<String> stanza, int index, String rhymeWith, List<String> hints, int syllables) {
        StringBuilder p = new StringBuilder(VOICE).append("\n\nHere is a stanza:\n\n");
        for (String line : stanza) p.append(line).append('\n');
        p.append("\nRewrite line ").append(index + 1).append(" (\"").append(stanza.get(index)).append("\") so that it ends with a word that rhymes with \"")
                .append(rhymeWith).append("\"");
        if (!hints.isEmpty()) p.append(", such as ").append(String.join(", ", hints));
        p.append(". Keep its meaning");
        if (syllables > 0) p.append(" and about ").append(syllables).append(" syllables");
        p.append(".\nReply with the rewritten line only.");
        return p.toString();
    }

    static String words(String poemText, String line, String word, int syllables, String how) {
        StringBuilder p = new StringBuilder(VOICE).append("\n\n").append(poem(poemText));
        p.append("\nIn the line \"").append(line.strip()).append("\", suggest 10 words to use instead of \"").append(word).append("\".\n");
        p.append("What the poet wants: ").append(how == null || how.isBlank() ? "a better word" : how.strip()).append('\n');
        p.append("Each must fit the line's grammar as it stands");
        if (syllables > 0) p.append(", ideally with ").append(syllables).append(syllables == 1 ? " syllable" : " syllables").append(" like \"").append(word).append("\"");
        p.append(".\nReply with one word (or a short phrase) per line, nothing else.");
        return p.toString();
    }

    static String ideas(String topic, String kind, String poemText) {
        StringBuilder p = new StringBuilder(VOICE).append("\n\n");
        if (poemText != null && !poemText.isBlank()) p.append(poem(poemText)).append('\n');
        p.append("Give 8 ").append(kind).append(" about: ").append(topic.strip()).append('\n');
        p.append("Make each one different and specific. One per line, each under 14 words. No numbering, no explanations.");
        return p.toString();
    }

    static String titles(String poemText) {
        return VOICE + "\n\n" + poem(poemText)
                + "\nSuggest 8 titles for this poem: some plain, some surprising, none that just name the topic. "
                + "One per line, no quotes, no numbering.";
    }

    static String answer(String poemText, String question) {
        return """
                You are a thoughtful, honest reader of poetry, like a good workshop teacher. Be specific: quote the \
                lines you mean. Be kind but don't flatter.

                """ + poem(poemText) + "\nThe poet asks: " + question.strip()
                + "\n\nAnswer in at most 150 words. Use short paragraphs or a few bullet points.";
    }

    // -------------------------------------------------------------------------
    // More than one line, more than one stanza

    static String nextLines(PoemShape shape, PoemShape.Continuation next, java.util.Map<Integer, List<String>> hints, String direction) {
        StringBuilder p = new StringBuilder(VOICE).append("\n\n").append(poem(shape.text()));
        p.append(shape.describe()).append("\n\n");
        p.append("Write the next ").append(next.lines().size())
                .append(" lines of the poem, going on from the last line, in the same stanza.\n");
        p.append("Their shape: ").append(Form.describeLines(next.lines())).append('\n');
        for (var e : next.rhymesWith().entrySet()) {
            p.append("Line ").append(e.getKey() + 1).append(" of them must rhyme with \"").append(e.getValue().endWord()).append('"');
            List<String> h = hints.getOrDefault(e.getKey(), List.of());
            if (!h.isEmpty()) p.append(", for example: ").append(String.join(", ", h));
            p.append(".\n");
        }
        p.append(direction(direction));
        p.append("Reply with the new lines only, one per line: no title, no quotes, no explanation.");
        return p.toString();
    }

    static String nextStanzas(PoemShape shape, List<Form.Line> form, int count, String what, String direction) {
        StringBuilder p = new StringBuilder(VOICE).append("\n\n").append(poem(shape.text()));
        p.append(shape.describe()).append("\n\n");
        p.append("Write ").append(what).append(": ").append(count).append(" stanzas.\n");
        p.append("Each stanza's shape: ").append(Form.describeLines(form)).append('\n');
        if (form.stream().anyMatch(l -> l.rhyme() != ' ')) p.append("Use new rhyme sounds, and make the rhymes exact.\n");
        p.append(direction(direction));
        p.append("Put a blank line between stanzas. Reply with the stanzas only: no title, no quotes, no explanation.");
        return p.toString();
    }

    // -------------------------------------------------------------------------
    // Suggestions to choose from

    /**
     * A short list for the poet to pick from: topics, moods, directions...
     *
     * @param ask      what to suggest, with how many
     * @param poemText the poem, if the suggestions are about it, or null
     */
    static String options(String ask, String poemText) {
        StringBuilder p = new StringBuilder("You help a poet who is writing in PoetWrite, a poetry editor.\n\n");
        if (poemText != null && !poemText.isBlank()) p.append(poem(poemText)).append('\n');
        p.append(ask.strip()).append('\n');
        p.append("One per line, each under 9 words. Plain words, specific and fresh. No numbering, no quotes, no explanations.");
        return p.toString();
    }

    // -------------------------------------------------------------------------
    // Reading the poem

    /** The devices to look for, as the model is asked about them. */
    static final String DEVICES = "metaphor, simile, personification, imagery (say which sense: sight, sound, touch, smell, "
            + "taste, motion), symbol, motif, hyperbole, understatement, irony, paradox, oxymoron, contrast, apostrophe "
            + "(speaking to someone or something absent), allusion, metonymy, synecdoche, repetition, alliteration, "
            + "onomatopoeia, and a turn (where the poem shifts)";

    static String analyse(String poemText) {
        return "You are a careful, honest reader of poetry.\n\n" + poem(poemText) + "\n"
                + "Find the poetic devices in this poem: " + DEVICES + ".\n"
                + """
                List each on its own line, in exactly this form:
                device | the exact words from the poem | what it does, in under 15 words
                For example:
                metaphor | the city is a hive | compares the busy city to a hive of bees
                imagery (sound) | the kettle's thin whistle | a small sound that makes the kitchen feel empty
                Copy the poem's words exactly, a few words only, from one line. Only devices that are really there. \
                At most 14 lines, and nothing else.""";
    }

    static String explain(String poemText) {
        return "You are a careful, honest reader of poetry. Describe this poem for the person who wrote it, "
                + "in plain words, without flattery.\n\n" + poem(poemText) + "\n"
                + """
                Reply with exactly these six lines and nothing else, each under 20 words:
                Subject: what the poem presents
                Themes: the ideas it explores
                Tone: the speaker's attitude
                Mood: the feeling it leaves with a reader
                Sentiment: positive, negative, mixed or neutral, and why
                Movement: how it develops, and where it turns""";
    }
}
