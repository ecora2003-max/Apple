# Albumdetail · Vom Künstler über Wiedergabe zum ersten Titel

Die Rückmeldung und das zugehörige Gerätefoto betreffen ein Album mit Künstlerlink, Shuffle, Wiedergabe, Download und anschließenden Titeln. Für diese Variante führt kurz Down vom Künstler zur Wiedergabe. Erst das folgende Down auf einer Hauptaktion wählt die erste verfügbare Titelzeile und richtet deren Unterkante aus. Up von Titel 1 stellt die zuvor fokussierte Hauptaktion wieder her, ohne Vorgeschichte die Wiedergabe. Up von Wiedergabe erreicht den Künstler. Eine sichtbare, tatsächlich verlinkte Beschreibung anderer Alben bleibt gemäß § 7.1 erreichbar. Wiedergabe wird ausschließlich über die ursprüngliche Aktion bei bestätigtem OK ausgelöst.

## Native Bindung und Korrektur

Im verifizierten U22 (7.0.0/1624) bindet `collection2.fragment.AlbumPageFragment.w1` das Modell `B7.c`. Der Konstruktor fordert den Play-Callback und speichert ihn in `c`. Im gerenderten Aktionsblock von `v7.s.b` gehen der dekorierte Play-Modifier und dieser unveränderte Callback an `s7.s.c`, weiter über `s7.s.b` zu `Tb.u.a`. Dort wird das Original-Clickable `K.S.c` in dieselbe Modifier-Kette aufgenommen. Der Künstlerlink in `v7.E.invoke` hat ein eigenes originales Clickable. Die U22-DEX-Definitionen bestätigen außerdem die bereits verwendeten Layoutkoordinaten `m1.A.b()Z`, `y(J)J` und `a()J` sowie `U.P.k(II)V` und `e(F)F`. Die vorhandenen Original-Hooks genügen.

Der vollständige Detailgraph enthielt bereits die geforderten Kanten. Der Compose-Owner konnte aber Play vor seiner ersten Platzierung aus der Modellgruppe entfernen. Eine bereits im nativen Lebenszyklus registrierte Wiedergabe bleibt nun auch in dieser Phase als Ziel erhalten. Eine Anforderung an einen bereits montierten Header wartet auf den konkreten Unterknoten und zeichnet keine Ersatzroute zu Track 1. Bei einem tatsächlich unmontierten Header bleibt die direkte Materialisierung seines Index möglich.

Bisher maß der Compose-Owner bei einem Headerziel das ganze LazyList-Item einschließlich Cover. Nun prüft er ausschließlich das fokussierte Control in der sichtbaren Fläche des Fragment-Views, begrenzt durch die gemessene Toolbar und den MiniPlayer. Ein vollständig sichtbarer Button erzeugt keinen vertikalen Scrollauftrag. Bei Clipping zählt die kleinste nötige Korrektur. Die anschließende Titelposition verwendet weiterhin den vorhandenen RowBottom-Plan. Die Legacy-Epoxy-Implementierung nutzt bereits das echte fokussierte Child für die Headermessung, dieselben logischen Detailkanten und die gebundene native View-Aktion.

## Prüfung

`DetailNavigationTest.waitsForPlayBeforePositioningTheFirstTrack` prüft die abgebildete Variante einschließlich einer verzögerten Play-Platzierung. Das Modell bestätigt die zwei einzelnen Down-Schritte, Rückweg, ausbleibende Titelpositionierung während der ersten Anforderung, getrennte Aktivierung sowie sichtbare und teilweise abgeschnittene Play-Bounds. JVM-Suite und SDK 35/D8 für API 30 bestanden. [Originaler Albumvertrag](p5-compose-album.md) · [Legacy-Renderer](p4-home-p5-legacy.md)

Der Einzelbeleg identifiziert den auf dem Philips verwendeten Renderer und den zeitlichen Ablauf nicht eindeutig. Für den Gerätepass fehlen Fokusidentität und vertikaler Offset vor und nach beiden einzelnen Eingaben bei derselben Albumansicht. Die Abnahmematrix bleibt offen.
