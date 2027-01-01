#!/usr/bin/env python3
"""Stands in for the AI providers and for GitHub, so everything can be tried without an account.
tiruan.py <port> <folder>: the folder gets one bare repository per name (coba/proyek is made at the start).
The models follow a script: what they do depends on how far their own conversation is, and on words in it."""
import base64, http.server, io, json, os, re, subprocess, sys, threading, time, urllib.parse, zipfile

PORT, ROOT = int(sys.argv[1]), sys.argv[2]
os.makedirs(ROOT, exist_ok=True)
LOCK = threading.RLock()
STATE = {"vars": {}, "secrets": {}, "releases": [], "runs": {}, "dispatch": [], "dry": {}, "asked": []}
LOG = open(os.path.join(ROOT, "tiruan.log"), "a")

def git(repo, *a, data=None, env=None):
    p = subprocess.run(["git", "-C", os.path.join(ROOT, repo + ".git"), *a], input=data, capture_output=True, env={**os.environ, **(env or {})})
    if p.returncode: raise KeyError(p.stderr.decode()[:200])
    return p.stdout
WHO = {k: v for r in ("AUTHOR", "COMMITTER") for k, v in ((f"GIT_{r}_NAME", "uji"), (f"GIT_{r}_EMAIL", "uji@contoh.id"))}
def make(repo, files):
    d = os.path.join(ROOT, repo + ".git")
    if os.path.isdir(d): return
    os.makedirs(d); subprocess.run(["git", "init", "-q", "--bare", "-b", "main", d], check=True); subprocess.run(["git", "-C", d, "config", "uploadpack.allowAnySHA1InWant", "true"])
    rows = "".join(f"100644 blob {git(repo, 'hash-object', '-w', '--stdin', data=v.encode()).decode().strip()}\t{k}\n" for k, v in files.items() if "/" not in k)
    t = git(repo, "mktree", data=rows.encode()).decode().strip()
    git(repo, "update-ref", "refs/heads/main", git(repo, "commit-tree", t, "-m", "awal", env=WHO).decode().strip())
make("coba/proyek", {"README.md": "# Proyek coba\n\nBaris satu\nBaris dua\nBaris tiga\n", "build.txt": "belum\n", ".gitignore": "uji/\nbuild/\n"})

# ---------- the script ----------

