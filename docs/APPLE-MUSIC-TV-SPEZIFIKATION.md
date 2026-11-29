# Apple Music TV – verbindliche Gesamtplanung der Navigation

**Stand:** Planung, 29.11.2026  
**Projekt:** TV-Anpassung der Apple Music Android-App für Philips 55OLED708/12 (Google TV)  
**Gegenstand:** Layoutbasierte Fernbedienungsnavigation, native Fokusdarstellung, Auswahlzustände, animierte Positionierung, vollständige Abdeckung der interaktiven App-Bereiche und schrittweise Migration.  
**Implementierungsstatus:** Neue Navigation nicht begonnen. Die unveränderte Original-APKM und die vorbereitete Atmos-ARMv7-Arbeitsbasis sind statisch geprüft; siehe BASELINE.md. Alle beschriebenen neuen Navigationsmechanismen sind Sollzustände, nicht bereits implementiert oder am Fernseher validiert.

> **Repository-Hinweis (29.11.2026, aktualisiert):** Der private Drive-Ordner „Apple Music“ enthält die unveränderte, verifizierte Originaldatei und die neu vorbereitete Atmos-Basis ARMv7 ohne alte Navigation. Dateinamen, Prüfsummen, Patchdetails und verbleibende P0-Prüfungen stehen in [BASELINE.md](BASELINE.md). Die früheren lokalen Befunde in dieser Spezifikation beziehen sich auf die modifizierte Referenz. Beispiele aus dem persönlichen Suchverlauf wurden für die öffentliche Dokumentation neutralisiert; die Navigationsregeln bleiben unverändert.

## 0. Konsistenzprüfung und verbindliche Entscheidungen

Die Planung ist als Architektur tragfähig, wenn folgende bisherige Unklarheiten aufgelöst werden. Die letzte explizite Nutzerentscheidung gilt vor älteren widersprechenden Vorschlägen.

| Konflikt bzw. Lücke | Verbindliche Auflösung |
|---|---|
| Fokus zuerst, Scroll danach versus noch nicht erzeugtes Listenelement | Bei geladenem und realisiertem Ziel zuerst echten Fokus setzen; andernfalls Ziel anhand Datenindex bestimmen, gezielt materialisieren und dann echten Fokus setzen. Niemals mittels stückweisem Scrollen nach Zielen suchen. Kann ein Container technisch nur beim Materialisieren scrollen, ist ein einziger gezielter Übergang zulässig; keine Suchschritte oder simulierte Fokusrechtecke. |
| Bildschirmanalyse versus layoutbasierte Navigation | Daten-/Layoutreihenfolge, stabile IDs und deklarierte Nachbarschaft entscheiden. Maße dienen ausschließlich Sichtbarkeit, Clipping, Positionierung und Animation. Kein globales geometrisches Ranking. |
| Alle Knöpfe grau bei Fokus versus bereits weiße Hauptaktionen | Normale Aktionen erhalten formgerechte graue Fokusfläche. Bereits dauerhaft kontraststark gefüllte Hauptaktionen behalten Originalfüllung und -symbol und werden wie Inhaltskacheln skaliert; benachbarte Aktionen werden dezent abgedunkelt. |
| Fokusblase in oberer Leiste versus Fokus außerhalb | Realer Fokus existiert ausschließlich am tatsächlich angesteuerten Element. Eine zurück zur ausgewählten Rubrik animierende, dezente Blase kann außerhalb der Leiste die Auswahl optisch begleiten; sie darf nicht wie ein zweiter gleichwertiger Fokus wirken. |
| Blaue Farbe versus bereits blau getönter Hintergrund oder laufende Wiedergabe | Blau ist ein Marker für ausgewählt/aktiv, nicht pauschal für jeden Klick. Vorhandene dynamische Albumfarben, destruktive Farben, Fortschrittszeichen oder Cover werden nicht pauschal überschrieben. |
| Anklickbare Überschrift versus bloße Überschrift | Anklickbare Überschrift mit echter Aktion ist separates Fokusziel; eine nicht anklickbare Überschrift ist es nie. Beide können mit ihrem Inhaltsblock eine gemeinsame visuelle Einheit bilden. |
| Oberer/unterer Fokusbereich verlassen durch langes Drücken versus Grenzfälle | Innerhalb des Hauptbereichs kurzer Tastendruck navigiert logisch. Langdruck springt zum konfigurierten Grenzziel. Spezifische definierte Kanten (z. B. Suchfeld ↔ Such-Tab, oberster Verlaufstitel → Löschen) haben Vorrang. Keine automatische Flucht aus einem inneren Listenbereich. |
| Hauptleiste → vorheriges Inhaltselement versus Such-Tab → Suchleiste | Für Suche/Genres und aktiven Such-Tab gilt ausdrücklich die direkte Suchfeld-Kante. Für die übrigen oberen Aktionen/Rubriken gilt die gespeicherte Rückkehrposition bei unveränderter Seite; bei Rubrikwechsel die Zielseite. |
| Zentrieren der Kachel versus erster/letzter Rasterzeile | Zentrierung ist das Soll im Inneren des Scrollbereichs. Anfang und Ende werden auf den natürlichen maximalen Scrollweg begrenzt; nicht künstlich bis in einen Leerraum weiterscrollen. |
| Alle horizontalen Listen auf ersten Slot schieben versus natürliche Endposition | Logisches Element nach links/rechts auswählen; dessen führende Kante auf den ersten Slot ausrichten, sofern der natürliche Scrollbereich dies ermöglicht. Am Ende keine künstlichen Nachlauf-Flächen. |
| Visuelles Verschieben versus obere und untere Leiste | Genre-Raster strikt unterhalb feststehendem Suchfeld + regulärem Rasterabstand beschneiden. Andere Ansichten behalten ihren jeweils vorgesehenen Inhaltsbereich und die Z-Reihenfolge. Fokusdarstellung bleibt Bestandteil der tatsächlichen UI, nicht Overlay über den Leisten. |
| Beim Öffnen Album/Playlist zunächst kein Fokus versus zuletzt festgelegter Fokus Wiedergabe | Die zuletzt vereinbarte Regel gilt: Beim Wechsel aus der Kachel alten Fokus sichtbar beenden und auf neuer Seite direkt native Hauptaktion Wiedergabe fokussieren, sobald bereit. Beim Zurück exakte Ursprungskachel wiederherstellen. |
| Wiedergabestatus, Auswahl und Fokus werden ähnlich dargestellt | Getrennte Zustände und Darstellungswege; Wiedergabeindikator bleibt sichtbar, auch wenn ein anderes Element fokussiert ist. Ein einmaliger Aktionsklick begründet keine dauerhafte Auswahl. |
| Teilen, Ändern, Löschen, Regler und Umordnen | Normaler D-Pad-Fokus aktiviert keine Aktion. Eigene Modi nur nach ausdrücklicher Bestätigung. Zurück verwirft Änderungen nur, falls das Original eine echte Transaktion oder Vorschau unterstützt. |
| Vollständigkeit aller App-Bereiche | Die benannten und analysierten Typen sind abgedeckt. Tatsächlich ausgelieferte dynamische, kontobedingte und experimentelle UI sowie Version/Ländervarianten bleiben bis zum Original- und Gerätetest offene Abdeckungspunkte. |

**Ergebnis:** Vollständiges Zielmodell für die bekannten Interaktionstypen; noch keine Garantie vollständiger technischer Abdeckung aller dynamischen Seiten. Unbekannte Strukturen sind als solche zu erfassen, nicht durch alte Heuristiken zu kaschieren.

## 1. Projektgrenzen, Ausgangsversion und Sicherheitsregeln

### 1.1 Ziel und Nicht-Ziele

Ziel ist ein durchgehend fernbedienbares TV-Layout mit vorhersehbarer Navigation, klarer Fokushervorhebung und gezielter, ruhiger Animation. Kein Nachbau einer App von Grund auf; die vorhandenen Layoutrollen, Bedienelemente, Aktionen und tatsächlich vorhandenen Medienfunktionen sollen für die TV-Eingabe verwendet werden. Nicht verändert werden sollen Wiedergabe-/Streaminglogik, Kontorechte, Lizenzprüfungen, Audioformate, Dolby-Atmos-Funktion, Downloadberechtigungen oder die sonstige Originalfunktionalität. Keine erzwungene Aktivierung nicht verfügbarer Features.

### 1.2 Audit der bestehenden TV-Modifikationen

Lokaler Befund aus der vorhandenen modifizierten Arbeitskopie: `src/tv/local/applemusic/TvControls.java` umfasst 3.680 Zeilen. Es existieren unter anderem `install`, `attach`, `ActivityCallbacks`, `RemoteCallback`, `Focus`, `Target`, `ComposeNodes`, `FocusRing`, `DetailGeometry`, `TopGeometry`, `RecentGeometry`, `GridGeometry`, `collectBubbleCandidates`, `buildDetailBlocks`, `buildMainShelfBlocks`, `findDetailNext`, `seekDetail`, `alignDetail`, `findRecentDestination`, `reloadLibrary`, `updateSearch` und `syncTopActions`. Die Datei koppelt Fenster-Callback, Orientierung, Fokuszielerkennung, Suche, Menüanpassungen und Positionierung. Bestehende Tests heißen unter anderem `TopNavigationTest`, `GridNavigationTest`, `FocusZonesTest`, `RecentNavigationTest`, `DetailNavigationTest`.

Wichtig: Alte Navigationsheuristiken zu löschen, ohne gleichzeitig zu prüfen, welche unabhängigen Anpassungen darin implementiert sind, würde andere Funktionen gefährden. Die Methode `attach` setzt beispielsweise auch die Landschaftsorientierung. Daher zuerst Klassifizierung und danach vollständige Entfernung des alten Navigationspfads.

### 1.3 Baseline und Entfernung (Paket P0)

1. Unveränderte vollständige Originaldateien zur Zielversion beschaffen und Identität verifizieren: Versionsname, Versionscode, Paketname, Split-/ABI-Zuordnung, unveränderte Herkunft und Prüfsummen. Nicht irgendeine neuere APK mit passenden Dateinamen einsetzen. Die Originaldatei 7.0.0/1614 ist inzwischen statisch bestätigt und als unveränderte Kopie gesichert. Eine separat vorbereitete Atmos-ARMv7-Arbeitsbasis ohne Alt-Navigation steht bereit. Beide im Codex-Workspace neu verifizieren; siehe BASELINE.md.
2. Original-Manifest, Original-Dex, Ressourcen, Assets, native Bibliotheken und gegebenenfalls Splits inventarisieren. Existierende TV-Mods gegen diese Basis vergleichen.
3. Unabhängige Modifikationen gesondert erfassen: TV-Launcherfähigkeit, Landschaftsmodus, Geräte-/ABI-Kompatibilität, bisherige funktionsfähige Audiokonfiguration, ggf. Refresh-Menü. Nur tatsächlich vorhandene erforderliche Änderungen übernehmen, keine pauschalen Annahmen.
4. Gesamten bisherigen positions-/sichtbarkeitsbasierten Navigationspfad entfernen: `TvControls`-Installationsaufrufe, Callback-Proxy, alter Aktivitäts-Hook, FocusRing-Drawable, Target- und Compose-Semantik-Suchlogik, alte geometrische Zielfindung, Suchscroll-Schleifen, Fokus-Polling, künstliche Klick-/Tastensimulation, alte Fokus-/Scroll-Zeitgeber, Shims und Patches, sofern sie ausschließlich für alte Navigation bestehen. Erforderliche unabhängige Eigenschaften in klar begrenzte Module übernehmen, statt die alte Klasse als Fallback zu behalten.
5. Layoutverschiebungen, alte Padding-Korrekturen, Z-Order-Patches und Fokusüberlagerungen dieser Navigation gegen die Originalbasis vergleichen und ggf. entfernen. Such- und Refresh-Funktion nur als verhaltensbasierte, native Einzelanpassung neu integrieren.
6. Signatur- und Buildpfad prüfen; keine Signaturschlüssel oder Kennwörter in Quelltext, Plan, Logs oder unverschlüsselten Repository-Stand aufnehmen. Vorhandenen autorisierten Schlüssel nur zur Signierung/Updatekompatibilität nutzen; Zertifikatfingerabdruck gegen installierte TV-Version prüfen.
7. Neues Test-Basispaket offline bauen, Installations- und Upgrade-Kompatibilität testen, unabhängige Funktionen prüfen. Suchmuster nach alten Klassen, Methodenreferenzen, Hook-Aufrufen, Tests und Ressourcen erneut durchführen. Bytecode-Verweise und tatsächlich aktiven Laufzeitpfad kontrollieren. Keine Aussage „vollständig entfernt“, bevor statischer Vergleich und Laufzeittest bestanden sind.

Abnahme P0: keine alte Fokus-/Suchscrolllogik im aktiven Code; funktionierende authentische App-Grundfunktionen; dokumentierte bewusst behaltene, unabhängige Anpassungen. Das Gate bleibt bis zur vollständigen Integration und Laufzeitprüfung offen. Die statisch geprüfte Atmos-Arbeitsbasis ist kein neuer TV-Release.

## 2. Architektur: deklarative Navigation statt Geometriesuche

### 2.1 Verantwortlichkeiten

| Modul (Sollbezeichnung, noch kein vorhandener Code) | Aufgabe | Nicht zulässig |
|---|---|---|
| NavigationRegistry | Registriert die tatsächlich vorhandenen Seiten, Layouttypen, Gruppen, Aktionen und Layoutadapter | Ziele anhand von Bildschirmbildern, Labels oder Koordinaten raten |
| NavigationGraph | Logischer Graph aus Gruppen, Reihenfolge, Nachbarschaften, Ein-/Austrittskanten und stabilen IDs | Fokusdarstellung, echte Scrolloperationen |
| InputRouter | Verarbeitet D-Pad, OK, Back, Langdruck, Tastatur; delegiert geordnete Modi | Ungefiltert System-oder Medientasten verschlucken |
| FocusController | Setzt und bestätigt echten Komponentenfokus, verwaltet Wiederherstellung | Separates simuliertes Zielrechteck oder Fake-Touch |
| FocusRenderer | Reagiert auf echten nativen Fokus und Zustände; nutzt vorhandene Form/States | Auswahl ändern oder Wiedergabe starten |
| SelectionAdapter | Liest echte Auswahl-, Favoriten-, Wiedergabe-, Download- und Einstellungszustände | Eigenen parallelen Musik-/Kontostatus führen |
| PositionController | Löst gezielte Positionsanimation anhand Zielanker und Container aus | Das nächste Ziel durch Scrollen suchen |
| RouteHistory / ModalStack | Speichert Rückkehrkontext, verschachtelte Eingabeflächen und Dialoge | Veraltete View-Referenzen ungeprüft wiederverwenden |
| LayoutAdapter (Views / RecyclerView / Compose oder bestätigte weitere Typen) | Registriert native IDs/Elemente sowie Adapter-/Modellindizes, materialisiert konkrete Ziele, setzt den nativen Fokus und meldet Layout-/Scrollgrenzen | In der globalen sichtbaren UI anhand geografischer Nähe nach Klickzielen suchen |
| Diagnostics / Tests | Navigationstransaktionen, Fokusverlust, fehlende Adapter, Frame-/Scrollmeldungen in lokaler Entwicklung prüfen | Private Such-/Musik-/Kontoinhalte oder Signaturgeheimnisse protokollieren |

### 2.2 Datenmodell (vertragliche Semantik)

Jeder registrierte Knoten besitzt mindestens: `routeId` (Seitenidentität inkl. Inhalt), `scopeId` (aktiver Pane/Modal/Dialog), `groupId`, `itemId` (stabile Identität innerhalb der Gruppe), `role`, `order`, optionale Zeilen-/Spaltenindizes, `action`, `isEnabled`, `focusable`, `selectedStateRef`, `focusStyle`, `scrollGroupId`, `scrollAnchor`, `nativeAdapterRef`, `restoreId`. Bei mehrfach vorkommenden Titeln muss die ID Kontext/Instanz beinhalten (z. B. dieselbe Song-ID in zwei verschiedenen Gruppen). Keine Positionsnummer allein als persistente Identität. Kein Fokus auf bloße Grafik, Ladeplatzhalter, Trennlinie oder deaktiviertes Element.

Eine Gruppe besitzt Typ, ordered items, definierte logische Kanten für oben/unten/links/rechts, Eintritts- und Austrittsregeln, optional zuletzt fokussiertes Kind. Eine visuelle Gruppe besitzt ihren gemeinsamen Scrollcontainer, Titelbereich und Inhaltsbereich; mehrere einzelne Fokusziele können darauf zeigen. Die Registrierung erfolgt beim Binden eines echten Layout-/Datenmodells, nicht über eine Auswertung des sichtbaren Bilds. Die Sortierung läuft über native Daten-/Adapterreihenfolge oder explizite deklarierte Nachbarschaft. Keine Zuordnung anhand übersetzter Strings wie „More by“ oder „Wiedergabe“, sondern Rolle/Aktion/Endpunkt/Komponenten-ID; lokalisierte Texte dienen der Anzeige.

