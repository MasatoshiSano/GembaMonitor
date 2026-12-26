"""Deterministic camera-like signal tower pictures for controlled image validation."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter
import math
import random

OUT = Path(__file__).parent / "fixtures"
WIDTH, HEIGHT = 960, 540
CENTERS = (220, 480, 740)
TOWERS = (("red", "yellow", "green"), ("blue", "white", "blue"),
          ("red", "yellow", "green", "blue", "white"))
RGB = {"red": (245, 27, 18), "yellow": (255, 183, 18), "green": (34, 232, 84),
       "blue": (20, 111, 255), "white": (242, 242, 236)}
OFF = tuple(tuple(0 for _ in tower) for tower in TOWERS)
ON = tuple(tuple(1 for _ in tower) for tower in TOWERS)
STEADY = ((1, 0, 0), (0, 1, 1), (1, 0, 1, 0, 1))
BLINK_A = ((0, 1, 0), (1, 0, 0), (0, 0, 1, 0, 0))
BLINK_B = ((1, 1, 0), (1, 1, 1), (1, 0, 1, 1, 0))

def rgb_clipped(values):
    return tuple(max(0, min(255, round(v))) for v in values)

def render(name, states, ambient, seed):
    rng = random.Random(seed)
    bg = Image.new("RGB", (WIDTH, HEIGHT))
    px = bg.load()
    for y in range(HEIGHT):
        for x in range(WIDTH):
            glow = 14 * math.cos((x - 480) / 400) + 14 * y / HEIGHT
            base = ambient * .53 + glow + rng.gauss(0, 2.0)
            px[x, y] = rgb_clipped((base*.89, base, base*1.09))
    d = ImageDraw.Draw(bg)
    for x in (40, 350, 610, 920):
        d.rectangle((x, 0, x+16, HEIGHT), fill=rgb_clipped((ambient*.35,)*3))
        d.line((x+2, 0, x+2, HEIGHT), fill=rgb_clipped((ambient*.72,)*3), width=2)
    d.rectangle((0, 464, WIDTH, HEIGHT), fill=rgb_clipped((ambient*.57,ambient*.60,ambient*.62)))
    d.line((0, 464, WIDTH, 464), fill=rgb_clipped((ambient*.86,)*3), width=4)
    for machine, (cx, colors, lamps) in enumerate(zip(CENTERS,TOWERS,states)):
        first_y = 110
        last_y = first_y + 64*(len(colors)-1)
        d.rounded_rectangle((cx-71,first_y-42,cx+72,last_y+43), radius=20, fill=(18,24,29))
        d.rounded_rectangle((cx-67,first_y-39,cx+67,last_y+39), radius=18, fill=(40,44,46))
        d.rectangle((cx-18,last_y+42,cx+18,463), fill=(42,48,52))
        d.rectangle((cx-13,last_y+42,cx-6,463), fill=(81,86,90))
        d.rounded_rectangle((cx-71,first_y-43,cx+71,first_y-29), radius=5, fill=(29,34,38))
        d.rounded_rectangle((cx-71,last_y+29,cx+71,last_y+43), radius=5, fill=(29,34,38))
        for i,(color,on) in enumerate(zip(colors,lamps)):
            y = first_y + i*64
            d.rounded_rectangle((cx-62,y-28,cx+62,y+28),radius=8,fill=(10,14,18))
            lamp=Image.new("RGB",(116,50))
            lp=lamp.load()
            hue=RGB[color]
            for ly in range(50):
                for lx in range(116):
                    u=abs(lx-57.5)/58
                    v=abs(ly-24.5)/25
                    lens=(.64+.36*(1-u*u))*(.79+.21*(1-v*v))
                    ridges=(.92 if lx%8 in (0,1) else 1.0)
                    reflection=ambient*.24*(.5+.5*(1-u))*(1.2 if 6<=ly<=10 else 1)
                    if on:
                        coeff=(.84+.0005*ambient)*lens*ridges
                        values=[channel*coeff + 40*lens+reflection*.2 for channel in hue]
                    else:
                        coeff=(.11+.0006*ambient)*lens*ridges
                        values=[channel*coeff+reflection+8 for channel in hue]
                    noise=rng.gauss(0,2.4)
                    lp[lx,ly]=rgb_clipped([channel+noise for channel in values])
            bg.paste(lamp,(cx-58,y-25))
            d.line((cx-54,y-24,cx+54,y-24),fill=(108,112,117),width=1)
            d.line((cx-54,y+24,cx+54,y+24),fill=(7,10,12),width=2)
        d.rounded_rectangle((cx-49,469,cx+49,502),radius=4,fill=(20,24,28))
        d.text((cx-28,479),f"TOWER {machine+1}",fill=(224,227,230))
    bg=bg.filter(ImageFilter.GaussianBlur(.45))
    bg.save(OUT/f"{name}.png", optimize=True)
    return bg

def main():
    OUT.mkdir(exist_ok=True)
    for illumination,ambient,seed in (("morning",125,100),("day",194,200),("night",45,300)):
        render(illumination+"_off",OFF,ambient,seed)
        render(illumination+"_on",ON,ambient,seed+1)
    render("held_steady",STEADY,153,400)
    render("blink_a",BLINK_A,78,501)
    preview=render("blink_b",BLINK_B,78,502)
    preview.save(OUT/"preview.png")

if __name__=="__main__":
    main()