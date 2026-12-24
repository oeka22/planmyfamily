
## 8. Ortung „Wo ist wer“ (Home Assistant, Findmykids)
PlanMyFamily zeigt nur Orte (Zuhause, Schule, Sport, Unterwegs), keine Karte und keine Koordinaten.
Bitte mit den Kindern absprechen.

**A) Home Assistant erlauben (einmalig):** in `configuration.yaml` ergänzen und HA neu starten:
```yaml
http:
  cors_allowed_origins:
    - https://DEINNAME.github.io
```
Token: HA → Profil → Sicherheit → „Langlebige Zugriffstoken“ → in PlanMyFamily unter Familie → Ortung →
„Home Assistant verbinden“ eintragen (bleibt nur auf dem jeweiligen Gerät).

**B) Kinder über die Home-Assistant-App (empfohlen, offiziell):** App auf dem Handy des Kindes, Zonen in HA
anlegen (Einstellungen → Bereiche & Zonen, z. B. „Schule“). In PlanMyFamily je Person `person.emir` usw. eintragen.

**C) Findmykids (Brücke über Benachrichtigungen, nur Android):**
Wer ein iPhone nutzt: Ein Android-Gerät dient als Brücke – am einfachsten das Wandtablet selbst (Android) oder ein altes Android-Handy, das zu Hause am Strom liegt. Darauf die Findmykids-Eltern-App mit demselben Konto anmelden.
1. Home-Assistant-App auf diesem Android-Gerät installieren.
2. App → Einstellungen → Companion App → Sensoren verwalten → „Letzte Benachrichtigung“:
   zuerst Benachrichtigungszugriff erlauben, dann unten bei „Sensoreinstellungen“ die **Allow-Liste nur auf Findmykids** setzen, dann einschalten.
3. Den Sensornamen (z. B. `sensor.pixel_8_last_notification`) in PlanMyFamily bei „Findmykids-Meldungen“ eintragen.
4. Unter „Findmykids & Benachrichtigungen testen“ eine echte Meldung einfügen und prüfen, ob sie verstanden wird.
   Schulnamen o. Ä. unter „Orte und Stichwörter“ ergänzen.
Grenzen: inoffizieller Weg – ändert Findmykids die Texte, muss man Stichwörter anpassen. iPhones erlauben das Mitlesen
fremder Benachrichtigungen nicht. Die Claude-Version kann Home Assistant nicht erreichen (dort: von Hand oder per Sprache).

Erkannte Findmykids-Meldungen (Stand 17.12.2026): „🚶 Emir geht – bis Zuhause und werde um ~14:37 dort sein“, „🚌 Elyas fährt – bis Home …“, „⬅️ Elyas hat MCG verlassen“. Unterwegs-Meldungen zeigen Ziel und Ankunftszeit; 20 Minuten nach der Ankunftszeit steht „vermutlich Zuhause“.

Auch erkannt: „➡️ Emir ist in MCG angekommen“, „Elyas ist bei Oma angekommen“ (unbekannte Orte werden mit ihrem Namen angezeigt), „⬅️ Elyas hat Fußballplatz verlassen“.

## 9. Ausrichtung
Anpassen → Allgemein → „Ausrichtung des Bildschirms“: automatisch, Querformat oder Hochformat. Spaltenzahl im Ruhebild getrennt für Quer- und Hochformat. „Ruhebild automatisch einpassen“ verkleinert alles, wenn es nicht auf den Bildschirm passt. Mit „Vollbild“ (Familie → Allgemein) versucht die App auf Android, die gewählte Ausrichtung zu sperren; sicherer ist die Drehsperre des Tablets bzw. Fully Kiosk (Einstellung „Bildschirmausrichtung“).

## 10. Neue Bereiche (V1.8)
- Einkauf (Kategorien automatisch, im Laden am Handy abhaken), Speiseplan (Woche, Zutaten → Einkaufsliste), Pinnwand,
  Belohnungen (unter Aufgaben → Belohnungen, Einlösen mit Eltern-PIN), Infos (Notfallnummern, Kontakte, Fristen),
  Packliste je Fach (Familie → Schule <Name>).
- Sprache je Person: Familie → Person bearbeiten → Sprache; am eigenen Handy oben auf das Personen-Symbol tippen.
- „Woche planen lassen“ und „Zettel scannen“ brauchen Claude und gehen nur in der Claude-Version.
- Systembenachrichtigungen: Familie → Hinweise & Warnungen → „Benachrichtigungen aufs Gerät“ (wenn die App im Hintergrund offen ist).

## 11. Gebetszeiten
Gleiche Berechnung wie die Miqat-App (Diyanet als Standard, weitere Methoden). Familie → Islamische Gebetszeiten: Moschee, Ort,
Koordinaten, Minuten-Anpassung an den Kalender der Moschee, „Gebete als Aufgaben“. Der automatische Abgleich mit den
veröffentlichten Zeiten der Moschee nutzt die Websuche von Claude und geht nur in der Claude-Version.

## 12. Moschee über Mawaqit, Profilbilder
- Familie → Islamische Gebetszeiten → „Moschee über Mawaqit“: Moschee suchen und übernehmen. Die eigenständige Version nutzt die
  öffentliche Mawaqit-Suche (liefert die heutigen Zeiten, Cemaat-Abstände und Freitagsgebet) und gleicht täglich ab.
  Sollte Mawaqit den Abruf aus dem Browser blockieren: offizielle Mawaqit-Integration für Home Assistant
  (github.com/mawaqit/home-assistant) – Anbindung an PlanMyFamily folgt mit dem Home-Assistant-Modul.
- Profilbilder: Familie → Person antippen → „Foto aufnehmen“ oder „Bild wählen“ (quadratisch, 192 px, mit synchronisiert).

## 13. Glaube & Religion, Gebetsalarme
- Familie → „Glaube & Religion“: optionales Modul „Islamische Gebetszeiten“ (Standard aus). Weitere Module können dazukommen.
- Gebetsalarme je Gebet (Zeitpunkt, Ton, eigene MP3 z. B. Adhan). MP3-Dateien werden nur auf dem jeweiligen Gerät gespeichert.