### 2.3 Layouttypen und native Integration

- Aktionszeile: feste logische Reihenfolge; links/rechts Aktion wechseln; hoch/runter in deklarierte Nachbargruppe.
- Vertikale Inhaltsliste: hoch/runter nächstes/vorheriges Element; links/rechts ggf. einzelne echte Zeilenaktionen, sonst kein ungewollter Gruppenwechsel.
- Raster: feste Zeilen-/Spaltenindizes aus Grid-/Span-Modell; hoch/runter gleiche logische Spalte, bei unvollständiger letzter Zeile nächster gültiger Index in derselben Zeile. Links/rechts keine unbeabsichtigten Zeilenumbrüche.
- Horizontale Liste (Carousel/Shelf): links/rechts echte Datenreihenfolge; hoch/runter außerhalb der Liste, niemals nur aufgrund optischer Nähe zum Nachbarelement. Merkt zuletzt fokussierte Karte pro Gruppe.
- Mehrzeilige horizontale Titelliste (z. B. Künstlerseite): echte Datenstruktur ist entscheidend. Ist es eine spaltenweise horizontal scrollende Gruppe mit mehreren Titelzeilen, werden innerhalb der Spalte hoch/runter die Zeilen und links/rechts die Nachbarspalte mit gleicher Zeilenposition angesteuert; Austritt erst an konfigurierter Gruppengrenze/gezielter Modusregel. Ist es eine echte vertikale Liste, gelten deren Regeln. Kein erneutes Sortieren nach Pixelkoordinaten.
- Visuelle Einheit: Überschrift und zugehöriger Inhalt verschieben sich zusammen; Klickziele bleiben separat. Bei statischem Titel beginnt Fokus bei erstem/zuletzt fokussiertem Kind.
- Einstellungen/Optionen: vertikale Zeilen, optionale native Unteraktionen, Auswahlgruppen.
- Formulare: echte Eingabefelder, Textcursor, native IME; Bereichswechsel bei geschlossenem IME.
- Dialoge: modal isolierte Gruppe mit eigenen Eintritts-/Austrittsregeln.
- Lesebereich: keine künstlichen Fokuspunkte pro statischem Textabsatz; expliziter Lesemodus, dessen Pfeiltasten scrollen.
- Mediensteuerung: Hauptaktionen, Regler, Video-/Lyrics-/Queue-Panes.

Für klassische Views native Focus-States wie tatsächlichen Fokus und komponentengebundenes Zustandszeichnen nutzen. Recycler-/Lazy-Container müssen Ziele über ihre Datenindizes eindeutig anfordern können; die konkrete API hängt von der nachzuweisenden Originallayoutklasse ab. Für Compose die tatsächliche Fokussteuerung des Komponentensystems verwenden, nicht nur Accessibility-Fokus oder `selected`. Für Mischlayouts Adaptergrenze explizit überbrücken. Gegebenenfalls vorhandene Stilressourcen selektiv erweitern statt alles grafisch neu zeichnen. Ob jede betreffende Komponente auf der Originalbasis patchbar ist, wird in P0/P1 nachgewiesen; keine pauschale Behauptung, jede Originalkomponente sei bereits nativ TV-fokusfähig.

### 2.4 Navigationstransaktion

1. Eingabe gehört zu genau einem aktiven Scope und Modus.
2. Graph entscheidet über genau ein logisches Ziel (oder keinen Übergang am Rand).
3. Generations-ID/Route-Token garantiert, dass veraltete Requests nicht auf einer neuen Seite wirken.
4. Falls Ziel bereits realisiert: tatsächlichen Fokus setzen, Erfolg bestätigen; dessen Fokushervorhebung kommt aus dem Element selbst. Falls Ziel noch nicht realisiert: Adapter materialisiert direkt genau dieses Ziel oder zeigt dokumentierten Lade-/Retry-Zustand. Keine wiederholte Scroll-/Suchschleife.
5. Viewport- und Ankermaße aus Layout nach stabilisiertem Layout lesen. PositionController startet genau eine gezielte Bewegung pro betroffener Achse, ohne konkurrierenden nativen Auto-Scroll. Falls Materialisierung eine eigene Scrolloperation zwingend benötigt, Bewegung nach Möglichkeit gemeinsam mit der Zielposition planen; keine zweite sichtbare Korrektur, sobald das Ziel aus dem echten Layout messbar ist.
6. Endposition innerhalb erlaubter Scrollgrenzen, echter Fokus bleibt auf der gewählten ID. Schnelle Folgetaste erzeugt neue gültige Transaktion; überholte Animation umplanen/abbrechen, nicht stapeln. Keine alte Callback-Kette darf einen neuen Fokus überschreiben.
7. Rückkehr-/Gruppenstatus aktualisieren. Falls Ziel verschwindet: logischer Nachfolger, Vorgänger, dann übergeordneter definierter Eintritt. Wenn keine Ziele verfügbar, bestätigter „leer“-Scope mit Rückkehr/Retry/Top-Bar statt unsichtbarem Fokus.

P1-Abnahme: deterministisches Ziel bei gleichen Layoutdaten unabhängig von Auflösung, Sichtbarkeit, Schriftlänge oder Theme; kein globaler Geometrie-Fallback; kein Scrollen zur Zielsuche; echte Aktion nur durch Bestätigung; unbekannte Layoutkomponenten explizit gemeldet.

## 3. Fokus-, Auswahl- und Darstellungsvertrag (P2)

### 3.1 Unabhängige Zustandsdimensionen

- **Priorität:** normale oder primäre, bereits kontraststark gefüllte Aktion (z. B. weißer Play-Button). Statisch aus Komponentenstil/Rolle bestimmt, nicht anhand aktueller Pixelfarbe.
- **Fokus:** Element, das als nächstes durch OK bedient werden kann. Pro aktivem Scope höchstens ein echter Fokus; außerhalb eines fokussierbaren Scopes ist kein künstlicher Fokus zu zeigen.
- **Auswahl:** gewählte Rubrik, Option, Mehrfachauswahl, Filter oder persistenter aktiver Schaltzustand. Entsteht durch Originalaktion, nicht durch bloßen Fokuswechsel.
- **Wiedergabe/Aktivität:** laufender Titel, Pause, Wiederholung, Shuffle, Autoplay, Cast-Ziel, laufender Download oder native Anzeige einer laufenden Radiosendung. Originalzustände bleiben maßgeblich.
- **Pressed:** kurzfristige native Klick-/Ripple-Animation nur bei echter Bestätigung/Taste, nicht beim Fokussieren.
- **Enabled/visible/busy:** deaktivierte Aktion ist nicht normal fokussierbar. Ein Zustand, in dem die Aktion tatsächlich noch möglich bleibt (z. B. Download abbrechen), wird nicht inaktiv gemacht. Ladeindikator zeigt tatsächlichen Zustand, übernimmt nicht automatisch Fokus.

Fokus, Auswahl und Wiedergabe können gleichzeitig am selben oder an unterschiedlichen Elementen liegen. Bei Touch-/Mausbedienung ist die TV-spezifische Hervorhebung nach Bedarf auszublenden; tatsächliche aktive Zustände bleiben erhalten. Bei erster Tastaturnavigation nach Touch wird aus einem realen definierten Kontext der Fokus wiederhergestellt. Hardwaretasten für Play/Pause bleiben Originalverhalten.

### 3.2 Vollständige Stilmatrix

| Elementrolle | Normal | Fokussiert | Ausgewählt/aktiv (unabhängig vom Fokus) |
|---|---|---|---|
| Obere Rubrik/Tab | Native Form/Schrift | Graue längliche Fokusblase entsprechend tatsächlicher Form; animierter Wechsel | Blaue Schrift bzw. Icon, auch wenn Fokus auf anderer Rubrik liegt |
| Seitliche Top-Aktionen (Zurück, Schließen, Neue Playlist, mehr, weitere echte Toolbar-Aktionen) | Originale runde Blase | Graue Füllung innerhalb der Originalform; klarer Kontrast gegenüber unfokussierter Fläche | Falls Menü offen, nur solange tatsächlich offen; eine einmalige Aktion bleibt nicht blau |
| Rückwärts, Teilen, Info, Menü, Plus, Download usw. | Originalform und Icon | Graue Füllung, bei schon grauer Fläche deutlich unterscheidbare Füllung/Deckkraft | Nur echte aktive Zustände, etwa schon favorisiert; Downloadfortschritt bleibt erkennbar |
| Primäre weiße/helle gefüllte Aktion (Wiedergabe, runder Künstler-Play) | Originalfüllung und Vordergrundkontrast | 1,06–1,08-fache visuelle Skalierung; übrige Aktionen der Gruppe dezent abdunkeln | Nicht automatisch blau; Play/Pause-Icon folgt tatsächlichem Playerzustand |
| Primäre farbig gefüllte Aktion (z. B. Formular-CTA, je nach Originallayout) | Originalfarbe und Form | Wie kontraststark gefüllte Hauptaktion; keine Farbinversion | Originalsemantik bleibt sichtbar |
| Album/Artist/Playlist/Genre/Video/Radio-Kacheln | Originalcover | 1,06–1,08-fach; übrige Karten in derselben Gruppe ca. 20 % dunkler; keine pauschale Entsättigung | Favorit/Download/Pin/Playing-Status nativ beibehalten |
| Horizontale Medienkarten | Wie Kacheln | Identische Kachelhervorhebung | Nativer Zustand |
| Vertikale Medienlisten (Titel, Verlauf, Suche, Queue) | Originalzeile | Gleiches Prinzip wie Kacheln; visuelle Skalierung und Abdunkeln ohne Änderung der Zeilenmaße | Aktueller Titel/Markierung unabhängig vom Fokus |
| Einzelne Menüaktion innerhalb Medienzeile | Nativer Button | Formgerechte graue Füllung, wenn diese Aktion fokussiert ist | Nur ihr eigener Zustand; keine zweite gleichwertige Zeilen-Fokushervorhebung |
| Anklickbare Überschrift/Links/Artistname/Beschreibung | Originaltext und Pfeil, falls vorhanden | Formgerechte hinterlegte graue Aktion; keine Änderung der Textfunktion | Kein dauerhafter Auswahlzustand für Navigation/Klick |
| Nicht anklickbare Überschrift, Uhrzeit, Credit, Artwork | Statische Darstellung | Kein Fokus | Kein Auswahlmarker; On-Air/Timing kann separat aktuell sein |
| Menü- und Einstellungszeile | Original | Graue Zeilenhinterlegung | Blaue Auswahl bzw. nativer Haken/Radio-Indikator, keine pauschale Vergrößerung |
| Checkbox, Radio, Toggle, Filter-Chip | Native eigene Form | Graue formgerechte Hinterlegung der bedienbaren Einheit | Tatsächlich gewählte Option/nativer Schalterstatus; Blau, wo semantisch passend |
| Textfeld | Originalfeld | Graue charakteristische Füllung/kontrastreiche native Fokusdarstellung | Textcursor und Textselektion nur im Eingabemodus |
| Regler/Seekbar/Equalizer | Native Spur und Wert | Hervorgehobener ganzer Regler; separates sichtbares Bearbeitungssignal nach OK | Tatsächlicher Wert, keine Auswahlfarbe als Fake-Fortschritt |
| Interaktive synchronisierte Lyrics-Zeile | Originaltypografie | Graue Hinterlegung der Zeile; keine Verwechslung mit aktuell gesungener Zeile | Native Timing-Hervorhebung bzw. ausgewählte Share-Zeile |
| Destruktive Aktion | Native Warnfarbe | Graue Füllung; Warnfarbe erhalten | Keine dauerhafte blaue Auswahl |
| Deaktivierte/Ladeplatzhalter | Originalstil | Kein regulärer Fokus | Beibehaltung des Zustandes; ggf. eigener Retry-/Abbrechen-Button |

Ressourcenbefund: Es existieren unterschiedliche Familien wie `button_a`, `button_a_inverse`, `button_b`, `button_c`, `button_a_background`, `button_a_inverse_background`, `button_b_background_white`, `artist_headerbutton_play`, `artist_headerbutton_info`, `artist_headerbutton_star`, mehrere `button_group_play_shuffle_*` und Player-Selektoren. Das bestätigt getrennte Varianten auf Ressourcenebene; Namen allein beweisen nicht, dass jede Variante im Zielgerät gerendert wird oder genaue Fokuszustände besitzt. Original-Stile, ColorStateLists/Drawables bzw. Compose-Parameter vor Änderung nachweisen. Bereits hervorgehobene Hauptaktionen als zentrale Rollenklasse `PRIMARY_FILLED` behandeln, nicht anhand weißer RGB-Pixel. Auch bestehende graue, transluzente, konturierte und farbige Variationen prüfen. Native Klickanimationen beibehalten, soweit sie mit dem TV-Fokus verträglich sind.

### 3.3 Vergrößerung, Abdunkelung und Fokusblase

- Maßvorschlag: Kachel und innere visuelle Einheit (Bild + Text) 106–108 %, zunächst 107 %. Für eine sehr lange Zeile ist zusätzlich zu prüfen, ob gleichmäßiges Skalieren nahe den horizontalen Inhaltsgrenzen zu ungewolltem Abschneiden führt. Die Skalierung beschränkt sich ggf. auf die zulässige visuelle Fläche bzw. inneren Inhalt statt den gemessenen Listenplatz zu verändern. Keine überlappenden Aktionen, keine Veränderung von Row/Grid-Maßen oder Item-Abständen.
- Dimme nur übrige Elemente der aktuellen visuellen Gruppe, nicht den gesamten Screen, obere/untere Leiste oder gerade laufende Zustandsindikatoren. 20 % bedeutet im ersten Entwurf Helligkeitsfaktor ca. 0,8, keine halbtransparente Abblendung gegen wechselnde Hintergrundbilder. Keine Abdunklung dauerhaft zurücklassen. Ausreichenden Text- und Symbolkontrast auf dynamischen Albumhintergründen sicherstellen.
- Wenn eine weiße Hauptaktion neben einer fokussierten normalen Aktion weiterhin zu dominant wirkt, darf die Weißfläche dezent bei aktivem Fokus einer anderen Aktion der Gruppe gedimmt werden (kurzer Test am TV nötig), ohne ihre Funktion, deaktiviert/aktiv-Semantik oder Priorität zu verfälschen. Hauptaktion nicht permanent grau machen. Die Nutzbarkeit einer nur 7% großen Vergrößerung aus Sitzabstand ist am TV zu testen, nicht als erwiesen anzunehmen.
- Fokussierte Ansicht korrekt intern zeichnen (eigene Komponente bzw. deren nativer Fokuszustand). Z-Reihenfolge innerhalb Inhaltsgruppe so wählen, dass Fokus bei Skalierung sichtbar bleibt; an Sichtbereichsgrenzen kontrolliertes Clipping und Reservierung der Animationstoleranz. Keine globale FocusRing-Grafik, kein künstlicher Rahmen über fremden Leisten. Ein Fokusindikator darf nicht unbeabsichtigt einen anderen Klickbereich verdecken.
- Obere Leiste: graue Fokusblase zwischen echten Tab-Fokuszielen in X-Position und Breite interpolieren; sichtbarer Stauchungs-/Verschiebungseffekt. Beim Verlassen ohne Neu-Auswahl Blase zur tatsächlich ausgewählten Rubrik zurückführen, dort deutlich dezenter als aktiver Fokus. Blaue Auswahl bleibt während bloßer Pfeiltastennavigation auf der alten Rubrik. Neuen Tab erst mit OK auswählen. Bei direktem Eintritt in die Top-Bar actual selected Tab fokussieren; nicht den optisch nächsten Knopf per Koordinate.
- Sind echte Hintergründe/Originalzustände bereits ausreichend, diese verwenden und die fehlende Kontrastverstärkung ergänzen. Native Focus-State niemals durch Klick-/Selected-State fälschen. Fokusereignisse durch die zuständige Komponente verarbeiten.

### 3.4 Animationsparameter und Priorität

Vorschlagswerte (nach Gerätetest zentral kalibrieren): Graufüllung 150 ms; Skalierung/Dimmen 180 ms; Fokusblase Breite/Position ca. 180 ms; zielgerichtete Positionsanimation 220–300 ms, sanftes Abbremsen. Kein künstliches Warteintervall zwischen Fokuswechsel und Scrollanimation: Visuell Fokus zuerst sichtbar machen, Scroll im selben oder unmittelbar folgenden Layoutzyklus starten. Nie die vollständige Fokusanimation abwarten, ehe die Position beginnt. Änderungen am selben Ziel nicht erneut starten. Bei schnelleren Eingaben aktuellen Fokus und Animationsziel nachführen; keine Warteschlange alter Animationen. Falls Systemeinstellungen reduzierte Animationen vorsehen, diese respektieren und direkte Endposition bei deaktivierten Animationen anbieten.

