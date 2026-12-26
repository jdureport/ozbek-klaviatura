#!/usr/bin/env python3
"""Özbekça luğatga fellarning öğzaki şakllarini qöşadi.

Luğat (assets/dict/uz.txt) asosan rasmiy matnlardan olingan, şuning uçun
"kelmadim", "bölyapti", "qilaylik" kabi şakllar yetişmaydi. Bu skript
tools/uz_verbs.txt dagi fel negizlaridan (köp işlatiladiganlari boşida)
şakllar yasaydi va ularni luğatga işlatiliş tartibiga mos joyga qöşadi.

    python3 tools/uz_verbs.py

Qayta işga tuşirsa ham natija özgarmaydi: avval qöşilgan şakllar
tools/uz_verbs_added.txt da saqlanadi va olib taşlanadi.
"""
import os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DICT = os.path.join(ROOT, 'app/src/main/assets/dict/uz.txt')
VERBS = os.path.join(ROOT, 'tools/uz_verbs.txt')
ADDED = os.path.join(ROOT, 'tools/uz_verbs_added.txt')

VOWELS = set('aeiouö')

# (undoşdan keyin, unlidan keyin) — "@" örniga k/q bilan moslaşadigan g yoziladi.
FORMS = [
    ('di', 'di'), ('dim', 'dim'), ('adi', 'ydi'), ('aman', 'yman'), ('yapti', 'yapti'),
    ('@an', '@an'), ('ib', 'b'), ('sa', 'sa'), ('ing', 'ng'), ('madi', 'madi'),
    ('maydi', 'maydi'), ('dik', 'dik'), ('ding', 'ding'), ('dingiz', 'dingiz'),
    ('asiz', 'ysiz'), ('amiz', 'ymiz'), ('yapman', 'yapman'), ('yapsiz', 'yapsiz'),
    ('yapmiz', 'yapmiz'), ('madim', 'madim'), ('mayman', 'mayman'), ('may', 'may'),
    ('iş', 'ş'), ('ingiz', 'ngiz'), ('aylik', 'ylik'), ('ay', 'y'), ('sin', 'sin'),
    ('ma', 'ma'), ('adigan', 'ydigan'), ('ma@an', 'ma@an'), ('dilar', 'dilar'),
    ('adilar', 'ydilar'), ('yaptilar', 'yaptilar'), ('@anman', '@anman'),
    ('@ansiz', '@ansiz'), ('@ani', '@ani'), ('@anini', '@anini'), ('@anda', '@anda'),
    ('@andan', '@andan'), ('@anlar', '@anlar'), ('@animiz', '@animiz'),
    ('@aningiz', '@aningiz'), ('@anim', '@anim'), ('@anmi', '@anmi'),
    ('dimi', 'dimi'), ('dingizmi', 'dingizmi'), ('asizmi', 'ysizmi'), ('adimi', 'ydimi'),
    ('yaptimi', 'yaptimi'), ('yapsizmi', 'yapsizmi'), ('sam', 'sam'), ('sangiz', 'sangiz'),
    ('sak', 'sak'), ('salar', 'salar'), ('masa', 'masa'), ('masam', 'masam'),
    ('madik', 'madik'), ('madingiz', 'madingiz'), ('madilar', 'madilar'),
    ('maysiz', 'maysiz'), ('maymiz', 'maymiz'), ('maydilar', 'maydilar'),
    ('maydigan', 'maydigan'), ('mayapti', 'mayapti'), ('mayapman', 'mayapman'),
    ('ma@anman', 'ma@anman'), ('ma@anmi', 'ma@anmi'), ('ma@anlar', 'ma@anlar'),
    ('@uncha', '@uncha'), ('@aç', '@aç'), ('işi', 'şi'), ('işni', 'şni'),
    ('işga', 'şga'), ('işim', 'şim'), ('maslik', 'maslik'), ('moq', 'moq'),
    ('moqçi', 'moqçi'), ('moqçiman', 'moqçiman'), ('moqçimiz', 'moqçimiz'),
    ('moqçisiz', 'moqçisiz'), ('moqda', 'moqda'), ('masin', 'masin'), ('mang', 'mang'),
    ('@in', '@in'), ('asan', 'ysan'), ('yapsan', 'yapsan'),
]


def inflect(stem, suffix):
    vowel_end = stem[-1] in VOWELS
    s = suffix[1] if vowel_end else suffix[0]
    if '@' in s:
        last = stem[-1]
        g = 'k' if last == 'k' else ('q' if last == 'q' else 'g')
        s = s.replace('@', g)  # "çiq" + "@an" → "çiqqan", "ket" + "@an" → "ketgan"
    # e-li negizlar: "de" → "deyiş", "ye" → "yeyiş"
    if vowel_end and stem[-1] == 'e' and s.startswith('ş'):
        s = 'yi' + s
    return stem + s


def main():
    with open(DICT, encoding='utf-8') as f:
        words = [w.strip() for w in f if w.strip()]
    if os.path.exists(ADDED):
        with open(ADDED, encoding='utf-8') as f:
            old = {w.strip() for w in f if w.strip()}
        words = [w for w in words if w not in old]
    present = set(words)

    stems = []
    with open(VERBS, encoding='utf-8') as f:
        for line in f:
            line = line.split('#')[0].strip()
            if line and line not in stems:
                stems.append(line)

    # (kalit, tartib, söz): mavjud söz i örnida qoladi; yangi şakl —
    # fel qançalik köp işlatilsa va şakl qançalik keng tarqalgan bölsa, şunçalik yuqorida.
    keyed = [(i, 0, w) for i, w in enumerate(words)]
    added = []
    seen = set(present)
    for vi, stem in enumerate(stems):
        for fi, suffix in enumerate(FORMS):
            w = inflect(stem, suffix)
            if w in seen:
                continue
            seen.add(w)
            key = 250 + vi * 25 + fi * fi * 6 + fi * 40
            keyed.append((key, 1, w))
            added.append(w)
    keyed.sort(key=lambda t: (t[0], t[1]))
    with open(DICT, 'w', encoding='utf-8') as f:
        for _, _, w in keyed:
            f.write(w + '\n')
    with open(ADDED, 'w', encoding='utf-8') as f:
        for w in added:
            f.write(w + '\n')
    print(f'{len(stems)} fel, {len(added)} yangi şakl; luğatda {len(keyed)} söz')


if __name__ == '__main__':
    main()
