"""Original, deterministic mallet score and foley driven by timeline.json."""
from pathlib import Path
import array, json, math, random, wave

ROOT = Path(__file__).parent
timeline = json.loads((ROOT / 'timeline.json').read_text())
SR = 48000
N = int(timeline['duration'] * SR)
left = [0.0] * N
right = [0.0] * N
rng = random.Random(40126)

def add(start, duration, signal, gain=1.0, pan=0.0):
    offset = int(start * SR)
    for j in range(min(int(duration * SR), N - offset)):
        t = j / SR
        value = signal(t, j) * gain
        left[offset+j] += value * math.sqrt((1-pan)/2)
        right[offset+j] += value * math.sqrt((1+pan)/2)

def note(midi, start, duration=.75, gain=.15, pan=0):
    f = 440 * 2 ** ((midi - 69) / 12)
    add(start, duration, lambda t,j: (1-math.exp(-t*900))*math.exp(-t*6.5)*
        (math.sin(2*math.pi*f*t) + .26*math.sin(2*math.pi*f*2.01*t)*math.exp(-t*5)), gain, pan)

for i in range(20):
    t = .25 + i*.5
    if 4.65 < t < 5.3 or 7.65 < t < 8.05: continue
    root = [49, 45, 52, 47][min(3, int(t/2.5))]
    add(t, .22, lambda s,j: math.sin(2*math.pi*(48*s + 48*.035*(1-math.exp(-s/.035))))*math.exp(-s*23)*(1-math.exp(-s*800)), .22)
    note(root, t, .45, .11)
    if i % 2:
        add(t, .065, lambda s,j: (rng.random()*2-1)*math.exp(-s*70)*(1-math.exp(-s*1800)), .035, .12)

melody = [73,80,76,80, 69,76,73,76, 76,83,80,83, 71,78,75,78]
for i, pitch in enumerate(melody):
    t = .4 + i*.5
    if 4.65 < t < 5.3 or 7.65 < t < 8.05: continue
    note(pitch, t, .8, .18, -.18 if i%2 else .18)

for event in timeline['events']:
    t, kind = event['time'], event['kind']
    if kind == 'swipe':
        add(t, .24, lambda s,j: (rng.random()*2-1)*math.sin(math.pi*s/.24)**2*.4, .15, -.12)
    elif kind == 'click':
        note(88, t, .16, .2)
        add(t, .04, lambda s,j: (rng.random()*2-1)*math.exp(-s*130), .08)
    elif kind == 'expand':
        for j, pitch in enumerate([73,76,80,85]): note(pitch,t+j*.045,.7,.14,j*.08-.12)
    else:
        for j,pitch in enumerate([49,61,68,73,80]): note(pitch,t+j*.018,1.3,.14)

for i in range(N):
    t=i/SR
    fade = min(1,t/.015,max(0,(10-t)/.28))
    if 4.78<t<5.0: fade *= .22
    if 7.78<t<8.0: fade *= .25
    left[i]*=fade;right[i]*=fade
peak = max(max(map(abs,left)),max(map(abs,right)),.001)
scale = .71 / peak
pcm = array.array('h')
for a,b in zip(left,right): pcm.extend([int(a*scale*32767),int(b*scale*32767)])
with wave.open(str(ROOT/'score.wav'),'wb') as out:
    out.setnchannels(2);out.setsampwidth(2);out.setframerate(SR);out.writeframes(pcm.tobytes())
print('Original score.wav generated from timeline.json')
