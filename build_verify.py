"""Build and verify a personal-test APK on a Linux CI runner."""
import hashlib, os, pathlib, re, shutil, subprocess, zipfile
root = pathlib.Path(__file__).resolve().parent
os.chdir(root)
out = root / "verified-output"
out.mkdir(exist_ok=True)
for name in ("CTS-Mini-0.2-test.apk", "verification.txt"):
    (out / name).unlink(missing_ok=True)
def run(*args):
    args = [str(x) for x in args]
    print(">", " ".join(args), flush=True)
    return subprocess.check_output(args, text=True, stderr=subprocess.STDOUT)
try:
    sdk = pathlib.Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
    bt = sdk / "build-tools/35.0.0"
    print(run("gradle", "--no-daemon", "clean", ":app:assembleDebug"))
    apk = root / "app/build/outputs/apk/debug/app-debug.apk"
    perms = run(bt / "aapt", "dump", "permissions", apk)
    manifest = run(bt / "aapt", "dump", "xmltree", apk, "AndroidManifest.xml")
    cert = run(bt / "apksigner", "verify", "--verbose", "--print-certs", apk)
    if "uses-permission" in perms or "E: uses-permission" in manifest:
        raise RuntimeError("Unexpected APK permissions:\n" + perms)
    if re.search(r"\bE: (service|receiver|provider|activity-alias)\b", manifest):
        raise RuntimeError("Unexpected component")
    if len(re.findall(r"\bE: activity\b", manifest)) != 1:
        raise RuntimeError("Expected exactly one activity")
    if re.search(r"android:debuggable[^\n]*0xffffffff", manifest):
        raise RuntimeError("APK is debuggable")
    with zipfile.ZipFile(apk) as z:
        if any(n.startswith("lib/") and n.endswith(".so") for n in z.namelist()):
            raise RuntimeError("Unexpected native library")
    final = out / "CTS-Mini-0.2-test.apk"
    shutil.copyfile(apk, final)
    digest = hashlib.sha256(final.read_bytes()).hexdigest()
    report = "SHA-256: " + digest + "\n\n" + perms + "\n" + cert + "\n" + manifest
    (out / "verification.txt").write_text(report, encoding="utf-8")
    print(report)
    print("PASS: manifest and signature checks only; device behavior not verified.")
except subprocess.CalledProcessError as exc:
    print(exc.output)
    raise
