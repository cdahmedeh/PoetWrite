# Working on PoetWrite

Conventions for anyone, human or AI, changing this code.

## Order of work

1. Describe the feature first: what the user sees, with a concrete example.
2. Write the decision in `docs/decisions.md` if it involves a choice, including what it assumes.
3. Then write the code and its tests.
4. Update the docs in the same change as the code.

## Code rules

- Plain Java 21 and Swing with FlatLaf. No DI framework, no event bus, no Lombok.
- `poem/`, `pronunciation/`, `analysis/`, `lexicon/`, `grammar/`, `search/` and `file/` never import Swing or AWT. `ArchitectureTest` fails if they do.
- `poem/PoemLexer` is the only place that decides what a note, aside, word or error is. Highlighting and parsing both go through it; never add a second set of rules.
- Prefer immutable records for data passed around.
- Colours, sizes and fonts live in `ui/Theme`. User-facing text lives in `ui/Strings`.
- All Swing calls happen on the Event Dispatch Thread.
- `grammar/RitaBackend` is the only class that imports RiTa.
- Background work only for things that are measurably slow (see decision 4), and only on the shared `ui/Worker`. New analyses go into the single `PoemAnalysis` pass, not into their own threads or events.
- New autocomplete queries are new `WizardFlow`s (or new branches of `WordWizard`); `QueryWizard` stays content-free.
- Function words (`analysis/FunctionWords`) are the one list of small grammatical words; meter, sound devices and the wizard all use it.
- Comments explain why, not what. Keep them short.
- Every source file keeps the GPLv3 header.

## Checking analysis changes

- `PronouncerTest.unknownWordBenchmark` measures syllable accuracy on words CMU lacks. Don't let it drop.
- `PoemAnalyzerTest` holds whole poems with expected syllables and rhyme letters. Add a poem when fixing a wrong result.
