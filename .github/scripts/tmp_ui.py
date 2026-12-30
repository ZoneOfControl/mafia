import subprocess, re, time, glob, os, sys
import xml.etree.ElementTree as ET
os.makedirs('shots', exist_ok=True)
def adb(*a, **k): return subprocess.run(['adb', *a], capture_output=True, **k).stdout
def dump():
    for _ in range(4):
        adb('shell', 'uiautomator dump /sdcard/u.xml')
        x = adb('exec-out', 'cat', '/sdcard/u.xml').decode('utf8', 'ignore')
        try: return list(ET.fromstring(x).iter('node'))
        except ET.ParseError: time.sleep(1)
    return []
def label(n): return (n.get('text') or '') + '|' + (n.get('content-desc') or '')
def mid(n):
    a = list(map(int, re.findall(r'\d+', n.get('bounds')))); return (a[0]+a[2])//2, (a[1]+a[3])//2
def tap(s, nodes=None):
    for n in nodes or dump():
        if s in label(n):
            x, y = mid(n); adb('shell', f'input tap {x} {y}'); time.sleep(1.5); return True
    return False
n = 0
def shot(name):
    global n; n += 1
    open(f'shots/{n:02}-{name}.png', 'wb').write(adb('exec-out', 'screencap', '-p'))
bad = []
def check(name, ok):
    print('OK ' if ok else 'BAD', name, flush=True); shot(re.sub(r'\W+', '_', name))
    if not ok: bad.append(name)
def has(s): return any(s in label(x) for x in dump())
def find(s):
    w, h = map(int, re.findall(r'\d+', adb('shell', 'wm size').decode())[:2])
    d = dump(); r = list(map(int, re.findall(r'\d+', d[0].get('bounds')))) if d else [0, 0, w, h]
    for _ in range(12):
        if any(s in label(x) for x in dump()): return True
        adb('shell', f'input swipe {r[2]//4} {int(r[3]*.7)} {r[2]//4} {int(r[3]*.35)} 400'); time.sleep(.8)
    return False
adb('install', '-r', glob.glob('composeApp/build/outputs/apk/debug/*.apk')[0])
adb('logcat', '-c')
start = lambda: (adb('shell', 'monkey -p ua.mafia.game -c android.intent.category.LAUNCHER 1'), time.sleep(8))
start(); check('підказки', has('Пропустити')); tap('Пропустити')
check('головний екран', has('Створити кімнату'))
tap('Створити кімнату'); check('без імені є пояснення', has('Спершу введи')); tap('Зрозуміло')
for b, sign in [('Налаштування', 'Готово'), ('Правила й ролі', 'Дон'), ('Відгук і ідеї', 'Telegram')]:
    find(b); tap(b); check('відкрилось ' + b, has(sign))
    if 'Відгук' in b: tap('Telegram'); check('порожній відгук', has('Спершу напиши')); tap('Закрити')
    else: adb('shell', 'input keyevent 4'); time.sleep(1)
find('Запросити друзів'); tap('Запросити друзів'); time.sleep(2); shot('поділитися'); adb('shell', 'input keyevent 4'); time.sleep(1); start()
find('Конфіденційність'); tap('Конфіденційність'); time.sleep(4); shot('браузер')
adb('shell', 'am force-stop ua.mafia.game'); start()
d = [x for x in dump() if x.get('class', '').endswith('EditText')]
x, y = mid(d[0]); adb('shell', f'input tap {x} {y}'); time.sleep(1); adb('shell', 'input text Test'); adb('shell', 'input keyevent 4'); time.sleep(1)
tap('Створити кімнату'); tap('Погоджуюсь'); time.sleep(7); check('кімната', has('Гравці'))
find('Відкрити 3'); tap('Відкрити 3'); check('кнопка покупки відповідає', has('Google Play ще') or not has('Гравці'))
time.sleep(4)
find('Почати гру'); tap('Почати гру'); check('пояснення про гравців', has('Недостатньо гравців'))
tap('Зіграти з ботами'); check('пояснення гри з ботами', has('Голосування'))
[adb('shell', 'input tap %d %d' % mid(x)) for x in dump() if label(x).strip('|') == 'Почати']
time.sleep(2); check('партія з ботами', has('Ніч 1') and has('Що робити зараз'))
end = time.time() + 420; over = False; seen = set()
while time.time() < end:
    d = dump(); assert_tip = any('Що робити зараз' in label(x) for x in d); t = ' '.join(label(x) for x in d)
    if 'Гра закінчена' in t: over = True; break
    ph = next((p for p in ('Друге голосування', 'Голосування · день', 'Ніч', 'День', 'Захист') if p in t), '')
    if ph and ph not in seen: seen.add(ph); shot(ph)
    if 'Готовий(а) до' in t: tap('Готовий(а) до', d)
    elif 'Кого вигнати' in t or 'Друге голосування' in t:
        find('Утриматись'); tap('Утриматись')
    time.sleep(2)
check('партія дійшла до кінця', over)
find('Зіграти ще'); tap('Зіграти ще'); check('нова партія', has('Ніч 1'))
log = adb('logcat', '-d').decode('utf8', 'ignore')
crash = [l for l in log.splitlines() if 'FATAL EXCEPTION' in l or 'ANR in ua.mafia' in l]
i = log.find('FATAL EXCEPTION'); print(log[i:i+2500] if i >= 0 else 'без падінь')
check('без падінь', not crash)
print('ПОМИЛКИ:', bad); sys.exit(1 if bad else 0)
