#!/usr/bin/env python3
"""Offline, standard-library capture export lint; never modifies or prints capture contents."""
import argparse
import base64
import html
import urllib.parse
import json
import re
import sys
import tempfile
import zipfile
from pathlib import Path, PurePosixPath

MAX_FILE = 4 * 1024 * 1024
MAX_TOTAL = 20 * 1024 * 1024
MAX_FILES = 1000
# Refuse actual runtime secret fields; strings inside schema/path arrays are permitted.
RUNTIME_KEYS = {
    "password", "passwd", "pwd", "psk", "passphrase", "username", "login",
    "token", "csrftoken", "csrf", "sessionid", "sessiontoken", "sessionkey",
    "cookie", "setcookie", "authorization", "secret", "key", "macaddress",
    "serialnumber", "wanip", "ssid", "value", "rawbody", "rawresponse",
    "responsebody", "requestbody", "outerhtml", "innerhtml", "rawheaders"
}
SCHEMA_MARKERS = {"string", "number", "boolean", "null", "object", "array", "unknown",
                  "file", "redacted", "~", "[redacted]", "[masked]", "<redacted>"}
BUILT_IN_CANARIES = ("V2ADMIN_SECRET_7943", "V2PPPOE_USER_7943", "V2PPPOE_PASS_7943",
                     "V2WIFI_SSID_7943", "V2WIFI_PASS_7943", "V2TOKEN_7943")
URL_SECRET = re.compile(r"https?://[^\s/]+:[^\s/@]+@", re.IGNORECASE)
MAC = re.compile(r"(?<![0-9A-Fa-f])(?:[0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}(?![0-9A-Fa-f])")

def norm(k):
    return re.sub("[^a-z0-9]", "", k.lower())

def inspect_obj(o, errors):
    if isinstance(o, dict):
        for k, v in o.items():
            nk = norm(k)
            if nk in RUNTIME_KEYS:
                # This deliberately disallows booleans/numbers and nested structures under runtime keys.
                # Key names should live in schema arrays, never as raw data fields.
                # Value can exist as explicit redaction/type placeholder only.
                if v is not None and not (isinstance(v, str) and (v == "" or v.lower() in SCHEMA_MARKERS)):
                    errors.add("field runtime sensível ou valor bruto não mascarado")
            if nk in {"url", "targeturl", "requesturl", "responseurl", "path", "route"} and isinstance(v, str):
                if "?" in v or "#" in v:
                    errors.add("URL/rota contém query ou fragmento")
            inspect_obj(v, errors)
    elif isinstance(o, list):
        for v in o:
            inspect_obj(v, errors)

def inspect_canaries(text, canaries, errors):
    # Bounded normalization of common encodings; no exhaustive secret detector.
    variants = [text, urllib.parse.unquote(text), html.unescape(text),
                urllib.parse.unquote(html.unescape(text))]
    decoded = [v.casefold() for v in variants]
    for secret in canaries:
        bs = secret.encode("utf-8")
        patterns = (secret, base64.b64encode(bs).decode().rstrip("="),
                    base64.urlsafe_b64encode(bs).decode().rstrip("="),
                    "".join("\\u%04x" % ord(c) for c in secret))
        if any(p.casefold() in v for p in patterns for v in decoded):
            errors.add("CANÁRIO DE SEGREDO ENCONTRADO (valor omitido)")


def inspect_blob(filename, blob, canaries, errors):
    if len(blob) > MAX_FILE:
        errors.add("entrada individual excede limite"); return
    suffix = PurePosixPath(filename).suffix.lower()
    if suffix not in {".json", ".jsonl", ".ndjson", ".txt", ".md", ".js"}:
        errors.add("formato não auditável pelo lint"); return
    try:
        s = blob.decode("utf-8")
    except UnicodeDecodeError:
        errors.add("entrada não UTF-8"); return
    inspect_canaries(s, canaries, errors)
    inspect_canaries(filename, canaries, errors)
    if URL_SECRET.search(s):
        errors.add("URL contém credenciais")
    if suffix in {".json", ".jsonl", ".ndjson"} and MAC.search(s):
        errors.add("MAC completo possivelmente exportado")
    try:
        if suffix == ".json":
            inspect_obj(json.loads(s), errors)
        elif suffix in {".jsonl", ".ndjson"}:
            for line in s.splitlines():
                if line.strip():
                    inspect_obj(json.loads(line), errors)
    except (json.JSONDecodeError, RecursionError, TypeError):
        errors.add("JSON/JSONL inválido ou excessivamente profundo")

def inspect_capture(path, canaries):
    errors = set()
    if zipfile.is_zipfile(path):
        with zipfile.ZipFile(path) as z:
            members = [x for x in z.infolist() if not x.is_dir()]
            if len(members) > MAX_FILES or sum(x.file_size for x in members) > MAX_TOTAL:
                return {"arquivo excede limites de segurança"}
            for x in members:
                p = PurePosixPath(x.filename)
                if p.is_absolute() or ".." in p.parts or "\\" in x.filename:
                    errors.add("caminho ZIP inseguro"); continue
                if x.file_size > MAX_FILE:
                    errors.add("entrada individual excede limite"); continue
                if x.flag_bits & 1:
                    errors.add("entrada criptografada não auditável"); continue
                # Do not extract paths to disk.
                inspect_blob(x.filename, z.read(x), canaries, errors)
    else:
        if path.stat().st_size > MAX_FILE:
            return {"arquivo excede limite"}
        inspect_blob(path.name, path.read_bytes(), canaries, errors)
    return errors

def selftest():
    with tempfile.TemporaryDirectory() as d:
        p = Path(d) / "capture.json"
        p.write_text(json.dumps({"type":"request","method":"POST","path":"/api/wan",
                                 "schema":{"fields":[{"path":["username"],"type":"string"},
                                                      {"path":["password"],"type":"string"}]}}))
        assert not inspect_capture(p, BUILT_IN_CANARIES)
        for bad in [
            {"password":BUILT_IN_CANARIES[0]},
            {"path":"/api/wan?token=test"},
            {"headers":{"authorization":"Bearer abc"}},
            {"data":{"nested":{"ssid":"Minha rede"}}},
            {"message":BUILT_IN_CANARIES[3]},
            {"value":"raw"},
            {"message":base64.b64encode(BUILT_IN_CANARIES[0].encode()).decode()},
            {"message":"".join("%%%02X" % ord(c) for c in BUILT_IN_CANARIES[1])}
        ]:
            p.write_text(json.dumps(bad))
            assert inspect_capture(p, BUILT_IN_CANARIES), bad
        p.write_text(json.dumps({"field":{"password":"~"}}))
        assert not inspect_capture(p, BUILT_IN_CANARIES)
    print("SELF-TEST: PASSOU (10 cenários)")

if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("capture", nargs="?", type=Path)
    ap.add_argument("--canary", action="append", default=[], help="Somente valor FICTÍCIO de teste; nunca senha real.")
    ap.add_argument("--self-test", action="store_true")
    args = ap.parse_args()
    if args.self_test:
        selftest()
    if args.capture:
        errs = inspect_capture(args.capture, (*BUILT_IN_CANARIES, *args.canary))
        if errs:
            for err in sorted(errs):
                print("FALHA:", err)
            sys.exit(1)
        print("PASSOU lint estrutural/canários; não comprova anonimização integral nem funcionamento físico.")
    elif not args.self_test:
        ap.error("informe arquivo ou --self-test")