def play(who, step, said, tools, last):
    """who: the system text. step: how many times it answered already. said: all that was said to it. Gives (text, [(tool, args)])."""
    lead = "Kamu Ketua" in who or "Ini tugas #" not in who
    if "Ringkas pekerjaan" in who: return "Ringkasan: README ditulis.", []
    if "What color is this picture" in said: return "Red", []
    if "Cari di web:" in said and not tools: return "Temuan dari web. https://contoh.id/sumber", []
    if "baca perangkat" in said.lower() and "lihat_perangkat" in tools:
        at = re.search(r"membaca folder ini di [^:]*: (.+?)\. (?:Hanya|Folder)", who).group(1).split(", ")[0]; sep = "\\" if "\\" in at else "/"
        plan = [("Saya lihat dulu.", [("lihat_perangkat", {"path": at})]), ("", [("baca_perangkat", {"path": at + sep + "catatan-hp.txt"})]), ("", [("baca_perangkat", {"path": at + sep + "lima.rar"})]), ("", [("baca_arsip", {"sumber": at + sep + "empat.rar", "path": "LibarchiveAddingTest.html"})]), ("Isi arsip: " + last[:120] + "\n\n**Selesai membaca.**", [])]
        return plan[min(step, 4)]
    if "tunggu lama" in said.lower() and "tunggu_build" in tools:
        return ("", [("tunggu_build", {})]) if step == 0 else ("Build beres.", [])
    if "LAMPIRAN" in said and "ambil_lampiran" in tools:
        plan = [("", [("ambil_lampiran", {"id": re.search(r"ambil_lampiran id (\w+)", said).group(1)})]), ("", [("perintah", {"command": "cat > /tmp/ukur.sh <<'EOF'\nwc -c .lumi/*.bin; git status --short 2>/dev/null\nexit 3\nEOF\nbash /tmp/ukur.sh"})]), ("Ukurannya: " + last[:200], [])]
        return plan[min(step, 2)]
    if "SALIN" in said and "salin_perangkat" in tools:
        at = re.search(r"membaca folder ini di [^:]*: (.+?)\. (?:Hanya|Folder)", who).group(1).split(", ")[0]
        plan = [("", [("salin_perangkat", {"path": at + "/besar.bin"})]), ("", [("perintah", {"perintah": "sha256sum .lumi/besar.bin"})]), ("Hasil: " + last[:200], [])]
        return plan[min(step, 2)]
    if "ARSIP" in said and "baca_arsip" in tools:
        return ("", [("baca_arsip", {"sumber": re.search(r'sumber "([^"]+)"', said).group(1), "path": "dalam/isi.txt"})]) if step == 0 else ("Di dalamnya: " + last[:80], [])
    if "TANYA" in said or "obrolan biasa" in who:
        if "cuaca" in said and step == 0: return "Saya cek dulu.", [("cari_web", {"kata": "cuaca Jakarta"})]
        return "Jawaban singkat untuk: " + last[:80] + "\n\n```kotlin\nval air = \"biru\"\n```\n\n- butir **satu**\n- butir dua\n\n| Kolom | Isi |\n|---|---|\n| a | 1 |", []
    if not lead:
        if "PELAN" in said and step < 6: return f"Langkah {step}.", [("lihat_folder", {})]
        if "tabrakan" in said:
            if step == 0: return "", [("ganti_teks", {"path": "README.md", "lama": "Baris dua", "baru": "Baris dua dari " + ("A" if "bagian A" in said else "B")})]
            if "<<<<<<<" in said and step < 4: return "Saya satukan.", [("tulis_file", {"path": "README.md", "isi": "# Proyek coba\n\nBaris satu\nBaris dua dari A dan B\nBaris tiga\n"})] if step == 2 else []
            return "Selesai menyunting README.", []
        if "periksa" in said.lower():
            return ("", [("baca_file", {"path": "catatan.md"})]) if step == 0 else ("Sudah diperiksa: catatan.md benar.", [])
        if step == 0: return "Saya tulis catatannya.", [("tulis_file", {"path": "catatan.md", "isi": "# Catatan\n\nDitulis oleh Penulis.\n"})]
        return "catatan.md sudah ditulis dan dibaca ulang.", []
    if "ajukan_rencana" in tools:
        return ("Saya baca dulu proyeknya.", [("lihat_folder", {})]) if step == 0 else ("", [("ajukan_rencana", {"rencana": "## Rencana\n\n1. Penulis menulis `catatan.md`\n2. Pemeriksa memeriksanya\n3. Kirim, tunggu build, lalu rilis 1.0.0"})]) if step == 1 else ("", [])
    if "HALO" in said: return "Halo! Proyeknya siap.", []
    if "TABRAK" in said:
        plan = [("Saya bagi dua.", [("buat_tugas", {"judul": "Sunting A", "rincian": "tabrakan bagian A", "untuk": "Penulis"}), ("buat_tugas", {"judul": "Sunting B", "rincian": "tabrakan bagian B", "untuk": "Pemeriksa"})]), ("", [("tunggu_tugas", {"nomor": [1, 2]})]), ("Keduanya sudah disatukan.", [])]
        return plan[min(step, 2)]
    if "RAHASIA" in said:
        plan = [("", [("tulis_file", {"path": "kunci.txt", "isi": "token = ghp_" + "a1B2" * 10})]), ("", [("kirim", {"pesan": "coba"})]), ("Ditahan, saya hapus.", [("hapus_file", {"path": "kunci.txt"})]), ("Kuncinya tidak jadi dikirim.", [])]
        return plan[min(step, 3)]
    if "IZIN" in said or "izin dulu" in said:
        return ("", [("perintah", {"perintah": "git push --force origin main"})]) if step == 0 or "izin dulu" in last else ("Dijawab: " + last[:60], [])
    if "GAMBAR" in said:
        return ("", [("baca_file", {"path": "logo.png"})]) if step == 0 else ("Gambar itu merah.", [])
    if "MESIN" in said:
        look = "echo SIAPA $(whoami); sudo -n true 2>/dev/null && echo BISA-SUDO; cat /home/*/lumi/* /home/runner/lumi/masuk.json 2>/dev/null | head -c 50; (cat /proc/*/environ | tr '\\0' '\\n' | grep -aE 'KUNCI|LUMI_|OAUTH|GITHUB_TOKEN|ACTIONS_RUNTIME'; ls /home/claude /home/runner) 2>/dev/null; java -version 2>&1 | head -1; node --version; git log --oneline -1; test -w $ANDROID_HOME && echo SDK-OK; test -w /dev/kvm && echo KVM-OK; docker ps >/dev/null 2>&1 && echo DOCKER"
        plan = [("", [("perintah", {"perintah": look})]), ("", [("tulis_file", {"path": "uji-mesin/a.sh", "isi": "echo halo dari skrip\n"})]), ("", [("perintah", {"perintah": "echo tambahan >> uji-mesin/a.sh && mkdir -p uji-mesin/b && echo isi > uji-mesin/b/c.txt && bash uji-mesin/a.sh | head -1"})]), ("", [("ganti_teks", {"path": "uji-mesin/b/c.txt", "lama": "isi", "baru": "diubah"})]), ("", [("kirim", {"pesan": "Uji mesin cloud [skip ci]"})]), ("Mesin siap.", [])]
        return plan[min(step, 5)]
    if "LAMA" in said: return ("", [("perintah", {"perintah": "sleep 60"})]) if step == 0 else ("Sudah.", [])
    base = 2 if "lihat_folder" in said[:0] else 0
    team = "buat_tugas" in tools
    plan = [("Saya bagi pekerjaannya ke tim.", [("buat_tugas", {"judul": "Tulis catatan", "rincian": "Tulis catatan.md berisi judul dan satu kalimat.", "untuk": "Penulis"}), ("buat_tugas", {"judul": "Periksa catatan", "rincian": "Periksa catatan.md.", "untuk": "Pemeriksa", "setelah": [1]})] if team else [("tulis_file", {"path": "catatan.md", "isi": "# Catatan\n"})]),
            ("", [("tunggu_tugas", {"nomor": [1, 2]})] if team else [("lihat_folder", {})]),
            ("Hasil tim bagus. Saya kirim.", [("kirim", {"pesan": "Tambah catatan"})]), ("", [("tunggu_build", {})]),
            ("Build gagal karena build.txt. Saya perbaiki.", [("tulis_file", {"path": "build.txt", "isi": "ok\n"})]), ("", [("kirim", {"pesan": "Perbaiki build"})]), ("", [("tunggu_build", {})]),
            ("Build lolos. Saya rilis.", [("rilis", {"versi": "1.0.0", "judul": "Proyek coba 1.0.0", "catatan": "- Catatan baru", "berkas": ["catatan.md"]})]),
            ("**Selesai.** Catatan ditulis Penulis, diperiksa Pemeriksa, build diperbaiki, dan 1.0.0 dirilis di saluran coba.\n\n- Sudah diuji: build GitHub\n- Belum diuji: di HP sungguhan", [])]
    more = said.count("Sekarang ubah")
    if more: return ("", [("tulis_file", {"path": "README.md", "isi": "# Proyek coba\n\nBaris satu yang baru\n"})]) if "Diganti" not in last else ("README sudah diubah.", [])
    return plan[min(step, len(plan) - 1)]

