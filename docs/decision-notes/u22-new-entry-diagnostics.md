# U22 · Privater Nachweis für den Einstieg in „Neu“

Der separate Diagnosestand nutzt den standardmäßig deaktivierten Schalter aus [der Toolbar-Diagnose](u21-top-nav-diagnostics.md). `TVNewEntryTrace` meldet ausschließlich `event=NEW_ENTRY state=READY|ABSENT|FOCUSED kind=NONE|HEADING|CARD`. Stabile Schlüssel und native Instanzen werden nur prozessintern verglichen. Die Meldung enthält keine Medien-ID, Beschriftung, Koordinate oder Kontoeigenschaft.

- `READY` belegt den ersten Originalslot nach einem geprüften nicht interaktiven Vorspann. Das Originalfragment ist sichtbar und fortgesetzt. Seine tatsächlich gebundene verlinkte Überschrift oder erste Karte ist der konfigurierte Einstieg der aktuell sichtbaren Inhaltsregion. Der eingehängte native Control entspricht exakt der aktuellen Adapterbindung.
- `FOCUSED` belegt zusätzlich übereinstimmenden Modell- und nativen Fokus, ohne ausstehenden Request und ohne widersprüchliche Fokusmeldung aus einer registrierten Region.
- `ABSENT` mit `kind=NONE` widerruft die vorherige Beobachtung. Der Eintrag folgt unter anderem auf Recycling, Schließen der Route, Verlust des Fensterfokus und den Austausch der nativen Control-Instanz. Bei unverändert nutzbarem Einstieg fällt nur der Fokuszustand auf `READY` zurück.

Die Beobachtung läuft nach den bestehenden Bindungs- und Fokusereignissen. Der Test setzt zusätzlich die aktive Originalroute `NewTabFragment` und die eindeutige native Toolbar-Rolle `NEW` voraus. Dann kann genau ein Down den bestätigten Einstieg anfordern. Ein passender Toolbar-Trace und ein nachfolgender `FOCUSED`-Eintrag bestätigen die Kante. Sichtbare Hervorhebung und Scrollposition brauchen eigene Frame-/Gerätenachweise. Wenn das Gerät keinen geladenen regulären „Neu“-Inhalt bereitstellt, bleibt Down unausgeführt.

### Passive Lebenszyklusdiagnose nach Stop 12

Lauf 46408505647 bestätigte den gespeicherten U22-Diagnosehash, 47 Frames in 5,372 Sekunden, einen NewTabFragment-Klassentoken, keine Eingabe und keinen passenden Entry-Event vor dem ersten Guard. Im verifizierten Companion der signierten Fixture liefert der Buildschalter tatsächlich true. Die Original-DEX binden den Modellhook in `NewTabFragment$a.invoke` und den äußeren Seitenhook in `newtab.e.a`. Eine erstmalig fehlende Bindung sendet bislang keinen ABSENT-Event. Der Guard macht beim Einstieg eine Momentaufnahme, bevor das restliche Video endet. Der Befund lokalisiert keinen einzelnen fehlgeschlagenen Lebenszyklusschritt.

Ein getrenntes Tag `TVNewMountTrace` meldet in einem Diagnosebuild jede der folgenden Beobachtungen höchstens einmal je Prozess. Es enthält ausschließlich den festen Stufennamen. Alle Meldungen beobachten bereits durchlaufene Codepfade und haben keinen Einfluss auf READY, Fokus, Scrollen und Eingaben.

| Stufe | Beobachtung |
|---|---|
| MODEL_OTHER / MODEL_RETRY / MODEL_CONTENT | Der native Callback erhielt im echten NewTabFragment einen anderen, den fest gebundenen Fehler- bzw. den regulären Inhaltszustand. |
| PAGE_RENDER | Der ursprüngliche LazyColumn-Renderer hat den Seitenhook mit Renderer und State aufgerufen. |
| PAGE_MOUNT | Compose meldete die Seiteninstanz als remembered. |
| SHELF_OBSERVED | Der Owner konnte ein konkretes reguläres Regal samt gebundenem Modell beobachten. Das Regal kann weiter unten liegen. |
| FIRST_BOUND | Die bestehende Prüfung bestätigte den nutzbaren ersten Originalslot in der sichtbaren Fragmentansicht. |
| REGION_REGISTERED | Die Registrierung der Inhaltsregion lieferte ein Handle. |

Diese Stufen sind historische Beobachtungen innerhalb desselben kalten Prozesses. Sie identifizieren keine aktuelle Zielinstanz und liefern keine Freigabe für Down. Die bestehende Prüfung des echten READY-Events gilt unverändert. Eine zusätzliche passive Abfrage nach einem Stop soll Anfangszeit, Prozess und Aufzeichnung begrenzen und kann zwischen bereits erreichten und später nachgelieferten Stufen unterscheiden. Der private U22-Build von Lauf 46408505647 enthält diese neuen Stufen noch nicht.
