"""Original 150 BPM beat, disk spin, transients and swipe foley."""
from pathlib import Path
import array,json,math,random,wave
ROOT=Path(__file__).parent
TL=json.loads((ROOT/'timeline.json').read_text())
SR=48000;N=int(TL['duration']*SR);L=[0.0]*N;R=[0.0]*N;rng=random.Random(8826)
def add(start,dur,fn,gain=1,pan=0):
 o=int(start*SR)
 for i in range(max(0,min(int(dur*SR),N-o))):
  v=fn(i/SR,i)*gain
  L[o+i]+=v*math.sqrt((1-pan)/2);R[o+i]+=v*math.sqrt((1+pan)/2)
def osc(midi,start,dur=.18,gain=.2,pan=0):
 f=440*2**((midi-69)/12)
 add(start,dur,lambda t,i:(1-math.exp(-t*900))*math.exp(-t*16)*(math.sin(2*math.pi*f*t)+.22*math.sin(2*math.pi*f*2*t)),gain,pan)
def kick(t,g=.5):
 add(t,.24,lambda s,i:math.sin(2*math.pi*(45*s+55*.035*(1-math.exp(-s/.035))))*math.exp(-s*19)*(1-math.exp(-s*1300)),g)
for n in range(25):
 t=n*.4
 if 1.04<t<1.2 or 8.12<t<8.4:continue
 kick(t,.48 if n%4==0 else .34)
 if n%2:
  add(t,.12,lambda s,i:((rng.random()*2-1)*.8+math.sin(2*math.pi*190*s)*.2)*math.exp(-s*33)*(1-math.exp(-s*1800)),.24)
 root=[38,38,41,36][min(3,n//7)]
 osc(root,t+.015,.22,.22)
 if n>5:osc(root+12+(7 if n%3==0 else 0),t+.2,.13,.14,-.12 if n%2 else .12)
for n in range(80):
 t=.1+n*.1
 if t>=9.8 or 1.04<t<1.2 or 8.12<t<8.4:continue
 add(t,.035,lambda s,i:(rng.random()*2-1)*math.exp(-s*140)*(1-math.exp(-s*2100)),.06 if n%4 else .1,(-1 if n%2 else 1)*.28)
for k in TL['events']:
 t,kind=k['time'],k['kind']
 if kind=='spin':
  add(t,1.05,lambda s,i:math.sin(2*math.pi*(100*s+460*s*s))*(.15+.85*s)*math.sin(math.pi*s/1.05),.08)
 elif kind=='file':
  osc(78+int(t*5)%5,t,.075,.23);add(t,.025,lambda s,i:(rng.random()*2-1)*math.exp(-s*170),.12)
 elif kind=='swipe':
  add(t-.035,.17,lambda s,i:(rng.random()*2-1)*math.sin(math.pi*s/.17)**2,.15,(-.25 if int(t*10)%2 else .25));osc(78,t,.12,.1)
 elif kind in ('impact','expand','stamp'):
  kick(t,.65);add(t,.075,lambda s,i:(rng.random()*2-1)*math.exp(-s*65)*(1-math.exp(-s*2500)),.23)
  for j,m in enumerate([50,57,62,69]):osc(m,t+j*.016,.35,.13)
 elif kind=='resolve':
  kick(t,.6)
  for j,m in enumerate([38,50,57,62,69,74]):osc(m,t+j*.018,.55,.14)
for i in range(N):
 t=i/SR;v=min(1,t/.025,max(0,(10-t)/.22))
 if 1.06<t<1.2 or 8.16<t<8.4:v*=.08
 L[i]*=v;R[i]*=v
peak=max(max(map(abs,L)),max(map(abs,R)),.001);scale=.72/peak;data=array.array('h')
for l,r in zip(L,R):data.extend([int(l*scale*32767),int(r*scale*32767)])
with wave.open(str(ROOT/'score.wav'),'wb') as w:w.setnchannels(2);w.setsampwidth(2);w.setframerate(SR);w.writeframes(data.tobytes())
print('150 BPM flash score generated')
