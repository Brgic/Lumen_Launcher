<p align="center">
  <img src="docs/logo.svg" width="96" alt="">
</p>

<h1 align="center">Lumen Launcher</h1>

<p align="center">
  Ruhiger Android-Startbildschirm ohne Internet-Zugriff und ohne Tracking.
</p>

<p align="center">
  <a href="https://github.com/Brgic/Lumen_Launcher/releases/latest/download/LumenLauncher.apk"><b>APK herunterladen</b></a>
  · <a href="https://github.com/Brgic/Lumen_Launcher/releases">Alle Versionen</a>
</p>

Dunkle Kacheln, einfarbige Symbole und nichts, was ablenkt. Lumen Launcher zeigt deine Apps und behält für sich, was du damit machst. Er gehört zur gleichen Familie wie Lumen TV, Lumen Drive und Lumen Keys.

<p align="center">
  <img src="docs/screenshots/startseite.png" width="31%" alt="Startseite mit Uhr, Kacheln und Leiste">
  <img src="docs/screenshots/app-liste.png" width="31%" alt="App-Liste mit Suchfeld unten">
  <img src="docs/screenshots/einstellungen.png" width="31%" alt="Einstellungen mit Akzentfarben und Symbolstil">
</p>
<p align="center"><sub>Die Apps auf den Bildern sind Platzhalter.</sub></p>

## Privatsphäre

- **Kein Internet:** Die Berechtigung fehlt in der App ganz, der Launcher kann also selbst nichts senden. Jeder Push und jede fertige APK werden automatisch darauf geprüft.
- **Kein Tracking**, keine Werbung, kein Konto, keine fremden Bibliotheken
- **Suche nur auf dem Gerät**, Suchbegriffe werden nicht gespeichert
- **Kein Cloud-Backup** der Einstellungen

Lumen verlangt nur drei Berechtigungen:

| Berechtigung | Wofür |
| --- | --- |
| `REQUEST_DELETE_PACKAGES` | Den Deinstallations-Dialog von Android öffnen |
| `USE_BIOMETRIC` | Fingerabdruck abfragen; Lumen erfährt nur Ja oder Nein |
| `ACCESS_HIDDEN_PROFILES` | Das Vertrauliche Profil anzeigen (ab Android 15) |

## Funktionen

**Startseite**

- Mehrere Seiten mit Kacheln, Uhr und fester Leiste
- Raster einstellbar: 3–6 Spalten, 4–8 Zeilen, 3–6 Plätze in der Leiste
- Ordner und Widgets
- Akzentfarbe, Symbolstil und abgedunkeltes Hintergrundbild

**App-Liste**

- Hochwischen, sortiert nach A–Z oder Kategorien
- Suche in Daumennähe, die Tippfehler verzeiht

**Schutz**

- Apps mit dem Fingerabdruck sperren
- Apps verstecken
- Übersicht, welche Apps Kamera, Mikrofon, Standort und mehr nutzen dürfen
- Vertrauliches Profil von Android

**Backup**

- Als Datei, Speicherort frei wählbar
- Lesbar und ohne versteckte oder gesperrte Apps, oder vollständig und mit Passwort verschlüsselt

> **Grenzen:** Sperren und Verstecken gelten nur im Launcher. Über Benachrichtigungen, Widgets, die letzten Apps oder die Android-Einstellungen bleiben diese Apps erreichbar. Widgets gehören zu ihrer eigenen App und dürfen ins Internet, wenn diese App es darf.

## Installieren

Lumen läuft ab Android 10 und ist auf einem Pixel und einem Samsung getestet.

1. [APK herunterladen](https://github.com/Brgic/Lumen_Launcher/releases/latest/download/LumenLauncher.apk) und öffnen.
2. Falls Android fragt, dem Browser „Unbekannte Apps installieren“ erlauben.
3. Lumen öffnen und als Startbildschirm auswählen.

Updates werden einfach darüber installiert, die Anordnung bleibt. Zurück zum alten Startbildschirm geht es jederzeit in den Android-Einstellungen unter „Start-App“.

## Bedienung

| Was | Wie |
| --- | --- |
| Alle Apps | Hochwischen |
| Einstellungen, Widgets, Hintergrundbild | Lange auf eine freie Stelle drücken |
| Kachel verschieben | Lange drücken und ziehen |
| Plätze tauschen | Auf eine andere App ziehen und sofort loslassen |
| Ordner erstellen | Kurz über einer anderen App halten, dann loslassen |
| Widget-Grösse ändern | Lange auf das Widget drücken |
| App sperren, verstecken, Original-Symbol | In der App-Liste lange auf die App drücken |
| Versteckte Apps öffnen | In der App-Liste lange auf das leere Suchfeld drücken |

## Geplant

- Kalender-Symbol mit dem heutigen Datum (Samsung zeigt sonst immer „31“)
- App-Namen auf den Kacheln zweizeilig, damit sie bei 5 oder 6 Spalten nicht abgeschnitten werden
- App-Liste: zuoberst eine Reihe mit den zuletzt geöffneten Apps (nur lokal gemerkt, versteckte Apps erscheinen dort nie)

## Für Entwickler

Java ohne Abhängigkeiten in der App. Die Logik (`Grid`, `Search`, `Categories`, `Mono`, `Rights`, `Backup`) kommt ohne Android-Oberfläche aus und ist getestet:

    ./gradlew testReleaseUnitTest

Verschlüsselte Backups nutzen AES-256-GCM, der Schlüssel entsteht per PBKDF2-HMAC-SHA256 mit 600 000 Runden.

Die APKs baut GitHub Actions. SHA-256 des Signatur-Zertifikats, zum Vergleichen mit `apksigner verify --print-certs`:

    482e6ca29dc43873534cf483aa1f23083bd676a222cbc3e73a2d9db20cb7b9a7

## Lizenz

Copyright © 2026 Brgic. Lumen Launcher ist freie Software unter der [GNU General Public License, Version 3](LICENSE). Du darfst ihn nutzen, ändern und weitergeben. Gibst du eine geänderte Version weiter, muss ihr Quellcode unter derselben Lizenz offen sein. Es gibt keine Garantie.

Die Schrift Roboto Flex steht unter der [SIL Open Font License](app/src/main/assets/fonts/RobotoFlex-OFL.txt). Die Platzhalter-Symbole auf den Bildern stammen aus den Material Design Icons (Apache-Lizenz 2.0).
