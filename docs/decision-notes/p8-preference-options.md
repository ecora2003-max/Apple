# P8 · Native Einzelauswahl-Einstellungen

## Belegte Route

`ListPreferenceFragment.PageContent` verwendet die originale, vom Fragment gelieferte `List<Ra.P>`, den tatsächlichen Präferenzschlüssel und die native ausgewählte Option. Der originale LazyColumn-Eintrag delegiert an `ListPreferenceFragment$a.invoke`; dieser erzeugt den ursprünglichen Auswahlhandler `K.g0` mit Fragment und originalem Zustandsobjekt und übergibt ihn an `Rb.z2.a`. Der native Renderer iteriert die Optionen in der Originallistenreihenfolge und verknüpft jede echte Option mit `Rb.x2` und dem originalen Selectable-Modifier `Z.c.b`. Der ursprüngliche ausgewählte Zustand, Radio-/Checkmarkdarstellung und Werte-/Berechtigungsprüfung bleiben beim Originalhandler.

## Eingabe und Fokus

`PreferenceOptionOwner` markiert ausschließlich die tatsächliche Fragment-/Callback-Identität. Ein vollständiger, eindeutig identifizierbarer Optionssatz ist Voraussetzung für eine graphbasierte Übernahme. Die stabile ID beruht auf dem nativen typisierten Wert, nicht Text, Bild, Position oder Übersetzung. Doppelte, unbekannte oder nicht vorhandene Werte führen nicht zu Phantomzielen. Der native Fokusrequester wird direkt am echten Selectable eingebunden und meldet bestätigten Fokus; eine zusätzliche graue Fläche ist vom originalen ausgewählten Zustand getrennt. OK ruft ausschließlich den ursprünglichen Zeilenhandler einmal auf. Die lokale Reihenfolge ist vertikal, die obere Kante nutzt die vorhandene registrierte bzw. native Toolbar. Nicht vollständig belegte Zustände bleiben native. Bei FocusRequester-Übergängen wird der unveränderte vollständige Graph nicht aufgrund kurzzeitigen Fokusverlusts entfernt.

Die Optionen gehören zu einem gemeinsamen nativ komponierten Lazy-Eintrag. Fokuspositionierung nutzt dessen originalen Compose-Bindungs-/Bring-Into-View-Pfad. Spezifischer visueller RowBottom-Anker, Animation und Rückkehr über neu erzeugte Fragmente sind nicht bewiesen; insbesondere auf einem TV prüfen. Das ist **kein** allgemeiner Owner für Haupt-Einstellungen, Crossfade-Regler, EQ, Atmos-Sonderdialoge oder Formulare.

## Prüfnachweis

- `PatchPreferenceOptionOwner.java` patcht nur Klassen 3: `ListPreferenceFragment$a.invoke` PC 0xc1 (Tag echter Producer/Originalcallback) und `Rb.z2.a` PC 0x136 (native selektierbare Zeile vor dem Originalmodifier). Der vollständige normalisierte DEX-Vergleich über `verify_preference_option_owner.py` gegen Wave4 bestand einschließlich Originalregister, Branches und sonstigem Code.
- `PreferenceOptionOrderTest` bestätigt echte Reihenfolge, stabile typisierte Werte/Enums, doppelte oder unbekannte Werte und leere Liste. Modell-/SDK/D8-Prüfung bestanden. Geräte-, Dialogscope- und Sichtnachweis bleiben offen. Keine Änderungen an Präferenzwerten, Autofokus-Aktion, Audio-/Abo-Regeln oder Dolby-Atmos-Logik.

Abhängigkeit: NAV-003/004, NAV-009/016; Spezifikation §10.2, F02–F06, M02. Echte vollständig integrierte Einstellungsfamilien und P8-Abnahme bleiben offen.
