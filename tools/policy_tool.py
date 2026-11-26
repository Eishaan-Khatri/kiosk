#!/usr/bin/env python3
"""Remote-management helper: make keys, sign policy/update files, hash PINs.

Needs:  pip install cryptography

  python tools/policy_tool.py keygen
      Makes policy_private.pem (KEEP SECRET, never commit) and keys/policy_public.pem (commit it).

  python tools/policy_tool.py sign policy.json policy_private.pem > policy.signed.json
      Wraps a policy in {"payload": ..., "sig": ...}. Upload policy.signed.json to your HTTPS host.

  python tools/policy_tool.py update APK URL VERSION_CODE SERIAL policy_private.pem > update.json
      Makes a signed update file for an APK (CI does this automatically when the
      POLICY_PRIVATE_KEY secret is set).

  python tools/policy_tool.py verify policy.signed.json keys/policy_public.pem
      Checks a signed file and prints the policy inside.

  python tools/policy_tool.py pin 4821
      Prints a PIN hash for "setupPinHash" in a policy.
"""
import base64
import hashlib
import json
import os
import sys


def _crypto():
    try:
        from cryptography.hazmat.primitives import hashes, serialization
        from cryptography.hazmat.primitives.asymmetric import ec
        return hashes, serialization, ec
    except ImportError:
        sys.exit("Install the library first:  pip install cryptography")


def keygen():
    hashes, serialization, ec = _crypto()
    key = ec.generate_private_key(ec.SECP256R1())
    priv = key.private_bytes(serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8,
                             serialization.NoEncryption())
    pub = key.public_key().public_bytes(serialization.Encoding.PEM,
                                        serialization.PublicFormat.SubjectPublicKeyInfo)
    if os.path.exists("policy_private.pem"):
        sys.exit("policy_private.pem already exists; refusing to overwrite it.")
    open("policy_private.pem", "wb").write(priv)
    os.makedirs("keys", exist_ok=True)
    open(os.path.join("keys", "policy_public.pem"), "wb").write(pub)
    print("Wrote policy_private.pem  (SECRET: back it up offline, never commit it)")
    print("Wrote keys/policy_public.pem  (public: commit it so new builds trust it)")


def sign_bytes(data: bytes, private_pem_path: str) -> str:
    hashes, serialization, ec = _crypto()
    key = serialization.load_pem_private_key(open(private_pem_path, "rb").read(), password=None)
    sig = key.sign(data, ec.ECDSA(hashes.SHA256()))
    return base64.b64encode(sig).decode()


def envelope(policy: dict, private_pem_path: str) -> str:
    data = json.dumps(policy, separators=(",", ":"), ensure_ascii=False).encode("utf-8")
    return json.dumps({"payload": base64.b64encode(data).decode(), "sig": sign_bytes(data, private_pem_path)}, indent=2)


def sign(policy_path, private_pem_path):
    policy = json.load(open(policy_path, encoding="utf-8"))
    if "serial" not in policy:
        sys.exit("policy needs a \"serial\" number (and it must go up every time)")
    print(envelope(policy, private_pem_path))


def update(apk, url, version_code, serial, private_pem_path):
    sha = hashlib.sha256(open(apk, "rb").read()).hexdigest()
    policy = {"serial": int(serial), "devices": ["*"],
              "update": {"versionCode": int(version_code), "url": url, "sha256": sha}}
    print(envelope(policy, private_pem_path))


def verify(signed_path, public_pem_path):
    hashes, serialization, ec = _crypto()
    env = json.load(open(signed_path))
    data = base64.b64decode(env["payload"])
    pub = serialization.load_pem_public_key(open(public_pem_path, "rb").read())
    pub.verify(base64.b64decode(env["sig"]), data, ec.ECDSA(hashes.SHA256()))
    print("Signature OK")
    print(json.dumps(json.loads(data), indent=2, ensure_ascii=False))


def pin(p):
    if not (p.isdigit() and 4 <= len(p) <= 12):
        sys.exit("PIN must be 4-12 digits")
    salt = os.urandom(16)
    it = 20000
    h = hashlib.pbkdf2_hmac("sha1", p.encode(), salt, it, dklen=32)
    print("pbkdf2:%d:%s:%s" % (it, base64.b64encode(salt).decode(), base64.b64encode(h).decode()))


if __name__ == "__main__":
    args = sys.argv[1:]
    cmds = {"keygen": (keygen, 0), "sign": (sign, 2), "update": (update, 5), "verify": (verify, 2), "pin": (pin, 1)}
    if not args or args[0] not in cmds or len(args) - 1 != cmds[args[0]][1]:
        sys.exit(__doc__)
    cmds[args[0]][0](*args[1:])
