"""Author the light traveler's poses in ticks and solve two-link legs at each ground pose."""
import json
from math import acos, atan2, degrees, hypot
from pathlib import Path

path = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/giaction/animations/player/common.animation.json'
prefix = 'animation.player.common.light_'
raw = path.read_text(encoding='utf8')
base = raw.split(',\n    "' + prefix)[0].removesuffix('\n  }\n}\n')
clips = {}

# torso yaw, lean, roll, sword shoulder xyz, counter-arm x and spread, hip drop and drift
guard = (12, 4, 0, -16, 12, 10, -18, 12, .5, 0)
low = (-29, 13, -7, -38, -28, 12, 17, 36, 1.3, -.6)
high = (32, -5, 5, -128, 29, 30, -44, 32, 1, .3)
cross = (-37, 15, -6, -81, -37, 15, 27, 46, 1.6, -.9)
crown = (29, -9, 8, -162, 16, 23, -57, 39, .9, .2)
rest = (0, 0, 0, 0, 0, 5, 0, 5, 0, 0)
coil = (64, 9, 13, -144, 35, 43, -70, 38, 2, 1)
snap = (1, 17, -5, -96, 6, 18, 12, 64, 2.3, -1)
finish = (-61, 27, -15, -27, -52, 16, 41, 61, 2.6, -1.5)
reverse = (59, -10, 11, -145, 45, 38, -69, 53, 1.4, .6)
plunge = (9, 27, 8, -21, 16, 13, -150, 60, 0, 0)

def pose(params, air=False):
    yaw, lean, roll, ax, ay, az, lx, spread, drop, drift = params
    data = {'torso':[lean,yaw,roll], 'head':[-lean*.7,-yaw*.72,-roll*.65],
            'right_arm':[ax,ay,az], 'left_arm':[lx,-yaw*.3,-spread]}
    for side, sign in [('left',1),('right',-1)]:
        # Left foot leads. Translate the hips but keep both soles on the ground.
        z = -sign*min(2,drop*3)-drift
        h = 12-drop
        half = degrees(acos(min(1,hypot(h,z)/12)))
        thigh = degrees(atan2(z,h))-half
        if air:
            thigh,half = (-65,39) if sign==1 else (-12,24)
        data[side+'_leg'] = [thigh,0,-sign*min(9,drop*6)]
        data[side+'_knee'] = [2*half,0,0]
    return data, [0,-drop,drift]

# Carry velocity through the blade's pass instead of easing to a stop mid-cut.
strike = {'hit_1': (4,6), 'hit_2': (3,5), 'hit_3': (5,), 'hit_4': (4,6),
          'hit_5': (10,12), 'charged': (5,6,8,10)}

def clip(name, frames, loop=False):
    tracks = {}
    for tick, params in frames:
        bones, hip = pose(params, name in ('plunge_start','plunge_loop') or (name=='plunge_land' and tick==0))
        for bone, vector in dict(bones,root=hip).items():
            key = 'position' if bone=='root' else 'rotation'
            track = tracks.setdefault(bone,{key:{}})[key]
            values = [round(v,3) for v in vector]
            ease = 'linear' if tick in strike.get(name, ()) else 'easeInOutSine'
            track[str(tick/20)] = values if tick==0 else {'vector':values,'easing':ease}
    clips[prefix+name] = {'loop':loop,'animation_length':frames[-1][0]/20,'bones':tracks}

clip('hit_1',[(0,guard),(2,coil),(4,snap),(6,finish),(9,low),(13,(-18,9,-3,-25,-17,11,8,22,.7,0)),(19,low)])
clip('hit_2',[(0,low),(1,finish),(3,(-4,6,-3,-86,0,25,13,65,1.9,-.8)),(5,reverse),(10,high),(15,(21,2,1,-91,24,28,-33,25,.7,0)),(20,high)])
clip('hit_3',[(0,high),(3,(62,4,14,-68,64,68,-83,16,2.4,1.7)),(5,(-19,23,-7,-110,15,7,42,51,2.8,-2.2)),(7,(-48,24,-9,-104,-29,12,40,61,2.6,-1.7)),(11,cross),(16,low),(21,cross)])
clip('hit_4',[(0,cross),(2,(-80,10,-4,-85,-39,30,43,71,2.8,-1)),(4,(2,8,1,-88,4,36,-38,65,1.7,0)),(6,(68,6,5,-92,42,39,-57,45,1.6,.4)),(12,crown),(17,high),(23,crown)])
clip('hit_5',[(0,crown),(5,(59,6,9,-102,44,48,-86,25,2.1,1)),(8,(82,12,5,-91,61,40,-93,22,3,1.3)),(10,(1,12,0,-88,2,31,11,70,2.8,-1)),(12,(-76,16,-5,-84,-52,29,56,79,3.4,-1.7)),(17,finish),(23,low),(28,guard),(33,rest)])
clip('charged',[(0,guard),(3,(72,22,19,-103,56,52,-86,34,3,1.6)),(5,snap),(6,(-70,13,-9,-56,-45,32,22,74,3,-1)),(8,(0,8,2,-92,0,32,-15,67,2.1,0)),(10,reverse),(17,high),(22,(41,12,7,-47,61,69,-40,28,1.3,.5)),(27,guard),(32,rest)])
clip('plunge_start',[(0,guard),(2,(40,4,-14,-129,43,41,-89,54,0,0)),(4,(24,17,-5,-68,32,18,-131,61,0,0)),(6,plunge)])
clip('plunge_loop',[(0,plunge),(4,(4,34,4,-31,21,10,-159,68,0,0)),(8,plunge)],True)
clip('plunge_land',[(0,plunge),(2,(-23,50,-17,-51,-14,15,48,75,5.3,-2)),(5,(-32,39,-13,-46,-25,19,33,62,4,-1)),(9,(-21,44,-9,-48,-17,15,25,54,4.3,-1.3)),(15,low),(22,guard),(28,rest)])
parts = [json.dumps(k)+': '+json.dumps(v,ensure_ascii=False, separators=(',',':')) for k,v in clips.items()]
out = base + ',\n    ' + ',\n    '.join(parts) + '\n  }\n}\n'
assert len(json.loads(out)['animations']) == 31
path.write_text(out,encoding='utf8',newline='\n')
