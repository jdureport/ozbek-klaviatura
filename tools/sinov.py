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

    def word(t):
        for c in t:
            if c.isupper():
                sh(f'input tap {int(.75 * unit)} {y(2)}')
                time.sleep(.3)
            key(c.lower())
            time.sleep(.15)

    def clear():
        sh('input keycombination 113 29')
        sh('input keyevent 67')
        time.sleep(.6)

    def text(t):
        # Avto katta harf yoqilgan bölsa, ⇧ bosilsa kiçrayib qoladi: natijaga qarab qayta yoziladi
        word(t)
        if not field()[0].startswith(t[0]):
            clear()
            word(t.lower())

    text('Ötgan kuni çiroyli ğunça oçil')
    shot(f'{tag}-d1')
    print(field()[0])
    clear()
    text('Men seni ')
    shot(f'{tag}-d2')
    clear()
    text('Ertaga körişamiz ')
    shot(f'{tag}-d3')
    print(field()[0])
    sh(f'input tap {int(22 * D)} {int(top + 22 * D)}')
    shot(f'{tag}-d4')
    sh(f'input tap {int(22 * D)} {int(top + 22 * D)}')
    time.sleep(.5)
    sh(f'input tap {int(2 * unit)} {y(3)}')
    shot(f'{tag}-d5')
    sh(f'input tap {int(.7 * unit)} {y(3)}')
    time.sleep(.5)
    for i in range(4):
        sh(f'input swipe {int(4.5 * unit)} {y(3)} {int(7 * unit)} {y(3)} 150')
        shot(f'{tag}-t{i}')
    sh('input keyevent 4')
    sh(f'am start -n {PKG}/{CLS}SettingsActivity')
    time.sleep(3)
    shot(f'{tag}-d6')


tag = os.environ.get('REJIM', 'kun')
sh('cmd uimode night ' + ('yes' if tag == 'tun' else 'no'))
sh('settings put global hide_error_dialogs 1')
sh('settings put system time_12_24 24')
sh('settings put global sysui_demo_allowed 1')
D0 = 'am broadcast -a com.android.systemui.demo -e command '
for c in ['enter', 'clock -e hhmm 0930', 'battery -e level 100 -e plugged false', 'network -e wifi show -e level 4 -e fully true', 'network -e mobile hide', 'notifications -e visible false']:
    sh(D0 + c)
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
