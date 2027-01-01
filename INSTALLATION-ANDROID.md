# PlanMyFamily als Android-App aufs Tablet

Die App enthält PlanMyFamily komplett (läuft auch ohne Internet, Sync über Supabase, wenn eingerichtet) und nutzt
Funktionen des Tablets, die im Browser fehlen:

| Funktion | Wie |
|---|---|
| Spracheingabe | Spracherkennung des Tablets (Google), Deutsch/Türkisch/Englisch |
| Sprachausgabe | Stimmen des Tablets (Google-Sprachausgabe, „Natural“-Stimmen in den Android-Einstellungen laden) |
| Google Kalender | direkt über die Google-Konten des Tablets – keine Client-ID, keine Anmeldung nötig |
| Findmykids | nur Variante **PlanMyFamily-Ortung** (Installation per PC, siehe Anleitung): Findmykids-Eltern-App auf dem Tablet + „Benachrichtigungszugriff“ erlauben |
| Kiosk | Vollbild, Bildschirm bleibt an, Ausrichtung sperrbar, optional als Startbildschirm, Start nach dem Einschalten |
| Fotos | Kamera oder Galerie für Profilbilder, Stundenpläne, Zettel |
| Mawaqit, Wetter | Abruf direkt über die App (keine Browser-Sperren) |

## 1. APK bauen lassen
Die ausführliche Schritt-für-Schritt-Anleitung steht in **ANLEITUNG-GITHUB-ANDROID.md**. Kurzfassung:
1. Auf github.com ein Repository **`planmyfamily`** (Public) anlegen.
2. Den **kompletten Inhalt** dieses Ordners hochladen – wichtig: auch die Ordner `android/` und `.github/`.
   (Im GitHub-Upload den Ordner `.github` ggf. einzeln hineinziehen; versteckte Ordner werden sonst übersehen.)
3. Reiter **Actions** → „Android-App bauen“ → **Run workflow**. Nach ca. 5 Minuten ist die App fertig.
4. Reiter **Releases** → „PlanMyFamily (neueste Version)“ → `PlanMyFamily.apk`.

Bei jeder neuen Version reicht es, `index.html` (bzw. geänderte Dateien) hochzuladen – die APK wird automatisch neu gebaut.

## 2. Auf dem Tablet installieren
1. Auf dem Tablet `https://DEINNAME.github.io/planmyfamily/download.html` öffnen (oder QR-Code scannen) → App herunterladen.
2. Öffnen → Installation aus dieser Quelle erlauben → Installieren. Updates genauso (die alte Version wird überschrieben, Daten bleiben).
3. Beim ersten Start Mikrofon und Benachrichtigungen erlauben.

## 3. Einrichten in der App
- **Gerät zuordnen:** oben auf das Personen-Symbol → „Alle (gemeinsames Gerät)“.
- **Google Kalender:** Familie → Kalender → „Zugriff auf Kalender erlauben“ → Kalender einschalten, Personen zuordnen, Zielkalender wählen.
- **Findmykids:** Findmykids-Eltern-App auf dem Tablet installieren und mit deinem Konto anmelden. Dann Familie → Ortung → „Ortung verwenden“ → „Zugriff erlauben“ → PlanMyFamily einschalten.
- **Sync mit den Handys:** Familie → Synchronisation & Sicherung → Supabase (siehe EINRICHTUNG.md, Abschnitt 2). Ohne Supabase bleiben die Daten nur auf dem Tablet.
- **Ausrichtung:** ⚙ Anpassen → Allgemein → Ausrichtung (Quer-/Hochformat wird gesperrt).
- **Kiosk:** Home-Taste drücken → „PlanMyFamily“ → „Immer“. Dann startet PlanMyFamily statt des normalen Startbildschirms,
  auch nach dem Einschalten. Zurück zum normalen Startbildschirm: Android-Einstellungen → Apps → Standard-Apps → Startbildschirm.
- **Andere Apps öffnen (z. B. NewPipe, AirPlay-Empfänger):** Familie → ganz oben „Andere Apps“. Beim ersten Mal „Über anderen Apps einblenden“ erlauben, dann bringt dich ein schwebender Knopf zurück.
- **Nachts ganz dunkel:** ⚙ Anpassen → Ruhebild. „Stärke der Abdunkelung“ gilt im Nachtmodus, Antippen weckt (manche Tablets schalten die Beleuchtung dabei nicht ganz ab). „Display ganz aus“ hat eigene Uhrzeiten und geht zur Uhrzeit und vor Weckern wieder an, nicht durch Antippen; dafür einmal „Geräteadministrator“ erlauben. Vor dem Löschen der App diese Erlaubnis in Android unter „Sicherheit“ ausschalten.
- **Mikrofon hört nichts:** In PlanMyFamily unter Anpassen → Sprache auf „Mikrofon prüfen“ tippen. Dort steht, ob das Mikrofon, die Berechtigung oder die Spracherkennung von Google das Problem ist. Hilft das nicht, „Spracheingabe in der App“ auf „Google-Fenster“ stellen.
- **E-Mail-Erinnerung:** Familie → „E-Mail-Erinnerung“ → „Postfach einrichten“ (Gmail braucht ein App-Passwort, die Schritte stehen dort). Dann bei jeder Person die E-Mail-Adresse eintragen. Verschickt wird an offene Aufgaben mit Uhrzeit und Alarm.
- **Push aufs Handy:** Familie → „Push aufs Handy (ntfy)“ → bei der Person „Einrichten“. Auf dem Handy die kostenlose App „ntfy“ installieren und dort den angezeigten geheimen Namen abonnieren. Verschickt wird an offene Aufgaben mit Uhrzeit und Alarm, nur vom Wandtablet aus.
- **Stimme:** Android-Einstellungen → Bedienungshilfen bzw. System → Sprachausgabe → „Google Sprachausgabe“ → Stimmdaten installieren; in PlanMyFamily unter Anpassen → Sprache die Gerätestimme wählen.

## Grenzen dieser Version
- Der KI-Assistent für freie Sätze, „Woche planen“, Foto-Scan von Zetteln/Stundenplänen und der Mawaqit-Abgleich per Websuche
  brauchen Claude. In der App funktionieren einfache Sprachbefehle; die freien Sätze folgen mit der Server-Funktion (V2).
- Wecker klingeln, solange die App läuft (Kiosk: immer). Bei ausgeschaltetem Bildschirm kommt eine Benachrichtigung.
- Der Signaturschlüssel liegt in `android/app/planmyfamily.keystore` (wie bei Miqat) – nicht löschen; Updates nur über deinen eigenen Download-Link installieren.
