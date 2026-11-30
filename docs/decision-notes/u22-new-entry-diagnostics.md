# U22 · Privater Nachweis für den Einstieg in „Neu“

Der separate Diagnosestand nutzt den standardmäßig deaktivierten Schalter aus [der Toolbar-Diagnose](u21-top-nav-diagnostics.md). `TVNewEntryTrace` meldet ausschließlich `event=NEW_ENTRY state=READY|ABSENT|FOCUSED kind=NONE|HEADING|CARD`. Stabile Schlüssel und native Instanzen werden nur prozessintern verglichen. Die Meldung enthält keine Medien-ID, Beschriftung, Koordinate oder Kontoeigenschaft.

- `READY` belegt den ersten Originalslot nach einem geprüften nicht interaktiven Vorspann. Das Originalfragment ist sichtbar und fortgesetzt. Seine tatsächlich gebundene verlinkte Überschrift oder erste Karte ist der konfigurierte Einstieg der aktuell sichtbaren Inhaltsregion. Der eingehängte native Control entspricht exakt der aktuellen Adapterbindung.
- `FOCUSED` belegt zusätzlich übereinstimmenden Modell- und nativen Fokus, ohne ausstehenden Request und ohne widersprüchliche Fokusmeldung aus einer registrierten Region.
- `ABSENT` mit `kind=NONE` widerruft die vorherige Beobachtung. Der Eintrag folgt unter anderem auf Recycling, Schließen der Route, Verlust des Fensterfokus und den Austausch der nativen Control-Instanz. Bei unverändert nutzbarem Einstieg fällt nur der Fokuszustand auf `READY` zurück.

Die Beobachtung läuft nach den bestehenden Bindungs- und Fokusereignissen. Der Test setzt zusätzlich die aktive Originalroute `NewTabFragment` und die eindeutige native Toolbar-Rolle `NEW` voraus. Dann kann genau ein Down den bestätigten Einstieg anfordern. Ein passender Toolbar-Trace und ein nachfolgender `FOCUSED`-Eintrag bestätigen die Kante. Sichtbare Hervorhebung und Scrollposition brauchen eigene Frame-/Gerätenachweise. Wenn das Gerät keinen geladenen regulären „Neu“-Inhalt bereitstellt, bleibt Down unausgeführt.
