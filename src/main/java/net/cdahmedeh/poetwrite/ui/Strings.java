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

package net.cdahmedeh.poetwrite.ui;

/**
 * All text the user reads: menu labels, dialog titles and prompts.
 */
public final class Strings {
    private Strings() {}

    public static final String APP_NAME = "PoetWrite";

    // Title bar. "PoetWrite - name" and "PoetWrite - name (unsaved changes)".
    public static final String TITLE_WITH_FILE = APP_NAME + " - %s";
    public static final String TITLE_UNSAVED_SUFFIX = " (unsaved changes)";

    // Menu
    public static final String MENU_POEM = "Poem";
    public static final String MENU_NEW = "New";
    public static final String MENU_OPEN = "Open";
    public static final String MENU_SAVE = "Save";
    public static final String MENU_SAVE_AS = "Save As";
    public static final String MENU_EXIT = "Exit";

    // File chooser
    public static final String CHOOSER_OPEN_TITLE = "Open Poem";
    public static final String CHOOSER_SAVE_TITLE = "Save Poem As";
    public static final String FILTER_POEM = "Poem Files (*.poem)";
    public static final String FILTER_TEXT = "Text Files (*.txt)";

    // Unsaved changes
    public static final String UNSAVED_TITLE = "Unsaved Changes";
    public static final String UNSAVED_PROMPT = "Do you want to save the changes to \"%s\"?";
    public static final String UNSAVED_SAVE = "Save";
    public static final String UNSAVED_DONT_SAVE = "Don't Save";
    public static final String UNSAVED_CANCEL = "Cancel";

    // Overwrite
    public static final String OVERWRITE_TITLE = "Overwrite Confirmation";
    public static final String OVERWRITE_PROMPT = "The poem \"%s\" already exists. Do you want to replace it?";

    // Gutter hover popup. Each label sits above its value.
    public static final String HOVER_SIMILAR = "Similar";
    public static final String HOVER_OPPOSITE = "Opposite";
    public static final String HOVER_KIND_OF = "A Kind Of";
    public static final String HOVER_KINDS = "Kinds";
    public static final String HOVER_PARTS = "Parts";
    public static final String HOVER_PART_OF = "Part Of";
    public static final String HOVER_ASSOCIATED = "Associated";
    public static final String HOVER_HOMOPHONES = "Homophones";
    public static final String HOVER_IN_THIS_POEM = "In This Poem";
    public static final String HOVER_REPEATS = "%d times, %s %s";
    public static final String HOVER_LINE = "line";
    public static final String HOVER_LINES = "lines";
    // Shown in the empty editor until the first keystroke. The parts between
    // asterisks are in italics and a pastel accent.
    public static final String EDITOR_PROMPT =
            "Start *typing* to speak your soul out, or press *Ctrl+Space* for a bit of inspiration...";

    public static final String HOVER_METER = "Meter";
    public static final String HOVER_STRESS = "Stress";
    public static final String HOVER_LINE_HEADING = "Line %d";
    public static final String HOVER_STANZA = "Stanza";
    public static final String HOVER_STANZA_VALUE = "%d, line %d of %d";
    public static final String HOVER_NO_METER = "No regular meter";
    public static final String HOVER_ALLITERATION = "Alliteration";
    public static final String HOVER_ASSONANCE = "Assonance";
    public static final String HOVER_INTERNAL_RHYME = "Internal Rhyme";
    public static final String HOVER_RHYMING_PATTERN = "Rhyming Pattern";
    public static final String HOVER_ENDS_IN = "Ends In";
    public static final String HOVER_RHYME = "Rhyme";
    public static final String HOVER_RHYMES_WITH = "Rhymes With";
    public static final String HOVER_NO_RHYME = "none";
    public static final String HOVER_PARTNER = "%s (line %d)";
    public static final String HOVER_MORE_PARTNERS = "and %d more";

    // Word hover popup.
    public static final String HOVER_DICTIONARY_FORM = "Dictionary Form";
    public static final String HOVER_MEANING = "Meaning";
    public static final String HOVER_PRONUNCIATION = "Pronunciation";
    public static final String HOVER_SYLLABLES = "Syllables";
    public static final String HOVER_NOTE = "Note";
    public static final String SOURCE_PREDICTED = "Not in the dictionary; this pronunciation is an estimate.";

    // How a line rhymes with its closest match.
    public static final String RHYME_FULL = "Exact rhyme";
    public static final String RHYME_VOWEL = "Slant rhyme: same vowel sound";
    public static final String RHYME_CONSONANTS = "Slant rhyme: same consonant sounds";
    public static final String RHYME_ENDING = "Slant rhyme: same unstressed ending";

