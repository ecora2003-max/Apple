# P8 · Diagnose und verknüpfte Apps

## Diagnose

`PatchDiagnosticsReadingOwner` reicht den Original-Modifier und seinen nativen `K.j1`-ScrollState unmittelbar vor der vertikalen Scroll-Komponente `K.e1.c` an `DiagnosticsReadingOwner` weiter. FocusRequester und Fokusbeobachtung binden den bereits vom nativen Scrollable delegierten FocusTarget. Der statische Text bleibt am Original. Der Owner registriert nur einen belegten, tatsächlich scrollbaren Viewport, dessen Layout die native Höhe, aktuelle Position und obere Scrollgrenze liefert.

OK am bestätigten Viewport-Fokus aktiviert den bestehenden `ViewportReadingMode`. Hoch/Runter bewegt die originale Scrollposition pro Schritt um 60 Prozent der tatsächlichen Viewport-Höhe, an der Originalgrenze begrenzt. Neue Schritte, Fokusverlust und Fensterausgänge beenden alte Animationen. Bei einer anderweitig laufenden nativen Scrollbewegung konkurriert kein TV-Auftrag. OK oder Back verlässt zuerst den Lesemodus. Ein nachfolgendes Back bleibt dem Original. Statische Inhalte werden nicht zu Aktionen.

## Verknüpfte Apps

`PatchLinkedAppsSettingsOwner` hängt die tatsächlich erzeugte `SDKLinkedAppsSettingsFragment`-Liste am vorhandenen Settings-Owner ein. Im ursprünglichen Bearbeitungszustand identifiziert der tatsächliche App-Identifier aus der geprüften `Ra.O`-Selection-Closure die Zeile. Außerhalb des Bearbeitungszustands bleiben diese Zeilen statisch. OK auf einer bestätigten Auswahlzeile folgt dem Original und verändert nur deren native Auswahlliste. Der separate native Toolbarpfad für Abbrechen oder Widerruf und sämtliche Prüfungen und Ergebnisse verbleiben beim Original. Der Owner liest den Bezeichner nur für die Fokusidentität und protokolliert ihn nicht.

Bezug zu NAV-047 und Spezifikation §§ 10.1–10.3, F05 und M02. JVM-Suite, Android-SDK-/D8-Prüfung und beide normalisierten DEX-Vergleiche auf der privaten Wave-11-Basis nach Download-Location-Einfügung bestanden. Fokusbestätigung und Sichtbarkeit im Diagnosefenster, Fernbedienungs-Back sowie die bedingte Linked-Apps-Bearbeitungsleiste und ihre tatsächlichen Ergebnisse stehen für die Geräteabnahme aus. Die Toolbar erhält durch die Listenbindung keine neuen Pfeilkanten. Externer Equalizer, konto-/regionsbedingte Formulare, Passcode und Zahlungsvalidierung bleiben bei ihren nativen Grenzen. Der Hauptsettings-Producer belegt den Originalschalter für Hörverlauf. Eine separate Clear-/Reset-Aktion war dort im statischen Audit nicht belegt.
