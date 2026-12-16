"""Offline inspection of the exact AGSL program embedded in the Android app.

Dependencies for this optional desktop tool only: numpy, skia-python 144.1 and
ffmpeg with libx264. No UI screenshots or device data are used as input.
"""

import argparse
import math
from pathlib import Path
import subprocess

import numpy as np
import skia as sk

ROOT = Path(__file__).resolve().parents[1]
APP = ROOT / "app/src/main"
PROGRAM = (APP / "java/pl/hibanax/luma/GlassOptics.kt").read_text(encoding="utf-8")
EFFECT = sk.RuntimeEffect.MakeForShader(PROGRAM.split("private const val OPTICS =")[1].split('"""')[1])
FONT = sk.Typeface.MakeFromFile(str(APP / "res/font/inter.ttf"))
WIDTH, HEIGHT, FPS = 1280, 720, 30
NAVY = 0xff161827
PAPER = 0xfff6f6fb
VIOLET = 0xff6742b4


def ink(color):
    return sk.Paint(Color=color, AntiAlias=True)


def label(canvas, x, y, message, px, color=NAVY, strong=False):
    font = sk.Font(FONT, px)
    font.setEmbolden(strong)
    canvas.drawString(message, x, y, font, ink(color))


def background(grid):
    """Fixed stripes or checks show displacements even if the material is still."""
    sheet = sk.Surface(WIDTH, HEIGHT)
    c = sheet.getCanvas()
    c.clear(PAPER)
    label(c, 64, 64, "LUMA    /    0.4.0", 22, VIOLET, True)
    label(c, 913, 64, "PRÓBA SZKŁA     /     SKIA", 22)
    title = "Łączenie i rozdzielanie soczewek" if grid else "Załamanie światła i ruch refleksu"
    label(c, 62, 138, title, 46, strong=True)
    view = sk.Rect.MakeXYWH(60, 184, 1160, 364)
    c.save()
    c.clipRRect(sk.RRect.MakeRectXY(view, 50, 50), True)
    if grid:
        for i in range(-1, 23):
            for j in range(-1, 8):
                color = 0xff31426d if (i+j) % 2 else 0xffeef0ff
                c.drawRect(sk.Rect.MakeXYWH(48 + 54*i, 177 + 54*j, 54, 54), ink(color))
    else:
        paint = ink(NAVY)
        paint.setShader(sk.GradientShader.MakeLinear(
            [(100, 510), (1210, 260)],
            [0xff332d47, 0xff8d7b74, 0xffe6d7c6, 0xfff7f4ed, 0xffaea8bd]))
        c.drawRect(view, paint)
        c.rotate(-22, 640, 366)
        for i in range(-12, 13):
            x = 640+i*62
            bold = i % 3 == 0
            c.drawRect(sk.Rect.MakeXYWH(x-6, -400, 16 if bold else 5, 1500),
                       ink(0xee233356 if bold else 0xe6ffffff))
    c.restore()
    desc = ("Krawędzie tworzą wspólny obrys, kiedy soczewki są blisko siebie." if grid else
            "Obserwuj linie przy obrzeżu soczewki i ich przebieg w środku.")
    label(c, 62, 616, desc, 28)
    label(c, 63, 664, "Symulacja shadera Lumy na danych testowych", 22, 0xff55576e)
    return sheet.makeImageSnapshot()


def setup(image):
    blurred = sk.Surface(WIDTH, HEIGHT)
    paint = sk.Paint(ImageFilter=sk.ImageFilters.Blur(11, 11, sk.TileMode.kClamp))
    blurred.getCanvas().drawImage(image, 0, 0, sk.SamplingOptions(), paint)
    program = sk.RuntimeEffectBuilder(EFFECT)
    for name, texture in [("detail", image), ("diffuse", blurred.makeImageSnapshot())]:
        program.setChild(name, texture.makeShader(samplingOptions=sk.SamplingOptions(sk.FilterMode.kLinear)))
    program.setUniform("screen", [0., 0., 1/WIDTH, 1/HEIGHT])
    program.setUniform("texels", [float(WIDTH), float(HEIGHT)] * 2)
    program.setUniform("stripe", [0., 0., 0., 0.])
    return image, program


def render(scene, phase, grid=False, bend=.86, dispersion=.57):
    image, program = scene
    surface = sk.Surface(WIDTH, HEIGHT)
    c = surface.getCanvas()
    c.drawImage(image, 0, 0)
    # A repeatable input trajectory, independent of the frame time of the host.
    angle = math.tau * phase
    lift = math.sin(angle/2)**2
    radius = 101 + 10*lift
    offset = 275 * math.cos(angle) if grid else 0.
    x = 640 - offset if grid else 640 - 332 * math.cos(angle)
    y = 366 + (0 if grid else 30 * math.sin(2*angle))
    width = radius if grid else 175 + 18*lift
    shoulder = 17*3.1
    program.setUniform("box", [x, float(y), width, radius])
    program.setUniform("edge", [radius, shoulder, bend*shoulder*(.89+.38*lift), 3.1])
    program.setUniform("finish", [.19, 0., .45*(1-.46*lift), dispersion])
    program.setUniform("finger", [x+65*math.sin(angle), y-55*math.cos(angle), lift, 2*offset])
    brush = sk.Paint(Shader=program.makeShader())
    c.drawRect(sk.Rect.MakeLTRB(x-width+min(0.,2*offset), y-radius,
                               x+width+max(0.,2*offset), y+radius), brush)
    return surface.makeImageSnapshot().toarray(colorType=sk.ColorType.kRGBA_8888_ColorType)


def check(scene):
    normal = render(scene, 0., True)
    flat = render(scene, 0., True, bend=0.)
    mono = render(scene, 0., True, dispersion=0.)
    yy, xx = np.ogrid[:HEIGHT, :WIDTH]
    distance = np.hypot(abs(xx+.5-640)-275, yy+.5-366)
    edge = (distance >= 52) & (distance < 101)
    split = np.any(normal != mono, axis=2)
    assert not split[distance < 48].any()
    assert not split[distance > 103].any()
    assert split[edge].sum() > 200
    assert np.count_nonzero(normal[edge] != flat[edge]) > 1200
    assert np.array_equal(flat, render(scene, 0., True, bend=0., dispersion=0.))
    assert np.array_equal(normal, render(scene, 1., True))
    print("Skia • separated edge pixels", int(split[edge].sum()), "• centre differences 0")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--video", type=Path)
    args = parser.parse_args()
    checks = setup(background(True))
    check(checks)
    if args.video:
        cmd = ["ffmpeg", "-v", "error", "-f", "rawvideo", "-pix_fmt", "rgba",
               "-s", f"{WIDTH}x{HEIGHT}", "-r", str(FPS), "-i", "-", "-an",
               "-c:v", "libx264", "-threads", "2", "-crf", "17", "-pix_fmt",
               "yuv420p", "-movflags", "+faststart", str(args.video)]
        with subprocess.Popen(cmd, stdin=subprocess.PIPE) as encoder:
            for grid, scene in [(False, setup(background(False))), (True, checks)]:
                for i in range(5*FPS):
                    encoder.stdin.write(render(scene, i/(5*FPS), grid).tobytes())
        if encoder.returncode:
            raise SystemExit(encoder.returncode)


if __name__ == "__main__":
    main()
