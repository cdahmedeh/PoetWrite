"""
Writes src/main/resources/pronunciation/g2p-en.bin from the g2p_en package.

PoetWrite runs g2p_en's neural model in pure Java (NeuralG2p). This script
is how its weights file was made, kept so it can be made again.

    pip download --no-deps g2p_en==2.1.0
    unzip g2p_en-2.1.0-py3-none-any.whl 'g2p_en/checkpoint20.npz'
    python tools/export_g2p_weights.py g2p_en/checkpoint20.npz

Format: the bytes "G2P1", then for each tensor in ORDER its rows and columns
as little-endian int32, then its values as little-endian float32.

g2p_en is by Kyubyong Park and Jongseok Kim, Apache License 2.0.
"""
import struct
import sys

import numpy as np

ORDER = ['enc_emb', 'enc_w_ih', 'enc_w_hh', 'enc_b_ih', 'enc_b_hh',
         'dec_emb', 'dec_w_ih', 'dec_w_hh', 'dec_b_ih', 'dec_b_hh', 'fc_w', 'fc_b']
OUT = 'src/main/resources/pronunciation/g2p-en.bin'

weights = np.load(sys.argv[1])
with open(OUT, 'wb') as f:
    f.write(b'G2P1')
    for name in ORDER:
        tensor = weights[name].astype('<f4')
        rows, cols = tensor.shape if tensor.ndim == 2 else (1, tensor.shape[0])
        f.write(struct.pack('<ii', rows, cols))
        f.write(tensor.tobytes())
print('wrote', OUT)
