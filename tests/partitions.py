import csv
from pathlib import Path
rows = [list(map(str.strip,r)) for r in csv.reader(Path("firmware/partitions.csv").read_text().splitlines()) if r and not r[0].startswith("#")]
offset=0x9000
slots={}
for name,kind,part,addr,length in rows:
    start, size=int(addr,0),int(length,0)
    assert start==offset and size>0 and size%4096==0 and start%4096==0
    if kind=='app':
        assert start%65536==0
        slots[part]=size
    offset+=size
assert offset==16*1024*1024 and slots=={"ota_0":5242880,"ota_1":5242880}
assert any(r[1:3]==['data','ota'] and int(r[4],0)==8192 for r in rows)
print("PASS 16MiB partition bounds, two aligned 5MiB app slots, 8KiB OTA metadata")
