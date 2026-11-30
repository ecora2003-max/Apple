# Zeichenreihenfolge fokussierter Medien in Compose

In U23 vergrößert „Neu“ die bestätigte Karte am ursprünglichen Klick-Modifier. Die rechte Pagerseite kann sie anschließend übermalen. Im gepinnten Compose-Vertrag baut `Rb.I4.invoke` den nativen HorizontalPager. `Rb.H4.invoke` rendert einzelne Karten unmittelbar und mehrere Karten pro Seite unter einer gemeinsamen Spalte. `O9.e.a` beginnt den eigenen Klick-Modifier mit dem leeren Modifier. Ein bloßer Zoom wirkt daher auf einer anderen Ebene als die Reihenfolge der Pagerseiten.

| Registrierter Medienbereich | Nachweis der lokalen Grenze |
| --- | --- |
| „Neu“, einspaltige redaktionelle Pager im Seiten- und Einzelregal-Owner | Ursprünglicher Pagerzustand und Modell-ID aus demselben `ListBinding` |
| Album, horizontale Related-Shelves und Titelzeilen | Zugeordneter Shelf-Pager bzw. äußere native Titelliste |
| Künstler, Pagerkarten, Rasterkarten und Top-Titel | Modellgebundener Pager bzw. äußere Artist-Liste |
| Radioprogramm, Listen- und Rasterdarstellung | Originäre Senderkennung, gebundener Klick und native LazyColumn |

Die ursprüngliche Platzierungskoordinate führt über `o1.b0.M` zum LayoutNode. Dessen `H()` liefert den nichtvirtuellen Layout-Elternknoten. Der Vergleich zweier Platzierungspfade endet am originalen Pager (`X.S.z.getValue()`) bzw. an der Liste (`U.P.k`). Nur wenn zwei gebundene Medien derselben Gruppe an einem gemeinsamen Elternknoten verschiedene Zweige bilden, erhält dessen innerer Koordinator eine lokale Reihenfolge. Die registrierte Fokusbindung prüft beim Zeichnen nochmals Fokus, Modell und Eingabebesitz. Bei Fokusverlust oder Entsorgung verfällt die Reihenfolge. Beim Wechsel invalidiert `LayoutNode.N()` die betroffene native Zeichenebene.

Der einzelne primäre DEX-Hook betrifft `o1.v.Q1(V0.x,Y0.e)`. Direkt hinter dem Auslesen der vom Original sortierten Kinder und ihrer Anzahl erhält die lokale Zeichenschleife die Kartenreihenfolge. Das fokussierte Kind belegt den letzten nachgewiesenen Medienplatz. Andere Medien behalten ihre relative Reihenfolge, fremde Kinder ihren Index. Das Originalarray, Clip, Layout, HitTest, Fokusanforderungen und Klickaktionen bleiben in der Hand ihrer ursprünglichen Owner. Die bestehende Mediathek-Hauptseite verwendet ihren eigenen nativen Karten-/Pin-Wrapper mit ZIndex. Native View- und Recycler-Renderer haben einen separaten Darstellungsvertrag.

`tools/test-compose-media-stack.sh` prüft mit Android-/Compose-Doubles verschachtelte Karten und Kartenspalten, fremde Kinder, fremde Pager, Fokus-/Fensterverlust, Touch, Recycling, erneute Bindung und vollständigen Abbau. Der private DEX-Test auf U22 und dem identischen primären DEX der signierten und zurückgelesenen U23 prüft Register, Originalzweige, genau eine Einfügung und sämtliche anderen Methoden. Die tatsächliche Darstellung beim horizontalen Wechsel auf dem Philips bleibt die Geräteabnahme.