    // Autocomplete wizard. Rows are lowercase, like the first version's.
    public static final String WIZARD_PLACEHOLDER = "word...";
    public static final String WIZARD_SEARCHING = "Searching";
    public static final String WIZARD_RHYME_WITH = "rhyme with";
    public static final String WIZARD_PREVIOUS_LINE = "previous line";
    public static final String WIZARD_NEXT_LINE = "next line";
    public static final String WIZARD_MATCHING_PATTERN = "matching pattern";
    public static final String WIZARD_MEANS = "means";
    public static final String WIZARD_SPECIFIC_LINE = "a specific line";
    public static final String WIZARD_NO_LINES = "no lines found";
    public static final String WIZARD_OPPOSITE_OF = "opposite of";
    public static final String WIZARD_A_KIND_OF = "a kind of";
    public static final String WIZARD_BROADER_THAN = "broader than";
    public static final String WIZARD_A_PART_OF = "a part of";
    public static final String WIZARD_CONTAINS = "contains";
    public static final String WIZARD_ASSOCIATED_WITH = "associated with";
    public static final String WIZARD_ANY_WORD = "any word";
    public static final String ABOUT_SPECIFIC_LINE = "Choose any line of the poem. Type a line number, or words from the line, to narrow the list.";
    public static final String ABOUT_MEANS = "Words that mean something like the word you choose: sad \u2192 sorrowful, blue.";
    public static final String ABOUT_OPPOSITE_OF = "The opposite of the word you choose: dark \u2192 light; love \u2192 hate.";
    public static final String ABOUT_A_KIND_OF = "Kinds of the word you choose: tree \u2192 oak, pine; fire \u2192 blaze.";
    public static final String ABOUT_BROADER_THAN = "Broader words: oak \u2192 tree; rose \u2192 flower.";
    public static final String ABOUT_A_PART_OF = "Parts of the word you choose: tree \u2192 trunk, crown; day \u2192 noon.";
    public static final String ABOUT_CONTAINS = "What the word you choose is a part of: petal \u2192 flower; night \u2192 day.";
    public static final String ABOUT_ASSOCIATED_WITH = "Related forms and associations: sleep \u2192 sleepy; fire \u2192 burn.";
    public static final String ABOUT_ANY_WORD = "Every word that rhymes, whatever it means: full rhymes first, most common first.";
    public static final String WIZARD_FIND = "find words for";
    public static final String WIZARD_START_LIKE = "start like";
    public static final String ABOUT_RHYME = "Words that rhyme with a line and mean something like a word you choose.";
    public static final String ABOUT_FIND = "Words linked to a word in meaning or sound: the same meaning, opposites, broader words, kinds, parts, wholes, sound-alikes.";
    public static final String ABOUT_START = "Alliteration: words that mean something like one word and start with another word's sound.";

    // Ways of finding words, as the wizard lists them.
    public static final String KIND_SAME_MEANING = "same meaning";
    public static final String KIND_OPPOSITE = "opposite";
    public static final String KIND_BROADER = "broader";
    public static final String KIND_NARROWER = "kinds of";
    public static final String KIND_PARTS = "parts";
    public static final String KIND_WHOLES = "part of";
    public static final String KIND_ASSOCIATED = "associated";
    public static final String KIND_SOUNDS_THE_SAME = "sounds the same";
    public static final String KIND_SOUNDS_LIKE = "sounds like";
    public static final String WIZARD_NO_RHYMES = "no rhymes found";
    public static final String WIZARD_NO_WORDS = "no words found";
    public static final String WIZARD_NO_DICTIONARY = "dictionary unavailable";
    public static final String WIZARD_PATTERN_ROW = "%s  %s";

    // Wizard previews.
    public static final String PREVIEW_LINE = "Line %d";
    public static final String PREVIEW_LAST_WORD = "Last Word";
    public static final String PREVIEW_TEXT = "Text";
    public static final String PREVIEW_NO_LINE_ABOVE = "No line with words above this one.";
    public static final String PREVIEW_NO_LINE_BELOW = "No line with words below this one.";
    public static final String PREVIEW_NO_PATTERNS = "No lines rhyme yet.";
    public static final String PREVIEW_PATTERNS = "Patterns";
    public static final String PREVIEW_LINES = "Lines";
    public static final String PREVIEW_MEANING = "Meaning";
    public static final String PREVIEW_RHYME = "Rhyme";
    public static final String PREVIEW_LINK = "Link";
    public static final String PREVIEW_RHYMES_ON = "Rhymes On";
    public static final String PREVIEW_ONE_SYLLABLE = "1 syllable";
    public static final String PREVIEW_SYLLABLES = "%d syllables";
    public static final String PREVIEW_KIND = "%s: \u201C%s\u201D";
    public static final String PREVIEW_ALLITERATION = "Alliteration";
    public static final String PREVIEW_STARTS_LIKE = "Starts with the same sound as \u201C%s\u201D";

    // How a suggestion relates in meaning to the searched word.
    public static final String LINK_SYNONYM = "Shares a meaning with \u201C%s\u201D";
    public static final String LINK_SIMILAR = "Similar to \u201C%s\u201D";
    public static final String LINK_BROADER = "A broader term for \u201C%s\u201D";
    public static final String LINK_NARROWER = "A kind of \u201C%s\u201D";
    public static final String LINK_FORM = "A related form of \u201C%s\u201D";
    public static final String LINK_NEIGHBOUR = "Related to \u201C%s\u201D";
    public static final String LINK_DEFINITION = "Appears in a definition of \u201C%s\u201D";
    public static final String LINK_THROUGH = "%s, which relates to \u201C%s\u201D";
    public static final String LINK_OPPOSITE = "The opposite of \u201C%s\u201D";
    public static final String LINK_PART = "A part of \u201C%s\u201D";
    public static final String LINK_WHOLE = "\u201C%s\u201D is a part of it";
    public static final String LINK_SOUNDS_THE_SAME = "Sounds the same as \u201C%s\u201D";
    public static final String LINK_SOUNDS_LIKE = "Sounds like \u201C%s\u201D, one sound apart";

    // Errors
    public static final String ERROR_OPEN_TITLE = "Couldn't Open Poem";
    public static final String ERROR_SAVE_TITLE = "Couldn't Save Poem";
    public static final String ERROR_NOT_UTF8 = "\"%s\" isn't UTF-8 text, so PoetWrite can't open it safely.";
    public static final String ERROR_IO = "Something went wrong with \"%s\":\n%s";
}
