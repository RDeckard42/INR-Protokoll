# INR-Protokoll

Eine deutschsprachige Android-App ab Android 8.0 (API 26) zur lokalen Erfassung von INR-Messwerten.

## Google Drive

Unter **Einstellungen → Google Drive** in der Android-Dateiauswahl Drive und das gewünschte Konto wählen. Auf dem ersten Gerät **Neue Drive-Datei anlegen** verwenden. Auf weiteren Geräten **Vorhandene Drive-Datei verknüpfen** wählen und dieselbe Datei öffnen. Auch eine CSV-Sicherung aus der vorherigen App-Version lässt sich verknüpfen.

Die App stößt den Abgleich beim Öffnen, nach lokalen Änderungen und in regelmäßigen Abständen im Hintergrund an. Android kann Abgleiche im Hintergrund verschieben. Offline bleiben Daten lokal verfügbar. Haben beide Seiten seit dem letzten Abgleich unterschiedliche Änderungen, bleiben die Stände erhalten und die Einstellungen zeigen den Konflikt. Die verknüpfte Datei hat Versionsinformationen und kann in der App auch über den CSV-Import gelesen werden.

## Bedienung

- **Messung erfassen** öffnet das Formular mit Datum und Uhrzeit des Geräts. Beide Angaben lassen sich ändern.
- Pro Messung lassen sich die Ergebnisse von Altgerät, Neugerät und Arzt sowie eine mehrzeilige Notiz hinterlegen. Zum Speichern genügt ein Messwert. Dezimalkomma und Dezimalpunkt werden akzeptiert.
- Das Protokoll zeigt die neuesten Messungen zuerst. In der detaillierten Ansicht stehen Notizen und Aktionen direkt auf jeder Karte. In der kompakten Ansicht öffnet ein Tipp auf die Messung ihre Details mit **Korrigieren** und **Entfernen**.
- Unter **Einstellungen** lässt sich das Farbschema auf **Systemeinstellung**, **Hell** oder **Dunkel** setzen. Dort lässt sich auch zwischen **Kompakt** und **Detailliert** wechseln.
- **PDF speichern und drucken** speichert alle Messungen der aktuellen Ansicht in ihrer Anzeigereihenfolge. In der detaillierten Ansicht enthält die PDF auch Notizen. Nach dem Speichern öffnet sich die Android-Druckvorschau.
- Unter **Einstellungen → CSV-Sicherung** speichert **CSV exportieren** eine Sicherung am gewählten Ort. **CSV importieren** ergänzt die vorhandenen Daten aus einer Sicherung. Bereits vorhandene, identische Datensätze werden beim erneuten Import berücksichtigt.

## CSV-Format

Der Export verwendet UTF-8 mit BOM und Semikolon als Trennzeichen. Datum und Uhrzeit stehen im ISO-Format (z. B. `2026-12-09` und `14:30`). Der Import erwartet die Kopfzeile aus dem Export. Anführungszeichen und Zeilenumbrüche in Notizen werden beim Export und Import unterstützt.

Die App speichert das Protokoll im privaten App-Speicher. Exportdateien enthalten die Messwerte und Notizen im Klartext.

## Build

In Android Studio das Repository als Gradle-Projekt öffnen. Für die Kommandozeile werden ein JDK ab Version 17 und das Android SDK 35 benötigt.

```sh
./gradlew :app:assembleDebug
```

Die installierbare Test-APK liegt anschließend unter `app/build/outputs/apk/debug/app-debug.apk`.
