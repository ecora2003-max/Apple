# P7 Kategorien bearbeiten – native Checkboxen und Fertig-Aktion

Der In-Place-Editor der Compose-Mediathek verwendet den Originalzustand `LIBRARY_EDIT_CATEGORIES`. Die neue Bindung bleibt auf diesen Zustand begrenzt. Sie liest das tatsächlich vom Stock-Renderer `library3.f` erzeugte Kategorienintervall `N0` und verwendet die native Enum-ID und den absoluten LazyGrid-Index. Die Kategorien bleiben in der Originalreihenfolge. Hoch von der ersten Zeile und Lang-Hoch führen zur aktiven Mediathek-Rubrik. Die vorhandene Fertig-Aktion bleibt über die gemeinsame obere Aktionszeile erreichbar.

`LibraryCategoryEditorOwner.toggle` ergänzt den nativen Kategorie-Modifier vor dem bestehenden `K.S.c` mit `T0.D/T0.e` und einem echten FocusRequester. Die Bindung wird nach Compose- und Layoutbefestigung veröffentlicht. Fehlende Zeilen werden per bekanntem Index über `V.Y.j` materialisiert. Fokussieren zeichnet eine graue Füllung innerhalb der vorhandenen Komponente. Der vorhandene Haken kommt aus dem nativen Compose-Zustand. OK ruft einmal den originalen `library3.J`-Handler auf. Dessen Edit-Zweig aktualisiert die originale MutableState-Checkbox und `LibrarySections.setEnabled`. Fokusbewegung ändert den Zustand nicht. Scrollsichtbarkeit verbleibt beim nativen LazyGrid.

Die Fertig-Aktion sieht bei Kategorie- und Pin-Bearbeitung gleich aus, die beiden Originalhandler bleiben getrennt. `v1` behandelt Kategorien bei 0x193 mit `LX/u` und Pins bei 0x1ef mit `LK/w`. Die gemeinsame Toolbar registriert den tatsächlich gerenderten Button mit der nativen Fertig-Rolle. Die Arbeit verändert den ursprünglichen Commit-/Back-Pfad der Mediathek nicht.

`PatchLibraryCategoryEditorOwner` läuft nach `PatchLibraryContentOwner`. Die neue DEX-Stufe setzt fünf App-Hooks im vorhandenen Grid-, Modell-, Toggle- und Fragmentlifecycle. Die gepinnte Prüfung belegt die vorherigen P4-Hooks und die erhaltenen Originalinstruktionen und Zweige einschließlich des bestehenden Refresh- und Toolbarpfads. Wechsel aus dem Edit-Modus sperren weitere Edit-Aktionen sofort und entfernen die Region nach der Komposition. Sichtbarkeits- und Destroy-Hooks lösen veraltete Bindungen.

## Prüfstand

- Android-SDK-Kompilierung und D8 für API 30 bestanden. Die allgemeine JVM-Suite bleibt anwendbar.
- DEX-Stufenvergleich gegen den P7-Listen-Stage `8788549a260b62ade5f1083f8052db8ab71facf45f94cded57413f6efbf09bfb` bestanden. Privater Ausgang SHA-256 `584d36c38b6e9e967dab09f3e25efc09525d7aa4b98cceba2645ee50e49e8bb6`. Die Kombination mit dem geprüften Wave-3-Toolbar-Fertig-Stage `d5137073c208bcd8949cec581e3a23c378e9298d6d42b763f24b3192308e338c` bestand ebenfalls. Ihr privater Ausgang ist `c46e2936f5b96a055c1e664799b6806b876522923571945f5e2b7ae4423592e3`. Eine zweite Patchanwendung wurde abgelehnt.
- Geräteprüfung bleibt offen für Fokus, Originalhaken, Einzelauslösung, Speichern über Fertig, Back und den unveränderten Wiedereinstieg. Ein expliziter TV-Umordnungsmodus für Kategorien und Pin-Edit-Steuerungen benötigen weitere native Bindungen. Der Original-Pointerpfad bleibt erhalten.

Bezug zu NAV-003, NAV-004 und NAV-009 sowie Spezifikation §9 und M03.
