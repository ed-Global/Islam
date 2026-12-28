import glob, sys, zipfile
bad = [s.encode(c) for s in ("aistudio", "lcom/example/") for c in ("utf-8", "utf-16-le")]
apks = glob.glob("**/*.apk", recursive=True)
if not apks:
    sys.exit("No APK found to check")
for apk in apks:
    with zipfile.ZipFile(apk) as z:
        hits = [n for n in z.namelist() if not n.startswith("lib/") and any(b in z.read(n).lower() for b in bad)]
    if hits:
        sys.exit(f"AI Studio traces in {apk}: {hits}")
print("Clean:", apks)
