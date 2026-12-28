"""Reviewable, exact-text source edits. No generated code is executed."""
import base64
import json
import os
import time
import uuid
import urllib.request
import urllib.error
from pathlib import Path

REPO = "vladiknokio3310-ai/VladAI"
BASE = "main"
ALLOWED = {
    "model/v2/train.py", "model/v2/tokenizer.py", "model/v2/export.py",
    "model/v3/train_large.py", "app/src/main/java/com/vladai/app/VladLM2.java",
}
PENDING = {}

def api(method, path, data=None):
    token = os.environ.get("GITHUB_TOKEN")
    if not token:
        raise ValueError("Set GITHUB_TOKEN on the server first")
    body = None if data is None else json.dumps(data).encode()
    req = urllib.request.Request("https://api.github.com/repos/" + REPO + path,
        data=body, method=method, headers={"Authorization": "Bearer " + token,
        "Accept": "application/vnd.github+json", "Content-Type": "application/json",
        "User-Agent": "VladAI-Council"})
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            return json.load(r)
    except urllib.error.HTTPError as e:
        raise ValueError("GitHub HTTP " + str(e.code)) from None

def prepare(plan):
    if not isinstance(plan, dict) or not isinstance(plan.get("edits"), list):
        raise ValueError("Invalid edit plan")
    edits = plan["edits"]
    if not 1 <= len(edits) <= 5:
        raise ValueError("Expected 1–5 edits")
    files = {}
    for e in edits:
        path, old, new = e["path"], e["old"], e["new"]
        if path not in ALLOWED or not isinstance(old, str) or not old or not isinstance(new, str):
            raise ValueError("Invalid edit")
        if len(new) > 16000:
            raise ValueError("Replacement too large")
        if path not in files:
            obj = api("GET", "/contents/" + path + "?ref=" + BASE)
            if obj.get("type") != "file" or obj.get("encoding") != "base64":
                raise ValueError("Unsupported file")
            original = base64.b64decode(obj["content"]).decode("utf-8")
            files[path] = [original, original, obj["sha"]]
        f = files[path]
        if f[1].count(old) != 1:
            raise ValueError("Text must match exactly once: " + path)
        f[1] = f[1].replace(old, new, 1)
    if any(f[0] == f[1] for f in files.values()):
        raise ValueError("No change")
    import difflib
    diff = "".join("".join(difflib.unified_diff(f[0].splitlines(True), f[1].splitlines(True),
        fromfile="a/"+p, tofile="b/"+p)) for p,f in files.items())
    now = time.time()
    for k in list(PENDING):
        if now - PENDING[k][0] > 900:
            del PENDING[k]
    if len(PENDING) >= 10:
        raise ValueError("Too many pending plans")
    key = uuid.uuid4().hex
    PENDING[key] = (now, files)
    return {"id": key, "diff": diff}

def apply(key):
    item = PENDING.pop(key, None)
    if not item or time.time() - item[0] > 900:
        raise ValueError("Plan expired; generate again")
    files = item[1]
    # Check all files against main before creating a branch.
    for p, f in files.items():
        if api("GET", "/contents/" + p + "?ref=" + BASE)["sha"] != f[2]:
            raise ValueError("Main changed; generate again")
    head = api("GET", "/git/ref/heads/" + BASE)["object"]["sha"]
    branch = "council/proposal-" + uuid.uuid4().hex[:12]
    api("POST", "/git/refs", {"ref": "refs/heads/" + branch, "sha": head})
    try:
        for p, f in files.items():
            api("PUT", "/contents/" + p, {"message": "Council proposal: " + p,
                "branch": branch, "sha": f[2],
                "content": base64.b64encode(f[1].encode()).decode()})
        pr = api("POST", "/pulls", {"title": "VladAI council proposal",
            "head": branch, "base": BASE, "draft": True,
            "body": "AI-generated proposal. Review and test before merging. No automatic merge."})
        return {"url": pr["html_url"], "branch": branch}
    except Exception as e:
        raise ValueError("Partial work may exist on " + branch + ": " + str(e)) from e
