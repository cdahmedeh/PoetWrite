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

package net.cdahmedeh.poetwrite.grammar;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The cleanup rules, on a fake RiTa that gives the tags it's told to. Each
 * test's raw tags are the mistakes RiTa really made on the demo poem.
 */
class PartOfSpeechTaggerTest {

    /** Tags words from a "word/tag" table; knows the given nouns, verbs, adjectives. */
    private static final class FakeBackend implements PartOfSpeechTagger.Backend {
        final Map<String, String> tags = new HashMap<>();
        final Set<String> nouns, verbs, adjectives;

        FakeBackend(String tagged, Set<String> nouns, Set<String> verbs, Set<String> adjectives) {
            for (String pair : tagged.split(" ")) {
                int slash = pair.lastIndexOf('/');
                tags.put(pair.substring(0, slash), pair.substring(slash + 1));
            }
            this.nouns = nouns;
            this.verbs = verbs;
            this.adjectives = adjectives;
        }

        @Override public String[] pos(String[] tokens) {
            return Arrays.stream(tokens).map(t -> tags.getOrDefault(t, "NN")).toArray(String[]::new);
        }
        @Override public boolean isNoun(String word) { return nouns.contains(word); }
        @Override public boolean isVerb(String word) { return verbs.contains(word); }
        @Override public boolean isAdjective(String word) { return adjectives.contains(word); }
    }

    private static String tag(FakeBackend backend, String text) {
        List<String> tokens = List.of(text.split(" "));
        List<String> tags = new PartOfSpeechTagger(backend).tag(tokens);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < tokens.size(); i++) out.append(i == 0 ? "" : " ").append(tokens.get(i)).append('/').append(tags.get(i));
        return out.toString();
    }

    @Test
    void verbTaggedAsPluralNoun() {
        FakeBackend rita = new FakeBackend("it/PRP vies/NNS", Set.of(), Set.of("vie"), Set.of());
        assertEquals("it/prp vies/vbz", tag(rita, "it vies"));
    }

    @Test
    void realPluralNounStaysNoun() {
        FakeBackend rita = new FakeBackend("the/DT dreams/NNS", Set.of("dream"), Set.of("dream"), Set.of());
        assertEquals("the/dt dreams/nns", tag(rita, "the dreams"));
    }

    @Test
    void adjectiveTaggedAsNoun() {
        FakeBackend rita = new FakeBackend("with/IN insipid/NN harshness/NN",
                Set.of("harshness"), Set.of(), Set.of("insipid"));
        assertEquals("with/in insipid/jj harshness/nn", tag(rita, "with insipid harshness"));
    }

    @Test
    void unknownWordWithAdjectiveEndingIsAdjective() {
        FakeBackend rita = new FakeBackend("is/VBZ depletable/NN", Set.of(), Set.of("is"), Set.of());
        assertEquals("is/vbz depletable/jj", tag(rita, "is depletable"));
    }

    @Test
    void verbAfterModal() {
        FakeBackend rita = new FakeBackend("will/MD not/RB fight/NN", Set.of("fight"), Set.of("fight"), Set.of());
        assertEquals("will/md not/rb fight/vb", tag(rita, "will not fight"));
    }

    @Test
    void verbAfterModalAndSubjectInQuestion() {
        FakeBackend rita = new FakeBackend("can/MD I/PRP live/JJ", Set.of(), Set.of("live"), Set.of("live"));
        assertEquals("can/md I/prp live/vb", tag(rita, "can I live"));
    }

    @Test
    void verbAfterTo() {
        FakeBackend rita = new FakeBackend("to/TO dim/JJ the/DT", Set.of(), Set.of("dim"), Set.of("dim"));
        assertEquals("to/to dim/vb the/dt", tag(rita, "to dim the"));
    }

    @Test
    void superlativeTaggedAsNoun() {
        FakeBackend rita = new FakeBackend("the/DT dimmest/NN of/IN", Set.of(), Set.of(), Set.of("dim"));
        assertEquals("the/dt dimmest/jjs of/in", tag(rita, "the dimmest of"));
    }

    @Test
    void imperativeAtSentenceStart() {
        FakeBackend rita = new FakeBackend("Paint/NN the/DT sky/NN ./.", Set.of("paint", "sky"), Set.of("paint"), Set.of());
        assertEquals("Paint/vb the/dt sky/nn ./.", tag(rita, "Paint the sky ."));
    }

    @Test
    void nounBeforeDeterminerMidSentenceStaysNoun() {
        FakeBackend rita = new FakeBackend("a/DT paint/NN the/DT", Set.of("paint"), Set.of("paint"), Set.of());
        assertEquals("a/dt paint/nn the/dt", tag(rita, "a paint the"));
    }

    @Test
    void possessiveTaggedWithoutApostropheS() {
        FakeBackend rita = new FakeBackend("my/PRP$ mind/NN reflections/NNS",
                Set.of("mind", "reflection"), Set.of("mind"), Set.of());
        assertEquals("my/prp$ mind's/nn+pos reflections/nns", tag(rita, "my mind's reflections"));
        assertEquals("my/prp$ mind’s/nn+pos reflections/nns", tag(rita, "my mind’s reflections"));
    }

    @Test
    void emptyInput() {
        FakeBackend rita = new FakeBackend("x/NN", Set.of(), Set.of(), Set.of());
        assertEquals(List.of(), new PartOfSpeechTagger(rita).tag(List.of()));
    }
}