Abnahme P2: Normal/focused/pressed/selected/active/disabled/busy und sinnvolle Kombinationen (fokussiert + ausgewählt, fokussiert + playing, unfokussiert + playing, fokussiert + primär) auf hellen, dunklen und farbigen Hintergründen klar erkennbar. Tatsächlicher Komponentenfokus stimmt mit sichtbarer Hervorhebung überein; keine alte Overlay-Darstellung. Keine Fokusbewegung ändert Auswahl oder startet Medienwiedergabe. Stilvorschläge für weiß gefüllte Hauptaktionen auf Künstler-, Album-, Radio- und Player-Seiten aus Sitzabstand validieren.

## 4. Eingabemodi, Zonen und globale Kanten (P1/P3)

### 4.1 Modi und Priorität der Eingabebehandlung

1. Systemdialog, Android-IME, externe Oberfläche oder native Berechtigungs-/Login-Fläche: Originalbehandlung. Keine TV-Mod-Hooks darüberlegen.
2. App-Modal (Menü, Dialog, Bottom Sheet): nur Inhalt des obersten Modals; weitere Modals stapeln.
3. Aktiver Untermodus: Eingabe, Regler/Seek, Umordnen, Lesemodus, Mehrfachauswahl (kann Navigation mit OK-Toggle kombinieren). Spezifische Tastenregeln.
4. Reguläre Navigation im aktuell fokussierten Scope (Top, Main, SearchHeader, Bottom/Player, Pane).
5. Native System-/Medientasten, nicht übernommene Eingaben an Original weiterreichen. Kein global ungefiltertes Konsumieren.

OK auf Button aktiviert Originalaktion exakt einmal, bei Repeat keine mehrfachen Käufe, Löschungen, Abspiel-/Pause-Umschaltungen oder mehrfachen Navigationswechsel. Back-Reihenfolge: IME/Untermodus → oberstes Modal → Seitenverlauf → ursprünglicher Fokus; Back verlässt die App nur, wenn normaler Original-Back dies vorsieht. Android-Systemtasten und externe Mediensteuerungen bleiben nutzbar. Fokus wird nicht absichtlich unsichtbar gelassen, außer beim kurzen Seitenübergang oder wenn kein echtes Ziel verfügbar ist.

### 4.2 Kurz-/Langdruck und schnelle Eingaben

Ein Tastendruck darf weder doppelt verarbeitet werden noch versehentlich eine falsche Zone verlassen. Langdruck ist nur dort reserviert, wo ein expliziter Grenzsprung definiert ist. Vorschlag als zentraler Startwert: ca. 500 ms, später mit echter Philips-Fernbedienung abstimmen. Bei Tastenrichtung mit reserviertem Langdruck kann der kurze Übergang beim Loslassen vor Schwelle erfolgen; bei erreichter Schwelle genau einen Langdruckübergang durchführen und entsprechendes Release/Repeat konsumieren. Dadurch kein zusätzliches leichtes Scrollen vor dem Langsprung. In Bereichen ohne reservierten Langdruck kann wiederholte Taste zügig schrittweise navigieren; in Reglermodus eigene Repeat-Geschwindigkeit. Kein mehrfaches Überspringen aus zwei gleichzeitig aktiven Timern. Drückt der Nutzer schnell einzelne Tasten, wird jedes logisch gültige Ziel verarbeitet; die Animation darf alte Zwischenziele überspringen, ohne den logischen Index zu verlieren. Abbruch bei Route-/Dialogwechsel oder Fokusverlust. Native System-Long-Press-Aktionen nicht überschreiben, wenn nicht in unserem registrierten Scope.

### 4.3 Top-Bar, Zusatzaktionen und Bottom-Bar

Die logischen Haupttabs sind die tatsächlich vorhandenen Register Startseite, Neu, Radio, Mediathek und Suche (plus Original-Menüsymbol, sofern bedienbar). Die aktive Rubrik entspricht dem tatsächlichen Seitentab, auch in zugehöriger Unterseite. Jedes Betreten der Top-Bar aus Main/Bottom setzt Fokus zuerst auf diese aktive Rubrik (Ausnahme: konkret logisch innerhalb Top zwischen Elementen navigieren). Links/rechts wandern zwischen Tab-Aktionen, ohne Rubrik zu wechseln, OK aktiviert das Tab-Ziel. Navigation in der Top-Bar kann niemals direkt ein sichtbares Inhaltsbild fokussieren, nur deklarierte Down-/Up-Kanten.

**Seitliche Top-Aktionsblasen (verbindliche Ergänzung):** Der gemeinsame Top-Bar-Container ist eine einzige logische horizontale Navigationsgruppe aus führenden Seitenaktionen, Hauptleiste mit unveränderter Tab-Reihenfolge und nachfolgenden Toolbar-Aktionen.

```
[Zurück]  G  [Menü | Startseite | Neu | Radio | Mediathek | Suche]  G  [Aktion 1]  G  [Aktion 2]  G  [Mehr]
```

- **Zurück links:** Existiert die tatsächliche seitenbezogene Zurück-Blase, wird sie unmittelbar links neben dem Menü-Icon/der linken Außenkante der Hauptleiste positioniert. Mittelpunkt Y, Durchmesser und freier Randabstand entsprechen den rechten Aktionsblasen. Die Hauptleiste bleibt horizontal mittig; die seitlichen Aktionen verschieben ihre Mitte nicht. Der Abstand `G = topActionGap` gilt zwischen Leiste und beiden unmittelbar angrenzenden Blasen sowie zwischen mehreren Blasen auf derselben Seite. Keine feste Position am linken Bildschirmrand. Auf Hauptseiten ohne echte Zurück-Aktion wird kein leerer Slot und kein künstlicher Back-Button erzeugt.
- **Kanten links:** Menü-Icon + Links → Zurück, Zurück + Rechts → Menü-Icon. Links auf dem letzten linken Element bleibt am Rand; bei tatsächlich weiteren führenden Navigationsaktionen (z. B. Schließen/Abbrechen in passendem Scope) werden sie in expliziter Reihenfolge weiter links angeordnet; Zurück bleibt bei Vorhandensein unmittelbar neben der Leiste. Kein Wrap-around. Nur existierende, sichtbare, aktivierte native Aktionen registrieren. OK auf Zurück führt die ursprüngliche seitenbezogene Back-Aktion exakt einmal aus und restauriert deren Ursprungsfokus gemäß RouteHistory. Die Hardware-Zurücktaste behält Originalverhalten einschließlich IME/Modal-Priorität.
- **Kanten rechts:** Suche + Rechts → erste tatsächlich vorhandene nachfolgende Aktion; weitere Rechts-/Links-Tasten wechseln in der Original-/Adapter-Reihenfolge der registrierten Toolbar-Aktionen. Im beobachteten Normalzustand der Mediathek bleibt Suche → Neue Playlist → Drei Punkte; bei Startseite, Neu, Radio oder Suche Suche → Drei Punkte. Sind weitere native Aktionen auf derselben Seite verfügbar, werden sie logisch an der entsprechend registrierten Stelle aufgenommen. Ein nativer Mehr-/Overflow-Trigger ist die letzte Aktion, nicht jedes Menü-Item ein eigener Button. Fehlende, versteckte oder deaktivierte Aktionen überspringen.
- **Zonen:** Eintritt von Main in Top weiterhin immer zur tatsächlich aktiven Rubrik (kein direkter Hoch-Sprung auf eine linke/rechte Blase); von dort nur horizontal zu den seitlichen Blasen. Runter von *jeder* seitlichen Blase einschließlich Zurück stellt den zuletzt fokussierten Main-Knoten und Scrollkontext wieder her, auch wenn keine OK-Aktion stattfand. Wechsel zwischen Main, Top oder Player löst keine Back-/Menü-/Sonstaktion aus. Such-Tab ↔ Suchfeld behält die ausdrückliche Sonderkante.
- **Layout:** Seitliche Aktionsblasen bilden visuell eigenständige gleichartige runde Komponenten, keine Slots im Hauptleiste-Hintergrund. Gleiche Mittelachse, gleiches Randmaß, gleiche gemeinschaftliche Stil-/Animierungsparameter. Die Anzahl der sichtbaren Aktionen kann sich ändern; berechne die Layoutbreite anhand des tatsächlichen verfügbaren Fensters, nicht anhand Pixelpositionen eines Screenshots. Bei zu vielen Actions zuerst passende native responsive Dichte/Größen nutzen. Wenn die gleichzeitige Darstellung tatsächlich nicht passt, nachgewiesene native Overflow-Regeln erhalten/verwenden; keine Aktion abschneiden oder unerreichbar machen, keine Mitte der Hauptleiste unkontrolliert verschieben. Zulässige Ausnahmen bei schmalen Fenstern explizit testen und dokumentieren. Keine duplizierten Symbole.
- **Fokus/State:** Seitliche Actions verwenden dieselbe formgerechte graue Füllung und Animation wie bisherige rechte Blasen. Back/Schließen/Teilen/Neue Playlist sind einmalige Aktionen und bleiben nach der Betätigung nicht blau. Favorit, Filter-/Sortierzustand, Download, Übersetzung, Verbindungs-/Bearbeitungszustand etc. behalten ihre tatsächliche native Auswahl-/Aktivitätsanzeige unabhängig vom Fokus. Ein laufender Download bleibt tatsächlicher Fortschritt, der ggf. anklickbare Abbruch separate echte Aktion. Wenn eine Originalaktion bereits eine kontraststark gefüllte Hauptaktion ist, gilt die Primäraktionsausnahme aus Abschnitt 3.

**Original-Ressourcen-Audit (7.0.0 / 1614):** Die XML-Menüs im geprüften Original-`base.apk` wurden anhand tatsächlicher IDs und `showAsAction` analysiert. Die folgenden Kandidaten sind auf Ressourcenebene belegt; `always` / `ifRoom` sind Toolbar-Deklarationen, nicht der Nachweis, dass sie auf jeder TV-Seite gleichzeitig gerendert werden. Mehrere deklarierte Aktionen sind initial verborgen. Die registrierte sichtbare Originalkomponente und ihr Handler sind maßgeblich, nicht die Icon-Datei allein.

| Originalbereich / Menüressource | Tatsächlich deklarierte mögliche Toolbar-Aktionen (IDs) | Behandlung |
|---|---|---|
| Hauptleiste / `app_bar_main.xml`, `app_bar.xml` | Suche `action_search`, Neue Playlist `new_playlist`, aktive Downloads `active_downloads_menu_item`, Favorit `favorite_artist_item` (ifRoom) | Bei tatsächlich sichtbarer globaler Suche vorhandenen Hauptleisten-Suchknoten verwenden und nicht duplizieren. Übrige aktive Toolbar-Actions rechts; Einstellungen, Account, Debug sind Menüeinträge (showAsAction=never), keine neuen Blasen. |
| Mediathek-Unteransichten / `menu_library_details_sort.xml` | Suche, Neue Playlist, Downloads, Favoriten, Sortier-Overflow `action_overflow` | Wenn verfügbar registrieren; lokales Such-/Filterfeld bleibt im eigenen Inhaltsscope. Sortierung ist je tatsächlich angezeigtem Originalmenü eine Action, keine zusätzliche zweite Mehr-Blase. |
| Album/Playlist/Collection / `activity_collection_page.xml` | Apple Music Classical `open_in_classical`, Kollaboration `menu_item_playlist_collab`, Downloads `active_downloads_menu_item`, Mediathek-/Sammlungsstatus `collection_state_menu_item` (Plus/Downloadstatus), Teilen `share_menu_item`, Mehr `action_more` | Bedingt sichtbare native Aktionen rechts in echter Reihenfolge. Originalaktion/Icons und Berechtigungen erhalten. Nicht die im Albumheader befindlichen Shuffle/Play/Add-Buttons verschieben; es handelt sich um deren separate echte Toolbar-Varianten, falls angezeigt. |
| Artist / `activity_artist.xml` | Classical, Teilen `share_artist_item`, Downloads, Profil `app_bar_profile`, Mehr `action_overflow` | Tatsächlich sichtbare Toolbar-Actions rechts; Profil/Share keine bleibende Auswahl. Künstler-Play/Info/Favorit im Inhalt bleiben Main-Gruppe. |
| User Playlist und Auswahlmodus / `activity_user_playlist.xml`, `activity_user_playlist_selected.xml` | Downloads, Profil, Löschen `menu_item_playlist_delete` | Auswahlmodus/Toolbar-Scope respektieren, Löschen nur nach explizitem OK und Originalbestätigung. `menu_item_playlist_edit` ist im XML Menüeintrag, nicht automatisch Blase. |
| Lyrics und Song-Credits / `activity_lyrics.xml`, `activity_song_credits.xml` | Übersetzung `translations_menu_item`, Liedtext teilen `share_lyrics_menu_item`, Mehr | Nur im zuständigen tatsächlichen Lyrics-/Credits-Scope; obere Toolbar-Gruppe, Fokus nicht mit Playback-Zeile verwechseln. |
| Konzert / `concert_details_menu.xml`, `concert_hub_menu.xml` und Replay / `replay_menu.xml` | Teilen `share` (teils ifRoom), Mehr `action_overflow` | Nur falls tatsächlich als Toolbar-Aktion gerendert. Replay `add_to_playlist` ist in XML Menüeintrag. |
| Profil, Bearbeiten, Bestätigung / `social_profile.xml`, `social_profile_edit.xml`, `activity_userprofile_edit.xml`, `save_menu_option_without_search.xml`, `activity_report_concern.xml` | Downloads, Mehr, Speichern/Done/Haken `profile_edit_done`, `menu_item_userprofile_save`, `menu_item_save`, `menu_item_report_concern` | Tatsächlich verfügbare Aktionen im jeweiligen Scope; eine explizite Bestätigung darf nicht schon durch Fokus ausgelöst werden. |
| Equalizer / `activity_eq.xml` | `eq_toggle` | Nativer Schalter: tatsächlichen Ein/Aus-Zustand erhalten. Nicht zwangsläufig runde Blase, wenn Originalkomponente ein Schalter ist; gemäß Fokusstilmatrix. |

Zusätzlich weisen Originalressourcen u. a. `btn_back`, `btn_close`, `close_button`, `navbar_close`, `ic_navbar_download`, `ic_navbar_platter_progress`, `ic_navbar_platter_stop_download_progress`, `ic_navbar_favorite_selected`, `ic_navbar_translate_on_30x30` nach. Diese Ressourcen sind Kandidaten zur Laufzeitinventarisierung; keine automatische Verlegung jeder ähnlich benannten Aktion. Native Toolbar-NavigationIcon/Back und tatsächlich als Aktion deklarierte Menüeinträge bzw. Compose-Toolbar-Aktionen aus dem realen Layout-/Menümodell registrieren; keine Icon-/Geometrie-/Label-Erkennung.

**Geltungsbereich:** Auf Detailseiten mit sichtbarer gemeinsamer Hauptleiste werden tatsächlich vorhandene *seitenbezogene obere* Aktionen in die seitliche Top-Gruppe integriert. Seiten ohne gemeinsame Hauptleiste (z. B. eigenständige Einstellungen, Vollbildplayer/Lyrics, Formulare) behalten ihre originale lokale Toolbar und wenden dieselbe logische horizontale Navigation/Fokusrolle innerhalb ihres eigenen Scopes an; keine künstliche Hauptnavigation einfügen. Zurück/Schließen in einem Modal, der eingebettete Zurück-Pfeil eines Such-/Textfelds, Playeraktionen, Header-Play/Aktion und Kontext-Actions einzelner Titel bleiben in ihren jeweiligen nativen Scopes. Nur eine eigenständige obere Navigationsblase wird am linken Top-Rand angeordnet. Keine lokale Back-/Cancel-/IME-Funktion auflösen oder duplizieren. Weitere dynamisch konfigurierte obere Aktionen nach derselben Regel ergänzen und im Abdeckungskatalog nachweisen.

Beim Verlassen von Main nach Top vorherigen `routeId/groupId/itemId` sowie internen Scrollkontext speichern. Down von einem oberen Steuerelement ohne Rubrikwechsel kehrt grundsätzlich zum exakt gespeicherten Inhalt zurück. Suche/Genres: Down vom Such-Tab bei aktiver Suchrubrik direkt zur Suchleiste (konkrete Nutzerregel); Down von einer Zusatzblase darf zur zuvor gespeicherten Inhaltskachel zurück. Wenn ein neues Tab ausgewählt wurde, Rückkehrzustand des neuen Tabs validieren; andernfalls dessen definierter Ersteinstieg. Bei leerem oder nicht validem Speicher keine beliebige Koordinatenwahl. Bottom-Bar: tatsächliche Miniplayer-Steuerelemente in Originalreihenfolge; Eintritt auf gemerkte oder primäre Play/Pause-Aktion. Up aus Bottom kehrt zum gespeicherten Main-Ziel zurück. Reservierter Down-Langdruck aus Main erreicht die untere Leiste, wenn diese existiert; keine weitere Kachelnachlauf-Animation am Listenende. Kein kurzer Druck in die untere Leiste mitten in einer Gruppe. Wenn Player ausgeblendet ist, fehlt die Kante und der verfügbare Inhaltsbereich passt sich an.

## 5. Einheitliche animierte Positionierung (P3)

### 5.1 Koordinatensystem, Abstände und Anker

