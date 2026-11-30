# U24 · Synchronisierte Liedtexte

## Native Zeitzeile

Der Philips-Befund stammt laut Nutzer von U22. Im lokal hashgeprüften U22-APK liest `PlayerLyricsViewFragment.y2` die Wiedergabeposition des nativen MediaBrowsers und aktualisiert den TTML-TimeProcessor. Seine Callback-Handoffs `$m/$o` liefern die Daten auf dem UI-Handler an `g1.P`. Beide synchronisierten Adapter, `S0` für Zeilen und `x` für Wort-Timing, übergeben die aktuelle Recycler-Position an `K.b(II)`.

`K.b` schreibt den ersten Parameter vor jedem Scroll-Guard nach `PlayerLyricsViewFragment.G0`. Das Original positioniert genau diesen Index über `LinearLayoutManager.u1` und veröffentlicht ihn anschließend über `setCurrentHighlightedLine`. Der bereits integrierte TV-Hook umschließt nur die Positionierung. `onCreateView` und die Resetpfade von `w2` setzen `G0` auf −1. Die Ziel-ID stammt aus dem realen Adapter, dem aktuellen `BaseContentItem`, dem `SongInfoPtr`, dem Vers-Typ und der eindeutigen `LyricsLineNative.getLineId()`. Bei beiden Renderern ist der positionierte Slot vom zeitlich zusätzlich gelieferten zweiten Index unterscheidbar.

## Fernbedienung und Fokusrückkehr

Erst ein verschiedener, tatsächlich fokussierter Vers nach Up oder Down innerhalb des Textes setzt die manuelle Leseposition. Bei einem noch nicht montierten Ziel schützt nur der ausstehende gerichtete Auftrag seinen einmaligen nativen Indexsprung. Abbruch oder Ablauf des Auftrags beendet diesen vorläufigen Schutz.

Rückkehr auf die echte, aktuell gesungene Zeile gibt die automatische Positionierung frei. Das gilt beim gerichteten Verswechsel und bei bestätigter Rückkehr aus der lokalen Kopfzeile, dem Bedienfeld oder einem modalen Fenster. Ein Zeitwechsel zur gerade manuell gelesenen Zeile genügt dafür allein nicht. Temporärer Fensterfokusverlust sowie der Wechsel zu einer Aktion erhalten eine bereits erworbene manuelle Pause. Der Austausch des nativen Liedtextmodells und das Entfernen des Panels geben die Pause frei.

Beim Freigeben setzt der Owner das native Force-Follow-Feld `T0`. Beim nächsten echten `K.b`-Callback berücksichtigt das Original dieses Feld vor seinen Idle-/Positionsbedingungen, quittiert es bei gültigen Indizes und darf wieder selbst positionieren. Ohne neuen Callback, etwa bei pausierter Wiedergabe, löst die Freigabe keine Wiedergabeaktion aus.

Bei aktivem Mitlesen kann ein tatsächlicher nativer Positionscallback den Fernbedienungsfokus mitführen. Voraussetzung ist der vorher bestätigte Fokus in der Versgruppe desselben aktiven Fensters. Erst wenn der Recycler den aktuellen, vollständig sichtbaren Originalholder gebunden hat, erhält dessen View den Android-Fokus. Bei einer konkurrierenden Eingabe, anderem Pane, geändertem Zeit-/Modellziel oder fremdem Fokus entfällt die Übergabe. Die native Liste übernimmt den Scroll. Die nächste Richtung arbeitet mit dem übernommenen Vers. Ein laufender manueller Lesemodus verschiebt den Fokus durch Zeitereignisse nicht.

Fokusdarstellung, Anforderung und OK vergleichen bei einem recycelten Holder den Original-Holder-Tag, seine Adapterposition und die aktuelle TTML-ID. Bei neuer Bindung einer zuvor abgehängten View entsteht ein neuer Control. Der native Zeilenklick bleibt an die ausdrückliche Aktivierung gebunden.

## Nachweis

Die Hostfälle prüfen Richtungen und Scopewechsel, Rückkehr bei geändertem Playback-Index, Modalrückgabe, mehrfach gemeldete Ereignisse, Fokusverlust durch Recycling sowie abgelaufene Playback-Ziele. `tools/test-lyrics-native-lines.sh` führt den produktiven Zeilenleser gegen getrennte JVM-Fixtures beider Adapter aus. Mitgeprüft sind fehlende, doppelte und wiederverwendete IDs, Modellwechsel und die ausschließliche Änderung des Follow-Flags. `tools/test-view-focus-identity.sh` prüft die native Control- und Zeichenbindung bei Fokusgewinn und Holderwechsel.

Die sichtbare Fokusfolge bei laufender Musik mit Zeilen- und Wort-Timing sowie übergroße Verse bleiben auf dem Philips zu prüfen. Für eine nur teilweise sichtbare Zeile führt der Owner keinen weiteren Scroll aus. Der Gerätebefund weist keine installierte APK-Prüfsumme nach.
