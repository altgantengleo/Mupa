"""Periksa APK rilis sebelum dibagikan.

Tes biasa tidak memakai hasil R8, jadi kode yang salah diterjemahkan baru ketahuan saat aplikasinya dibuka.

1. Tidak boleh ada fungsi yang butuh lebih dari 255 register. Di atas itu R8 pernah salah menulis kode (V9.0),
   dan fungsi sebesar itu memang sebaiknya dipecah.
2. Kalau ada HP atau emulator di adb, semua kelas dilewatkan ke pemeriksa kode Android (dex2oat) di sana.
   Tidak ada yang dipasang; berkas sementaranya dihapus lagi.

Pakai: python scripts/check_release_apk.py <apk> [mapping.txt]
"""

import os
import re
import shutil
import struct
import subprocess
import sys
import zipfile

MAX_REGISTERS = 255


def uleb(data, at):
    value = shift = 0
    while True:
        byte = data[at]
        at += 1
        value |= (byte & 127) << shift
        shift += 7
        if byte < 128:
            return value, at


def methods(dex):
    """(register, kelas, fungsi) untuk setiap fungsi yang punya isi."""
    u32 = lambda at: struct.unpack_from("<I", dex, at)[0]
    u16 = lambda at: struct.unpack_from("<H", dex, at)[0]
    strings, types, method_ids, class_count, classes = u32(60), u32(68), u32(92), u32(96), u32(100)

    def text(index):
        _, at = uleb(dex, u32(strings + 4 * index))
        return dex[at:dex.index(0, at)].decode("utf-8", "replace")

    for c in range(class_count):
        at = u32(classes + 32 * c + 24)
        if not at:
            continue
        sizes = []
        for _ in range(4):
            size, at = uleb(dex, at)
            sizes.append(size)
        for _ in range(2 * (sizes[0] + sizes[1])):
            _, at = uleb(dex, at)
        for count in sizes[2:]:
            method = 0
            for _ in range(count):
                step, at = uleb(dex, at)
                method += step
                _, at = uleb(dex, at)
                code, at = uleb(dex, at)
                if code:
                    owner = text(u32(types + 4 * u16(method_ids + 8 * method)))[1:-1].replace("/", ".")
                    yield u16(code), owner, text(u32(method_ids + 8 * method + 4))


def original_names(mapping, owner, name):
    if not mapping:
        return []
    found, inside = [], False
    with open(mapping, encoding="utf-8") as lines:
        for line in lines:
            if not line.startswith((" ", "#")):
                if inside:
                    break
                inside = line.rstrip().endswith(" -> %s:" % owner)
            elif inside:
                match = re.match(r"\s+(?:\d+:\d+:)?\S+ ([\w.$<>-]+)\(.* -> (\S+)$", line.rstrip())
                if match and match[2] == name and "." in match[1] and match[1] not in found:
                    found.append(match[1])
    return found[:3]


def check_size(apk, mapping):
    with zipfile.ZipFile(apk) as archive:
        dexes = [archive.read(n) for n in archive.namelist() if re.fullmatch(r"classes\d*\.dex", n)]
    found = sorted((m for dex in dexes for m in methods(dex)), reverse=True)
    print("%d fungsi, terbesar %d register" % (len(found), found[0][0]))
    too_big = [m for m in found if m[0] > MAX_REGISTERS]
    for registers, owner, name in too_big:
        print("  TERLALU BESAR: %d register, %s.%s %s" % (registers, owner, name, original_names(mapping, owner, name)))
    return not too_big


def find_adb():
    home = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if not home and os.name == "nt":
        home = os.path.expandvars(r"%LOCALAPPDATA%\Android\Sdk")
    path = os.path.join(home or "", "platform-tools", "adb.exe" if os.name == "nt" else "adb")
    return path if os.path.exists(path) else shutil.which("adb")


def check_on_device(apk):
    adb = find_adb()
    listed = subprocess.run([adb, "devices"], capture_output=True, text=True).stdout if adb else ""
    device = next((line.split("\t")[0] for line in listed.splitlines() if line.endswith("\tdevice")), None)
    if not device:
        print("Tidak ada HP atau emulator di adb; pemeriksaan dengan dex2oat dilewati.")
        return True
    run = lambda *args: subprocess.run([adb, "-s", device, *args], capture_output=True, text=True, encoding="utf-8", errors="replace").stdout
    target = {"arm64-v8a": "arm64", "x86_64": "x86_64"}.get(run("shell", "getprop", "ro.product.cpu.abi").strip())
    if not target:
        print("%s terputus atau bukan 64-bit, jadi kodenya belum diperiksa." % device)
        return False
    folder = "/data/local/tmp/mupa-check"
    run("shell", "rm -rf %s; mkdir -p %s" % (folder, folder))
    run("push", apk, folder + "/app.apk")
    run("logcat", "-G", "16M")
    run("logcat", "-c")
    run(
        "shell",
        "cd %s && /apex/com.android.art/bin/dex2oat64 --dex-file=app.apk --oat-file=app.odex --compiler-filter=verify"
        " --instruction-set=%s --runtime-arg -verbose:verifier; rm -rf %s" % (folder, target, folder),
    )
    log = [line for line in run("logcat", "-d").splitlines() if "dex2oat64" in line]
    checked = sum("VerifyClass took" in line for line in log)
    rejected = sorted({line.split("because: ")[-1][:400] for line in log if "Verifier rejected" in line})
    print("%d kelas diperiksa di %s, %d ditolak" % (checked, device, len(rejected)))
    for line in rejected:
        print("  DITOLAK:", line)
    if not checked:
        print("  Pemeriksa kode tidak berjalan, jadi hasilnya tidak bisa dipercaya.")
    return checked > 0 and not rejected


if __name__ == "__main__":
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    results = [check_size(sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else None), check_on_device(sys.argv[1])]
    sys.exit(0 if all(results) else 1)