Der verfügbare Viewport ist relativ zum tatsächlichen Layout nach Insets, Rundungen/TV-Safe-Area, Top-/Bottom-Bar, feststehenden Suchfeldern und ggf. IME. Er ist nicht fest in 1080p-Pixeln definiert. In jedem Layout wird ein gemeinsamer Abstandstoken `G` aus den tatsächlichen regulären Kachelabständen bzw. dem festgelegten äquivalenten Layoutabstand in dp abgeleitet. Für Genre-Raster gilt eigener identischer Grid-Gap zum Abstand zwischen Suchfeld und erster Rasterzeile. Keine zufällige Suche nach einer Kachel, um den Abstand über Bildanalyse zu raten; Layoutkonstante/Spacing des zuständigen Grids benutzen. Falls je nach Orientierung/Theme mehrere reguläre Abstände vorhanden sind, ist je Viewport eine explizite Zuordnung zu dokumentieren.

Definitionen: `T` = Unterkante der Top-Bar (oder höherer fester Header-Endbereich), `B` = Oberkante der Bottom-Bar (wenn ausgeblendet: unterer Safe-Area-Rand), `G` = Abstand. Für Inhaltsbereiche mit festem Suchfeld ist `S` = Unterkante Suchfeld. Zulässiger Clipbereich ist pro Route definiert; bei Genres beginnt er strikt bei `S + G`. Bei unveränderten fließenden Bereichen darf Inhalt entsprechend dem vorgesehenen Layout hinter schwebenden Leisten weiterlaufen, jedoch Fokuszeichnung nie vor ihnen und Ziel muss sichtbar sein. Für Titel-/Shelf-Anker gilt ein sichtbarer Endabstand `G` zu B. Für Kachelzentrierung zwischen Top und Bottom gilt Mitte `(T + B)/2`, wobei ein feststehendes Suchfeld zusätzlich den tatsächlich nutzbaren oberen Rand bestimmt. Maße werden aus unskaliertem Layout gelesen: visuelle Skalierung verändert keine Anchorgeometrie. Der letzte Fokus muss auch im skalierten Zustand vollständig bedienbar und sichtbar sein; Randreserve/Clipping ggf. lokal konfigurieren, ohne den Sollabstand nachträglich ruckartig zu korrigieren.

| Ankermodus | Ziel |
|---|---|
| ArtworkCenter | Mittelpunkt des Bildes (nicht der gesamten Kachel inkl. Text) auf Mitte des tatsächlich zulässigen Bereichs zwischen den Leisten; falls SearchHeader vorhanden, unterer Suchfeldrand + Gap als obere Grenze |
| RowBottom | Unterkante des logisch fokussierten Titels auf `B - G` |
| VisualGroupBottom | Unterkante aus Überschrift und kompletter zugehöriger horizontaler Liste auf `B - G` |
| ShelfLeading | Führende Kante der fokussierten Karte auf ursprüngliche Position des ersten Listenslots, bei natürlichem Endanschlag begrenzt |
| RecentThird | Position der dritten Titelzeile im unverschobenen Suchverlauf als stabiler vertikaler Anker |
| AbsoluteStart | Natürliche oberste Scrollposition des Containers, typischerweise Offset 0; genau einmal gezielt dorthin animieren |
| EnsureVisible | Nur so viel verschieben, wie zum vollständigen Sichtbarwerden nötig (Menüs/Formulare/kleine Listen) |
| ReadingCenter | Aktive bzw. fokussierte interaktive Liedtextzeile mittig im Lesebereich |

Allgemeine Berechnung: aktueller Layoutanker `a` minus gewünschter Viewportanker `q` ergibt erforderliche Änderung des Scrolloffsets. Gewünschter Offset = aktueller Scrolloffset + (`a - q`), auf den realen erlaubten Scrollbereich begrenzen. Horizontal analog in Leserichtung (LTR/RTL reguläre Layoutordnung beachten). Für noch nicht realisiertes Ziel über Adapterindex zum Ziel; keine Iteration über onscreen Pixel. Keine künstlichen Extra-Spacer hinter der letzten Kachel nur um sie in Mitte zu zwingen. Bereits bestehendes Layoutpadding bleibt möglich und ist zu dokumentieren. Wenn ein Zielanker durch Insets/IME/Player-Sichtbarkeit wechselt, nur im tatsächlich betroffenen Scope korrekt neu ausrichten.

### 5.2 Besondere Größen- und Zustandsfälle

- Ein visueller Block größer als der Viewport kann nicht gleichzeitig vollständig angezeigt werden und seinen normalen Bottom-Anker erfüllen. Standard: den logisch fokussierten Teil vollständig sichtbar halten; den Rest gezielt zugänglich machen. Beim fokussierten anklickbaren Titel muss dessen Text erreichbar sichtbar bleiben, selbst wenn nicht die ganze Liste mit in die Fläche passt. Keine endlose Korrektur zwischen Titel und Shelf; Anpassung explizit als Oversize-Regel.
- Kleine, leere oder sehr kurze Listen scrollen nicht, obwohl Fokus wechseln kann. Übergänge an Ende/Anfang ändern nur Fokus, wenn gewünschter Offset gleich dem aktuellen ist. Grenzen aus Container/Adapter, nicht anhand sichtbarer Teilkacheln ermitteln.
- Vertikaler und horizontaler Scroll in derselben Transaktion nur wenn beide tatsächlich erforderlich sind (z. B. Wechsel zwischen Gruppen, Zielkarte in zuvor fokussierter Spalte). Ein horizontales Shelf-Navigationsereignis verschiebt die Hauptseite nicht. Ein Wechsel zwischen Überschrift und zugehöriger Liste löst normalerweise keinen vertikalen Scroll aus.
- Keine mehrfachen Post-Layout-`requestFocus`-Korrekturen, kein Festhalten von falschem Scrolloffset über Layoutwechsel. Native Auto-Scroll und eigene Positionssteuerung so koordinieren, dass genau eine beabsichtigte Bewegung erfolgt. Wenn Originalcontainer dies nicht zuverlässig erlaubt, Adapter ändern und testen, statt mit nachträglichen Scrollkaskaden zu reparieren.
- Inhalte und Fokusanimationen gehören zur tatsächlichen Clipping-/Z-Reihenfolge der App. Genre-Kacheln dürfen niemals hinter oder über dem festen Suchfeld erscheinen. An anderen vorgesehenen überlagerten Leisten nicht in Vordergrundsebene ziehen. Keine globalen Overlay-Rechtecke.

P3-Abnahme: an jeder Route korrektes Ziel und zulässige Endposition, natürliche erste/letzte Grenzen, höchstens eine gezielte Endposition je betroffener Achse, keine Suchbewegungen; Tests in abweichenden Auflösungen, mit ausgeblendeter/eingeblendeter Playerleiste, IME und dynamischen Daten. Toleranz zunächst etwa 1–2 dp für messbare Anker, sofern reale Grenzen und Animation sicher eingehalten werden; keine starre Toleranz für Oversize-/Clamp-Fälle.

## 6. Verbindliche Seitenregeln: Hauptnavigation (P4)

### 6.1 Startseite, Neu, Radio

- Daten aus den tatsächlich ausgelieferten Abschnitten als geordnete Main-Gruppen registrieren: Header/Feature, Aktionen, verlinkte Überschrift, horizontale Kartenlisten, mehrreihige Titellisten, weitere Blöcke. Keine feste maximale Anzahl oder bestimmte englische Titel voraussetzen.
- Einstieg vom oberen Tab: zuletzt fokussiertes gültiges Inhaltselement, andernfalls erste echte Aktion bzw. erste Karte. Der Tab bleibt blau ausgewählt; benachbarte Tabs werden nicht durch bloßes Fokussieren aktiv.
- Hoch/runter zwischen logischen Gruppen, links/rechts innerhalb horizontaler Inhaltslisten und Aktionszeilen. Mehrreihige horizontale Titelgruppen gesondert nach Struktur adaptieren. Beim Wechsel zu einem Shelf dessen zuletzt fokussiertes Kind oder erstes Kind; bei anklickbarer Überschrift Einstieg zuerst auf Überschrift und Down zum gespeicherten Kind. Überschrift und kompletter Shelf gehören zum selben VisualGroupBottom-Anker (Abschnitt 5). Statische Überschriften keine Ziele, aber Teil der Einheit.
- Lange Hoch-Taste aus dem Main gelangt zur aktiven Top-Rubrik, außer ein echter vorgeschalteter Such-/Filterheader ist als erstes Grenzziel konfiguriert. Lange Runter-Taste zur Bottom-Bar, sofern sichtbar. Kurze Tasten lösen keine ungewollten Scopewechsel mitten in einer Liste aus. Am allerobersten Inhalt bei kurzer Hoch-Taste zum definierten festen Header oder aktiven Tab, nicht zu Zusatzblasen.
- Radio: Sender-Play-CTA und stark gefüllte Hauptaktion nach P2. Aktuell laufende Sender und Sendungen behalten Anzeige unabhängig vom Fokus. Radio-Schedule als chronologisch sortierte vertikale Liste, Datumsauswahl als horizontaler/vertikaler nativer Kontrolltyp. Inaktive/nicht anklickbare Sendungen werden nicht künstlich klickbar.
- Linke seitenbezogene Zurück-Blase und weitere tatsächlich vorhandene Toolbar-Aktionen ausschließlich über die horizontale Top-Aktionszeile; Abschnitt 4.3. Originale Aktionen, nicht doppelt erstellt. Kein Verwechseln mit Kontextmenüs einzelner Kacheln.
- Routing: Öffnet eine Karte eine Unterseite, Navigator-Frame mit exakter `itemId`, Gruppe, Scrollzustand und aktivem Tab speichern. Zurück führt dorthin, nicht automatisch an den Seitenanfang.

### 6.2 Mediathek-Hauptseite

Struktur: optionale konfigurierte Such-/Filterleiste → tatsächlich sichtbare Kategorien (z. B. Playlists, Künstler:innen, Alben, Titel, TV & Filme) → Überschrift Zuletzt hinzugefügt → Raster. Kategorien sind echte geordnete Aktionen, nicht bloße Koordinaten einer Liste. „TV & Filme“ ist nur der derzeit beobachtete letzte Kategorieeintrag; die letzte aktive Kategorie wird dynamisch aus dem Layout bestimmt.

- Kurzes Hoch/runter innerhalb der Kategorien. Hoch von oberster Kategorie zum echten Such-/Filterheader sofern vorhanden, ansonsten zum aktiven Mediathek-Tab. Nie zu Neuer Playlist oder Drei Punkten.
- Runter von letzter Kategorie direkt zur ersten Rasterzeile (erstes oder gespeichertes gültiges Kachelelement). Kategorie-/Rasterübergang anhand deklarierter Kante.
- Raster: Links/rechts nächste echte Spalte, hoch/runter nächste Zeile in derselben logischen Spalte. Native vier Spalten, sofern tatsächlich vier im Layout; beliebige Spaltenanzahl bei abweichendem Format. Fokus zuerst auf Ziel, dann Bildmittelpunkt in sichtbarem Bereich ausrichten (ArtworkCenter). Der Text unter dem Bild wird nicht zur Bestimmung des Bildmittelpunkts verwendet.
- Hoch von oberster Rasterzeile: **direkt zur letzten aktiven Kategorie** (im früheren Screenshot TV & Filme), echter Fokus setzen, danach einmal `AbsoluteStart` auf natürliche oberste Position. Keine inkrementelle Suche, keine mehrfache Scrollkorrektur, kein Zwischenfokus auf Überschrift. Auch wenn Kategorie aktuell aus dem Viewport ist, bekanntes Ziel direkt materialisieren.
- Lang hoch von tieferen Kacheln → tatsächlich vorhandene zu dieser Seite zugehörige Suchleiste, sofern als fester Inhaltseinstieg vorgesehen; sonst aktiver Mediathek-Tab. Der frühere Wunsch „Auch bei Zuletzt hinzugefügt lang hoch zuerst zur Suchleiste“ gilt dort, wo die betreffende Ansicht wirklich ein Suchfeld besitzt. Kein Suchfeld als Funktion erfinden. Falls in der Hauptmediathek ein Suchfeld fehlt, Originalbasis prüfen und erst dann ggf. speziell festlegen, ob ein vorhandener sinnvoller Header als Zwischenziel dient. Von einer fokussierten Suchleiste kurz hoch zum aktiven Tab.
- Unterste Rasterzeile: Kein weiteres künstliches Scrollen beim kurzen Runter, Endoffset natürlich begrenzen; lang runter führt zur Playerleiste, falls vorhanden.
- Beim Klick auf Kachel Fokus der Karte beim Seitenübergang entfernen, Detailseite öffnen und direkt den tatsächlichen Play-Button fokussieren, sobald verfügbar. Rückkehr über Navigator-Frame mit exakter Karte/Scrollanker. Bei neuer/dynamisch geänderter Mediathek stabilen ID-Fallback anwenden.
- Die seitlichen oberen Aktionsblasen (im Grundzustand rechts Neue Playlist und Mehr; ggf. links Zurück und weitere echte Toolbar-Aktionen) genau wie Abschnitt 4.3 ausrichten und in Top-Graph anbinden.
- Refresh: Im Drei-Punkte-Menü „Neu laden“ als echte native Menüaktion zur bestehenden Aktualisierung einfügen. TV-Ansicht benötigt keine Pull-to-Refresh-Geste; alte eigene Pull-/Fake-Scroll-Lösung entfernen, TV-spezifische Gestenentfernung prüfen ohne die eigentliche Refresh-Funktion zu beseitigen. Refresh nicht doppelt gleichzeitig auslösen. Laufender Status anzeigen, vorhandenen Inhalt und Fokus bis zur neuen Datenversion behalten; nach Erfolg gleiche ID beibehalten, ansonsten logischer Fallback. Fehler: Retry oder vorhandene native Fehlermeldung, keine falsche Erfolgsmeldung.

### 6.3 Suchübersicht / Genres

Zonen: Top-Bar + Drei-Punkte-Aktion, darunter feststehendes echtes Suchfeld, darunter eigener scrollbarer Genre-Rastercontainer; untere Playerleiste, falls vorhanden. Suchfeld ist nicht Teil des vertikal scrollenden Rasters. Erster Rasterzeilenrand genau `genreGridGap` unter Suchfeldunterkante. Bei Seiteintritt Layout vollständig stabil initialisieren: erste Zeile bei Offset 0 vollständig sichtbar und nicht abgeschnitten, bevor erstmals ein Fokus ins Raster gesetzt wird. Kein nachträgliches „Richtigziehen“ beim ersten Pfeiltastendruck. Raster-Clip ist unter Suchfeld + Gap; keine zurückliegenden Kacheln hinter dem Suchfeld oder der oberen Leiste. Restliche zulässige Untergrenze gemäß Bottom-Bar-Layout; Zielkacheln sichtbar in nutzbarem Bereich.

| Aktueller Fokus / Ereignis | Ziel und Position |
|---|---|
| Aktiver Such-Tab + kurz runter | Suchfeld; Feld fokussieren, Tastatur noch nicht öffnen |
| Suchfeld + kurz hoch | Aktiver Such-Tab; keine lange Taste notwendig |
| Suchfeld + kurz runter | Erstes bzw. gespeichertes gültiges Rasterelement gemäß Suchfeld-Kante |
| Oberste Rasterzeile + kurz hoch | Suchfeld (definierter Grenzübergang), keine Zusatzblase |
| Tiefere Rasterzeile + kurz hoch/runter | Nächste/vorherige logische Zeile, gleicher Spaltenindex sofern gültig, ArtworkCenter-Anker |
| Beliebige Rasterkachel + lang hoch | Direkt Suchfeld; kein Umweg über Titel, keine Auswahl/Klick |
| Unterste Rasterzeile + kurz runter | Fokus und Endscroll unverändert; keine zusätzlichen Scrollbewegungen |
| Raster + lang runter | Playerleiste, sofern vorhanden; Up wieder zur gespeicherten Kachel |
| Suchfeld + OK | Zuletzt gesucht / Eingabeseite öffnen, zunächst ohne IME; erst nach positioniertem Feld native IME öffnen |
| Top-Such-Icon + rechts | Erste registrierte sichtbare rechte Toolbar-Aktion (im bekannten Grundzustand Drei-Punkte-Blase); Links/Down gemäß Top-Graph |

Die ausdrückliche Suchfeld ↔ Such-Tab-Verbindung hat Vorrang vor der generischen Top-Rückkehrregel. Down von Zusatzaktionen kehrt dagegen gemäß gespeichertem Scope zurück. Wenn Such-Tab neu ausgewählt wurde, Suchübersicht mit korrekt positioniertem Suchfeld und erstem Raster-Viewport anzeigen. Genre-Klick öffnet tatsächlich vorhandene Genre-Seite; Back stellt ursprüngliche Genrekarte und Rasterzustand wieder her.

### 6.4 Zuletzt gesucht / Eingabe

Die Eingabeseite ist eine andere Route/Subview als die Genreübersicht. Das ursprüngliche Suchfeld auf der Genreübersicht ist ein Einstiegspunkt. Die Tastatur darf erst auf der Eingabeseite öffnen:

