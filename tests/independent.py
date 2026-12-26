"""Optional black-box check using the independent move tables from kociemba 1.2.1.
Build out/puzzle with tests/run.sh first. kociemba is only a host test dependency.
"""
from kociemba.pykociemba.cubiecube import CubieCube, moveCube
import random, subprocess

def read_facelets(cube,n):
    s=cube.toFaceCube().to_String()
    if n==3:
        return s
    return ''.join(s[9*i+j] for i in range(6) for j in (0,2,6,8))

def apply(cube,m):
    for _ in range(1+m%3):
        cube.multiply(moveCube[m//3])

rng=random.Random(573)
samples=[]
for n in [2,3]:
    for k in range(100):
        c=CubieCube()
        for _ in range(29):
            apply(c,rng.randrange(18))
        samples.append((n,c))
inputs=''.join(read_facelets(c,n)+'\n' for n,c in samples)
results=subprocess.check_output(['out/puzzle','read'],input=inputs,text=True).splitlines()
assert len(results)==len(samples)
for (n,c),line in zip(samples,results):
    for m in map(int,line.split()):
        apply(c,m)
    s=read_facelets(c,n)
    assert all(len(set(s[i:i+n*n]))==1 for i in range(0,len(s),n*n)), (s,line)
print('PASS reference-generated and reference-replayed states, 100 per order')
