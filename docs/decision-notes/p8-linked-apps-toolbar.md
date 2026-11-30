# P8 · Native Toolbar für verknüpfte Apps

Die App übergibt an `Rb.m2.a` die tatsächliche Preference-Liste und die Toolbar-Aktionen derselben `SDKLinkedAppsSettingsFragment`-Komposition. `Rb.l2` führt die Aktionsliste an `Aa.C.a` weiter. Der gemeinsame Icon-Renderer `Aa.C.f` gibt den tatsächlichen Callback unverändert an `Aa.C.e` weiter. Dort existiert bereits der unmittelbar vor der nativen Aktion eingebundene Compose-Fokus-Modifier. Die ergänzte Abfrage übernimmt ausschließlich Modelle aus dem verifizierten Producer und nur, wenn der gemeinsame Top-Owner die Aktion noch keinem eigenen Scope zugeordnet hat.

Im Normalzustand enthält die Liste Bearbeiten. Im Bearbeitungszustand enthält sie Abbrechen und abhängig von der vorhandenen Auswahl und dem Original-Ladezustand zusätzlich Widerrufen. Die native Reihenfolge „Widerrufen, Abbrechen“ bleibt erhalten. Ein neuer Toolbar-Einstieg bevorzugt Abbrechen bzw. im Normalzustand Bearbeiten. Hoch von der ersten erreichbaren Auswahlzeile führt zur lokalen Aktion. Herunter führt zur ersten belegten Zeile. Die lokale Gruppe verwendet ihre tatsächlichen nativen Fokusereignisse. Der Owner ruft keinen Callback direkt auf. Explizites OK auf einem aktuell bestätigten Originalziel geht an dessen unverändertes Steuerelement.

W15-Integrationskandidat. `PatchLinkedAppsToolbarOwner` ist nach `PatchLinkedAppsSettingsOwner` in `classes3.dex` anzuwenden. Der neue Anker liegt bei 0x1c6 im Originalrenderer-Aufruf mit bereits eingebundener Listenmeldung. Register und Callback-Pfade wurden am privaten W15-Bestand gelesen. W16 JVM-, SDK-/D8- und DEX-Prüfung bestanden; native Geräteabnahme offen. Weder Konto-, Login-, PIN- noch Zahlungsrouten sind Teil des Eingriffs. Die alte Karaoke-Komponente hat ein kompiliertes Ziel und drei originale Checkboxen. Ein tatsächlicher Einstieg aus den aktuellen Einstellungen wurde statisch nicht belegt.

## Gebundener Widerrufs-Receiver und Rückkehrgrenzen

W19 im Vergleich mit dem exakten Original 7.0.0/1614. Bearbeiten (`F7.o`, Discriminator 9) und Abbrechen (`F7.p`, Discriminator 6) verwenden das in Feld `b` gebundene Fragment und dessen ViewModel. Abbrechen beendet den Editmodus und setzt das Auswahlset zurück. Die Zeilenauswahl über `SDKLinkedAppsSettingsFragment$a` meldet ausschließlich die Auswahl an das gebundene ViewModel.

Auch der tatsächliche Widerrufs-Callback `fragment.D` ist fragmentgebunden. Die Factory übergibt das Fragment an den Kotlin-Konstruktor. `D.invoke` liest `c.receiver` und bezieht daraus über `s1()` das ViewModel. Der öffentliche Getter `c.getBoundReceiver()` liest exakt dasselbe Feld. NAV-095 verlangt nun für die lokale Revoke-Zuordnung dieselbe Fragmentinstanz. Vor der Übergabe eines bestätigten OK muss zusätzlich der sichtbare, angehängte Compose-Host zur aktuellen View des sichtbaren, fortgesetzten Fragments gehören. Der Owner ruft weder den Callback noch den ViewModel-Getter auf.

Die native Auswahloperation prüft Auswahl und laufende Verarbeitung. Der Coroutine-Abschluss veröffentlicht den aktualisierten Zustand und meldet das Ergebnis an `Ua.j` (Fall 9). Bei verfügbarem Fragmentkontext zeigt dieser einen Toast. Ein zusätzliches Bestätigungs- oder Accountfenster folgt aus diesem Callback nicht. Der kompilierte Navigationsgraph enthält die Linked-Apps-Fragmentdestination `0x7f0a09c4`. Kontobedingte Erreichbarkeit und konkreter Fokus nach Rückkehr bleiben am Gerät zu prüfen.

Der separate Equalizer-Einstieg `SettingsFragment.s1` übergibt das konfigurierte System-Intent mit Requestcode 112 an `startActivityForResult` und behandelt einen fehlenden Empfänger. Die fremde Oberfläche, ihre Ergebnisdaten und der tatsächlich wieder fokussierte App-Eintrag bleiben geräteabhängig. Der Rückkehrpfad erhält keine zusätzliche Navigation. Ein Widerruf wurde nicht ausgeführt.

```sh
python3 -B tools/verify_linked_apps_return_contract.py --build-tools "$BUILD_TOOLS" "$ORIGINAL_BASE" "$W19"
```

Der Prüfer vergleicht Original und Kandidat für die relevanten Methoden in DEX 2–4 einschließlich Switchdaten, Catchtabellen und Kotlin-Klassenhierarchie sowie den Navigationsgraphen. Nur die beiden bestehenden Einfügungen im Toolbar-Producer werden mit ihren exakten Registern und rückübersetzten Sprungzielen berücksichtigt. Der JVM-Test prüft unter anderem fremde, per `equals` gleich erscheinende Fragmente, fehlende bzw. ausgetauschte Wurzeln und veraltete Receiver. Der tatsächliche Android-Fokus, eine Kontoaktion und die Rückkehr aus dem Systempanel sind damit nicht abgenommen.