1. OK am Genre-Suchfeld aktiviert die native Eingabe-Navigation, ohne am alten Feld die Tastatur einzublenden.
2. Eingabeseite mit oberer Bar und Eingabeheader **direkt in finalem Layout** anordnen. Suchfeld inklusive Back-Schaltfläche beginnt unter Top-Bar; keine erste gezeichnete Frame-Position in/über der Bar und keine Layoutkorrektur nach dem Anzeigen.
3. Native Eingabe auf Zielseite fokussieren, Layout-/Fensterfokus-Bereitschaft bestätigen, IME genau einmal anfordern. Asynchrone IME-Anforderung bei Back/Routewechsel abbrechen.
4. Nativen IME-Action-Handler für Suchen/Done/Haken und externe Enter-Taste an die Original-Suchfunktion koppeln. Live-Suche (falls Original) und explizite Bestätigung dürfen keine konkurrierenden Requests starten. OK am Haken soll die Suchaktion bestätigen bzw. Tastatur schließen, aktuelle Suchseite/Ergebnisse beibehalten; kein zweimaliges Zurück erforderlich.
5. Back bei offener IME schließt zunächst nur diese, bleibt auf der Eingabeseite und behält zugänglichen Suchfeldfokus. Erneutes Back gemäß nativer Route zum Genre-View; keine unerwünschte Navigation beim Schließen der Tastatur. Suchfeld bleibt fokussierbar und kann durch OK wieder geöffnet werden.

Header: Top-Bar bleibt oben; stabiler Eingabeheader darunter, Back links und echte Textfield-Aktion. Header ist aus Verlaufsliste ausgegliedert; Verlauf clippt unter diesem Bereich. „Zuletzt gesucht“ ggf. nur Text, **Löschen** ist echtes Fokusziel. Scroll-Anker `RecentThird` ist die in der initialen nicht gescrollten Ansicht gemessene Layoutposition der dritten Zeile; bei weniger als drei Einträgen kein künstlicher Anker. Bei Header-/IME-Änderung im passenden Layout neu bestimmen.

- Down von Suchfeld führt entsprechend dem letzten Nutzerwunsch zum tatsächlichen Header-Action-Ziel „Löschen“ (falls vorhanden), danach zum ersten Verlaufstitel; alternativ kommt über Back-/Suchfeld-Aktionsgruppe eine explizite Kante zum selben Verlauf. Up ab zweitem Titel zuerst zum vorherigen Titel, nicht zur Suchleiste. **Nur vom obersten Titel** führt Up zu Löschen (falls vorhanden) und von dort Up zum Suchfeld. Keine Abkürzung aus tiefer liegenden Verlaufstiteln direkt in Suchleiste durch normale Richtungsnavigation. Im Verlauf keinen generischen Hoch-Langdruck verwenden, der diese explizite Regel unterläuft. Top-Bar erst vom Suchfeld aus gemäß echter Header-Kante.
- Vertikale Bewegung bis einschließlich Titel 3: Fokus springt von Titel zu Titel, Scroll bleibt an natürlichem Anfang. Ab dem vierten Titel: zunächst Fokus auf nächstes Ziel, dann so weit scrollen, dass es an der ursprünglichen dritten Zeilenposition steht, sofern scrolltechnisch möglich. Beim vorletzten Titel kann damit die Ansicht bereits am Anschlag sein. Fokussiert der Nutzer den letzten Titel, bleibt dieser eine Zeile unter dem Anker, wenn er bereits vollständig sichtbar ist. Sonst nur minimal erforderlicher Restscroll bis natürliche Grenze. Niemals Zusatz-Leerfläche, um letztes Element auf den Drittanker zu zwingen. Nach oben umgekehrt zurück zur stabilen Drittposition bis zur natürlichen oberen Position; oberster Titel tatsächlich erreichbar.
- Konkreter Beispielsollzustand: Eintrag A → Eintrag B → Eintrag C, Fokusposition 3. Down → Eintrag D, dieser wird auf Position 3 geschoben, soweit natürlicher Scrollweg erlaubt. Down → Eintrag E als letzter Titel, bleibt unterhalb von D, wenn bereits sichtbar. Abstände und tatsächliche Row-Höhen durch Layout bestimmt, keine Annahme gleich großer Zeilen.
- Menüaktion eines echten Titelpunkts über deklarierte Unteraktion (z. B. Rechts von Titelzeile → vorhandene Drei Punkte; Links zurück). Eine eigene Menüaktion darf nicht die Zeilenordnung verdrängen. Bei „Löschen“ originalen Bestätigungs-/Löschablauf verwenden; Rückkehr bei geleertem Verlauf zum Suchfeld. Bei deaktiviertem/fehlendem Löschen direkt zur Suchleiste.

### 6.5 Suchvorschläge, Ergebnisse, Scope und Result-Unterseiten

- Suchvorschläge als separate geordnete Liste und nur echte klickbare Vorschläge. Bei aktiver IME keine D-Pad-Eingaben an hinterliegende Resultatseite leiten. Vorschlagsklick und Submit an native Suche, nicht über simulierte Tastendrücke.
- Apple Music / Mediathek-Scope, Filter-Chips, Kategorien/Ergebnis-Pager: Fokus horizontal in entsprechender Gruppe, Auswahl erst OK, blauer aktiver Scope bleibt unabhängig vom Fokus. Native State und tatsächliche Ergebnisse stets konsistent halten.
- Resultate nach Original-Gruppen deklarieren (Top-Hit, Künstler:innen, Alben, Titel, Playlist, Videos, Radio, ggf. Songtexte, weitere tatsächlich vorhandene Resultattypen). Medienkarten/Kachelraster, vertikale Titelbibliothek, horizontale Shelves und verlinkte Überschriften nach gemeinsamen Regeln. „Alle anzeigen“ als echte Aktion mit anschließender Rückkehr-ID; statische Überschriften überspringen.
- Suchanfrage erhält Generation/Query-ID. Überholte Resultate/Ankermanipulationen nicht auf neuere Suchanfrage anwenden. Während Suche keine unkontrollierte Verschiebung des Fokus durch Live-Updates. Wenn ausgewählte Resultate verschwinden, definierte Wiederherstellung; keine Ergebnisse: SearchHeader/Filter/Retry verfügbar, keine nicht vorhandenen Listenziele.
- Eingabe per App-/Android-Tastatur sowie Fernbedienung/Haken/Enter testen. Touch-/Tablet-Bedienung beibehalten, keine zusätzliche IME auf alter Seite. Ergebnisöffnung und Back stellen Query, Scope und logische Position wieder her, sofern noch gültig.

## 7. Detailseiten und visuelle Inhaltsgruppen (P5)

### 7.1 Album-/Single-/Playlistseite: formale Ereignisarchitektur

Typisches Modell (tatsächliche Originalreihenfolge/Verfügbarkeit aus Layout): Header-Artwork und statische Angaben; anklickbarer Künstlername; anklickbare Beschreibung (falls echte Aktion); horizontale Hauptaktionsgruppe (Shuffle, Wiedergabe, Hinzufügen/Download, ggf. Weitere Aktionen); Tracks-Liste; optionale „Vollständiges Album anzeigen“-Aktion; weitere Sektionen. Nicht jedes Album besitzt jeden Block; keine feste englische Beschriftung als Navigationsbedingung.

```
Top/Back (durch deklarierte Kante)
                 ↑
Künstlername (anklickbar, falls vorhanden)
                 ↓
Beschreibung (falls anklickbar und vorhanden)
                 ↓
Shuffle  ←→  Wiedergabe  ←→  Add/Download [optional weitere echte Aktionen]
      ↓             ↓               ↓
                  Track 1
                     ↓
                  Track n
                     ↓
      Vollständiges Album (falls vorhanden)
                     ↓
     Anklickbarer Shelf-Titel (falls vorhanden)
                     ↓
     Inhalt dieses Shelfs (←/→ im Shelf)
                     ↓
     nächste logische Gruppe, dynamisch
```

- Öffnen aus Mediathek-Kachel: alter Fokus verliert Hervorhebung mit Seitenübergang; nicht auf Artwork, statische Albumtitel oder zufällige Zellen springen. Neue Seite zuerst auf **Wiedergabe** fokussieren, sofern vorhanden; bei nicht verfügbaren Hauptaktionen deterministischer nächster Header-Action- bzw. Ersttrackersatz, verifiziert anhand Originallayout. Keine automatische Wiedergabe durch Setzen des Fokus. Weiß ausgefüllte Play-Hauptaktion nach P2 skalieren.
- Play + kurz Hoch: direkt Künstlername, wenn anklickbar. Ist eine anklickbare Beschreibung vorhanden, Künstlername + Down → Beschreibung, Beschreibung + Down → Hauptaktion Wiedergabe; Beschreibung + Up → Künstlername. Die mögliche asymmetrische direkte Up-Kante von Play zum Künstler erfüllt die zuletzt präzisierte Nutzerpräferenz, ohne Beschreibung unerreichbar zu machen. Falls Künstlername nicht anklickbar: tatsächliche nächste echte Headeraktion/Top-Kante. Von Artist- oder Beschreibungsklick bei Back exakt zurück.
- Play links Shuffle, rechts native Add/Download-Aktion; diese kann sich nach Status ändern (Plus, Download, laufender Fortschritt, bereits geladen) – stabile Aktionsrolle und native Zustandsschnittstelle, keine Interpretation des aktuellen Icons durch Bildanalyse. Zusätzliche vorhandene Header-Aktionen in definierter technischer Gruppenreihenfolge berücksichtigen. Alle drei Hauptaktionen + Down direkt erster abspielbarer Track; falls leer, erste folgende echte Aktion/Gruppe. UP von Track 1 → zuvor fokussierte Headeraktion, Standard Wiedergabe.
- Tracks: Down/Up nächste/vorherige logische Zeile, Fokus dann `RowBottom` (Unterkante vor Playerleiste Abstand G). Am Anfang/Ende natürliche Begrenzung; Back stellt Ausgangskachel wieder her. Right kann zu vorhandener Kontextaktion der Zeile führen; Left zurück, Down/Up bleibt deterministisch an benachbarter Trackzeile. Für mehrzeilige horizontale Trackgruppen gelten tatsächliche Datenstruktur und eigener Graph, kein pauschales Vertikal-Scrollen.
- Nach letztem Track: direkte Kante zur nächsten realen Aktion oder Gruppe (z. B. Vollständiges Album anzeigen), ohne Schritt-/Suchscroll. Ist Aktion vorhanden, Fokus darauf und Zielposition als RowBottom bzw. passende visuelle Einheit, kein Herunterscrollen in Pixelportionen. Danach nächster registrierter Block. An Überschrift ohne Aktion geht Fokus direkt zum ersten/zuletzt fokussierten Kind; Überschrift mit `>` und echter Aktion wird als eigene Aktion registriert. Ein Pfeil als Grafik ohne echte Aktion ist nicht ausreichend, um eine Klickfunktion zu erfinden.
- Featured on, More by, You might also like und jede gleichartige Shelf-Komponente: **Header + gesamter zugehöriger Shelf sind eine visuelle Einheit**; beim Up-/Down-Eintritt Fokus zuerst auf anklickbaren Header oder erstes/gespeichertes Item und VisualGroupBottom ausrichten. Relationen nicht abhängig von den englischen Labels; tatsächliche Daten-/Layoutstruktur. Down vom Header führt direkt zu gespeicherter/erster Karte der Liste, ohne Main-Scrollkorrektur. Up vom Shelf zurück zu seinem anklickbaren Header, sonst vorherige Gruppe. Down vom Shelf zur nächsten Gruppe, nicht zu einem anderen horizontalen Item. Sowohl verlinkte Überschriften als auch Karten können jeweils unabhängig durch OK geöffnet werden. Nach Öffnen Back zum exakten Header/Kartenknoten, kein Rücksetzen auf den ersten Shelf.
- Horizontal innerhalb jedes Shelfs: Right/Left zum nächsten echten Listenelement; fokussiertes Ziel dann mit führender Bild-/Kartenkante an Slot 1 ausrichten (`ShelfLeading`), bis zum natürlichen horizontalen Endanschlag. Am Rand keine Bewegung ins Leere, keine künstlichen Nachlauf-Slots. Gruppenspezifischen zuletzt fokussierten Index/ID und Horizontaloffset speichern, Scroll in X verschiebt die übergeordnete Vertikalseite nicht. Kein Verarbeiten statischer Textlabel als zusätzlicher Navigationsstopp.
- Am letzten Main-Element: kurzer Down nicht weiter scrollen; lang Down kann Player scope erreichen. Lang Up zu konfiguriertem Suchheader oder aktiver oberer Rubrik (sofern vorhanden). Top-Bar-Down zurück zum gespeicherten Detailziel, nicht automatisch zur Play-Aktion.

### 7.2 Künstlerseite und mehrzeilige horizontale Top-Titel

- Header aus echter Struktur: statischer großer Künstlername ggf. nicht anklickbar, Info-CTA, weißer runder Play und Favoritenstern als separate echte Aktionen; linke/rechte Nachbarschaft entsprechend Layoutreihenfolge. Der weiße Play ist `PRIMARY_FILLED`, andere Blasen bekommen graue formgerechte Hervorhebung; Favoritenstatus des Sterns unabhängig von Fokus. Keine dauerhafte Auswahl auf Info/Play-Klick selbst.
- Down zu tatsächlich nächster Inhaltsgruppe. Top-Titel können aus vertikal gestapelten Reihen in einem horizontal scrollenden Container bestehen (Screenshot zeigt mehr als eine Spalte). Das Datenmodell/Original-Adapterlayout bestimmt, ob Spalten oder einfache Shelves vorliegen. Wenn mehrzeilig, innerhalb einer echten Spalte hoch/runter zu nächstem Titel, links/rechts Nachbarspalte gleicher Zeile; am Rand erklärte Gruppenkante bzw. regelgebundener Austritt. Optionen (⋮) je Titel sind echte Unteraktionen, ohne das Raster in falsche Spalten zu zerlegen. Priorität bei Rechts: nächste Medien-Spalte, sofern vorhanden; Kontextaktion durch expliziten Aktionsmodus oder vorhandene native Long-OK-Funktion erreichbar machen, nicht beide auf dieselbe Taste legen. Konkreten nachweisbaren Originalaktionspfad in P5 festlegen; keine konstruierte Langdruck-Aktion ohne Original-Handler.
- Gruppen wie Alben, Singles, Essentials, Playlists, Videos, Live, Featured on, Biografie – anhand ihrer tatsächlichen Reihenfolge, gleiche VisualGroup-Regeln. Künstlerinfo/Biografie: Link öffnen; Lesemodus für längeren statischen Text, nicht jeden Absatz fokussieren. Favoritenaktion ändert native Markierung, bleibt fokussiert, keine Re-Navigation bei Model-Update.

### 7.3 Charts, kuratierte Rooms, Genre- und Editorial-Detailseiten

- Ranking-Listen in ihrer echten Rang-/Adapterreihenfolge; statische Rangzahl gehört zum Eintrag und wird nicht einzeln fokussiert. Filter-/Datum-/Regionauswahl als echte Auswahlgruppe.
- Kachelreihen und Grid unabhängig von dynamischer Reihenfolge wiederverwendbar. Auf großen Features mit eingebettetem Play-Button echte Action-Rollen registrieren, nicht Dekoration. Bei Repositionierung von VisualGroups vollständige Gruppe aus Überschrift/Shelf berücksichtigen.
- Deep-Link-/Editorial-Seiten dürfen nur ihren bestätigten Gültigkeitsbereich verwalten; native URL, externe Dienste, Tickets und Anmeldung als echter Routenübergang; Back restore.

P4/P5-Abnahme: alle expliziten Übergänge der Tabellen, insbesondere Rückkehr vom ersten Mediathekraster zu letzter Kategorie mit einem einzigen Scrollziel; Suchfeld keine initiale falsche Position/Kachelabschneidung, korrekte IME-Bestätigung; kürzeste direkte Tracks-zu-Shelf-Transitions, vollständige klickbare Überschrift/Shelf-Einheit, horizontale Positionierung und natürliche Grenzen; Back auf dieselbe stabile Karte, native Auswahl bleibt unverändert bei Fokusbewegung.

## 8. Player, Warteschlange, Liedtexte und Video (P6)

### 8.1 Untere schwebende Playerleiste

Die einzelnen tatsächlichen Aktionen (z. B. Shuffle, Zurück, Play/Pause, Weiter, Repeat, aktuell abgespielter Titel/Artwork, Weitere Optionen, Lyrics, Queue) werden gemäß Originalposition als logische horizontale Gruppe registriert. Nur tatsächlich anklickbare Artwork-/Titelbereiche als zusammengehörige Aktion behandeln. Links/rechts in Originalreihenfolge; OK ruft Originalaktion. Play/Pause, Shuffle, Repeat, Autoplay, Lyrics/Queue-Öffnung unterscheiden zwischen einmaliger Aktion, echter Auswahl und tatsächlichem Aktivitätsstatus. Aktive Icons dürfen blau bzw. nativ aktiv markiert sein, auch ohne Fokus. Nicht vorhandene Aktionen überspringen; während Ladezustand Fokus nicht auf dekorativen Spinner legen. Aktuelles Lied wechselt ohne automatischen Fokuswechsel. Up zurück zum exakten Main-Element; bei aktivem Modal dessen Stackregeln. Player nicht durch Kachelsichtbarkeit ersetzen/verschieben.

