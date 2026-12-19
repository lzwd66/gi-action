"""GeckoLib tracks in ticks, one tick reserved for the entry blend."""
from pathlib import Path
from math import acos, atan2, degrees, hypot
import json

output = Path(__file__).resolve().parents[3] / "src/main/resources/assets/giaction/animations/characters/traveler_light/skills.animation.json"
output.parent.mkdir(parents=True, exist_ok=True)
clips = {}

# Torso pitch/yaw/roll, main shoulder, off shoulder, hip drop and travel (model pixels).
rest = (0,0,0, 0,0,5, 0,0,-5, 0,0)
draw = (12,24,4, -65,-35,7, -70,38,-8, 1.6,.6)
spread = (-10,-8,-4, -102,42,60, -105,-45,-58, .55,-.3)
open_sky = (-16,10,4, -158,19,26, -151,-18,-29, .35,0)
gather = (6,36,9, -123,14,27, -87,-19,-34, 1.5,.5)
coil = (14,73,8, -92,35,32, -78,-39,-26, 2.8,1.2)
cut = (10,0,-3, -90,4,17, 18,-8,-61, 2.1,-.9)
finish = (21,-68,-10, -78,-39,22, 38,24,-57, 3,-1.4)

def clip(name, frames):
    bones = {}
    for tick, pose in frames:
        pitch,yaw,roll,*_,drop,drift = pose
        keys = dict(root=[0,-drop,drift], torso=pose[:3], head=[-.6*pitch,-.74*yaw,-.65*roll],
                    right_arm=pose[3:6], left_arm=pose[6:9])
        for leg, sign in (("right",-1),("left",1)):
            h,z = 12-drop, -sign*min(2,drop*3)-drift
            bend = degrees(acos(min(1,hypot(h,z)/12)))
            keys[leg+"_leg"] = [degrees(atan2(z,h))-bend,0,-sign*min(8,drop*5)]
            keys[leg+"_knee"] = [2*bend,0,0]
        for bone, vector in keys.items():
            channel = "position" if bone=="root" else "rotation"
            track = bones.setdefault(bone,{channel:{}})[channel]
            ease = "linear" if tick in (38,39,40) and name=="slash" else "easeInOutSine"
            values = [round(x,3) for x in vector]
            track[str(tick/20)] = values if tick==0 else dict(vector=values,easing=ease)
    clips["animation.player.common.traveler_light."+name] = dict(loop=False,animation_length=frames[-1][0]/20,bones=bones)

clip("skill",[(0,draw),(1,(17,29,7,-87,-53,2,-76,44,-5,2,.9)),(3,spread),
              (5,(-4,-18,-5,-68,35,74,-70,-36,-68,1.4,-.6)),
              (8,(4,-12,-3,-27,16,33,-29,-12,-38,.7,-.2)),(12,rest)])
channel = [(0,draw),(4,(14,32,6,-97,-31,6,-91,39,-7,2.4,.9)),(9,open_sky),
           (14,(-9,4,1,-132,27,35,-139,-24,-39,.85,-.4)),
           (21,(-14,13,6,-154,20,23,-125,-32,-49,.45,0))]
clip("rain",channel+[(29,(-10,-10,-4,-125,32,48,-155,-14,-24,.75,.1)),
                     (36,open_sky),(39,spread),(42,(9,-9,1,-36,28,42,-43,-32,-36,1.6,-.4)),(45,rest)])
clip("slash",channel+[(26,gather),(32,(6,58,8,-120,36,28,-94,-29,-30,2,.9)),
                      (36,coil),(38,(12,46,3,-89,25,24,-39,-11,-43,2.5,.3)),
                      (39,cut),(40,(14,-45,-8,-87,-25,18,37,15,-67,2.7,-1.3)),
                      (42,finish),(45,(15,-49,-8,-52,-34,18,22,14,-42,2,-.9)),
                      (48,(4,-15,-3,-17,-15,9,5,6,-15,.55,-.2)),(50,rest)])
output.write_text(json.dumps(dict(animations=clips),indent=2)+"\n",encoding="utf8")
