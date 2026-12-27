#!/usr/bin/env python3
"""Virtual telefonda klaviaturani örnatib, yozib köradi va ekran rasmlarini oladi (CI uçun)."""
import os, re, subprocess, sys, time

PKG = 'uz.volontyor.klaviatura'
CLS = 'uz.yangialifbo.klaviatura.'
os.makedirs('rasmlar', exist_ok=True)


def adb(*a, out=False):
    r = subprocess.run(['adb', *a], capture_output=True)
    return r.stdout if out else r.stdout.decode('utf-8', 'replace') + r.stderr.decode('utf-8', 'replace')


def sh(cmd):
    return adb('shell', cmd)


def shot(name):
    time.sleep(1.2)
    open(f'rasmlar/{name}.png', 'wb').write(adb('exec-out', 'screencap', '-p', out=True))


def field():
    sh('uiautomator dump /sdcard/u.xml')
    x = sh('cat /sdcard/u.xml')
    m = re.search(r'text="([^"]*)"[^>]*class="android.widget.EditText"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x)
    return (m.group(1), [int(v) for v in m.groups()[1:]]) if m else ('', None)


print(adb('install', '-r', 'app/build/outputs/apk/release/app-release.apk'))
adb('root')
time.sleep(4)
adb('wait-for-device')
ime = f'{PKG}/{CLS}KlaviaturaService'
# Gboard özini qayta asosiy qilib olmasin
print(sh('pm disable-user --user 0 com.google.android.inputmethod.latin'))
time.sleep(2)
for _ in range(10):
    print(sh(f'ime enable {ime}'), sh(f'ime set {ime}'))
    time.sleep(2)
    if PKG in sh('settings get secure default_input_method'):
        break
print(sh('settings get secure default_input_method'), sh('ime list -s'))
D = int(re.findall(r'(\d+)', sh('wm density'))[-1]) / 160
W = int(re.search(r'(\d+)x\d+', sh('wm size')).group(1))
errors = []


def ime_top():
    m = re.findall(r'type=ime[^\n]*?frame=\[0,(\d+)\]\[\d+,(\d+)\]', sh('dumpsys window'))
    tops = [int(a) for a, b in m if int(a) > 0]
    print('ime', m)
    return tops[0] if tops else None


def run(tag):
    sh(f'am start -n {PKG}/{CLS}MainActivity')
    time.sleep(4)
    shot(f'{tag}-1-bosh')
    for _ in range(8):
        text, b = field()
        if b and b[3] - b[1] > 60 * D:
            break
        shot(f'{tag}-qidiruv')
        sh(f'input swipe {W // 2} 1500 {W // 2} 900 400')
    sh(f'input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}')
    time.sleep(3)
    shot(f'{tag}-2-ochildi')
    top = ime_top()
    unit = W / 11
    rows = {'q': 0, 'a': 1, 'z': 2}
    R = ['qertyuioöp', 'asşdfgğhjkl']
    y = lambda r: int(top + (48 + 43 + 27 + 54 * r) * D)

    def key(c):
        if c == ' ':
            pos = (5.5, 3)
        elif c in R[0]:
            pos = ((R[0].index(c) + .5) * 1.1, 0)
        elif c in R[1]:
            pos = (R[1].index(c) + .5, 1)
        else:
            pos = (1.5 + 'zxçvbnmʼ'.index(c) + .5, 2)
        sh(f'input tap {int(pos[0] * unit)} {y(pos[1])}')

    def pick(i):
        left = 44 * 1.05 * D
        sh(f'input tap {int(left + (i + .5) * (W - 2 * left) / 3)} {int(top + 22 * D)}')
        time.sleep(.6)

    for c in 'men ':
        key(c)
    shot(f'{tag}-3-men')
    pick(2)
    shot(f'{tag}-4-seni')
    for _ in range(4):
        pick(0)
    shot(f'{tag}-5-davomi')
    t = field()[0]
    print(tag, 'matn:', t)
    if not t.lower().startswith('men seni ') or len(t.split()) != 6:
        errors.append(f'{tag}: {t}')
    for c in 'mak':
        key(c)
    shot(f'{tag}-6-yozyapti')
    sh(f'input tap {int(22 * D)} {int(top + 22 * D)}')
    shot(f'{tag}-7-asboblar')
    sh(f'input tap {int(22 * D)} {int(top + 22 * D)}')
    sh(f'input tap {int(.7 * unit)} {y(3)}')
    shot(f'{tag}-8-belgilar')
    sh(f'input tap {int(.7 * unit)} {y(3)}')
    time.sleep(1)
    sh(f'input tap {int(2 * unit)} {y(3)}')
    shot(f'{tag}-9-emoji')
    sh('input keyevent 4')
    sh(f'am start -n {PKG}/{CLS}SettingsActivity')
    time.sleep(3)
    shot(f'{tag}-a-sozlama')
    sh(f'input swipe {W // 2} 2000 {W // 2} 700 500')
    shot(f'{tag}-b-sozlama')
    sh(f'am start -n {PKG}/{CLS}LayoutEditorActivity')
    time.sleep(3)
    shot(f'{tag}-c-harflar')


tag = os.environ.get('REJIM', 'kun')
sh('cmd uimode night ' + ('yes' if tag == 'tun' else 'no'))
time.sleep(2)
run(tag)
sh('input keyevent 3')
time.sleep(1)
sh('input swipe 540 1900 540 400 300')
shot('ikonka')
crash = sh('logcat -d -b crash')
open('rasmlar/crash.txt', 'w').write(crash)
if PKG in crash:
    errors.append('ilova yiqildi')
print('XATOLAR:', errors)
sys.exit(1 if errors else 0)
