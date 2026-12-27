# PlanMyFamily auf GitHub zum Download für Android – Schritt für Schritt

Ergebnis am Ende: eine feste Adresse, unter der jedes Android-Gerät immer die neueste App bekommt:
`https://github.com/DEINNAME/planmyfamily/releases/latest/download/PlanMyFamily.apk`
(DEINNAME = dein GitHub-Benutzername). Alles geht im Browser, ohne Programme zu installieren.

Du brauchst: das ZIP **planmyfamily-github.zip** (entpackt).

---

## Schritt 1 – GitHub-Konto
Falls noch nicht vorhanden: github.com → „Sign up“. (Für Miqat/GymTracker hast du schon eins – das kannst du nehmen.)

## Schritt 2 – Repository anlegen
1. Oben rechts **+** → **New repository**.
2. Repository name: `planmyfamily`
3. **Public** wählen (nötig, damit das Tablet die App ohne Anmeldung laden kann). Hinweis: Der Signaturschlüssel liegt im Code. Theoretisch könnte jemand damit eine gefälschte Version signieren – das ist nur ein Risiko, wenn du eine APK aus einer fremden Quelle installierst. Installiere Updates daher nur über deinen eigenen Download-Link.
4. Haken bei „Add a README file“ **nicht** setzen → **Create repository**.

## Schritt 3 – Dateien hochladen
1. Im neuen Repository auf **„uploading an existing file“** klicken.
2. Den **Inhalt** des entpackten Ordners `planmyfamily` in das Fenster ziehen
   (also `index.html`, `download.html`, `android`, `icons`, `README.md` … – nicht den Ordner selbst).
3. Unten **Commit changes**.
4. **Wichtig – der versteckte Ordner `.github`:** Am Mac/Handy wird er beim Hochladen oft nicht mitgenommen. Prüfe, ob im
   Repository ein Ordner `.github` erscheint. Wenn nicht:
   **Add file → Create new file** → als Name genau `.github/workflows/android.yml` eintippen (die Schrägstriche legen die
   Ordner an) → den Inhalt der Datei `android.yml` aus dem ZIP (Ordner `.github/workflows`) hineinkopieren → **Commit changes**.

## Schritt 4 – (entfällt)
Der Signaturschlüssel liegt fest im Ordner `android/app` (`planmyfamily.keystore`) – wie bei Miqat. Dadurch lassen sich
Updates immer über die installierte App drüberinstallieren. Diese Datei **nie löschen oder austauschen**.

## Schritt 5 – App bauen lassen
1. Reiter **Actions**. Falls GitHub fragt: **„I understand my workflows, go ahead and enable them“**.
2. Links **„Android-App bauen“** → rechts **Run workflow** → **Run workflow**.
3. Nach ca. 4–6 Minuten erscheint ein grüner Haken. (Roter Haken? → den Lauf anklicken, die rote Zeile öffnen und mir den Text schicken.)
4. Reiter **Code** → rechts **Releases** → „PlanMyFamily 1.10.1“ → dort liegt **PlanMyFamily.apk**.

## Schritt 6 – Download-Seite einschalten (optional, empfohlen)
1. **Settings** → **Pages** → Source: **Deploy from a branch** → Branch **main**, Ordner **/ (root)** → **Save**.
2. Nach 1–2 Minuten erreichbar:
   - App im Browser: `https://DEINNAME.github.io/planmyfamily/`
   - Download-Seite mit QR-Code: `https://DEINNAME.github.io/planmyfamily/download.html`

## Schritt 7 – Auf dem Tablet installieren
1. Am Tablet die Download-Seite öffnen (oder den QR-Code mit der Kamera scannen) → **App herunterladen**.
   Alternativ direkt: `https://github.com/DEINNAME/planmyfamily/releases/latest/download/PlanMyFamily.apk`
2. Benachrichtigung „Download abgeschlossen“ antippen bzw. in „Dateien → Downloads“ **PlanMyFamily.apk** öffnen.
3. Android fragt „Aus dieser Quelle installieren?“ → **Einstellungen** → **Dieser Quelle vertrauen** einschalten → zurück → **Installieren**.
4. Meldet Google Play Protect „Unbekannte App“: **Details** → **Trotzdem installieren** (normal bei Apps außerhalb des Play Store).
   Die normale App `PlanMyFamily.apk` enthält keine der von Google gesperrten Berechtigungen und lässt sich so installieren.
5. App öffnen → Mikrofon und Benachrichtigungen erlauben → weiter mit `INSTALLATION-ANDROID.md` (Kalender, Findmykids, Kiosk).

## Schritt 8 – Updates
- Neue Version von mir bekommen → im Repository nur die geänderten Dateien hochladen (meist `index.html`) → **Commit changes**.
- GitHub baut automatisch eine neue APK (neue Versionsnummer 1.10.2, 1.10.3 …).
- Am Tablet: **Familie → Allgemein → Jetzt aktualisieren** (ab der Version mit Update-Knopf). Gibt es eine neue Version, steht ein Punkt an „Familie“. Beim ersten Mal fragt Android nach der Erlaubnis, dass PlanMyFamily Apps installieren darf. Danach im Fenster von Android bestätigen. Alle Daten bleiben.
- Ersatzweg: am Tablet denselben Download-Link öffnen und installieren.

## Variante mit Ortung (Findmykids direkt auf dem Tablet)
Jeder Bau erzeugt zwei Dateien:
- **PlanMyFamily.apk** – die normale App (empfohlen, installiert sich über den Browser).
- **PlanMyFamily-Ortung.apk** – zusätzlich mit Benachrichtigungszugriff, um Findmykids-Meldungen auf dem Tablet zu lesen.

Google Play Protect blockiert Apps mit Benachrichtigungszugriff automatisch („App wurde zum Schutz deines Geräts blockiert“),
wenn sie über Browser, Messenger oder Dateimanager installiert werden. Über ein USB-Kabel vom PC (ADB) gilt diese Sperre nicht:
1. Am Tablet: Einstellungen → Über das Tablet → 7× auf „Build-Nummer“ tippen → Entwickleroptionen → **USB-Debugging** an.
2. Am PC die „Android SDK Platform-Tools“ von developer.android.com laden und entpacken.
3. Tablet per USB verbinden, am Tablet „USB-Debugging zulassen“ bestätigen.
4. Im Platform-Tools-Ordner eine Eingabeaufforderung öffnen: `adb install -r PlanMyFamily-Ortung.apk`
5. Danach USB-Debugging wieder ausschalten. Updates der Ortungs-Variante ebenso per `adb install -r`.
Beide Varianten haben dieselbe App-ID: Die Ortungs-Variante wird über die normale App installiert, Daten bleiben.

## Häufige Fragen
- **„App nicht installiert“ beim Update:** Die alte Version wurde mit einem anderen Schlüssel gebaut (z. B. eine Test-APK). Einmal deinstallieren, dann neu installieren.
- **„App wurde zum Schutz deines Geräts blockiert“:** Du hast die Ortungs-Variante über den Browser installiert. Nimm `PlanMyFamily.apk` oder installiere die Ortungs-Variante per PC (Abschnitt oben).
- **Workflow startet nicht:** Liegt `.github/workflows/android.yml` genau so im Repository? (Schritt 3.4)
- **Andere Familien sollen die App auch nutzen?** Der Download-Link funktioniert für jedes Android-Gerät; die Daten jeder Familie bleiben getrennt (eigenes Gerät bzw. eigenes Supabase-Konto).
