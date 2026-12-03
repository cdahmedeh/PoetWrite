"""
Builds PoetWrite's dictionary resources:

  src/main/resources/lexicon/wordnet.tsv.gz    definitions and word relations
  src/main/resources/lexicon/frequency.tsv.gz  how common each word is

From WordNet 3.1 (Princeton University, WordNet License) and wordfreq
(Robyn Speer, data under CC BY-SA 4.0):

    npm pack wordnet-db@3.1.14 && tar xzf wordnet-db-3.1.14.tgz
    pip install wordfreq
    python tools/export_lexicon.py package/dict

wordnet.tsv.gz has two kinds of lines, tab-separated:

  S  pos  lemma|lemma  definition  relations
     One synset (a set of words sharing one meaning). Synsets are numbered
     by order of appearance, from 0. relations look like "@:12,40 &:7":
     a WordNet pointer symbol, then the synsets it points to.

  W  word  synset,synset,...
     A word's meanings, most common first.

frequency.tsv.gz: word, then its Zipf frequency times 100 (wordfreq's
scale: 700 is "the", 300 is a rare but real word).
"""
import gzip
import os
import re
import sys
from collections import defaultdict

import wordfreq

DICT = sys.argv[1]
OUT = 'src/main/resources/lexicon'
POS_FILES = {'n': 'noun', 'v': 'verb', 'a': 'adj', 'r': 'adv'}
# Relations worth following: broader and narrower (@ ~), similar (&), see
# also (^), related forms (+ = \ <), opposites (!), parts (%), wholes (#),
# entailments (*) and causes (>).
KEEP = {'@', '@i', '~', '~i', '&', '^', '+', '=', '\\', '<',
        '!', '%p', '%m', '%s', '#p', '#m', '#s', '*', '>'}

synsets = []            # (pos, lemmas, gloss, [(symbol, offset, pos)])
by_offset = {}          # (pos, offset) -> index

for pos, name in POS_FILES.items():
    for line in open(os.path.join(DICT, 'data.' + name), encoding='latin-1'):
        if line.startswith('  '):
            continue
        body, _, gloss = line.partition(' | ')
        parts = body.split()
        offset, ss_type = parts[0], parts[2]
        count = int(parts[3], 16)
        lemmas = [re.sub(r'\(.*\)$', '', parts[4 + 2 * i]).lower() for i in range(count)]
        i = 4 + 2 * count
        pointer_count = int(parts[i]); i += 1
        pointers = []
        for _ in range(pointer_count):
            symbol, target, target_pos = parts[i], parts[i + 1], parts[i + 2]
            i += 4
            if symbol in KEEP:
                pointers.append((symbol, target, 'a' if target_pos == 's' else target_pos))
        definition = gloss.strip().split('; "')[0].strip().rstrip(';').strip()
        index = len(synsets)
        by_offset[('a' if ss_type == 's' else ss_type, offset)] = index
        synsets.append((pos, lemmas, definition, pointers))

# Sense order: WordNet's tag counts (how often each meaning appeared in its
# annotated corpus), then its own sense numbers.
tag_counts = {}
for line in open(os.path.join(DICT, 'index.sense'), encoding='latin-1'):
    key, offset, sense_number, count = line.split()
    lemma, rest = key.split('%')
    ss_type = {'1': 'n', '2': 'v', '3': 'a', '4': 'r', '5': 'a'}[rest.split(':')[0]]
    index = by_offset.get((ss_type, offset))
    if index is not None:
        tag_counts[(lemma.lower(), index)] = (int(count), -int(sense_number))

senses = defaultdict(list)
for index, (pos, lemmas, _, _) in enumerate(synsets):
    for lemma in lemmas:
        if index not in senses[lemma]:
            senses[lemma].append(index)
for lemma in senses:
    senses[lemma].sort(key=lambda i: tag_counts.get((lemma, i), (0, -99)), reverse=True)

os.makedirs(OUT, exist_ok=True)
with gzip.open(os.path.join(OUT, 'wordnet.tsv.gz'), 'wt', encoding='utf-8', compresslevel=9) as f:
    f.write('# WordNet 3.1, Princeton University. See WORDNET-LICENSE.txt. Built by tools/export_lexicon.py.\n')
    for pos, lemmas, definition, pointers in synsets:
        grouped = defaultdict(list)
        for symbol, target, target_pos in pointers:
            index = by_offset.get((target_pos, target))
            if index is not None and index not in grouped[symbol]:
                grouped[symbol].append(index)
        relations = ' '.join(s + ':' + ','.join(map(str, t)) for s, t in grouped.items())
        f.write('S\t%s\t%s\t%s\t%s\n' % (pos, '|'.join(lemmas), definition.replace('\t', ' '), relations))
    for lemma in sorted(senses):
        f.write('W\t%s\t%s\n' % (lemma, ','.join(map(str, senses[lemma]))))

# Frequencies for single words in WordNet or CMU, from wordfreq's English list.
words = {l for l in senses if re.fullmatch(r"[a-z][a-z'-]*", l)}
for line in open('src/main/resources/pronunciation/cmudict.dict', encoding='utf-8'):
    w = line.split(' ', 1)[0]
    if re.fullmatch(r"[a-z][a-z'-]*", w):
        words.add(w)
with gzip.open(os.path.join(OUT, 'frequency.tsv.gz'), 'wt', encoding='utf-8', compresslevel=9) as f:
    f.write('# Zipf frequency x 100, from wordfreq (Robyn Speer), CC BY-SA 4.0. Built by tools/export_lexicon.py.\n')
    for w in sorted(words):
        z = wordfreq.zipf_frequency(w, 'en')
        if z >= 1.0:
            f.write('%s\t%d\n' % (w, round(z * 100)))

print(len(synsets), 'synsets,', len(senses), 'words')