### 8.2 Vollbild-Audioplayer

Native sichtbare Aktionsgruppen inventarisieren: Back/Close; Titel/Artist-Link, Favoriten, weitere Aktionen; Cover falls anklickbar; Fortschrittsregler; Shuffle/Prev/Play/Pause/Next/Repeat; Zusatzaktionen Lyrics/Queue/Audioausgabe. Dynamische Originalanordnung beachten. Standard-Einstieg echte Play/Pause-Hauptaktion (nicht Playback automatisch starten). Horizontal innerhalb logischer Reihe, vertikal zwischen expliziten Gruppen; bei Wechsel in/aus Lyrics- und Queue-Pane vorherigen Pane-Fokus merken. Zurück zum Mini-Player oder Ursprung, entsprechend Originalroute; keine Geometriewahl.

Regler: Fokussierter Seekbar navigiert normal weiter, solange nicht durch OK aktiviert. Bearbeitungsmodus deutlich visuell signalisieren. Links/rechts ändern vorgeschlagenen Wert in dokumentierten sinnvollen Schritten; Halten beschleunigt nach einheitlichem InputRouter. Bei echter Vorschau bestätigen mit OK und Back verwirft, wenn API dies unterstützt. Bei unmittelbarem Seek ohne transaktionale Vorschau Originalverhalten transparent beibehalten, Back beendet Modus und behauptet keine Rücknahme. Up/Down im Bearbeitungsmodus entsprechend eindeutiger Modusdefinition, danach normaler Gruppenwechsel. Zeit/Position des tatsächlich abgespielten Titels und Bearbeitungsvorschau getrennt halten, Playerwechsel invalidiert veraltete Vorschau.

### 8.3 Warteschlange, Verlauf, Autoplay

Geordnete logische Gruppen aus Originaldaten: ggf. History, derzeit spielender Titel, Up Next, Autoplay. Abschnittsüberschriften nur fokussierbar bei realer Aktion (z. B. Autoplay-Toggle), sonst Bestandteil des sichtbaren Bereichs. Reihenfolge nicht aus sichtbaren Zeilen rekonstruieren. Titelzeile P2-Medienfokus, Playing-Indikator unverändert; Down/Up RowBottom bzw. panel-relative Zeilenposition vor Pane-Unterkante. Native Kontextmenüs und explizite Sortier-/Entfernen-Action. Von Queue zurück Playersteuerung. Durch Trackwechsel, Autoplay-Laden oder Queue-Update Fokus an stabiler Track-Instanz (nicht bloßer Song-ID) halten; wenn Eintrag nicht mehr existiert, logischer Fallback. Keine ungewollte Neuauswahl laufenden Titels.

Umordnen: Der originale Drag-/Sortier-Handler wird über eine nachgewiesene native Umordnungsaktion erreichbar gemacht. Aktivierung durch OK auf echte Handle-/Bearbeiten-Aktion, alternativ original angebotene Lang-OK-Funktion, falls bestätigt. Im Modus Hoch/Runter Zielindex ändern, Fokus verbleibt auf verschobenem Eintrag; links/rechts ggf. deaktiviert, klare Modusdarstellung. OK bestätigt. Back verwirft nur falls Originalmodell eine Transaktion/Vorschau ermöglicht, sonst vor dem Beginn ggf. klare Bestätigung und Back beendet den Modus. Kein starkes Overscroll/Fake-Drag. Bei parallelem Queue-Update sichere Neuberechnung bzw. Abbruch mit verständlicher Rückmeldung; aktuell laufende und nicht umsortierbare Einträge respektieren.

### 8.4 Liedtexte, statischer Text und Teilen

Synchronisierte Lyrics: Drei voneinander getrennte Zustände: aktuelle zeitliche Wiedergabezeile, D-Pad-Fokus auf tatsächlicher interaktiver Zeile, ausgewählte Zeilen für Teilen. Zeilen navigieren nur, wenn Originalaktion wie Seek zu dieser Zeile existiert. ReadingCenter setzt fokussierte Zeile möglichst mittig im Pane. Bei manueller Navigation automatische Scrollposition vorübergehend aussetzen; Wiedergabe läuft weiter. Automatisches Mitscrollen mit explizitem Rückkehrziel/Verlassen des Lesemodus wiederherstellen. Eine neue Wiedergabezeile stiehlt den manuellen Fokus nicht. OK auf interaktive Zeile ruft den tatsächlichen Seek auf. Statische Liedtexte/nicht interaktive Textabschnitte im Lesemodus mit Pfeiltasten scrollen; kein pro-Zeile-Fokus ohne Aktion.

Liedtextübersetzung/Sprachauswahl, Lyrics-Optionen, Credits – tatsächliche native Modals oder Seiten, geordnete Aktionen. Statische Credits im Lesemodus, echte Künstler-/Linkaktionen registrieren. Teilen von Lyrics: native Mehrfachauswahl, Auswahl unabhängig von fokussierter Zeile, Originalbeschränkungen für Anzahl, zusammenhängende Zeilen, Berechtigung etc. unverändert; Teilen-Button nur wenn zulässig; Back Rückkehr in vorherige Lyrics-Ansicht. Externes Android-Teilen nicht durch unsere Navigation überdecken.

### 8.5 Video, Audioausgabe, Cast und Sleep Timer

Vollbildvideo: Steuerelemente native Sichtbarkeit, Gruppen für Play/Pause, Prev/Next, Seekbar, ggf. Vollbild/Back, Untertitel, Sprache/Qualität und weitere Aktionen. Wenn Steuerelemente ausgeblendet sind, erste D-Pad-Aktion nur zum Anzeigen und Wiederherstellen des letzten gültigen tatsächlichen Kontrollfokus verwenden; nicht zugleich Play/Seek ausführen. Automatisches Ausblenden nicht während aktiver Fernbedienungsinteraktion/Regler-/Dialogmodus, anschließend gewünschtes natives Verhalten. Nicht auf unsichtbare Buttons fokussieren; Video selbst bleibt dekodiert/wiedergegeben. Seek annähernd wie Audio. Vollbild-Back orientiert sich an nativen Player-/Seitenrouten.

Untertitel, Audio-Spur, Qualität: echte Optionen/Radio-Zuordnung. Aktuelle Spur/Qualität ist Auswahlzustand, Fokus davon getrennt. Keine Option erfinden, die Codec/Abonnement/Content nicht unterstützt. Cast-Controller: verfügbare Ziele in Originalreihenfolge, verbundenes Ziel separat markiert, dynamische Geräte-Discovery erhält Fokus per stabiler ID. Wenn Gerät verschwindet, definierter Nachfolger; Cast-Auswahl/Berechtigung/OS-Fenster native. Sleep Timer: voreingestellte Optionen und ggf. vorhandene Zeitfelder/Regler; aktiver Timer tatsächlich markiert, Zeitablauf aktualisiert Status ohne Fokusübernahme. OK setzt Originaltimer; Cancel/Off separate reale Aktion.

## 9. Mediathek-Unterseiten, Bearbeitung und Downloads (P7)

| Bereich | Layout- und Eingaberegel | Fokus / Auswahl / Position |
|---|---|---|
| Künstler:innen, Alben, Titel, Playlists, TV & Filme | Native tatsächliche Liste oder Grid, Sort-/Filterheader als eigene Gruppe; Such-/Sort-Routen behalten | Kacheln/Medienzeilen P2, ArtworkCenter bzw. RowBottom; Sort/Filter echte Auswahl |
| Geladene Musik / gespeicherte Inhalte | Inhaltstyp und Originaldatenreihenfolge beibehalten | Downloadstatus unabhängig von Fokus; natürlicher Scrollbereich |
| Laufende Downloads / Speicherverwaltung | Listen pro Download und echte Stop/Retry/Remove-Aktionen | Fortschritt nicht fokussieren, echte Aktionen erreichbar; Remove ggf. native Bestätigung |
| Kategorien bearbeiten | Vertikale Liste mit echten Haken/Toggle und ggf. Drag-Handles | Haken = gut lesbarer tatsächlicher Auswahlstatus; Zeile grau bei Fokus; expliziter Umordnungsmodus |
| Fixieren/Entfixieren | Tatsächliche native Pin-Aktion/Sortiergruppe | Pin-Status bleibt; Focus-ID bei Umordnen/Entfernen erhalten bzw. Fallback |
| Neue Playlist | Originalformular: Name, Beschreibung, Cover, Musik hinzufügen, Speichern/Abbrechen je Verfügbarkeit | Graue Felder, primäre Save-CTA nach Originalpriorität; Eingaberegeln; Fokus auf eindeutigem Startfeld, ohne voreilige IME auf alter Seite |
| Playlist bearbeiten | Header-Felder + Cover-Gruppe + Reihenfolge der Titel + echte Aktionen | Feldfokus, Auswahl, visuelles Tile/Row, getrennte Verschiebemode; Back ungespeichert nur anhand echter Änderungsdaten |
| Playlist-Cover wählen/bearbeiten | Raster vorhandener Cover bzw. native externe Foto-/Dateiauswahl/Editor | Bildfokus und echter ausgewählter Coverzustand; Crop-/Editor nur Originalsteuerung, externe Rechte nicht übergehen |
| Playlist wählen / Zu Playlist hinzufügen | Native Auswahlliste, Suchfeld falls vorhanden, Neue Playlist falls echte Aktion | Normaler Klick öffnet/fügt hinzu according to Originalaktion; keine automatische Auswahl beim Fokus; Rückkehr zur ursprünglichen Track-Aktion |
| Musik hinzufügen / Mehrfachauswahl | Ergebnis-/Bibliotheksliste mit Check-Zuständen; Filter/Search; echte Bestätigungsaktion | Fokus grau oder Medienfokus nach Rolle; ausgewählte Titel behalten Haken über Gruppenwechsel; bestätigte Originaländerung erst im vorgesehenen Ablauf |
| Kollaboration, Einladungen und Berechtigungen | Teilnehmerlisten, Status, native Rollenmenüs, Account-/Freigabe-Dialog | Rolle/Status getrennt von Fokus; Einladungen und Änderungen nur nach tatsächlicher Bestätigung; native Berechtigungsprüfungen beibehalten |

Klarstellung Formulare: Speichern nur nach echter Nutzeraktion; bei nativen zwingenden Sofortaktionen diese Semantik erhalten. Bei Back zunächst Tastatur/Feldbearbeitung verlassen, dann ggf. native Warnung über ungespeicherte Änderungen. Wenn Originalformular keinen Speicher-Entwurf anbietet, keine künstliche Zusage eines rückgängig machbaren Speichervorgangs. Mehrfachaktionen mit Netzwerkfehlern/Teilerfolg native Rückmeldung, keine automatisch doppelte Aktion durch Tastaturrepeat. Erreichbarkeit im TV-Layout testen, da ursprünglich Touch-optimierte Cover-/Drag-Dialoge eventuell eigene Adapter benötigen.

## 10. Menüs, Einstellungen, Formulare und externe Oberflächen (P8)

### 10.1 Native Menüs/Pop-ups/Dialoge

Universeller ModalStack: Beim Öffnen Ursprungsknoten und Scope speichern; temporär alle dahinterliegenden D-Pad-Ziele isolieren; echte native erste gültige Menüaktion (oder ausgewählte Option/angemessener Default) fokussieren; bei destruktiver Bestätigung sichere Abbrechen-/neutraler Einstieg, soweit Originaldarstellung zulässt. Hoch/runter entlang der tatsächlichen Menüaktionen, links/rechts nur bei tatsächlicher Optionsmatrix/Untergruppe. Statische Menüheader/Trennlinien nicht fokussieren. Lange Modals `EnsureVisible`; keine Hauptseite scrollen lassen. Ausgewählte Option mit nativem Check/Blau getrennt vom grauen Fokus, Warnfarbe auf Löschaktionen unverändert. Verschachteltes Untermenü in Stack; Back schließt genau oberste Ebene, danach stellt Fokus auf ursprünglicher tatsächlicher Aktion wieder her. Nach bestätigter Navigation Dialog schließen und Zielroute normal öffnen. Bei verschwundenem Ursprung definierte Wiederherstellung.

Anwendungsfälle: Top-Drei-Punkte, Track-/Album-/Artist-/Playlist-Kontextmenü, Filter/Sortierung/Ansicht, Hinzufügen/Download, Teilen, Favorites, Pins, Credit/Translations, Schlaf-Timer, Cast, Video-Optionen, Warnung/Löschen/Remove, Account-Dialog, Netzwerk-/Fehler-/Berechtigungshinweise. Echter Fokus niemals gleich OK; ausstehende asynchrone Aktionen nicht erneut auslösen. Systemdialoge bleiben native Scopes und werden nicht in App-ModalStack als selbst gerenderte Dialoge dupliziert.

### 10.2 Alle Einstellungsfamilien

- **Audioqualität, Lossless, Dolby Atmos, Downloadqualität, mobile Daten:** native Optionsseiten/Radio-Auswahl, aktiver tatsächlicher Wert separat von Fokus. Keine neuen Audioformatoptionen oder veränderte Decoder-/Streamingpfade.
- **Crossfade/Übergänge, Equalizer, Lautstärke und ähnliche Regler:** gesonderter Wertänderungsmodus, native Min/Max/Schritt, Presets und echte Frequenzband-Reihenfolge. Links/rechts zwischen Reglern im normalen Modus, im aktiven Modus ausschließlich entsprechende Wertänderung; Up/Down eindeutig anhand tatsächlichem Layout. Für unbestätigte Vorschau/Back keine Zusage des Rückgängigmachens. Sofort wirksame Originaleinstellungen nicht fälschlich nur als Vorschau bezeichnen.
- **Animationen/Bewegung, Darstellung, Sprache, Karaoke, Lyrics-Optionen:** vorhandene Optionen/Schalter, Layout-/Locale-Wechsel können Route/Viewport neu erzeugen, stabile Fokuswiederherstellung bzw. definierter Einstieg.
- **Speicherort, Downloads, Netzwerkeinstellungen, Notifications, SDK-verknüpfte Apps:** normale Aktionen und tatsächliche Auswahl. OS-Verzeichnis- oder Berechtigungsdialog an Original delegieren; keine Fake-Auswahl.
- **Inhaltsbeschränkungen/Kinderschutz, Account, Abonnement, Familie, Datenschutz, Diagnose:** Schalter/Optionslisten/Read-only Inhalte, echte Formulare und Plattformflüsse. Keine Änderung der Originalberechtigung/Account-Sicherheitsprüfung. Zugangscode/Anmeldedaten nicht protokollieren. Diagnose und Fehlerausgaben ggf. Lesemodus; Fehlerbehebung-/Retry-Buttons nur wenn Original anbietet.
- Einstellungslisten über tatsächliche Reihenfolge navigieren, graue Zeilenhinterlegung, `EnsureVisible` statt erzwungenem RowBottom für jeden kurzen Menüpunkt. Beim Schließen zurück zur ursprünglich fokussierten Top-/Menu-Aktion; nach Änderung des Datenmodells sichere ID-Wiederherstellung.

### 10.3 Formulare, IME und externe Eingaben

Textfeldfokus bedeutet noch keine Texteingabe. OK aktiviert nativen Eingabemodus und IME erst nachdem die richtige Route/Feldposition verfügbar ist. Native Cursor-/Textselektion, Tastatur-Back, Return/Done/Suchen entsprechend Formulardefinition. Beim Verlassen nicht automatisch absenden. D-Pad nicht gleichzeitig an Rückseiteninhalt senden. Dropdown, Date/Time Picker, numerische oder Passwortfelder nach originalen Regeln. Fokussierter aktiver Button nicht deaktiviert darstellen; tatsächliche Validierung kann ihn deaktivieren, Fokus dann deterministisch auf gültiges Feld/Fehleraktion. Back darf nicht unbeabsichtigt Konto-/Zahlungsänderung bestätigen. Native Biometrie/Anmeldung/Abonnementverwaltung, externe Browser/WebViews/Shares/OS-Dialoge als separate Scopes behandeln; keine eigene Nachbildung, kein Umgehen von Anmelde- oder Sicherheitsprüfungen. Bei Rückkehr route+item wiederherstellen. Eine WebView kann eine eigene originale Navigationslogik haben und ist ohne Analyse ihres tatsächlichen Inhalts nicht als vollständig layoutbasiert durch unsere App garantiert.

## 11. Sonstige Seiten, Abdeckung und Entdeckungsplan (P9)

