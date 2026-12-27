# Lumen Launcher

Ruhiger Android-Startbildschirm mit Fokus auf Privatsphäre. Schwester von Lumen TV, Lumen Drive und Lumen Keys.

## Privatsphäre

- **Keine Internet-Berechtigung.** Der Launcher kann selbst nichts senden. Bei jedem Push wird das automatisch geprüft.
- Kein Tracking, keine Werbung, kein Konto, keine fremden Bibliotheken
- Suche nur auf dem Gerät, Suchbegriffe werden nicht gespeichert
- Kein Cloud-Backup der Einstellungen
- Nur drei harmlose Berechtigungen: Deinstallations-Dialog öffnen, Fingerabdruck abfragen, Vertrauliches Profil anzeigen

## Stand

**Schritt 1 (fertig)**

- Mehrere Startseiten mit dunklen Kacheln, einfarbige Symbole mit Namen, Uhr, feste Leiste
- Kacheln verschieben und tauschen: lange drücken und ziehen
- Raster einstellbar: 3–6 Spalten, 4–8 Zeilen, 3–6 Plätze in der Leiste
- App-Liste per Hochwischen: A–Z oder Kategorien (in den Einstellungen), Suche unten mit Tippfehler-Toleranz
- Akzentfarbe, Symbolstil, Hintergrundbild mit einstellbarer Abdunkelung

**Schritt 2 (fertig)**

- Ordner: App kurz über eine andere halten und loslassen. Sofort loslassen tauscht die Plätze.
- Widgets anderer Apps, Grösse im Raster einstellbar. Sie laufen in ihrer eigenen App; ob diese ins Internet darf, entscheidet deren Berechtigung.

**Schritt 3 (fertig)**

- Apps verstecken; sichtbar nur nach Fingerabdruck (App-Liste, lange auf das leere Suchfeld)
- Apps sperren; bleiben nach dem Entsperren offen, bis der Bildschirm ausgeht
- Übersicht, welche Apps Kamera, Mikrofon, Standort usw. nutzen dürfen
- Vertrauliches Profil von Android (ab 15)
- Grenze: Verstecken und Sperren gelten nur im Launcher, nicht für Benachrichtigungen oder die letzten Apps

**Schritt 4 (fertig)**

- Backup als Datei, Speicherort frei wählbar. Lesbar und ohne versteckte oder gesperrte Apps, oder vollständig mit Passwort (AES-256-GCM, PBKDF2).
- Einspielen deckt nie eine versteckte App auf und hebt keine Sperre auf
- Einzelne Apps können ihr buntes Original-Symbol behalten

**Geplant für ein späteres Update**

- Kalender-Symbol mit dem heutigen Datum (Samsung zeigt sonst immer „31“)
- App-Namen auf den Kacheln zweizeilig, damit sie bei 5 oder 6 Spalten nicht abgeschnitten werden
- App-Liste: zuoberst eine Reihe mit den zuletzt geöffneten Apps (nur lokal gemerkt, versteckte Apps erscheinen dort nie)

## Technik

Java ohne Abhängigkeiten, ab Android 10. Die Logik (`Grid`, `Search`, `Categories`, `Mono`) kommt ohne Android aus und ist getestet:

    ./gradlew testReleaseUnitTest

Schrift: Roboto Flex (SIL Open Font License, siehe `app/src/main/assets/fonts`).
