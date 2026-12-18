#!/usr/bin/env python3
"""Collects every Bengali UI string of the app (the source language) into app/src/main/assets/i18n/keys.json.
Dynamic parts of a string (${...} or $name) become the placeholder {#}.
Run from the repository root after adding or changing any user-visible text:  python3 tools/gen_i18n.py"""
import glob, json, os, re, sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app', 'src', 'main')
SRC = os.path.join(ROOT, 'java', 'com', 'sahachor', 'app')
FILES = (glob.glob(SRC + '/ui/*.kt') + [os.path.join(SRC, p) for p in (
    'finance/Finance.kt', 'finance/Ledger.kt', 'finance/FinanceReport.kt', 'agent/FinanceTools.kt', 'llm/Models.kt', 'llm/KeySetup.kt', 'llm/LlmRouter.kt', 'llm/NetCheck.kt', 'reminders/Reminders.kt', 'voice/Voice.kt',
    'core/Security.kt', 'billing/BillingManager.kt', 'google/GoogleDrive.kt', 'chat/Attachments.kt', 'watch/WatchEngine.kt', 'watch/Fetching.kt', 'agent/Persona.kt')])
BN = re.compile(r'[\u0980-\u09FF]')
IDENT0 = re.compile(r'[A-Za-z_]')
IDENT = re.compile(r'[A-Za-z0-9_]')

def parse_string(s, i, found):
    """s[i] is the first character after an opening quote. Returns (text with {#} placeholders, index after the closing quote)."""
    cur = []
    n = len(s)
    while i < n:
        c = s[i]
        if c == '\\':
            nx = s[i + 1] if i + 1 < n else ''
            if nx == 'u':
                cur.append(chr(int(s[i + 2:i + 6], 16))); i += 6; continue
            cur.append({'n': '\n', 't': '\t', 'r': '\r'}.get(nx, nx)); i += 2; continue
        if c == '"':
            text = ''.join(cur)
            if BN.search(text): found.append(text)
            return text, i + 1
        if c == '$' and i + 1 < n and s[i + 1] == '{':
            depth = 1; i += 2
            while i < n and depth:
                d = s[i]
                if d == '"':
                    if s.startswith('"""', i):
                        j = s.find('"""', i + 3); i = (j + 3) if j >= 0 else n; continue
                    _, i = parse_string(s, i + 1, found); continue
                if d == "'":
                    j = i + 1
                    while j < n and s[j] != "'":
                        j += 2 if s[j] == '\\' else 1
                    i = j + 1; continue
                if d == '{': depth += 1
                elif d == '}': depth -= 1
                i += 1
            cur.append('{#}'); continue
        if c == '$' and i + 1 < n and IDENT0.match(s[i + 1]):
            j = i + 1
            while j < n and IDENT.match(s[j]): j += 1
            cur.append('{#}'); i = j; continue
        cur.append(c); i += 1
    return ''.join(cur), n

def scan(path):
    s = open(path, encoding='utf-8').read()
    if path.endswith('Ledger.kt'):
        s = '\n'.join(l for l in s.split('\n') if not re.match(r'^\s*add\(', l))
    found = []
    i, n = 0, len(s)
    while i < n:
        if s.startswith('//', i):
            j = s.find('\n', i); i = n if j < 0 else j; continue
        if s.startswith('/*', i):
            j = s.find('*/', i + 2); i = n if j < 0 else j + 2; continue
        if s.startswith('"""', i):
            j = s.find('"""', i + 3); i = n if j < 0 else j + 3; continue
        c = s[i]
        if c == "'":
            j = i + 1
            while j < n and s[j] != "'":
                j += 2 if s[j] == '\\' else 1
            i = j + 1; continue
        if c == '"':
            _, i = parse_string(s, i + 1, found); continue
        i += 1
    return found

def main():
    keys = []
    for f in sorted(FILES):
        for t in scan(f):
            if t not in keys: keys.append(t)
    out = os.path.join(ROOT, 'assets', 'i18n')
    os.makedirs(out, exist_ok=True)
    json.dump(keys, open(os.path.join(out, 'keys.json'), 'w', encoding='utf-8'), ensure_ascii=False, indent=0)
    print(len(keys), 'keys written')
    return keys

if __name__ == '__main__':
    main()
