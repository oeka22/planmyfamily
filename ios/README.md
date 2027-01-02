# PlanMyFamily für iPhone und iPad

Dünne iOS-Hülle (Swift, WKWebView) um dieselbe `index.html` wie auf Android. Ab iOS/iPadOS 17.5.

| Datei | Wofür |
|---|---|
| `build-web.mjs`, `web/` | macht aus `../index.html` die iOS-Fassung (Texte ohne Android/Claude, Brücke, vorgeplante Meldungen, Schriften) |
| `App/` | iOS-Programm: `Bridge.swift` ist das Gegenstück zu `Bridge.java` |
| `project.yml` | Bauplan, aus dem XcodeGen das Xcode-Projekt erzeugt |
| `test/` | Browser-Test (`web.cjs`), Test und App-Store-Bilder im Simulator (`simulator.sh`) mit der erfundenen Familie „Sommer“ |
| `../.github/workflows/ios.yml` | baut und testet automatisch; „Run workflow“ lädt zu Apple hoch |

**Wichtig:** Bricht `build-web.mjs` mit „Text nicht gefunden“ ab, wurde ein Text in `index.html` geändert. Dann die Stelle in `build-web.mjs` anpassen. Die Android-App ist davon nicht betroffen.

## Unterschrift
`hochladen.sh` benutzt absichtlich nicht Apples „Cloud Signing“: Steht im Namen des Apple-Kontos ein Umlaut, ist die Unterschrift ungültig („Invalid Signature“, [Apple-Forum](https://developer.apple.com/forums/thread/848968)). `apple.mjs` legt bei jedem Lauf ein Zertifikat und das Profil „PlanMyFamily GitHub“ an und ersetzt dabei nur die eigenen vom letzten Lauf.

## Secrets zum Hochladen (GitHub → Settings → Secrets and variables → Actions)
`ASC_KEY_ID`, `ASC_ISSUER_ID`, `ASC_KEY` (ganzer Inhalt der .p8-Datei, Rolle „Admin“) und `APPLE_TEAM_ID`. Nie als Datei ins Repository legen: Es ist öffentlich.

## Unterschiede zu Android
- Nicht möglich auf iOS: andere Apps starten, Display ganz ausschalten, Findmykids-Meldungen mitlesen, Update-Knopf (das macht der App Store), Lichtsensor (stattdessen Sonnenstand).
- Die Kamera-Gesichtserkennung ist in der iOS-Fassung aus, weil Apple sie vor allem bei Kindern streng prüft. „Wer bist du?“ zum Antippen bleibt.
- iOS hält Apps im Hintergrund an. Wecker, Timer, Aufgaben-Erinnerungen, Termine und Gebetszeiten werden deshalb vorab als Meldungen geplant (bis 60 Stück, 8 Tage). Steht das Gerät auf lautlos, bleiben diese Meldungen stumm.
