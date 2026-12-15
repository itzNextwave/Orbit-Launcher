#!/bin/sh
# Erzeugt store-out/ (catalog.json, apks/, banners/) aus den gebauten APKs.
# Danach den Inhalt von store-out/ als Ordner "store/" ins GitHub-Repository legen.
set -eu
cd "$(dirname "$0")"
export JAVA_HOME="$(echo "$PWD"/tools/jdk/*/Contents/Home)"
BT="$(echo "$PWD"/tools/bt/*)"

rm -rf store-out
mkdir -p store-out/apks store-out/banners

# Store-Apps stehen unter "apps". Orbit selbst steht getrennt unter "launcher": Es taucht nicht im
# Store auf, wird aber vom Update-Knopf in den Orbit-Einstellungen und vom Setup gelesen.
python3 - "$BT" <<'PY'
import hashlib, json, os, re, shutil, subprocess, sys
bt = sys.argv[1]
apps = [
    ("orbit", "build/orbit.apk", "design/logo-banner.png",
     "Der Orbit Launcher. Das Update ersetzt die installierte Version."),
    ("snake", "build-snake/snake.apk", "snake/res/drawable-nodpi/banner.png",
     "Ein einfaches Snake für die Fernbedienung. Ohne Berechtigungen."),
]
names = {"orbit": "Orbit Launcher", "snake": "Snake"}
out = {}
for id_, apk, banner, desc in apps:
    badging = subprocess.run([bt + "/aapt2", "dump", "badging", apk], capture_output=True, text=True, check=True).stdout
    m = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", badging)
    pkg, code, name = m.group(1), int(m.group(2)), m.group(3)
    data = open(apk, "rb").read()
    apk_path = f"apks/{id_}-{name}.apk"
    banner_path = f"banners/{id_}.png"
    shutil.copy(apk, "store-out/" + apk_path)
    shutil.copy(banner, "store-out/" + banner_path)
    out[id_] = ({"id": id_, "package": pkg, "name": names[id_], "description": desc,
                "versionName": name, "versionCode": code, "size": len(data),
                "sha256": hashlib.sha256(data).hexdigest(), "apk": apk_path, "banner": banner_path})
json.dump({"schema": 1, "apps": [out["snake"]], "launcher": out["orbit"]},
          open("store-out/catalog.json", "w"), ensure_ascii=False, indent=2)
open("store-out/catalog.json", "a").write("\n")
PY
ls -l store-out store-out/apks
cat store-out/catalog.json
