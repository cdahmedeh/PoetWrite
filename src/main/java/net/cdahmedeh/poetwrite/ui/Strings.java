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
    public static final String MENU_PREFERENCES = "Preferences...";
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
    public static final String HOVER_SPELLING = "Spelling";
    public static final String HOVER_NOT_IN_DICTIONARY = "Not in the dictionary. Press Ctrl+Space for suggestions.";
    public static final String SOURCE_PREDICTED = "Not in the dictionary; this pronunciation is an estimate.";

    // How a line rhymes with its closest match.
    public static final String RHYME_FULL = "Exact rhyme";
    public static final String RHYME_VOWEL = "Slant rhyme: same vowel sound";
    public static final String RHYME_CONSONANTS = "Slant rhyme: same consonant sounds";
    public static final String RHYME_ENDING = "Slant rhyme: same unstressed ending";

    // Autocomplete wizard. Rows are lowercase, like the first version's.
    public static final String WIZARD_HINT_APPLY = "Enter to apply \u00B7 Esc to discard";
    public static final String WIZARD_HINT_KEEP = "Enter to keep \u00B7 Esc to discard";
    public static final String WIZARD_HINT_WRITING = "Writing it in\u2026 \u00B7 Esc to stop";
    public static final String WIZARD_PLACEHOLDER = "type to search...";

    // What to type in each pane's field, shown in grey while it's empty.
    public static final String HINT_MEANS = "a meaning, like sea...";
    public static final String HINT_LINKED = "a word, like light...";
    public static final String HINT_LINE = "number or words...";
    public static final String HINT_FIND = "a word...";
    public static final String HINT_START = "a word...";
    public static final String HINT_ACROSTIC = "a word to spell...";
    public static final String HINT_DIRECTION = "where to, like toward hope...";
    public static final String HINT_TOPIC = "a topic, like sad about trees...";
    public static final String HINT_FORM = "a form, like free verse, aabb...";
    public static final String HINT_MOOD = "a mood, like wistful...";
    public static final String HINT_HOW = "how, like more vivid...";
    public static final String HINT_WORD_HOW = "what kind, like stronger...";
    public static final String HINT_IDEA_TOPIC = "about what? like the moon...";
    public static final String HINT_QUESTION = "ask about your poem...";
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
    // Artificial intelligence (Ctrl+Space, below the line)
    public static final String AI = "artificial intelligence";
    public static final String AI_ABOUT = "Gemma 3, a language model running on this computer: it can continue the poem "
            + "in its own form, write a new one, rewrite lines, find words in context, and answer questions about it. "
            + "PoetWrite checks its rhymes and syllables, and sends back lines that miss.";
    public static final String AI_SET_UP = "set up Gemma 3 (4B)...";
    public static final String AI_SET_UP_ABOUT = "Downloads llama.cpp (about 50 MB) and the Gemma 3 4B model (2.5 GB) "
            + "into PoetWrite's folder, then runs them on this computer only. Opens a window that shows every step.";
    public static final String AI_SETTINGS = "AI preferences...";
    public static final String AI_SETTINGS_ABOUT = "Where the model runs, what's downloaded, whether it's running, and the log.";

    public static final String AI_CONTINUE = "continue the poem";
    public static final String AI_CONTINUE_ABOUT = "The next line, the next stanza or an ending, in the poem's own form: "
            + "its line lengths, meter and rhyme scheme, or its freedom if it's free verse.";
    public static final String AI_NEW_POEM = "write a new poem";
    public static final String AI_NEW_POEM_ABOUT = "On a topic and in a form you describe or pick: a sonnet, a song with a chorus, "
            + "free verse, \u201Cquatrains rhyming abab\u201D...";
    public static final String AI_REWRITE_LINE = "rewrite a line";
    public static final String AI_REWRITE_LINE_ABOUT = "Versions of one line, made the way you say, keeping its length and rhyme.";
    public static final String AI_REWRITE_STANZA = "rewrite a stanza";
    public static final String AI_REWRITE_STANZA_ABOUT = "Versions of one stanza, made the way you say, keeping its shape.";
    public static final String AI_FIX = "fix what's out of step";
    public static final String AI_FIX_ABOUT = "Lines that miss their stanza's rhyme, length or meter, mended.";
    public static final String AI_NOTHING_TO_FIX = "Every line keeps its pattern: nothing to fix.";
    public static final String AI_WORD = "a better word";
    public static final String AI_WORD_ABOUT = "Words for the one at the caret that fit its line: its grammar, its sense, what you're after.";
    public static final String AI_NO_WORD = "Put the caret on a word first.";
    public static final String AI_IDEAS = "ideas";
    public static final String AI_IDEAS_ABOUT = "Images, metaphors, first lines and more, about anything.";
    public static final String AI_TITLES = "titles";
    public static final String AI_TITLES_ABOUT = "Titles for this poem.";
    public static final String AI_ASK = "ask about the poem";
    public static final String AI_ASK_ABOUT = "A reader's view: what's working, what isn't, what it means. The answer can be kept as a note.";
    public static final String AI_EMPTY_POEM = "The poem has no lines yet.";

    public static final String AI_NEXT_LINE = "the next line";
    public static final String AI_NEXT_STANZA = "the next stanza";
    public static final String AI_ENDING = "an ending";
    public static final String AI_NEW_VERSE = "a new verse";
    public static final String AI_BRIDGE = "a bridge";
    public static final String AI_CHORUS_AGAIN = "the chorus again";
    public static final String AI_CHORUS_AGAIN_ABOUT = "The chorus, word for word. No AI needed.";

    public static final String AI_TYPE_DIRECTION = "type a direction, or pick one";
    public static final String AI_TYPE_TOPIC = "type a topic, or pick one";
    public static final String AI_TYPE_FORM = "type a form, or pick one";
    public static final String AI_TYPE_MOOD = "type a mood, or pick one";
    public static final String AI_TYPE_HOW = "type how, or pick one";
    public static final String AI_TYPE_QUESTION = "type a question, or pick one";
    public static final String AI_TYPED = "\u201C%s\u201D";
    public static final String AI_YOUR_WORDS = "Your words, as typed.";
    public static final String AI_UNDERSTOOD = "Understood as";

    public static final String AI_THIS_LINE = "this line";
    public static final String AI_LINE_ABOVE = "the line above";
    public static final String AI_THIS_STANZA = "this stanza";
    public static final String AI_STANZA = "stanza %d";

    public static final String AI_STARTING = "starting Gemma (loading it into memory)";
    public static final String AI_WRITING = "writing %d of %d";
    public static final String AI_THINKING = "thinking";
    public static final String AI_MORE = "write more";
    public static final String AI_MORE_ABOUT = "Ask again: it writes differently every time.";
    public static final String AI_KEEP_NOTE = "keep it as a note in the poem";
    public static final String AI_KEEP_NOTE_ABOUT = "Adds the answer at the end of the poem as [notes], which PoetWrite leaves out of syllables, rhymes and meter.";
    public static final String AI_FAILED = "couldn't: %s";
    public static final String AI_NOT_SET_UP = "Gemma isn't set up yet.";
    public static final String AI_ASKED = "Asked";
    public static final String AI_CHECKED = "Checked";
    public static final String AI_LOCAL = "Written by %s on this computer.";

    // Loading the model: when "artificial intelligence" is chosen, not before
    public static final String AI_PRESS_TO_LOAD = "Press Enter to load %s. It runs on this computer and takes a few seconds, once.";
    public static final String AI_IS_LOADED = "%s is loaded and ready.";
    public static final String AI_IS_LOADING = "%s is loading\u2026";
    public static final String AI_SET_UP_FIRST = "Not set up yet: press Enter, then \u201Cset up\u201D.";
    public static final String AI_LOADING_ROW = "loading\u2026 %d s";
    public static final String AI_READY_ROW = "model ready";
    public static final String AI_PROBLEM_ROW = "couldn't start it";
    public static final String AI_LOADING_ABOUT = "PoetWrite starts llama.cpp with the model, on this computer only (127.0.0.1). "
            + "You can choose a task meanwhile: it starts writing once the model is in memory.";
    public static final String AI_WAITING = "waiting for the model to load";

    // Suggestions the model makes for topics, moods, directions...
    public static final String AI_SURPRISE = "surprise me";
    public static final String AI_ANY_MOOD = "any mood";
    public static final String AI_KEEP_GOING = "just keep going";
    public static final String AI_MAKE_BETTER = "make it better";
    public static final String AI_THIS_POEM = "this poem";
    public static final String AI_DEFAULT_QUESTION = "What's working, and what isn't?";
    public static final String AI_SUGGESTING = "thinking of more\u2026";
    public static final String AI_SUGGEST_OTHERS = "suggest others";
    public static final String AI_SUGGEST_OTHERS_ABOUT = "Asks for a fresh list. It's different every time.";
    public static final String AI_SUGGESTED_BY = "Suggested by %s.";
    public static final String AI_LEAVE_TO_IT = "Left to the model.";

    // How long
    public static final String AI_NEXT_LINES = "the next few lines";
    public static final String AI_NEXT_LINES_ABOUT = "Several lines at once, going on in this stanza, in its pattern.";
    public static final String AI_LINES_COUNT = "%d lines";
    public static final String AI_STANZAS_COUNT = "%d stanzas";
    public static final String AI_ONE_STANZA = "one stanza";
    public static final String AI_SHORT = "short";
    public static final String AI_AS_FORM = "as the form has it";
    public static final String AI_LONG = "long";
    public static final String AI_LENGTH_DETAIL = "%d stanzas, about %d lines";
    public static final String AI_LENGTH_ABOUT = "How much to write. Type your own: \u201C6 lines\u201D, \u201C4 stanzas\u201D.";
    public static final String HINT_LENGTH = "how many? like 6 lines...";

    // Reading the poem
    public static final String AI_ANALYSE = "analyse the poem";
    public static final String AI_ANALYSE_ABOUT = "Marks in the poem the figures of speech, images, symbols, contrasts and turns "
            + "it finds. Hover over a mark to read what it saw: a reading, not a verdict.";
    public static final String AI_EXPLAIN = "explain the poem";
    public static final String AI_EXPLAIN_ABOUT = "Its subject, themes, tone, mood, sentiment and movement, written at the top "
            + "of the poem as // comments, which PoetWrite leaves out of everything else.";
    public static final String AI_CLEAR_READING = "take the marks off";
    public static final String AI_CLEAR_READING_ABOUT = "Removes the analysis marks from the poem.";
    public static final String AI_READING = "reading";
    public static final String AI_READ_NOTHING = "found nothing it could place in the poem";
    public static final String AI_EXPLAIN_HEADER = "About this poem, as %s reads it:";

    // AI
    // Preferences window
    public static final String PREFS_TITLE = "Preferences";
    public static final String PREFS_OK = "OK";
    public static final String PREFS_CANCEL = "Cancel";
    public static final String PREFS_APPLY = "Apply";
    public static final String PREFS_AI = "AI";

    // Preferences: AI
    public static final String AI_PRIVATE_NOTE = "Everything runs on this computer. Your poems aren't sent anywhere.";
    public static final String AI_WHERE = "Where the model runs";
    public static final String AI_BACKEND_LOCAL = "PoetWrite's own: llama.cpp and Gemma 3 4B, downloaded below (recommended)";
    public static final String AI_BACKEND_OLLAMA = "Ollama, already installed on this computer";
    public static final String AI_BACKEND_CUSTOM = "Another server on this computer that speaks the OpenAI chat API (LM Studio...)";
    public static final String AI_MODEL_FIELD = "Model:";
    public static final String AI_ADDRESS_FIELD = "Address:";
    public static final String AI_USE_GPU = "Use the graphics card when there is one";
    public static final String AI_USE_GPU_NOTE = "Much faster. Turn it off if replies come out garbled.";
    public static final String AI_DOWNLOADS = "Gemma on this computer";
    public static final String AI_RUNTIME_ROW = "<html><b>llama.cpp</b> server for %s (about 50 MB)<br><font color='#888888'>%s \u00B7 %s</font></html>";
    public static final String AI_MODEL_ROW = "<html><b>Gemma 3 4B</b>, instruction-tuned, Q4_K_M (%s)<br><font color='#888888'>%s \u00B7 %s</font></html>";
    public static final String AI_INSTALLED = "\u2713 installed";
    public static final String AI_INSTALLED_RELEASE = "\u2713 installed (%s)";
    public static final String AI_NOT_INSTALLED = "not downloaded";
    public static final String AI_LICENSE = "I accept the Gemma Terms of Use";
    public static final String AI_READ_LICENSE = "read them";
    public static final String AI_DOWNLOAD = "Download and set up";
    public static final String AI_DOWNLOAD_REST = "Download the rest";
    public static final String AI_CANCEL = "Cancel";
    public static final String AI_PREPARING = "Getting ready";
    public static final String AI_CANCELLED = "Stopped. What's downloaded so far is kept: downloading again carries on from there.";
    public static final String AI_READY = "Ready. Press Ctrl+Space in the poem and choose \u201Cartificial intelligence\u201D.";
    public static final String AI_DONE = AI_READY;
    public static final String AI_INSTALL_FAILED = "Couldn't finish: %s";
    public static final String AI_HOW_NOTE = "PoetWrite downloads them once, checks each against its published SHA-256, and starts "
            + "the model only when you use an AI feature. It listens on 127.0.0.1, so only this computer can reach it, "
            + "and stops when PoetWrite closes. A download carries on if you close this window.";
    public static final String AI_STATUS = "Status";
    public static final String AI_RUNNING = "Running on %s (process %d)%s";
    public static final String AI_SPEED = ", last reply at %.1f tokens a second";
    public static final String AI_STOPPED = "Not running. It starts when you use an AI feature.";
    public static final String AI_ELSEWHERE = "PoetWrite's own model isn't used: the server chosen above answers instead.";
    public static final String AI_START = "Start";
    public static final String AI_STOP = "Stop";
    public static final String AI_FOLDER = "Files";
    public static final String AI_FOLDER_SIZE = "%s (%s on disk)";
    public static final String AI_OPEN_FOLDER = "Open folder";
    public static final String AI_SHOW_LOG = "Show log";
    public static final String AI_REMOVE = "Remove AI files";
    public static final String AI_REMOVE_CONFIRM = "Delete llama.cpp and the Gemma model from this computer? You can download them again later.";
    public static final String AI_MENU_SETTINGS = "AI preferences...";

    // Generative writing (Ctrl+Space, below the line)
    public static final String GEN = "generative writing";
    public static final String GEN_ABOUT = "Lines, stanzas and figures of speech made at random from sentence "
            + "patterns and a word list, fitted to syllables, meter and rhyme. Nothing is understood or "
            + "planned: it's dice, for a spark.";
    public static final String GEN_LINE = "a line";
    public static final String GEN_LINE_ABOUT = "One new line, of any length or fitted to the line above.";
    public static final String GEN_STANZA = "a stanza";
    public static final String GEN_STANZA_ABOUT = "A few lines in a form: rhymed quatrains, a ballad, a limerick, haiku...";
    public static final String GEN_FIGURE = "a figure of speech";
    public static final String GEN_FIGURE_ABOUT = "A short phrase to build a line around: an image, a simile, a kenning...";
    public static final String GEN_TITLE = "a title";
    public static final String GEN_TITLE_ABOUT = "Titles for the poem, mostly from its own words.";
    public static final String GEN_ACROSTIC = "an acrostic";
    public static final String GEN_ACROSTIC_ABOUT = "Lines whose first letters spell a word you type.";
    public static final String GEN_REMIX = "change a line";
    public static final String GEN_REMIX_ABOUT = "Swap some words of a line for others of the same kind: "
            + "nouns, verbs, every word, or keeping its rhythm and rhyme.";
    public static final String GEN_FROM_POEM = "from this poem";
    public static final String GEN_FROM_POEM_ABOUT = "New lines made only of the poem's own words: "
            + "a Markov chain, a cut-up, an erasure.";

    public static final String GEN_ANY_LINE = "any line";
    public static final String GEN_ANY_LINE_ABOUT = "A line of any kind, 4 to 12 syllables.";
    public static final String GEN_LIKE_ABOVE = "like the line above";
    public static final String GEN_LIKE_ABOVE_ABOUT = "As many syllables as the line above, and its meter if it has one.";
    public static final String GEN_RHYMING = "rhyming with it";
    public static final String GEN_RHYMING_ABOUT = "Ending on an exact rhyme for the line above.";
    public static final String GEN_LIKE_RHYMING = "like it and rhyming";
    public static final String GEN_LIKE_RHYMING_ABOUT = "The line above's length and meter, and a rhyme for its last word.";
    public static final String GEN_ALLITERATING = "alliterating";
    public static final String GEN_ALLITERATING_ABOUT = "Every chosen word starts with the same sound.";
    public static final String GEN_QUESTION = "a question";
    public static final String GEN_QUESTION_ABOUT = "Why does the river burn?";
    public static final String GEN_COMMAND = "a command";
    public static final String GEN_COMMAND_ABOUT = "Carry the salt into the morning.";
    public static final String GEN_IMAGE = "an image";
    public static final String GEN_IMAGE_ABOUT = "A fragment, no verb needed: a lantern in the rain.";
    public static final String GEN_ADDRESS = "speaking to something";
    public static final String GEN_ADDRESS_ABOUT = "O patient river, carry me.";
    public static final String GEN_NO_LINE_ABOVE = "There's no line above to go by.";
    public static final String GEN_LIKE_STANZA = "like the stanza above";
    public static final String GEN_LIKE_STANZA_ABOUT = "As many lines as the stanza above, each as long, "
            + "in the same meter, rhyming in the same pattern.";
    public static final String GEN_NO_STANZA_ABOVE = "There's no stanza above to go by.";
    public static final String GEN_THIS_LINE = "this line";
    public static final String GEN_LINE_ABOVE = "the line above";
    public static final String GEN_TYPE_A_WORD = "type a word";
    public static final String GEN_ACROSTIC_ON = "spell \u201C%s\u201D";
    public static final String GEN_NOT_ENOUGH = "The poem needs more words for this.";
    public static final String GEN_NOTHING_SWAPS = "This line has none of these to swap.";
    public static final String GEN_NOTHING = "nothing this time";
    public static final String GEN_LOADING = "words are still loading";
    public static final String GEN_OFF = "generative writing is off";

    public static final String GEN_MORE = "roll again";
    public static final String GEN_MORE_ABOUT = "More of the same, different every time.";
    public static final String GEN_WITH_EVOCATIVE = "with evocative words";
    public static final String GEN_WITH_EVOCATIVE_ABOUT = "A hand-picked list of concrete, sensory words: moon, salt, kneel, hollow. "
            + "The usual choice.";
    public static final String GEN_WITH_ANY = "with any word";
    public static final String GEN_WITH_ANY_ABOUT = "Any common word of the dictionary: wilder, more surreal, sometimes prosaic.";
    public static final String GEN_WITH_POEM = "with this poem's words";
    public static final String GEN_WITH_POEM_ABOUT = "Mostly the words of the poem itself, in any form.";
    public static final String GEN_WITH_AROUND = "with words around this poem";
    public static final String GEN_WITH_AROUND_ABOUT = "The poem's words and words linked to them in the dictionary: "
            + "similar, associated, kinds, parts.";
    public static final String GEN_WORDS_NOW = "Words now: %s.";

    public static final String PREVIEW_SHAPE = "Shape";
    public static final String PREVIEW_METER = "Meter";
    public static final String PREVIEW_RHYMES_WITH = "Rhymes With";
    public static final String PREVIEW_ALLITERATES_ON = "Alliterates";
    public static final String PREVIEW_WAS = "Was";
    public static final String PREVIEW_NOW = "Now";
    public static final String PREVIEW_SWAPS = "Swaps";
    public static final String PREVIEW_FORM = "Form";
    public static final String PREVIEW_WORDS = "Words";

    public static final String WIZARD_SPELLING = "spelling";
    public static final String WIZARD_NO_SUGGESTIONS = "no suggestions";
    public static final String ABOUT_SPELLING = "“%s” isn’t in the dictionary.";
    public static final String WIZARD_FIND = "find words for";
    public static final String WIZARD_START_LIKE = "start like";
    public static final String WIZARD_SAME = "mean the same as";
    public static final String WIZARD_SOUND = "sound like";
    public static final String WIZARD_RHYTHM = "fit the rhythm";
    public static final String WIZARD_FORMS = "other forms of";
    public static final String WIZARD_PLAY = "play with";
    public static final String ABOUT_SAME = "Words that mean the same as a word, and the same meaning in fewer or more syllables, to fit a line.";
    public static final String ABOUT_SOUND = "Words that sound like a word: the same, one sound apart, the same vowel (assonance), or the same consonants (consonance).";
    public static final String ABOUT_RHYTHM = "Words by their stresses: what would finish this line in its meter, or a shape you pick, like x / for \u201Caway\u201D. Type a meaning to narrow them.";
    public static final String ABOUT_FORMS = "A word's other forms (plural, past, -ing, -er) and words built on it: moon \u2192 moons, moonlight, moonlit, honeymoon.";
    public static final String ABOUT_PLAY = "Wordplay: anagrams, the same letters in another order, and words hidden inside a word.";
    public static final String RHYTHM_FILL = "to finish this line: %s";
    public static final String RHYTHM_FILL_HEADING = "To finish this line";
    public static final String RHYTHM_FILL_ABOUT = "This line is %d syllables short of the poem's pattern here. Words that scan %s would finish it in its meter.";
    public static final String RHYTHM_SHAPE_ABOUT = "Words of %d syllable%s stressed this way, like \u201C%s\u201D. Type a meaning to narrow them.";
    public static final String RHYTHM_MARKS = "/ stressed, x unstressed, \u00B7 either.";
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
    public static final String KIND_SHORTER = "same meaning, shorter";
    public static final String KIND_LONGER = "same meaning, longer";
    public static final String KIND_SAME_VOWEL = "same vowel sound";
    public static final String KIND_SAME_CONSONANTS = "same consonants";
    public static final String KIND_FORMS = "other forms";
    public static final String KIND_ANAGRAMS = "anagrams";
    public static final String KIND_HIDDEN = "hidden inside";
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
    public static final String PREVIEW_SUGGESTIONS = "Suggestions";
    public static final String PREVIEW_REPLACES = "Replaces";
    public static final String PREVIEW_SOUNDS_THE_SAME = "sounds the same";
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
    public static final String LINK_SHORTER = "Means the same as \u201C%s\u201D, in fewer syllables";
    public static final String LINK_LONGER = "Means the same as \u201C%s\u201D, in more syllables";
    public static final String LINK_SAME_VOWEL = "The same stressed vowel as \u201C%s\u201D: assonance";
    public static final String LINK_SAME_CONSONANTS = "The same consonants as \u201C%s\u201D, in order: consonance";
    public static final String LINK_FORMS = "Another form of \u201C%s\u201D, or built on it";
    public static final String LINK_ANAGRAMS = "The letters of \u201C%s\u201D in another order";
    public static final String LINK_HIDDEN = "Hidden inside \u201C%s\u201D";

    // What the AI reads in the poem, on hover
    public static final String READING_POSSIBLE = "Possible %s";
    public static final String READING_SAYS = "Reading";
    public static final String READING_WORDS = "Words";
    public static final String READING_CAVEAT = "As %s reads it. A reader may see it differently.";

    // Cut, copy, paste, for a right-click
    public static final String EDIT_CUT = "cut";
    public static final String EDIT_COPY = "copy";
    public static final String EDIT_PASTE = "paste";
    public static final String EDIT_SELECT_ALL = "select all";
    public static final String EDIT_UNDO = "undo";
    public static final String EDIT_REDO = "redo";
    public static final String EDIT_CUT_ABOUT = "Removes the selected text and keeps it to paste.";
    public static final String EDIT_COPY_ABOUT = "Keeps the selected text to paste.";
    public static final String EDIT_PASTE_ABOUT = "Puts in what was cut or copied:";
    public static final String EDIT_SELECT_ALL_ABOUT = "Selects the whole poem.";
    public static final String EDIT_UNDO_ABOUT = "Takes back the last change.";
    public static final String EDIT_REDO_ABOUT = "Makes the change that was taken back again.";

    // Errors
    public static final String ERROR_OPEN_TITLE = "Couldn't Open Poem";
    public static final String ERROR_SAVE_TITLE = "Couldn't Save Poem";
    public static final String ERROR_NOT_UTF8 = "\"%s\" isn't UTF-8 text, so PoetWrite can't open it safely.";
    public static final String ERROR_IO = "Something went wrong with \"%s\":\n%s";
}
