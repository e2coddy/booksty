#!/usr/bin/env python3
"""Check a Booksty APK before installing on an ARM Android phone."""
import argparse
import sys
import zipfile
from pathlib import PurePosixPath

p = argparse.ArgumentParser(description=__doc__)
p.add_argument('apk')
p.add_argument('--abi', default='arm64-v8a', choices=['arm64-v8a','armeabi-v7a','x86_64','x86'])
a = p.parse_args()
try:
    with zipfile.ZipFile(a.apk) as z:
        bad = z.testzip()
        if bad:
            sys.exit('FAIL: corrupt ZIP entry: ' + bad)
        native = {}
        for n in z.namelist():
            parts = PurePosixPath(n).parts
            if len(parts) == 3 and parts[0] == 'lib' and n.endswith('.so'):
                native.setdefault(parts[1], set()).add(parts[2])
        print('APK ABIs:', ', '.join(sorted(native)) or '(no native code)')
        if native:
            required = set().union(*native.values())
            missing = required - native.get(a.abi, set())
            if missing:
                sys.exit('FAIL: missing native libraries for ' + a.abi + ': ' + ', '.join(sorted(missing)))
        print('PASS: native library packaging for ' + a.abi)
except (OSError, zipfile.BadZipFile) as e:
    sys.exit('FAIL: ' + str(e))
