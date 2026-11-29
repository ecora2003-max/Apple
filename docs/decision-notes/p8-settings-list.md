# P8 · Haupteinstellungen, Crossfade-Optionen und Atmos

## Native Haupteinstellungen und Crossfade

Die beiden ursprünglichen `PageContent`-Methoden melden ihre echten Preference-Modelllisten. `Rb.m2.a` meldet denselben LazyColumn-Builder und dessen `LazyListState`. Nur diese beiden Produzenten erhalten einen Owner. `Rb.r2.a` ergänzt die Fokus- und Placement-Modifier vor dem originalen Zeilen-Control. Das ursprüngliche Layout bleibt maßgeblich. Bei Kurz-/Lang-OK bekommt ausschließlich die bestätigte Zeile den ursprünglichen nativen Eingabepfad. Die Fokusfarbe liegt im Compose-Modifier. Auswahl, Checkmark, Playbackzustand und Click-Handler bleiben am Original.

`SettingsListOrder` zählt den optionalen Seitentitel und führenden Slot, tatsächliche Gruppenkopfzeilen, Fußnoten, Abstände und statische Zeilen für den nativen Index mit. Nur unterstützte, aktivierbare Zeilen treten in den TV-Graphen ein. Die Identität verwendet den nativen Preference-Key oder den gepinnten Callback-Typ mit numerischem Discriminator. Mehrdeutige Rollen, der Crossfade-Regler und die nicht angebundene Preset-Zeile bilden explizite Unterbrechungen; an diesen Grenzen bleibt die Originaleingabe zuständig. Kein Vergleich lokalisierter Zeilentitel und keine Zielsuche über Bildschirmpositionen.

`SettingsListOwner` meldet die realisierten Zeilen mit dem Compose-Placement- und Disposal-Lifecycle an. Noch nicht sichtbare Ziele materialisiert der originale LazyListState über den bekannten Index in einem Auftrag. Ein begrenztes `EnsureVisible` nutzt anschließend die nativen Viewport- und Zeilenmaße. Auf dem Gerät sind das Verhalten der nativen Bring-into-View-Animation gegenüber der eigenen Positionsanimation, der erste Fokus, die echte Fernbedienungs-OK-Weitergabe und die Rückkehr zur vorigen Einstellungszeile offen.

## Dolby-Atmos-Optionen

`BasePreferenceFragment.onViewCreated` bindet durch `AtmosPreferenceOwner.attach` ausschließlich die originale Atmos-Fragmentklasse im TV-Modus. Der Aufruf folgt der nativen Adapterzuweisung. Der Owner nimmt die Auswahlobjekte aus dem Fragment und ihre tatsächliche Position aus dem AndroidX-Preference-Adapter. Der originale Preference-Key identifiziert jede Checkbox. Anhand des bestätigten Adapterindex wird höchstens der jeweilige native Holder abgefragt. Statische Zeilen werden nicht registriert.

Die beim Einstieg ausgewählte native Option ist das initiale Fokussierziel, wenn das Fenster noch keinen nativen Zeilenfokus meldet. Auswahl und grauer Fokus bleiben getrennt. Der Originalklick läuft über die bestehende Preference-Zeile und deren vorhandene Auswahl-/Persistenzlogik. Die Prüfung erhält die übrigen DEX-Instruktionen, einschließlich der Atmos-Verfügbarkeit, des Audioformat-Patches und der ursprünglichen Atmos-Auswahlmethode. Die tatsächliche Geräteverfügbarkeit, das Wählen und Wiederaufnehmen sowie Atmos-Ausgabe am Philips bleiben offen.

## Equalizer und weitere Regler

Der EQ-Eintrag in `SettingsFragment.s1` übergibt das ursprüngliche `android.media.action.DISPLAY_AUDIO_EFFECT_CONTROL_PANEL` mit Session- und Paketinformationen an das vom Gerät verfügbare Android-Panel. Der Originalpfad behandelt einen fehlenden Empfänger mit `ActivityNotFoundException`. Das zusätzlich gebündelte `EQActivityFragment` ist kein belastbarer Ersatz. Dessen `onCreateView` endet im geprüften DEX nach dem nativen Spinner-Lookup in `throw null`. Ein Zweig des Legacy-Seekbar-Callbacks endet ebenfalls so. Die geräteabhängige externe EQ-Oberfläche bleibt daher beim Original. Ein eigener Crossfade-Wertänderungsmodus und die reale EQ-Übergabe/Rückkehr bleiben offen.

## Nachweise

- `SettingsListOrderTest` besteht für statische LazyColumn-Slots, Crossfade-Indexverschiebung am Regler und mehrdeutige Rollen. Der vollständige JVM-Satz und die Android-SDK-/D8-Prüfung mit API 30 liefen erfolgreich.
- `PatchSettingsListOwner` und `verify_settings_list_owner` verglichen fünf genaue Einfügepunkte in vier nativen Methoden in `classes3.dex` auf der eingefrorenen Wave-4-Basis. `PatchAtmosPreferenceOwner` und `verify_atmos_preference_owner` bestätigten darauf die einzelne Preference-Lifecycle-Einfügung. Beide Prüfer vergleichen die originalen Opcode-/Register-/Sprungvertragsdaten und alle übrigen normalisierten DEX-Methoden.
- Abhängigkeiten und Grenzen: NAV-003/004, NAV-009/016 sowie Spezifikation §10.2, F04–F06 und M02. Die Tests belegen statische Integration und Modellverhalten. Native Android-/Philips-Abnahme bleibt offen.