| Seitentyp | Soll-Verhalten |
|---|---|
| Replay, Meilensteine, Replay Rooms | Zeitraumwahl = echte Auswahlgruppe, Stats/Artwork statisch außer echte Aktion, horizontale/vertikale Gruppen wie geplant. Autoablauf darf bei manueller Interaktion keinen Fokus stehlen. Story-/Fullscreen-Controls ggf. eigene Pane/Video-Regeln. |
| Konzertübersicht und Konzertdetail | Veranstaltungsdaten tatsächlicher Reihenfolge; geordnete Filter, Datum/Ort als Auswahl; Details/Link-Aktion, statische Informationen Lesemodus. Kartenbilder ohne echte Aktion unfokussiert; Ticket-/Kartenlinks native externe Routen. |
| Konzert-Standortauswahl | Native Suchfeld-/IME-Regeln, geordnete Vorschlags-/Resultatlisten, bewusst ausgewählter echter Standort; Standortberechtigungen native. |
| Social Profiles, Profil bearbeiten, Follow-/Follow-Requests | Tab-/Shelf-/Inhaltslisten, Follow-Aktionsstatus (folgt, angefragt) getrennt vom Fokus; Formulare wie P8; keine künstlichen Profilklicks. |
| Reaktionen/Emoji-Suche | Emoji-Raster mit Spalte/Zeile, echte gewählte Reaktion separat; SearchHeader und IME; nach Auswahl native Rückkehr zum Ursprung. |
| Editorial, Curator/Label, Replay, Feature-/Videoübersicht | Wiederverwendbare Layouttypen als registrierte Gruppen, keine hart codierte Reihenfolge von Kategorien/Headings. |
| Anmelde-, Account-/Abonnement-, Familien-, Kinder- und Giftcard-Dialoge | Tatsächlich erreichbare native Formulare/Modals/OS- oder Web-Übergänge; Originalvalidierung, keine Autoübermittlung. |
| QR-Code, statische Info-/Fehler-/Legal-Seite | Statische Grafik und Text nicht automatisch fokussierbar; nur reale Aktion (erneut laden, schließen, zurück, externe Links), Lesemodus für längeren Text. |
| Widget, Auto-/Systemoberflächen, externe Aktivitäten | Nur Ziel-TV-relevante und bestätigte Scopes modifizieren; systemfremde Oberflächen bewusst nativ belassen. |

### 11.1 Inventar und Abdeckungsnachweis

Bisherige DEX- und Layoutressourcenauswertung liefert zahlreiche potenzielle UI-Arten; exemplarische Prüfpunkte sind `PlayerMainFragment`, `PlayerSongViewFragment`, `PlayerLyricsViewFragment`, `NewPlayerQueueViewFragment`, `FullScreenVideoActivity`, `StaticLyricsFragment`, `SongCreditsFragment`, `CastControllerDialogFragment`, `ShareLyricsActionSheetFragment`, `SleepTimerViewModel`, `ActionSheetDialogFragment`, `PlaylistEditFragment`, `NewPlaylistFragment`, `PlaylistEditCoverFragment`, `SelectPlaylistFragment`, `AddMusicPickerSheetFragment`, `ManageCollaboratorsFragment`, `LibraryDetailsPageFragment`, `DownloadedMusicFragment`, `DownloadingFragment`, `ManageDownloadedContentActivity`, `ArtistFragment`, `ArtistInfoFragment`, `TopChartsFragment`, `TopChartRoomFragment`, `RadioScheduleFragment`, `ReplayInAppFragment`, `ConcertHubFragment`, `ConcertDetailsFragment`, `Search2ResultsPagerFragment`, `SettingsFragment`, Audio-/Atmos-/Crossfade-/EQ-/Account-/Restrictions-Einstellungen, Social-Profile- und WebView-Varianten. Dies ist ein **Inventar von Kandidaten**, keine Behauptung, alle seien auf TV mit dem vorliegenden Account erreichbar.

Vollständigkeitsarbeit nach bestätigter Originalbasis:

1. Vollständige Klassen-/Ressourcen-/Routenliste generieren; tatsächlich registrierte Native- und Compose-Komponenten, Bindings, Navigationsendpunkte und Datenmodelltypen zuordnen. Generische AndroidX-/Widget-/Debug-/Third-party-Ressourcen von relevanten App-Seiten unterscheiden.
2. Laufzeit-Routen dokumentieren: Ausgangselement, Zielroute, tatsächliche Gruppen/Elementrollen, nativer Fokus, Auswahlzustände, Scrollcontainer, Anchor, Loading/Empty/Error/Disabled/Fokuswiederherstellung, Back-Pfad. Nicht nur Screenshots zählen; auch tatsächlich zugängliche Aktionen und Layoutdaten prüfen.
3. Kandidaten als `reachable-and-tested`, `reachable-pending`, `conditional` (Account/Region/Featureflag/Inhalt), `native-external`, `not-applicable` mit Begründung oder `unsupported` markieren. So bleibt der Umfang überprüfbar statt eine ungenaue Prozentzahl zu nennen. Kein Release-Gate als „vollständig“ schließen, solange relevante erreichbare Scopes nicht geprüft/unterstützt sind.
4. Dynamische serverseitige Layouttypen über den echten Typregistry/Adapter entdecken. Unbekannter Typ darf nicht die alte geometrische Navigation aktivieren. Nicht registrierten Block im internen Test kenntlich machen; im Release sichere native Bereichsübergabe nur als ausdrückliche, dokumentierte Ausnahme, falls verifiziert; andernfalls letztes sicheres Ziel/Back/Top/Retry erreichbar halten. Native Standard-Fokusnavigation kann intern selbst geometrisch sein; sie ist bei so einer Ausnahme nicht als erfolgreich layoutbasiert deklarieren. Das Ziel ist die vollständige registrierte Abdeckung tatsächlich relevanter App-Bereiche, nicht das Vortäuschen durch Fallback.
5. Content-Varianten prüfen: Alben/EPs/Single/Playlist/Künstler, Live/Radio, nicht abspielbare Titel, TV & Filme, Favorit/Download/Pin, Shelf mit/ohne verlinkte Überschrift, kein/mehrere Shelf-Blöcke, lange/kurze Listen, fehlende Artworks, Multirow-Shelves, Empty/Retry, Loginzustände und Kontofunktionen, Sprachen, verschiedenen Screen-/Player-/IME-Zuständen. Keine private Kontodaten in Navigationsdiagnostik exportieren.

## 12. Zustandsänderungen und Wiederherstellung (P1–P9, Querschnitt)

- `RouteHistory` speichert pro logisch unterscheidbare Seite aktive Rubrik, vorherigen Route-/Scope-/Gruppenkontext, stabilen fokussierten Item-/Action-Knoten, vertikalen Scrollanker sowie IDs/Offsets je horizontalem Shelf. Für verschiedene Alben/Artists/Queries getrennte Zustände. Positionsnummern nicht als alleinige ID verwenden. Routezustand bleibt bei Seitenöffnung/Back erhalten, nicht zwangsläufig über vollständigen Prozessneustart hinaus (Originalspeicherverhalten prüfen, keine private Query-Historie neu persistieren).
- Gültigkeit prüfen: Item existiert, sichtbar gemäß aktuell gewähltem Scope, enabled, echte Aktion, Layoutgeneration aktuell. Bei Entfernen des Knotens nächster tatsächlicher Nachfolger in gleicher Gruppe, sonst Vorgänger, sonst Gruppenheader/nächste echte Gruppe, dann definierter Main-/Top-Einstieg. Kein Sprung in andere Rubrik aufgrund von Pixelnähe.
- Einschub neuer Elemente, Änderung Reihenfolge, Download-/Favorite-/Playback-/Cast-States, Lade-/Error-Placeholder, Filter/Sort/Query-Wechsel, Tabs neu betreten, Activity Resume, Rebind/Recycling, veränderte Fenstermaße, Media Pane sichtbar/versteckt, IME öffnen/schließen: als Zustandsübergänge behandeln; keine Fokusübernahme durch Datenupdate, sofern aktuelles Ziel noch gültig ist. Bei Abbruch von Transaktionen alte Post-Callbacks invalidieren.
- Pagination: kennt das Datenmodell den nächsten Index, direkt gezielt materialisieren. Ist der Datensatz am Rand noch nicht geladen und der Adapter bietet Paging, einmal echten Request auslösen, current focus behalten und optional Ladeindikator; nach Datenbereitstellung noch gültigen Navigationsauftrag fortführen. Überholte Eingaben löschen oder auf aktuelles Ziel umplanen. Fehler führt zu Retry/Back, nie zu Suchscroll-Spam. Wenn Liste endgültig erschöpft, natürlicher Endanschlag.
- Recycelte View-Halter/Compose-Elemente müssen Fokus-/Dimmen-/Scale-State neu binden und zurücksetzen, wenn sie andere Item-ID darstellen. Kein grauer/skalierter Zustand auf dem falschen Titel nach Recycling. UI-Lifecycle Listener/Requests bei Detach, Modal-/Routewechsel und Activity Destroy entfernen.
- Animationen/Positionierung dürfen keine Auswahl verändern und unabhängig von Async-Daten zuverlässig enden. Bei Pop-up-Öffnung Fokus und laufende Animationen des Hintergrunds stabilisieren; beim Schließen validen Ursprung wiederherstellen.

## 13. Arbeitsplanung: getrennte, nachvollziehbare und unabhängig testbare Pakete

Vollständige technische Unabhängigkeit aller Module wäre nicht sinnvoll: Navigation, Fokus und Positionscontroller benötigen einen gemeinsamen Vertrag, die jeweiligen Seitenadapter benötigen diesen Kern. Daher zuerst unveränderliche Schnittstellen, danach weitgehend getrennte Arbeitszweige mit isolierten Fixtures. Kein Seitenmodul darf selbst noch einen alternativen Bildschirmanalyse-Controller installieren.

| Paket | Inhalt / Ergebnis | Voraussetzung | Abnahme und zulässige Änderungen |
|---|---|---|---|
| P0 – Saubere Basis | Originalbasis prüfen, alte TV-Navigation vollständig entfernen, notwendige unabhängige Mods isolieren, Altstand sichern | Originaldateien verfügbar | Diff- und Laufzeitnachweis; kein Alt-Hook/FocusRing/Suchscroll; vorhandene kompatible Wiedergabefunktionen erhalten. Kein Destruktiv-Umbau ohne Baseline. |
| P1 – Logischer Kern | Registry, Graph, InputRouter, FocusController, Adaptervertrag, Modes/Scopes, History/ModalStack, Transaktions-ID und Tests | Abgestimmte P0-Vertragsgrenzen, echte Adapter erst mit P0 | In abstrakten Fixture-Layouts unabhängig von Stil/Scrolling deterministisch; kein Pixelranking; logische Kanten und Zustände testbar. |
| P2 – Fokus und Auswahl | Native State-Integration, Style-Registry, Top-Bubble, Primäraktionen, Media-Skalierung/Dimmen, Auswahl-/Aktivitätsadapter, Pressed/Disabled/Busy | P1-Vertrag, bestätigte Komponentenstile der Basis | Testbare Stilkomponenten auf mehreren Hintergrundfarben; echter Fokus, keine Änderung von Layoutmetrik/Medienstatus. |
| P3 – Position | Scrollanker, Containeradapter, Clipping, Gap, Safe-Area, Einzelanimation, Async-/Lazy-Materialisierung und Grenzen | P1-Vertrag und P0 für echte Containerintegration | Tests der mathematischen Anker und Animationsabbrüche; natürliche Grenzen; keine Suchscroll-Schleife, keine Overlay-Fokusbewegung. Kann parallel zu P2 entwickelt werden, wenn unveränderte Schnittstellen. |
| P4 – Hauptseiten | Top-/Bottom-Leisten, Startseite/Neu/Radio, Mediathek, Genres, Suchverlauf, Suche/Resultate/IME, Refresh | P0–P3 | Spezifische Pfeiltastentabellen vollständig geprüft, Layout korrekt ab erstem Frame, kein Ruckeln bei oberster Mediathekkachel, Suchbestätigung funktioniert. |
| P5 – Detail- und Shelf-Seiten | Album/Playlist/Lied/Artist, Top-Titel-Multirow, Charts/Genre/Editorial, alle Shelf-Varianten und Header | P0–P3; P4 nur für E2E-Rückkehr aus Hauptseiten erforderlich | Als eigene Layout-Fixtures unabhängig implementierbar; E2E von Kachel zu Play und Back, Track-zu-Shelf direkt, VisualGroupBottom und ShelfLeading geprüft. |
| P6 – Player & Medien | Mini-/Vollbildplayer, Fortschritt, Lyrics, Queue, Video, Cast, Sleep Timer | P0–P3; Modals/Settings-Schnittstellen aus P1/P8 | Panel-, Seek-, Playback-/Autoplay- und Modal-Tests; keine Wiedergaberegression; Originalsignale getrennt vom Fokus. |
| P7 – Mediathekverwaltung | Listen/Downloads, Playlist-/Coverbearbeitung, Hinzufügen, Pins/Kategorien, Kollaboration, Multi-Select/Reorder | P0–P3; Form-/Modal-Vertrag P1/P8 | Datenoperationen nur bei echter Bestätigung, stabile IDs, kein doppelter Request, sichere Back-/Cancel-Regeln. |
| P8 – Modals / Einstellungen / Input | Allgemeine Menüs, Dialoge, native Tastatur/Handoffs, Settings, Regler, Formulare und Berechtigungen | P0–P3 | Wiederverwendbare Module für alle Pakete; Tests mit verschachtelten Modals, Reglern, Haken, Tastatur und Rückkehr. |
| P9 – Sonderseiten | Künstlerinfo, Replay, Konzerte, Profile/Social, Abonnement/Login, WebView, Native-System-Grenzen, restlicher Kandidatenkatalog | P0–P3, die jeweiligen Typenadapter P5–P8 | Vollständig ausgefüllter Abdeckungskatalog; bedingte bzw. nicht unterstützte Scopes begründet. |
| P10 – Gesamtabnahme | Integration der Pakete, Originalfunktions-Regression, Geräteprüfungen, Performance, dokumentiertes Release | P0–P9 und tatsächliches Zielgerät | Harte Akzeptanzkriterien Abschnitt 14; Signatur-/Versionierungsprüfung und neue APK erst danach. |

Praktische Reihenfolge: P0 → P1 → P2/P3 → P8-Grundfunktionen und P4/P5/P6/P7/P9 je nach gemeinsamer API. Zuerst generische Komponenten mit Fixtures, dann Originaladapter, dann vollständige reale Route verbinden. Beim Abschluss jedes Pakets kurzer Status: unterstützte Routen, neue/aktualisierte Tests, bekannte Blocker, kein als fertig deklarierter ungetesteter Scope. Die ältere APK nicht als automatische Rückfallnavigation in die neue integrieren; separate Altdatei dient ausschließlich als bewusstes Rollback/Referenz.

## 14. Abnahmekatalog und Teststrategie

### 14.1 Testebenen

- **Unit-Tests** für NavigationGraph, Eingabemodi, Kanten, IDs, Auswahl-/Focus-Modelle, Berechnung/Clamping der Anker. Parametrische Fixtures für unterschiedliche Spalten-/Zeilenzahl, dynamische Gruppen und optionale Aktionen. Alte `FocusZonesTest`, `GridNavigationTest`, `RecentNavigationTest`, `DetailNavigationTest`, `TopNavigationTest` als Anforderungshinweise lesen; keine alten falschen Geometrieerwartungen übernehmen, sondern versionsunabhängige Sollverhalten neu testen.
- **Integration** für echte View-, Recycler-/Lazy- und Compose-Adapter: Fokus tatsächlich vom nativen System bestätigt, Materialisierung des Zielindex, View-Recycling, Dialog-Stack und ursprüngliche Klickhandler, Route-Wechsel, asynchrone Daten und cancellation. Prüfen, welcher Scrollcontainer bewegt wurde und wie viele geplante Bewegungen stattfinden. Native Fokus-Suche nicht unbeabsichtigt parallel aktiv.
- **UI-/Instrumentierung**: echte App-Routen/Popup- und IME-Verhalten soweit Emulator/Testkonto möglich; Seitenübergänge, erste Frames (kein bisheriges „Suchfeld rutscht von oben nach unten“), Screenshots/Video für die visualisierte Reihenfolge und Endabstände. Keine privaten Konto-/Suchdaten öffentlich speichern. Dynamische Inhalte mit deterministischen Fixture-Daten soweit zulässig und mit echten Testdaten, keine Berechtigungs-/Lizenzumgehung.
- **Geräteprüfung** auf Philips Google TV mit tatsächlich verwendeter Fernbedienung, incl. kurz/lang, Schnellfolge, Zurück, IME-Haken, System-/Medientasten, 1080p/4K-Layoutkonfiguration/TV-Skalierung soweit verfügbar, unterschiedlich helle Albumhintergründe und tatsächlich angezeigter Miniplayer. Sitzabstand: Gray Fill, Weiß-Hauptaktion um 7%, skalierte Zeilen und Dimmen sichtbar unterscheiden. Tablet/Touch und externe Tastatur zumindest Regression für Suche und Basisbedienung prüfen.
- **Regression unabhängiger Originalfunktionen**: App startete/installierte/aktualisierte korrekt; Abspielen/Anhalten/Fortsetzen, Titelwechsel, Queue, Hintergrundwiedergabe, Album/Playlist, Favorit/Download, Search, Auth/Account-UI, nativer Cast-/Audioausgabe-Pfad, vorhandene kompatible Atmos/Lossless-Funktion, Landschaft/TV-Launcher. Audioformat nicht anhand einer bloßen UI-Markierung als gesichert bezeichnen; Geräte-/Soundbar-Verhalten real vergleichen, soweit verfügbar.

