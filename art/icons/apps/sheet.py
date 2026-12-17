import sys, pathlib, importlib, io
sys.path.insert(0, str(pathlib.Path(__file__).parent)); import pen, cairosvg
from PIL import Image
for m in sys.argv[2:]: importlib.import_module(m)
n = list(pen.ICONS); W = 7; S = 200; im = Image.new('RGB', (W * (S + 6), ((len(n) + W - 1) // W) * (S + 6)))
for i, k in enumerate(n): im.paste(Image.open(io.BytesIO(cairosvg.svg2png(bytestring=pen.draw(k).encode(), output_width=S))).convert('RGB'), (i % W * (S + 6), i // W * (S + 6)))
im.save(sys.argv[1]); print(len(n), n)
