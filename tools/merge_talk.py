#!/usr/bin/env python3
"""uz_talk.txt dagi oğzaki davomlarni assets/dict/uz_next.txt ga qöşadi.

Qöl bilan tuzilgan davomlar oldinga çiqadi, korpusdan olinganlari ulardan keyin qoladi.
Qayta işga tuşirsa ham natija özgarmaydi.  python3 tools/merge_talk.py
"""
import os

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(os.path.dirname(HERE), 'app/src/main/assets/dict/uz_next.txt')
TOP = 6

nxt = {}
for line in open(OUT, encoding='utf-8'):
    a, _, rest = line.rstrip('\n').partition('\t')
    nxt[a] = rest.split()
talk = 0
for line in open(os.path.join(HERE, 'uz_talk.txt'), encoding='utf-8'):
    line = line.split('#')[0].strip()
    if not line:
        continue
    a, _, rest = line.partition(':')
    words = list(dict.fromkeys(rest.split()))
    assert words and a not in words, line
    nxt[a] = (words + [w for w in nxt.get(a, []) if w not in words])[:TOP]
    talk += 1
with open(OUT, 'w', encoding='utf-8') as f:
    for a, words in nxt.items():
        f.write(a + '\t' + ' '.join(words) + '\n')
print(talk, 'ta oğzaki,', len(nxt), 'ta jami')
