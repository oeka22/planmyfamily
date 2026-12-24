# PlanMyFamily

Familienplaner für ein Wandtablet: Ruhebild, Aufgaben & Routinen, Kalender (Google), Einkauf, Speiseplan, Pinnwand,
Schule & Prüfungen, Wecker & Timer, Sprachassistent, Ortung (Findmykids) und optional islamische Gebetszeiten.

## ⬇ Android-App herunterladen
**[PlanMyFamily.apk (neueste Version)](../../releases/latest/download/PlanMyFamily.apk)** · oder die
[Download-Seite mit QR-Code](download.html) über GitHub Pages öffnen.

## Inhalt
| Datei/Ordner | Wofür |
|---|---|
| `index.html` | die komplette App (läuft im Browser, auf GitHub Pages und in der Android-App) |
| `download.html` | Download-Seite mit QR-Code für Tablets |
| `android/` | Android-App (Java), wird automatisch von GitHub gebaut |
| `.github/workflows/android.yml` | Bauanleitung für GitHub Actions → erzeugt bei jeder Änderung eine neue APK unter „Releases“ |
| `ANLEITUNG-GITHUB-ANDROID.md` | Schritt-für-Schritt: Repository anlegen, Schlüssel hinterlegen, App bauen, aufs Tablet laden |
| `INSTALLATION-ANDROID.md` | Einrichtung auf dem Tablet (Kalender, Findmykids, Kiosk, Stimme) |
| `EINRICHTUNG.md`, `supabase-setup.sql` | Sync zwischen Tablet und Handys, Google, Home Assistant u. a. |

Der Signaturschlüssel liegt in `android/app/planmyfamily.keystore` – nicht löschen oder austauschen, sonst lassen sich Updates nicht mehr drüberinstallieren.

## Gesichtserkennung (Testversion)

Familie → Gesichtserkennung → bei der Person „Aufnehmen“. Danach erkennt das Tablet beim Antippen des Ruhebilds, wer davorsteht. Die Gesichtsdaten (nur Zahlenwerte, keine Fotos) bleiben auf dem Gerät. Programm und Modelle liegen im Ordner `face/`.

## Alte Tablets (Android 7)

`PlanMyFamily-Alt.apk` läuft ab Android 7.0. Auf dem Tablet im Play Store „Android System WebView“ und „Chrome“ aktualisieren. Die Fassung entsteht beim Bauen automatisch aus `index.html` (`tools/alte-tablets.mjs`), es gibt also nur eine Quelle.
