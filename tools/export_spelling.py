"""
Builds PoetWrite's spelling word list:

  src/main/resources/spelling/words.txt.gz   one word per line, sorted
  src/main/resources/spelling/SCOWL-LICENSE.txt

From SCOWL (Kevin Atkinson; permissive licence, see SCOWL-LICENSE.txt), as
packaged by wordlist-english. Every size up to 70 (the largest everyday
size; 80 and up are obscure words that would hide typos) and every
spelling: American, British, Canadian and Australian, so "colour" and
"color" are both right.

    npm pack wordlist-english@1.2.1 && tar xzf wordlist-english-1.2.1.tgz
    python tools/export_spelling.py package

The list has no proper names and no words with apostrophes. The spell
checker handles those itself ("don't", "mind's", "lov'd"), and
spelling/extra.txt, written by hand, adds the contractions and poetic forms
the rules don't cover ("o'er", "'tis", "won't").
"""
import glob
import gzip
import json
import os
import shutil
import sys

PACKAGE = sys.argv[1]
OUT = 'src/main/resources/spelling'

words = set()
for path in glob.glob(os.path.join(PACKAGE, '*-words-*.json')):
    with open(path, encoding='utf-8') as f:
        words.update(json.load(f))
words = sorted(w for w in words if w and ' ' not in w)

os.makedirs(OUT, exist_ok=True)
with gzip.open(os.path.join(OUT, 'words.txt.gz'), 'wt', encoding='utf-8') as out:
    out.write('# From SCOWL (Kevin Atkinson), sizes up to 70, all spellings. Built by tools/export_spelling.py.\n')
    for w in words:
        out.write(w + '\n')
shutil.copy(os.path.join(PACKAGE, 'Copyright'), os.path.join(OUT, 'SCOWL-LICENSE.txt'))
print(len(words), 'words')
