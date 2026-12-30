"""Genera el banner y los iconos a partir de carrusel-noche.jpg. Uso: python art/logo.py (necesita Pillow).
Foto: "Carousel Ride Rathaus", Wikimedia Commons, CC0.
https://commons.wikimedia.org/wiki/File:Carousel_Ride_Rathaus.jpg"""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ART = Path(__file__).parent
RES = ART.parent / 'app/src/main/res'
NIGHT = (10, 10, 18)
photo = Image.open(ART / 'carrusel-noche.jpg').convert('RGB')


def place(width, x, y, size):
    p = photo.resize((width, round(photo.height * width / photo.width)), Image.LANCZOS)
    out = Image.new('RGB', size, NIGHT)
    out.paste(p, (x, y))
    return out


banner = place(700, 55, -290, (640, 360))
stops = [(0, 1), (.12, 1), (.38, .6), (.55, 0), (1, 0)]
shade = Image.new('L', (640, 1))
for x in range(640):
    t = x / 639
    for (a, u), (b, v) in zip(stops, stops[1:]):
        if a <= t <= b:
            shade.putpixel((x, 0), round(255 * (u + (v - u) * (t - a) / (b - a))))
            break
banner = Image.composite(Image.new('RGB', banner.size, NIGHT), banner, shade.resize(banner.size))
ImageDraw.Draw(banner).text((34, 180), 'Carrusel', font=ImageFont.truetype('georgiab.ttf', 56), fill='white', anchor='lm')
banner.save(RES / 'drawable-xhdpi/banner.png', optimize=True)

icon = place(1040, -316, -392, (576, 576))
for name, px in {'mdpi': 48, 'hdpi': 72, 'xhdpi': 96, 'xxhdpi': 144, 'xxxhdpi': 192}.items():
    icon.resize((px, px), Image.LANCZOS).save(RES / f'mipmap-{name}/ic_launcher.png', optimize=True)
