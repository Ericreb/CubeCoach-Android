"""Evaluate labeled 3x3 JPEGs in a local copy of jansonsaj/rubiks-cube-images.
Pass the original zip archive as the only argument. No network access or extraction.
Requires Pillow, a little-endian host, and out/stills compiled from stills.cpp.
"""
import sys, io, zipfile, subprocess, pathlib, json
from PIL import Image, ImageOps
z = zipfile.ZipFile(sys.argv[1])
samples = sorted(k for k in z.namelist() if k.lower().endswith(".jpg") and k[:-4]+".json" in z.namelist())
if not samples:
    raise SystemExit("Expected a zip with JPG/JSON pairs")
def frames():
    for path in samples:
        with Image.open(io.BytesIO(z.read(path))) as pic:
            im = ImageOps.exif_transpose(pic).convert('RGB')
            # Fit the full image with letterboxing. Preserve original aspect and orientation.
            im.thumbnail((320,240),Image.Resampling.BILINEAR)
            frame = Image.new("RGBA",(320,240))
            frame.paste(im,((320-im.width)//2,(240-im.height)//2))
            yield frame.tobytes("raw","BGRA")
if '--cache' in sys.argv:
    cache=pathlib.Path('out/photos.raw')
    if not cache.exists(): cache.write_bytes(b''.join(frames()))
    raw=cache.read_bytes()
else:
    raw=b''.join(frames())
output=subprocess.check_output(["out/stills"],input=raw).decode().splitlines()
assert len(samples)==len(output)
ok=found=0
for name,result in zip(samples,output):
    truth=''.join(s[0].upper() for row in json.loads(z.read(name[:-4]+'.json')) for s in row)
    color=result.split()[0]
    found+=int('?' not in color)
    ok+=int(truth==color)
    print(pathlib.Path(name).stem,truth,result)
print('N',len(samples),'grids',found,'all 9 correct',ok,'wrong',found-ok,'abstained',len(samples)-found)
