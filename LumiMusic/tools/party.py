# A second listener for the walk-through: sits in a room with the app and plays the host, or listens to it.
import sys, os, json, time, hashlib, threading
import paho.mqtt.client as mqtt
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
code, role, secs = sys.argv[1], sys.argv[2], int(sys.argv[3])
key = hashlib.pbkdf2_hmac('sha256', code.encode(), b'lumimusic-dengar-bersama', 60000, 32)
topic = 'lumimusic/' + hashlib.sha256(key + b'\x01').hexdigest()[:32]
L = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789'
host, port = [('broker.hivemq.com', 8884), ('test.mosquitto.org', 8081)][L.index(code[0]) % 2]
def seal(d): n = os.urandom(12); return n + AESGCM(key).encrypt(n, json.dumps(d).encode(), None)
c = mqtt.Client(mqtt.CallbackAPIVersion.VERSION2, transport='websockets'); c.tls_set(); c.ws_set_options(path='/mqtt')
def say(k, **m): c.publish(topic, seal(dict(k=k, id='uji', name='Budi', host=role == 'host', **m)))
def got(cl, u, m):
    d = json.loads(AESGCM(key).decrypt(m.payload[:12], m.payload[12:], None))
    if d['id'] != 'uji': print('DENGAR', d['k'], {k: v for k, v in d.items() if k in ('at', 'on', 'what', 'text', 'shared')}, json.loads(d['song'])['title'] if 'song' in d else '', flush=True)
c.on_message = got; c.on_connect = lambda *a: (c.subscribe(topic), print('PYTHON tersambung', flush=True))
c.connect(host, port); c.loop_start(); time.sleep(3); say('hi'); t0 = time.time()
A = json.dumps(dict(id='5F28ye50-Kc', title='Teh Hijau', artists=[dict(name='Tulus')], length=213.0)); B = json.dumps(dict(id='qrnJL6P-QqQ', title='Jatuh Suka', artists=[dict(name='Tulus')], length=235.0))
while time.time() - t0 < secs:
    t = time.time() - t0
    if role == 'host':
        # one song, then a pause, on again from 40 s, then another song
        if t < 14: say('state', shared=False, song=A, at=t, on=True, speed=1.0, pitch=1.0)
        elif t < 24: say('state', shared=False, song=A, at=14.0, on=False, speed=1.0, pitch=1.0)
        elif t < 36: say('state', shared=False, song=A, at=40 + t - 24, on=True, speed=1.0, pitch=1.0)
        else: say('state', shared=True, song=B, at=t - 36, on=True, speed=1.0, pitch=1.0)
        if int(t) == 6: say('chat', text='Halo dari Budi')
    time.sleep(2)
say('bye'); time.sleep(1)
