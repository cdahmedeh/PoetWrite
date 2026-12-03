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

package net.cdahmedeh.poetwrite.pronunciation;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Guesses the pronunciation of a word from its spelling, using a small
 * neural network. Used only for words no dictionary has and that can't be
 * built from dictionary words.
 *
 * This is a pure-Java port of the inference code from g2p_en by Kyubyong
 * Park and Jongseok Kim (Apache License 2.0), with their trained weights.
 * The network was trained on the CMU dictionary: a GRU encoder reads the
 * letters, a GRU decoder writes phonemes one at a time.
 *
 * Its output matches the original Python implementation; see
 * NeuralG2pTest.
 *
 * The weights resource is the original checkpoint written out as plain
 * little-endian floats: "G2P1", then for each tensor its rows, columns and
 * values.
 */
public final class NeuralG2p {
    private static final String RESOURCE = "/pronunciation/g2p-en.bin";

    // Indexes into the vocabularies below.
    private static final int UNKNOWN_LETTER = 1;
    private static final int END_OF_WORD = 2;
    private static final int START_PHONEME = 2;
    private static final int END_PHONEME = 3;
    private static final int MAX_PHONEMES = 20;

    private static final String LETTERS = "abcdefghijklmnopqrstuvwxyz";   // indexes 3..28

    private static final String[] PHONEMES = {
            "<pad>", "<unk>", "<s>", "</s>",
            "AA0", "AA1", "AA2", "AE0", "AE1", "AE2", "AH0", "AH1", "AH2", "AO0", "AO1", "AO2",
            "AW0", "AW1", "AW2", "AY0", "AY1", "AY2", "B", "CH", "D", "DH",
            "EH0", "EH1", "EH2", "ER0", "ER1", "ER2", "EY0", "EY1", "EY2", "F", "G", "HH",
            "IH0", "IH1", "IH2", "IY0", "IY1", "IY2", "JH", "K", "L",
            "M", "N", "NG", "OW0", "OW1", "OW2", "OY0", "OY1", "OY2", "P", "R", "S", "SH", "T", "TH",
            "UH0", "UH1", "UH2", "UW", "UW0", "UW1", "UW2", "V", "W", "Y", "Z", "ZH"
    };

    private final Matrix encoderEmbedding, encoderInput, encoderHidden;
    private final float[] encoderInputBias, encoderHiddenBias;
    private final Matrix decoderEmbedding, decoderInput, decoderHidden;
    private final float[] decoderInputBias, decoderHiddenBias;
    private final Matrix output;
    private final float[] outputBias;
    private final int hiddenSize;

    private NeuralG2p(List<Matrix> t) {
        encoderEmbedding = t.get(0);
        encoderInput = t.get(1);
        encoderHidden = t.get(2);
        encoderInputBias = t.get(3).values;
        encoderHiddenBias = t.get(4).values;
        decoderEmbedding = t.get(5);
        decoderInput = t.get(6);
        decoderHidden = t.get(7);
        decoderInputBias = t.get(8).values;
        decoderHiddenBias = t.get(9).values;
        output = t.get(10);
        outputBias = t.get(11).values;
        hiddenSize = encoderHidden.cols;
    }

    /** Reads the 3 MB of weights. Call off the UI thread. */
    public static NeuralG2p load() throws IOException {
        InputStream stream = NeuralG2p.class.getResourceAsStream(RESOURCE);
        if (stream == null) {
            throw new IOException("Missing resource " + RESOURCE);
        }
        try (DataInputStream in = new DataInputStream(stream)) {
            byte[] magic = in.readNBytes(4);
            if (!Arrays.equals(magic, "G2P1".getBytes())) {
                throw new IOException("Not a G2P weights file");
            }
            List<Matrix> tensors = new ArrayList<>();
            for (int i = 0; i < 12; i++) {
                ByteBuffer header = ByteBuffer.wrap(in.readNBytes(8)).order(ByteOrder.LITTLE_ENDIAN);
                int rows = header.getInt();
                int cols = header.getInt();
                ByteBuffer data = ByteBuffer.wrap(in.readNBytes(rows * cols * 4)).order(ByteOrder.LITTLE_ENDIAN);
                float[] values = new float[rows * cols];
                data.asFloatBuffer().get(values);
                tensors.add(new Matrix(rows, cols, values));
            }
            return new NeuralG2p(tensors);
        }
    }

    /**
     * The predicted phonemes for a word. Letters other than a to z are
     * treated as unknown, so pass a lowercase, letters-only word.
     */
    public String[] predict(String word) {
        // Encoder: read the letters, then an end-of-word marker.
        float[] h = new float[hiddenSize];
        for (int i = 0; i <= word.length(); i++) {
            int index = END_OF_WORD;
            if (i < word.length()) {
                int letter = LETTERS.indexOf(word.charAt(i));
                index = letter >= 0 ? letter + 3 : UNKNOWN_LETTER;
            }
            h = gru(encoderEmbedding.row(index), h,
                    encoderInput, encoderHidden, encoderInputBias, encoderHiddenBias);
        }

        // Decoder: emit the most likely phoneme until the end marker.
        List<String> phonemes = new ArrayList<>();
        float[] x = decoderEmbedding.row(START_PHONEME);
        for (int step = 0; step < MAX_PHONEMES; step++) {
            h = gru(x, h, decoderInput, decoderHidden, decoderInputBias, decoderHiddenBias);
            int best = argmax(output.multiply(h, outputBias));
            if (best == END_PHONEME) break;
            if (best > END_PHONEME) phonemes.add(PHONEMES[best]);
            x = decoderEmbedding.row(best);
        }
        return phonemes.toArray(String[]::new);
    }

    /**
     * One step of a GRU cell, laid out like PyTorch's: the weights stack the
     * reset, update and new gates, in that order.
     */
    private float[] gru(float[] x, float[] h, Matrix wIn, Matrix wHidden, float[] bIn, float[] bHidden) {
        float[] a = wIn.multiply(x, bIn);
        float[] b = wHidden.multiply(h, bHidden);
        int n = hiddenSize;
        float[] next = new float[n];
        for (int i = 0; i < n; i++) {
            float reset = sigmoid(a[i] + b[i]);
            float update = sigmoid(a[n + i] + b[n + i]);
            float candidate = (float) Math.tanh(a[2 * n + i] + reset * b[2 * n + i]);
            next[i] = (1 - update) * candidate + update * h[i];
        }
        return next;
    }

    private static float sigmoid(float x) {
        return (float) (1 / (1 + Math.exp(-x)));
    }

    private static int argmax(float[] values) {
        int best = 0;
        for (int i = 1; i < values.length; i++) {
            if (values[i] > values[best]) best = i;
        }
        return best;
    }

    /** A row-major matrix of floats. */
    private record Matrix(int rows, int cols, float[] values) {
        float[] row(int r) {
            return Arrays.copyOfRange(values, r * cols, (r + 1) * cols);
        }

        /** This matrix times a vector, plus a bias. */
        float[] multiply(float[] vector, float[] bias) {
            float[] result = new float[rows];
            for (int r = 0; r < rows; r++) {
                float sum = 0;
                int offset = r * cols;
                for (int c = 0; c < cols; c++) {
                    sum += values[offset + c] * vector[c];
                }
                result[r] = sum + bias[r];
            }
            return result;
        }
    }
}
