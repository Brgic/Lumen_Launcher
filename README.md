# Lumen Launcher

Ruhiger Android-Startbildschirm mit Fokus auf Privatsphäre. Schwester von Lumen TV, Lumen Drive und Lumen Keys.

## Privatsphäre

- **Keine Internet-Berechtigung.** Der Launcher kann selbst nichts senden. Bei jedem Push wird das automatisch geprüft.
- Kein Tracking, keine Werbung, kein Konto, keine fremden Bibliotheken
- Suche nur auf dem Gerät, Suchbegriffe werden nicht gespeichert
- Kein Cloud-Backup der Einstellungen
- Einzige Berechtigung: den Deinstallations-Dialog von Android öffnen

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

**Geplant**

3. Apps verstecken, Start mit Fingerabdruck, Berechtigungs-Übersicht, Vertrauliches Profil
4. Backup als Datei, Feinschliff

## Technik

Java ohne Abhängigkeiten, ab Android 10. Die Logik (`Grid`, `Search`, `Categories`, `Mono`) kommt ohne Android aus und ist getestet:

    ./gradlew testReleaseUnitTest

Schrift: Roboto Flex (SIL Open Font License, siehe `app/src/main/assets/fonts`).
