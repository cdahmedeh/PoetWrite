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

import net.cdahmedeh.poetwrite.analysis.Meter.Scansion;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.LineAnalysis;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.WordAnalysis;
import net.cdahmedeh.poetwrite.analysis.SoundDevices.Device;
import net.cdahmedeh.poetwrite.analysis.SoundDevices.Echo;
import net.cdahmedeh.poetwrite.pronunciation.Phonemes;

import java.util.ArrayList;
import java.util.List;

/**
 * A line's rhythm and sound patterns, as two groups of popup rows under its
 * rhyme in the gutter's popup:
 * <pre>
 *   Meter             iambic tetrameter   x / x / x / x /
 *   Stress            the CI·ty SLEEPS be·NEATH the RAIN
 *
 *   Alliteration      s · city, sleeps
 *   Assonance         ee · sleeps, beneath, streets
 *   Internal Rhyme    -ain · rain, again
 * </pre>
 * Rows without anything to say are left out.
 */
final class SoundPopup {
    private SoundPopup() {}

    static Popups addRows(Popups popup, LineAnalysis info) {
        Scansion meter = info.meter();
        if (meter != null) {
            String name = meter.name() != null ? Popups.escape(meter.name()) : "<i>" + Strings.HOVER_NO_METER + "</i>";
            popup.section()
                    .row(Strings.HOVER_METER, name + "&nbsp;&nbsp;&nbsp;" + Popups.grey(meter.marks()))
                    .wrapped(Strings.HOVER_STRESS, Popups.escape(meter.reading(syllableCounts(info.words()))));
        }
        popup.section();
        addEchoes(popup, info, Device.ALLITERATION, Strings.HOVER_ALLITERATION);
        addEchoes(popup, info, Device.ASSONANCE, Strings.HOVER_ASSONANCE);
        addEchoes(popup, info, Device.INTERNAL_RHYME, Strings.HOVER_INTERNAL_RHYME);
        return popup;
    }

    private static void addEchoes(Popups popup, LineAnalysis info, Device device, String label) {
        StringBuilder text = new StringBuilder();
        for (Echo echo : info.echoes()) {
            if (echo.device() != device) continue;
            if (!text.isEmpty()) text.append("<br>");
            text.append("<b>").append(Popups.escape(echo.sound())).append("</b> &nbsp;·&nbsp; ")
                    .append(Popups.escape(String.join(", ", echo.words())));
        }
        if (!text.isEmpty()) popup.row(label, text.toString());
    }

    /** Syllables per word, skipping words without any, to group the scansion back into words. */
    private static List<Integer> syllableCounts(List<WordAnalysis> words) {
        List<Integer> counts = new ArrayList<>();
        for (WordAnalysis word : words) {
            int count = (int) word.phonemes().stream().filter(Phonemes::isVowel).count();
            if (count > 0) counts.add(count);
        }
        return counts;
    }
}
