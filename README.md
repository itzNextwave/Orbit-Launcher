# Orbit Launcher

Ein eigener, schlanker Launcher für **Android TV / Google TV** (gebaut und getestet auf dem Chromecast mit Google TV 4K), mit Glas-Optik, Profilen, Menütönen einem eingebauten Store für weitere Apps und einem Update-Knopf. Ohne Werbung, ohne Konto, ohne Bezahlfunktionen. Der Look ist selbst gezeichnet; es werden keine Apple-Grafiken oder -Schriften verwendet.

Paketname: `de.kachelhome.launcher`

## Installieren (für alle)

1. **Orbit Setup** herunterladen: [`release/Orbit-Setup.apk`](release/Orbit-Setup.apk)
   und auf den Fernseher bringen, zum Beispiel mit der App „Downloader“ oder per `adb install Orbit-Setup.apk`.
2. **Orbit Setup** öffnen. Beim ersten Mal erlaubt Android das Installieren von Apps nur nach Freigabe:
   *Einstellungen → Apps → Spezieller App-Zugriff → Unbekannte Apps installieren → Orbit Setup*.
3. Im Setup bei **Orbit Launcher** auf *Installieren* drücken und Androids Rückfrage bestätigen.
4. Danach kannst du das Setup deinstallieren. Updates von Orbit holst du dir in den Orbit-Einstellungen mit **Update**, Snake und weitere Apps über **Orbit Store** in der Seitenleiste.

### Home-Taste auf Orbit umstellen (optional)

In Orbit: *Orbit-Einstellungen → Alle Profile → Home-Taste → Einschalten*, dort **„Orbit: Home-Taste“** aktivieren.
Der Dienst reagiert nur auf die Home-Taste und liest keine Bildschirminhalte. Ein langer Druck auf Home öffnet weiterhin Google TV.
Übernimmt ein anderer Launcher (zum Beispiel Projectivy) die Home-Taste, schalte dort die Option zum Überschreiben des aktuellen Launchers ab.
Ausschalten geht jederzeit direkt in Orbit.

## Was drin ist

- Profile mit eigener App-Auswahl, Reihenfolge, Hintergrund, Sprache und optionaler 4-stelliger PIN
- **Abmelden** (Orbit-Einstellungen): öffnet die Vollbild-Profilauswahl, bei Profilen mit PIN ohne Umweg am Sperrbildschirm vorbei
- „Wer schaut?“-Auswahl nach dem Ausschalten des Fernsehers
- 15 Hintergründe, 10 Profilbilder, WLAN-Anzeige, Menütöne, Deutsch und Englisch
- **Orbit Store**: lädt weitere Apps (zum Beispiel Snake) aus diesem Repository (`store/`)
- **Update-Knopf** in den Orbit-Einstellungen (über „Home-Taste“): sieht nach, lädt und installiert Orbit-Updates direkt in der Zeile, ohne eigenen Bildschirm. Orbit steht dafür getrennt als `launcher` im Katalog und nicht in der Store-Liste
- **Snake**: ein kleines Spiel ohne Berechtigungen (`de.kachelhome.snake`)

## Berechtigungen und Sicherheit

| App | Berechtigungen | Wofür |
|---|---|---|
| Orbit | Internet, Apps installieren | nur für den Store |
| Orbit | Netzwerk- und WLAN-Status (lesend) | WLAN-Symbol |
| Orbit | Deinstallieren anfordern | öffnet Androids Löschdialog |
| Orbit Setup | Internet, Apps installieren | lädt und installiert Orbit |
| Snake | keine | |

Der Store installiert nur, wenn alles stimmt: Paketname beginnt mit `de.kachelhome.`, Größe und SHA-256 passen zum Katalog (`store/catalog.json`), die Versionsnummer ist höher, und die App ist mit dem **fest hinterlegten Zertifikat** (`CERT_SHA256` in `Config.java`) signiert. Eine veränderte oder fremd signierte APK wird abgelehnt. Android fragt außerdem immer selbst noch einmal nach.

Die Apps sind mit einem selbst erzeugten Testschlüssel signiert und nicht im Play Store.

## Selbst bauen

Es gibt kein Gradle. `build.sh`, `build-snake.sh` und `build-setup.sh` brauchen im Ordner `tools/` ein JDK (`tools/jdk/`), die Android-Build-Tools (`tools/bt/`) und `tools/platform/android-34/android.jar`. Diese Werkzeuge liegen nicht im Repository. Beim ersten Build erzeugt `build.sh` einen eigenen Testschlüssel (`tools/test.keystore`).

Wer einen eigenen Fork betreibt, trägt in `app/src/de/kachelhome/launcher/Config.java` (und in `setup-app/…/Config.java`) die eigene Repository-Adresse und das eigene `CERT_SHA256` ein und erzeugt den Katalog mit `make-store.sh` neu. Die Grafiken entstehen aus den Generatoren in `design/`.

## Ordner

- `app/` Orbit Launcher, `snake/` Snake, `setup-app/` Orbit Setup
- `store/` Katalog, APKs und Banner für den Store, `release/` das Setup-APK
- `design/` Generatoren für Logo, Hintergründe, Profilbilder und Töne