### 14.2 Konkrete Navigations- und UI-Abnahmetests

| ID | Test | Bestehenskriterium |
|---|---|---|
| N01 | Gleiches Layout in zwei Auflösungen/mit unterschiedlicher Textlänge | Identisches logisches nächstes `itemId` für dieselbe Eingabe; nur Animationsweg darf variieren |
| N02 | Mehrere nicht anklickbare Überschriften, versteckte oder deaktivierte Actions | Werden übersprungen; echte verlinkte Überschrift bleibt erreichbar |
| N03 | Offscreen-Track → nächste Shelf-Aktion noch nicht erstellt | Ein logisches Ziel vor jeglichem Scrollen; direkter Adapterrequest; kein sichtbares Herantasten |
| N04 | Schnelle Drücke während Fokus-/Scrollanimation | Logisch richtige End-ID, keine spät eintreffende alte Animation/Fokusübernahme, keine falsche Aktion |
| N05 | Kurz/lang Hoch, kurz/lang Runter, Tastenrepeat | Eindeutige Scope-Kanten oder regulärer Schritt, kein doppelt ausgeführter Übergang |
| N06 | Beliebiger Übergang Main → Top | Tatsächlich aktive Rubrik zuerst fokussiert, unabhängig von horizontaler Bildschirmposition |
| N07 | Top-Tabfokus ohne OK bewegen, danach zurück in Inhalt | Aktive Auswahl blau unverändert; graue Blase kehrt dezent zur Auswahl zurück; exakte Main-ID wiederhergestellt |
| N08 | Top-Suchsymbol Right in Mediathek im bekannten Grundzustand | Neue Playlist, nächster Right Drei Punkte; weitere tatsächliche Toolbar-Aktionen nach Abschnitt 4.3; gleiche horizontale Höhe und Randabstände; Links umgekehrt; Down stellt Ursprung wieder her |
| N09 | Top-Suchsymbol Right in Startseite/Neu/Radio/Suche | Tatsächlich vorhandene erste rechte Toolbar-Aktion (im Grundzustand Drei-Punkte-Blase); nicht aus Main durch einfache Hoch-Taste erreichbar |
| N10 | Mediathek erste Rasterreihe + Hoch | Letzte aktive Kategorie direkt fokussiert (TV & Filme, sofern vorhanden); genau ein Scrollziel natürlicher Anfang |
| N11 | Kachelbild statt Gesamtkarte zentrieren | Bildmittelpunkt trifft verfügbaren Viewportmittelpunkt, außer natürlicher Begrenzung; Original-Textbereich bleibt vorhanden |
| N12 | Mediathek Refresh | Drei-Punkte → Neu laden; genau eine echte Refresh-Aktion; kein Pull-Scroll erforderlich; Fokus gültig nach Erfolg/Fehler |
| N13 | Suchtab geöffnet, Genre-Gitter noch unfokussiert | Erste Reihe bereits komplett sichtbar; Suchfeld/Raster-Gap korrekt; kein Layoutspringen erst nach Fokus |
| N14 | Genre durchscrollen und rückwärts scrollen | Keine Kacheln hinter dem Suchfeld; Clip beginnt S+G; Unterste Reihe weiterer Down scrollbar unverändert |
| N15 | Aktiver Suchtab Down, Suchfeld Up | Direkt jeweils korrektes Gegenstück; tiefes Genre lang Up → Suchfeld, kein Menü-Icon |
| N16 | OK Genre-Suchfeld | Erst korrekt positionierte Eingabeseite, danach IME; kein einzelner sichtbarer Frame an alter vertikaler Position |
| N17 | Haken/IME Search/Enter | Original-Suche bzw. Suchbestätigung findet statt, IME schließen ohne Seitenwechsel; kein zweimaliges Back |
| N18 | IME geschlossen → Feld erneut mit Fernbedienung | Feld erreichbar über explizite Kanten, OK öffnet Tastatur auf richtiger Seite |
| N19 | Suchverlauf ≥5 Einträge | Erst drei unverändert, ab Titel 4 Drittanker; letzter Eintrag eine Zeile tiefer falls sichtbar; keine Nachlaufanimation |
| N20 | Suchverlauf von unten nach ganz oben | Zeile für Zeile, oberster Titel → Löschen → Suchfeld → Top; kein Fokusverlust/Bypass |
| N21 | Suchverlauf leer oder Löschen nicht verfügbar | Direkter definierter Suchfeld-/Header-Übergang und sinnvolle Rückkehr, kein imaginäres Ziel |
| N22 | Aus Albumkarte öffnen | Play fokussiert (nicht aktiviert); Künstlername/Shuffle/Add/Download/erste Zeile gemäß expliziten Kanten zugänglich |
| N23 | Back aus Detailseite | Exakte Ursprungskarte wieder fokussiert und ursprünglicher Inhalt positioniert; neuer Datenzustand verwendet dokumentierten Fallback |
| N24 | Track i Down → Track i+1 | Sichtbarer Fokuswechsel dann eine zielgerichtete Animation zu RowBottom, nicht zwei-/mehrstufig ruckeln |
| N25 | Letzter Track mit/ohne Vollständiges Album | Nächstes echtes Ziel direkt, optionale Aktion bei Vorhandensein; keine künstliche Textüberschrift |
| N26 | More by/Featured on/You might also like | Falls anklickbarer Titel, dieser zuerst fokussiert; kompletter Header+Shelf als Einheit vor Playerleiste; Down zum Kind verursacht keine ungewollte zweite Hauptseitenanimation |
| N27 | Horizontaler Shelf einschließlich natürlichem Ende | Fokus wechselt pro Karte; auf ersten Slot ausrichten soweit möglich, kein leeres Overscroll; vertikale Hauptseite unverändert; zuletzt fokussierte Karte gemerkt |
| N28 | Artist-Top-Titel in mehreren Spalten | Geordnete echte Zeilen-/Spaltennachbarschaft; Menüaktionen eindeutig erreichbar, nicht als Titelnachfolger verwechselt |
| N29 | Detailseite mit tatsächlicher linker Zurück-Blase | Unmittelbar links neben Hauptleiste mit identischer Mittelachse/Durchmesser/Gap zur rechten Blase; Menü-Icon Links ↔ Zurück Rechts; Down restauriert Main-ID, OK genau eine originale Back-Aktion |
| N30 | Hauptseite ohne Zurück / Top-Eintritt | Kein künstlicher Back-Button oder leerer Slot; Main → Top immer aktiver Tab; Links am äußeren Rand bleibt am Rand |
| N31 | Bedingte obere Aktionen auf Künstler-, Collection-, Mediathek- und Sonderseiten | Tatsächlich sichtbare/aktivierte Toolbar-Actions vollständig in logischer Seitengruppe, keine doppelten Suche-/Add-/Mehr-Aktionen; Menü-only-Einträge bleiben im Originalmenü |
| N32 | Mehrere rechte/ggf. zusätzliche linke Blasen und schmales Fenster | Gleichmäßige Abstände und gemeinsame Y-Achse, Hauptleiste zentriert soweit geometrisch möglich, keine Überdeckung, native Overflow-/responsive Regel erhält alle Aktionen erreichbar |
| N33 | Toolbar-Daten-/Statuswechsel (Favorit, Download, Sortierung, Übersetzung, Sichtbarkeit) | Aktueller Auswahl-/Aktivitätsmarker bleibt unabhängig vom Fokus; verschwundene Aktion per logischem Fallback, Down restauriert gültigen Main-Knoten |
| N34 | Standalone-Toolbar, Modal, Suchfeld/IME, Player und Hardware-Back | Eigene Scopes erhalten korrekte lokale Navigation; nur seitenbezogene obere Blasen integriert, kein künstlicher Tab-Container/duplizierter Back; native Modal-/IME-Priorität unverändert |
| F01 | Weiße oder farbige Hauptaktion | Originalpriorität und Kontrast bleiben, Fokus durch Skalierung/Dimmen ausreichend deutlich, kein pauschales Grau |
| F02 | Tabfokus auf ungewähltem, Auswahl auf anderem Tab | Beide Rollen klar getrennt erkennbar; Positionierung der Fokusblase korrekt |
| F03 | Aktueller Titel/Shuffle/Favorite aktiv anderswo | Aktiver Marker bleibt, wenn anderes Element fokussiert ist; Fokussierung löst keine Medienaktion aus |
| F04 | Recycling/Entfernen/Neu-Bindung | Fokus, Graufläche, Skalierung und Dimmen verschwinden aus alten Elementen, aktuelle ID stimmt |
| F05 | Disabled/Busy/Playback/Selected-Kombinationen | Nativer Status wahrheitsgemäß, keine ausgegraute aktive/destruktive Aktion falsch umgefärbt, kein Fokus auf Placeholders |
| F06 | Statische Texte, Bilder, Uhrzeiten | Kein Fokus auf nicht anklickbaren Elementen, bei Bedarf echter Lesemodus zugänglich |
| M01 | Verschachteltes Popup und Back | Fokus bleibt nur oberstes Modal, Back schließt schrittweise, ursprüngliche Aktion wieder fokussiert |
| M02 | Audio-/EQ-/Seek-Regler normal + Edit | Keine Wertänderung durch Navigieren; nach OK korrektes Bearbeiten; nur original unterstützte Vorschau/Undo |
| M03 | Playlist/Queue/Kategorien umsortieren | Nur im expliziten Modus, stabile Eintrags-ID; Originalreihenfolge sicher aktualisieren, Back-Regel wahrheitsgemäß |
| M04 | Mehrfachauswahl und Lyrics teilen | Gewählter Zustand bleibt über Fokuswechsel, original zulässige Auswahlgrenzen und tatsächliche Freigabe |
| M05 | Lyrics Auto-Scroll bei manueller Navigation | Gesungene Zeile bleibt markiert, manuelles Ziel wird nicht überschrieben; Auto-Scroll bei bewusstem Rückkehrmodus |
| M06 | Video-Controls verborgen | Erste Richtungsaktion zeigt Controls, keine Play-/Seek-Aktion; Focus-Restore auf echte sichtbare Kontrolle |
| M07 | Externe IME/OS/Share/Anmeldung | Native Bedienung nicht blockiert; keine künstliche Klickfolge, Rückkehr validiert |
| D01 | Daten-/Filter-/Querywechsel während Animation | Stale Requests abgebrochen, passende ID/Route/Scope, kein Fokus auf alte Ergebnisse |
| D02 | Nachladen/Offline/Retry/Empty | Ziel erst anhand realer Daten, ein Pagingrequest, kein Scrollsuchen oder unendliche Timer; Rückkehr/Retry erreichbar |
| D03 | Unbekannter Layouttyp | Test-/Abdeckungslücke explizit erfasst, keine alte heuristische Navigation heimlich aktiv |
| R01 | Installation/Update mit vorgesehenem Signaturzertifikat | Upgrade kompatibel, keine unnötige Deinstallation; Signatur und Version verifiziert |
| R02 | Alle Original-Wiedergabefunktionen und Gerät | Kein beobachteter Funktionsverlust; Atmos-/Lossless-/Cast-Verhalten nur nach tatsächlich durchgeführten Tests bestätigen |

### 14.3 Leistungs- und Qualitätskriterien

Ziel: logische Zielbestimmung vor visueller Bewegung; bei bekanntem, bereits realisiertem Ziel möglichst im selben bzw. nächsten UI-Zyklus reagieren. Keine feste Millisekunden-Garantie ohne Gerätetest. Alle Messungen mit realer Renderfrequenz und Last protokollieren (Framezeiten, sichtbare Zwischenkorrekturen, Eingabe bis bestätigtem Fokus, Fokus bis Animationsende, tatsächliches Scrollziel). Fokussierung selbst darf keine vollständige Bildschirmbaum-/Pixelanalyse oder globale Layout-Neuvermessung pro Tastenevent verlangen. Layoutänderungen nur aus tatsächlichem Daten-/Viewport-Update. Keine dauerhaften Poller, mehrfach ausstehenden Animationen, Leaks oder fortlaufenden Request-Repeats. Netzwerkbedingte Ladezeit ist ein eigener Zustand, nicht als Navigationsruckeln durch Scrollsuche kaschieren. Konkrete Schwellen erst nach Messung der Originalbasis und des Fernsehers festlegen; Vorschlagswerte aus Abschnitt 3.4 kalibrieren.

## 15. Release, Versionsführung und offene Entscheidungen

### 15.1 Veröffentlichung erst nach Implementierung und Abnahme

Die vorliegende Planung erzeugt keine neue APK. Wenn später ein umgesetztes und geprüftes Paket freigegeben wird:

1. Quelländerungen/Buildartefakte der passenden Projektversion nachvollziehbar versionieren; alte Stände nicht überschreiben.
2. APK-Paketname, intern passende TV-Versionskennung und Versionscode, ABI, Updatepfad/Signaturzertifikat bestätigen. Bisherige TV-Version nicht erneut verwenden, neue Version erst nach Verifikation des aktuellen Stands wählen.
3. Jede neue APK als **zusätzliche Datei** im bestehenden Apple-Music-Ordner auf Google Drive ablegen, nicht die bisherige ersetzen. Dateiname nur `Apple Music` plus aktuelle TV-Versionskennung und `.apk`, beispielsweise `Apple Music TV.8.apk` falls TV.8 tatsächlich nächste geprüfte Version wäre. Keine langen technischen Beschreibungen im Dateinamen.
4. Kurz dokumentieren, welche Pakete enthalten bzw. noch offen sind, welche Gerätetests tatsächlich stattgefunden haben, APK-Prüfsumme und Installationskompatibilität. Keine ungeprüfte „fertig“-Aussage. Signaturschlüssel nicht als Klartext-Datei ins Repository; bestehende gesicherte autorisierte Backup-Strategie und Zugangsschutz prüfen. Keine Zugangsdaten in Releasehinweise.

### 15.2 Noch zu validieren (explizite Blocker/Entwurfsparameter)

- **Offene P0-Prüfung:** Unveränderte Originaldatei und Atmos-ARMv7-Arbeitsbasis sind statisch verifiziert und privat gespeichert. In der Codex-Umgebung erneut bereitstellen; Abdeckung der nativen Adapter, übrige unabhängige TV-Mods und Laufzeit-/Gerätetests bleiben offen.
- Welche UI-Routen, dynamischen Blöcke, native Komponentenstile und Original-Optionen auf dem konkreten TV mit konkretem Konto tatsächlich sichtbar/erreichbar sind. Ressourcen-/Klassennamen reichen hierfür nicht.
- Ob der lange Hoch-Sprung in „Zuletzt hinzugefügt“ im konkreten Mediathek-Layout ein echtes separates Suchfeld als Zwischenziel besitzt. Falls ja, verwenden; falls nein, die ausdrücklich dokumentierte alternative Top-/Header-Kante verifizieren, nicht die Nutzerpräferenz stillschweigend ignorieren.
- Multirow-Track-Shelves: Originaldatenstruktur und zugelassene Kontextaktionspfade (ggf. native Long-OK-Funktion oder separater deklarierter Aktionsmodus) prüfen. Nicht pauschal als einfache einzeilige horizontale Liste modellieren.
- Sichtbarkeit/Lesbarkeit des 6–8%-Skalierungsfokus bei bereits weißem/farbigem Play-Button und voller Titelzeile aus TV-Sitzabstand; Bewegung/Farbkontrast und Schatten/Clipping kalibrieren, ohne einen alten Rahmen wieder einzuführen. 20% Dimmen, 150/180/220–300 ms und etwa 500 ms Langdruck sind konkrete Vorschlagswerte, keine schon gemessenen Tatsachen.
- Echte Fähigkeiten der Regler/Reorder-Modi: ob Vorschau, bestätigbare Änderungen, Cancel/Rollback im Original nativ vorhanden; externe UI-Fokusgrenzen. Nicht mehr versprechen, als originaler Handler leistet.
- Genaues Layoutspacing `G`, tatsächlich verfügbares Player-/SearchHeader-Fenster und natürliche Scrollgrenzen je Route; bei sehr großen Elementen dokumentierte Ausnahme `EnsureVisible` statt unmöglicher gleichzeitiger Anker.

**Abschließendes Urteil:** Die hier formulierten gemeinsamen Verträge, expliziten Kanten, Stilmatrix, Seitentypenabdeckung, Modi, Fehlerfälle und Abnahmetests ergeben eine kohärente technische Spezifikation für die bekannten Nutzungsbereiche. Die Planung ist ausreichend konkret, um die Neuimplementierung nach P0 schrittweise und mit getrennt testbaren Arbeitspaketen zu beginnen. Totale Abdeckung aller tatsächlich ausgelieferten App-Seiten und die Feinabstimmung der Animationen sind ein verifizierbares Abnahmeziel, kein jetzt schon nachgewiesener Zustand.