def texts(c):
    if isinstance(c, str): return c
    out = []
    for p in c or []:
        if isinstance(p, str): out.append(p); continue
        t = p.get("type")
        if t in ("text", "input_text", "output_text"): out.append(p["text"])
        elif t == "tool_result": out.append(texts(p.get("content")))
        elif t in ("image", "image_url", "input_image"): out.append("[ada gambar]")
    return "\n".join(out)

class H(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def log_message(self, *a): pass
    def send(self, code, body=b"", kind="application/json", **h):
        if isinstance(body, (dict, list)): body = json.dumps(body).encode()
        self.send_response(code); self.send_header("Content-Type", kind); self.send_header("Content-Length", str(len(body)))
        for k, v in h.items(): self.send_header(k.replace("_", "-"), v)
        self.end_headers(); self.wfile.write(body)
    def sse(self, events, slow=0.0):
        self.send_response(200); self.send_header("Content-Type", "text/event-stream"); self.send_header("Transfer-Encoding", "chunked"); self.end_headers()
        for name, e in events:
            d = ((f"event: {name}\n" if name else "") + f"data: {e if isinstance(e, str) else json.dumps(e)}\n\n").encode()
            self.wfile.write(f"{len(d):x}\r\n".encode() + d + b"\r\n"); self.wfile.flush()
            if slow: time.sleep(slow)
        self.wfile.write(b"0\r\n\r\n"); self.wfile.flush()
    def go(self):
        n = int(self.headers.get("Content-Length") or 0); raw = self.rfile.read(n) if n else b""
        if self.headers.get("Transfer-Encoding") == "chunked":
            while True:
                k = int(self.rfile.readline().split(b";")[0], 16); raw += self.rfile.read(k); self.rfile.readline()
                if not k: break
        u = urllib.parse.urlparse(self.path); self.q = dict(urllib.parse.parse_qsl(u.query)); path = urllib.parse.unquote(u.path)
        LOG.write(f"{self.command} {path} {len(raw)}\n"); LOG.flush()
        try: body = json.loads(raw) if raw[:1] in (b"{", b"[") else {}
        except ValueError: body = {}
        try:
            if path.startswith("/ai/"): return self.ai(path[3:], body)
            if path.startswith("/uji"): return self.control(path, body)
            with LOCK: return self.hub(self.command, path, body, raw)
        except KeyError as e: self.send(404, {"message": f"Not Found {e}"})
        except BrokenPipeError: pass
    do_GET = do_POST = do_PUT = do_PATCH = do_DELETE = do_HEAD = go

    # ---------- models ----------
    def ai(self, path, b):
        if path.endswith("/models"): return self.send(200, {"data": [{"id": "lumi-besar", "name": "Lumi Besar", "context_length": 200000, "architecture": {"input_modalities": ["text", "image", "file"], "output_modalities": ["text"]}, "supported_parameters": ["reasoning"], "reasoning": {"supported_efforts": ["low", "medium", "high"]}}, {"id": "lumi-kecil", "name": "Lumi Kecil", "context_length": 64000, "architecture": {"input_modalities": ["text"], "output_modalities": ["text"]}, "supported_parameters": ["tools"]}, {"id": "lumi-gambar", "name": "Lumi Gambar", "architecture": {"input_modalities": ["text"], "output_modalities": ["image"]}}]})
        if "count_tokens" in path: return self.send(200, {"input_tokens": 100})
        key = (self.headers.get("Authorization") or self.headers.get("x-api-key") or "").replace("Bearer ", "")
        if key == "salah": return self.send(401, {"error": {"message": "bad key"}})
        if STATE["dry"].get(b.get("model")): return self.send(429, {"error": {"message": "You exceeded your current quota", "code": "insufficient_quota"}})
        msgs = b.get("messages") or b.get("input") or []
        if isinstance(msgs, str): msgs = [{"role": "user", "content": msgs}]
        who = texts(b.get("system") or b.get("instructions") or next((m["content"] for m in msgs if m.get("role") == "system"), ""))
        ai = [m for m in msgs if m.get("role") == "assistant" or m.get("type") == "function_call"]
        if path.endswith("/responses"):
            step, was = 0, None
            for m in msgs:
                k = m.get("role") == "assistant" or m.get("type") in ("function_call", "message", "reasoning")
                if k and not was: step += 1
                was = k
        else: step = len(ai)
        heard = [m for m in msgs if m.get("role") in ("user", "tool") or m.get("type") == "function_call_output"]
        one = lambda m: texts(m.get("content") if "content" in m else m.get("output"))
        said = "\n".join(map(one, heard)); last = one(heard[-1]) if heard else ""
        # only since you last spoke: a new request begins its script anew
        users = [i for i, m in enumerate(msgs) if m.get("role") == "user" and not any(isinstance(p, dict) and p.get("type") == "tool_result" for p in (m.get("content") if isinstance(m.get("content"), list) else [])) and "Gambar dari alat" not in one(m)]
        if users and any(w in one(msgs[users[-1]]) for w in ("tunggu lama", "LAMPIRAN", "SALIN", "PERANGKAT", "Sekarang ubah", "HALO")) and not path.endswith("/responses"):
            new = msgs[users[-1]:]; step = len([m for m in new if m.get("role") == "assistant"]); said = "\n".join(one(m) for m in new if m.get("role") in ("user", "tool"))
        names = []
        for t in b.get("tools") or []:
            for f in t.get("tools") or [t]: names.append((f.get("function") or f).get("name", ""))
        short = {n.replace("mcp__lumi__", ""): n for n in names}
        STATE["asked"].append({"path": path, "model": b.get("model"), "effort": b.get("reasoning_effort") or (b.get("reasoning") or {}).get("effort") or (b.get("output_config") or {}).get("effort"), "step": step, "tools": len(names), "images": json.dumps(b).count("base64,") + json.dumps(b).count('"type": "base64"'), "last": last[:4000], "who": who[:60000]})
        text, calls = play(who, step, said, short, last)
        calls = [(short.get(n, n), a) for n, a in calls if n in short or not names]
        slow = 0.02; pieces = [text[i:i + 12] for i in range(0, len(text), 12)]; ids = [f"c{step}_{i}_{int(time.time() * 1000) % 100000}" for i in range(len(calls))]
        if path.endswith("/messages"):
            ev = [("message_start", {"type": "message_start", "message": {"id": f"msg_{time.time_ns()}", "type": "message", "role": "assistant", "model": b["model"], "content": [], "stop_reason": None, "stop_sequence": None, "usage": {"input_tokens": 50, "output_tokens": 1}}})]
            blocks = []
            if b.get("thinking"): blocks.append(({"type": "thinking", "thinking": "", "signature": ""}, [{"type": "thinking_delta", "thinking": "hmm"}, {"type": "signature_delta", "signature": "ttd"}]))
            if text: blocks.append(({"type": "text", "text": ""}, [{"type": "text_delta", "text": p} for p in pieces]))
            for (n, a), i in zip(calls, ids): blocks.append(({"type": "tool_use", "id": "toolu_" + i, "name": n, "input": {}}, [{"type": "input_json_delta", "partial_json": p} for p in (json.dumps(a)[:9], json.dumps(a)[9:])]))
            for i, (s, ds) in enumerate(blocks): ev += [("content_block_start", {"type": "content_block_start", "index": i, "content_block": s})] + [("content_block_delta", {"type": "content_block_delta", "index": i, "delta": d}) for d in ds] + [("content_block_stop", {"type": "content_block_stop", "index": i})]
            ev += [("message_delta", {"type": "message_delta", "delta": {"stop_reason": "tool_use" if calls else "end_turn", "stop_sequence": None}, "usage": {"output_tokens": 20}}), ("message_stop", {"type": "message_stop"})]
            if not b.get("stream"): return self.send(200, {"id": "m1", "type": "message", "role": "assistant", "model": b["model"], "content": [{"type": "text", "text": text or "ok"}], "stop_reason": "end_turn", "usage": {"input_tokens": 5, "output_tokens": 5}})
            return self.sse(ev, slow)
        if path.endswith("/responses"):
            for m in msgs:
                if m.get("type") == "message" and m.get("role") == "system": return self.send(400, {"error": {"message": "system item"}})
            ns = any(t.get("type") == "namespace" for t in b.get("tools") or [])
            out = [{"type": "reasoning", "id": "r1", "summary": [], "encrypted_content": "xx"}] + ([{"type": "message", "id": "m", "role": "assistant", "status": "completed", "content": [{"type": "output_text", "text": text, "annotations": []}]}] if text else []) + [{"type": "function_call", "id": "f" + i, "call_id": i, "name": n, "arguments": json.dumps(a), "status": "completed", **({"namespace": "lumi"} if ns else {})} for (n, a), i in zip(calls, ids)]
            end = {"id": "resp", "output": out, "usage": {"input_tokens": 50, "output_tokens": 20}}
            if not b.get("stream"): return self.send(200, end)
            return self.sse([("", {"type": "response.output_text.delta", "delta": p}) for p in pieces] + [("", {"type": "response.completed", "response": end})], slow)
        if not b.get("stream"): return self.send(200, {"choices": [{"message": {"role": "assistant", "content": text}, "finish_reason": "stop"}], "usage": {"prompt_tokens": 5, "completion_tokens": 5}})
        ev = [("", {"choices": [{"index": 0, "delta": {"content": p}}]}) for p in pieces]
        for i, ((n, a), d) in enumerate(zip(calls, ids)):
            s = json.dumps(a); ev += [("", {"choices": [{"index": 0, "delta": {"tool_calls": [{"index": i, "id": d, "type": "function", "function": {"name": n, "arguments": s[:7]}}]}}]}), ("", {"choices": [{"index": 0, "delta": {"tool_calls": [{"index": i, "function": {"arguments": s[7:]}}]}}]})]
        ev += [("", {"choices": [{"index": 0, "delta": {}, "finish_reason": "tool_calls" if calls else "stop"}]}), ("", {"choices": [], "usage": {"prompt_tokens": 50, "completion_tokens": 20, "cost": 0.001}}), ("", "[DONE]")]
        self.sse(ev, slow)

    def control(self, path, b):
        if self.command == "POST": STATE["lama"] = b.get("lama", 1.5); STATE["dry"].update(b.get("dry", {})); return self.send(200, {})
        self.send(200, {k: STATE[k] for k in ("vars", "releases", "dispatch", "asked")} | {"secrets": sorted(STATE["secrets"])})

    # ---------- GitHub ----------
    def hub(self, m, path, b, raw):
        me = "http://" + (self.headers.get("Host") or f"127.0.0.1:{PORT}")
        # OpenAI's sign-in
        if path == "/api/accounts/authorize":
            q = self.q; STATE["gpt"] = q; assert q["code_challenge_method"] == "S256" and "chatgpt.tokens.use.direct" in q["scope"]
            return self.send(302, Location=q["redirect_uri"] + "?" + urllib.parse.urlencode({"code": "k1", "state": q["state"], "client_id": "oaiapp_uji" if q["client_id"] == "dynamic_agent_client" else q["client_id"]}))
        if path == "/api/accounts/oauth/token":
            import hashlib
            f = dict(urllib.parse.parse_qsl(raw.decode())); q = STATE["gpt"]
            if f["grant_type"] == "authorization_code" and (base64.urlsafe_b64encode(hashlib.sha256(f["code_verifier"].encode()).digest()).decode().rstrip("=") != q["code_challenge"] or f["client_id"] != "oaiapp_uji" or f["redirect_uri"] != q["redirect_uri"]): return self.send(400, {"error": "invalid_grant"})
            if f["grant_type"] == "refresh_token" and f["refresh_token"] != STATE.get("putar"): return self.send(400, {"error": "invalid_grant"})
            STATE["putar"] = f"segar{time.time_ns()}"; claims = base64.urlsafe_b64encode(json.dumps({"nonce": q["nonce"], "email": "uji@contoh.id"}).encode()).decode().rstrip("=")
            return self.send(200, {"access_token": "akses-chatgpt-uji", "refresh_token": STATE["putar"], "expires_in": 100, "scope": q["scope"], "id_token": f"x.{claims}.y"})
        if path == "/user": return self.send(200, {"login": "coba"}, X_OAuth_Scopes="repo, workflow")
        if path == "/user/repos" and m == "GET": return self.send(200, [self.repo(o + "/" + r[:-4]) for o in sorted(os.listdir(ROOT)) if os.path.isdir(os.path.join(ROOT, o)) for r in sorted(os.listdir(os.path.join(ROOT, o))) if r.endswith(".git")])
        if path == "/user/repos": make("coba/" + b["name"], {"README.md": "# " + b["name"] + "\n"}); return self.send(201, self.repo("coba/" + b["name"]))
        if path.startswith("/upload/"): r = next(x for x in STATE["releases"] if x["id"] == int(path.split("/")[2])); r["assets"].append({"name": self.q["name"], "size": len(raw)}); return self.send(201, {})
        if path.startswith("/blobhost/"): return self.send(200, b"2026-12-31T10:00:00.1234567Z langkah 1\n2026-12-31T10:00:01.1234567Z ##[error]build.txt harus berisi ok\n", "text/plain") if not self.headers.get("Authorization") else self.send(400, {"message": "kunci ikut terkirim"})
        mm = re.match(r"/repos/([^/]+/[^/]+)(/.*)?$", path)
        if not mm: raise KeyError(path)
        R, p = mm.group(1), mm.group(2) or ""
        if not os.path.isdir(os.path.join(ROOT, R + ".git")): raise KeyError(R)
        if p == "": return self.send(200, self.repo(R))
        ref = re.match(r"/git/refs?/heads/(.+)$", p)
        if ref and m == "GET":
            sha = git(R, "rev-parse", "--verify", "-q", "refs/heads/" + ref.group(1)).decode().strip(); tag = f'"{sha}"'
            if self.headers.get("If-None-Match") == tag: return self.send(304)
            return self.send(200, {"object": {"sha": sha}}, ETag=tag)
        if ref and m == "PATCH":
            try: old = git(R, "rev-parse", "--verify", "-q", "refs/heads/" + ref.group(1)).decode().strip()
            except KeyError: return self.send(422, {"message": "Reference does not exist"})
            if not b.get("force") and git(R, "merge-base", "--all", old, b["sha"], ).decode().strip() != old: return self.send(422, {"message": "Update is not a fast forward"})
            git(R, "update-ref", "refs/heads/" + ref.group(1), b["sha"]); self.built(R, b["sha"], ref.group(1)); return self.send(200, {})
        if p == "/git/refs": git(R, "update-ref", b["ref"], b["sha"]); return self.send(201, {})
        if p.startswith("/git/trees/"):
            rows = git(R, "ls-tree", "-r", "-z", p.split("/")[3]).decode().split("\0")
            return self.send(200, {"tree": [{"mode": r.split()[0], "type": r.split()[1], "sha": r.split()[2], "path": r.split("\t", 1)[1]} for r in rows if r], "truncated": False})
        if p == "/git/blobs": return self.send(201, {"sha": git(R, "hash-object", "-w", "--stdin", data=base64.b64decode(b["content"])).decode().strip()})
        if p.startswith("/git/blobs/"): return self.send(200, {"content": base64.encodebytes(git(R, "cat-file", "blob", p.split("/")[3])).decode()})
        if p == "/git/trees":
            idx = os.path.join(ROOT, f"idx{time.time_ns()}"); e = {"GIT_INDEX_FILE": idx}
            if b.get("base_tree"): git(R, "read-tree", b["base_tree"], env=e)
            else: git(R, "read-tree", "--empty", env=e)
            git(R, "update-index", "-z", "--index-info", data="".join(f"{'0' if t['sha'] is None else t['mode']} {t['sha'] or '0' * 40}\t{t['path']}\0" for t in b["tree"]).encode(), env=e)
            sha = git(R, "write-tree", env=e).decode().strip(); os.path.exists(idx) and os.remove(idx); return self.send(201, {"sha": sha})
        if p == "/git/commits": return self.send(201, {"sha": git(R, "commit-tree", b["tree"], *[x for q in b["parents"] for x in ("-p", q)], "-m", b["message"], env=WHO).decode().strip()})
        if p.startswith("/zipball/"):
            z = io.BytesIO()
            with zipfile.ZipFile(z, "w") as f:
                for r in git(R, "ls-tree", "-r", "-z", p.split("/")[2]).decode().split("\0"):
                    if r: f.writestr("proyek-abc/" + r.split("\t", 1)[1], git(R, "cat-file", "blob", r.split()[2]))
            return self.send(200, z.getvalue(), "application/zip")
        if p == "/actions/runs": return self.send(200, {"workflow_runs": [self.run(r) for r in STATE["runs"].values() if r["repo"] == R and r["head_sha"] == self.q.get("head_sha", r["head_sha"])]})
        j = re.match(r"/actions/runs/(\d+)(/jobs|/artifacts)?$", p)
        if j:
            r = self.run(STATE["runs"][int(j.group(1))])
            if not j.group(2): return self.send(200, r)
            if j.group(2) == "/artifacts": return self.send(200, {"artifacts": []})
            return self.send(200, {"jobs": [{"id": r["id"], "name": "build", "conclusion": r["conclusion"], "steps": [{"name": "Uji", "conclusion": r["conclusion"]}]}]})
        if re.match(r"/actions/jobs/\d+/logs", p): return self.send(302, Location=me.replace("127.0.0.1", "localhost") + "/blobhost/log")
        if p == "/actions/workflows": return self.send(200, {"workflows": [{"path": ".github/workflows/build.yml", "name": "Build", "state": "active"}]})
        if p.endswith("/dispatches"): STATE["dispatch"].append(b); self.machine(R, (b.get("inputs") or {}).get("proyek", "")); return self.send(204)
        if p.endswith("/runs"): return self.send(200, {"workflow_runs": [{"status": "in_progress"} for q in STATE.get("machines", []) if q.poll() is None]})
        if p == "/actions/secrets/public-key":
            from nacl.public import PrivateKey
            if "key" not in STATE: STATE["key"] = PrivateKey.generate()
            return self.send(200, {"key_id": "1", "key": base64.b64encode(bytes(STATE["key"].public_key)).decode()})
        if p == "/actions/secrets": return self.send(200, {"secrets": [{"name": k} for k in STATE["secrets"]]})
        if p.startswith("/actions/secrets/"):
            from nacl.public import SealedBox
            if m == "DELETE": STATE["secrets"].pop(p.split("/")[3]); return self.send(204)
            STATE["secrets"][p.split("/")[3]] = SealedBox(STATE["key"]).decrypt(base64.b64decode(b["encrypted_value"])).decode(); json.dump(STATE["secrets"], open(os.path.join(ROOT, "rahasia.json"), "w")); return self.send(201, {})
        if p.startswith("/actions/variables"):
            n = p.split("/")[3] if p.count("/") > 2 else b["name"]
            if m == "POST": STATE["vars"][n] = b["value"]; return self.send(201, {})
            if n not in STATE["vars"]: raise KeyError(n)
            if m == "DELETE": del STATE["vars"][n]; return self.send(204)
            if m == "PATCH": STATE["vars"][n] = b["value"]; return self.send(204)
            return self.send(200, {"name": n, "value": STATE["vars"][n]})
        if p == "/releases" and m == "POST": r = {**b, "repo": R, "id": len(STATE["releases"]) + 1, "assets": [], "html_url": f"https://github.com/{R}/releases/tag/{b['tag_name']}", "upload_url": f"{me}/upload/{len(STATE['releases']) + 1}/assets{{?name,label}}"}; STATE["releases"].append(r); return self.send(201, r)
        if p == "/releases": return self.send(200, [r for r in STATE["releases"][::-1] if r["repo"] == R])
        if p.startswith("/releases/tags/"): return self.send(200, next((r for r in STATE["releases"] if r["repo"] == R and r["tag_name"] == p.split("/")[3] and not r.get("draft")), None) or self.none(p))
        if p.startswith("/releases/") and m == "DELETE": STATE["releases"] = [r for r in STATE["releases"] if r["id"] != int(p.split("/")[2])]; return self.send(204)
        if p.startswith("/releases/"): r = next(r for r in STATE["releases"] if r["id"] == int(p.split("/")[2])); r.update(b); return self.send(200, r)
        if p == "/pulls": return self.send(201, {"html_url": "https://github.com/x/pull/1"})
        if p == "/commits":
            rows = git(R, "log", "-40", "--format=%H%x1f%ct%x1f%an%x1f%B%x1e", self.q.get("sha", "main")).decode().split("\x1e")
            return self.send(200, [{"sha": a, "html_url": f"https://github.com/{R}/commit/{a}", "commit": {"message": d.strip(), "author": {"name": c}, "committer": {"date": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime(int(t)))}}} for a, t, c, d in (r.strip().split("\x1f") for r in rows if r.strip())])
        if re.match(r"/commits/[0-9a-f]{40}$", p):
            a = p.split("/")[2]; fs = []
            for r in git(R, "show", "--root", "--format=", "--numstat", a).decode().splitlines():
                x, y, n = r.split("\t"); d = git(R, "show", "--root", "--format=", a, "--", n).decode(); fs.append({"filename": n, "status": "added" if "new file mode" in d else "modified", "additions": int(x), "deletions": int(y), "patch": d[d.find("@@"):].rstrip("\n")})
            return self.send(200, {"sha": a, "files": fs})
        if p.startswith("/commits/"): return self.send(200, {"sha": git(R, "rev-parse", "refs/heads/main" if p.endswith("HEAD") else p.split("/")[2]).decode().strip()})
        raise KeyError(p)
    def machine(self, R, id):
        """MESIN: how the cloud's program is started here, in place of GitHub"""
        if not os.environ.get("MESIN"): return
        h = os.path.join(ROOT, f"mesin{time.time_ns()}"); os.makedirs(h + "/tempat"); s = STATE["secrets"]
        json.dump({"KUNCI": s.get("LUMI_KUNCI", ""), "AI": s.get("LUMI_AI", ""), "GITHUB": s.get("LUMI_GITHUB", "")}, open(h + "/masuk.json", "w"))
        STATE.setdefault("machines", []).append(subprocess.Popen(os.environ["MESIN"].split() + [R, id], stdout=open(h + ".log", "w"), stderr=subprocess.STDOUT, env={**os.environ, "LUMI_HOME": h, "LUMI_TEMPAT": h + "/tempat", "LUMI_GIT": os.path.join(ROOT, R + ".git")}))
    def none(self, p): raise KeyError(p)
    def repo(self, r): return {"full_name": r, "private": False, "default_branch": "main", "description": "Untuk uji", "pushed_at": "2026-12-31T10:00:00Z"}
    def built(self, R, sha, branch):
        if branch.startswith("lumi/"): return
        n = len(STATE["runs"]) + 100; ok = b"ok" in git(R, "show", sha + ":build.txt") if "build.txt" in git(R, "ls-tree", "--name-only", sha).decode() else True
        STATE["runs"][n] = {"id": n, "repo": R, "name": "Build", "head_sha": sha, "at": time.time(), "ok": ok, "html_url": f"https://github.com/{R}/actions/runs/{n}", "created_at": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime())}
    def run(self, r): done = time.time() - r["at"] > STATE.get("lama", 1.5); return {**r, "status": "completed" if done else "in_progress", "conclusion": ("success" if r["ok"] else "failure") if done else None}

if __name__ == "__main__": http.server.ThreadingHTTPServer(("0.0.0.0" if os.environ.get("SEMUA") else "127.0.0.1", PORT), H).serve_forever()
