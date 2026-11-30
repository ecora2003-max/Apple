# Oberer Aktionsbereich im synchronisierten Vollbild-Liedtext

## Native Zuordnung

Im U22-Layout `fragment_player_lyrics_sheet` ist der sichtbare Künstlername die eigenständige TextView `mini_player_subtitle` (ID `0x7f0a0793`, Binding 4). Die Adapterbindungen `q8.Y4.l` bei `0x019c`, `0x018e` und `0x0195` setzen die vorhandenen Klicklistener auf Künstlertext, Favoritenstern und Mehr-Icon. Über `q8.Y4.a` rufen sie jeweils `b1.G0`, `b1.A0` und `b1.B0` auf. Die Künstleraktion entscheidet anhand der aktuellen Wiedergabemetadaten zwischen einem direkten Originalziel und einer Auswahl u. a. von Künstler und Album. Der Stern ändert den ursprünglichen Favoritenstatus, Mehr öffnet das Kontextmenü. Das links liegende anklickbare Cover besitzt `P.onClick → b1.L0/K0 → PlayerMainFragment.s1(LYRICS,...)`. Die Titelzeile über dem Künstler besitzt hier keinen eigenen Klicklistener.

Der TV-Owner bindet die tatsächlich angehängte, sichtbare, aktivierte Künstler-TextView mit nichtleerem Text und originalem Klicklistener. Die vorhandene abgerundete Text-Fokusform umfasst die in XML auf `wrap_content` bemessene Zeile und behält ihren Hintergrund und ihre Abstände. Das Original setzt auf genau diese TextView die Ressource `player_vibrant_secondary_alpha` (0,45). Ein bestätigter Link-Fokus verwendet vorübergehend die vorhandene `player_vibrant_primary_alpha` (0,94), sofern die View noch den sekundären Wert hat. Beim Fokusverlust oder Unbind wird nur ein weiterhin eigener Wert zurückgesetzt. Andere native Alpha-Werte und spätere Änderungen bleiben erhalten. Stern und Mehr behalten ihre jeweilige native Bedienfläche.

## Eingabe und Rückkehr

In U23 ersetzte der lokale Lyricsmodus den Navigationseingang des gesamten Panels. Er meldete Pfeile und OK als delegiert. Der InputRouter versucht ausschließlich für Back einen weiteren Navigationsempfänger. Daher erreichten die realen Tasten die bereits definierten Graphkanten nicht zuverlässig. `LyricsPanelInput` verwendet den regulären Navigationseingang für alle Tasten, die der lokale Modus nicht reserviert. Er hält den gewählten Empfänger für den begonnenen physischen Tastendruck fest. Oberste Modal- und Fensterkontexte behalten Vorrang.

Lang-Hoch führt aus einer echten synchronisierten Verszeile direkt zum Künstler, auch wenn vorher Mehr gemerkt war. Fehlt der Künstlername, bevorzugt die Kante die erste bedienbare Originalaktion des oberen Bereichs. Gibt es keine, entfällt diese Langdruckkante. Kurz-Hoch bleibt beim Verswechsel und stoppt am ersten Vers. In LTR gehen Rechts und Links entlang Cover, Künstler, Stern und Mehr. RTL spiegelt die Richtung entsprechend der nativen Reihe. Runter aus der Titelgruppe benutzt den gemerkten verfügbaren Vers. Ein Fokuswechsel löst keine Aktion oder Änderung der Favoriten aus.

## Nachweise

`LyricsPanelNavigationTest` prüft Direktziel, Rückweg zum gemerkten Vers, kurze und lange Eingabe, bedingte Aktionen sowie LTR/RTL. Die aktualisierte Verbindung durch den tatsächlichen Panel-Eingang wird separat auf dem Host geprüft. `LyricsArtistContrastTest` prüft die native Kontraststufe, Wiederherstellung und Vorrang späterer Originaländerungen. Die produktive Änderung verwendet die vorhandene Lyrics-Lifecycle-Anbindung. Eine sichtbare Geräteabnahme mit laufender Wiedergabe ist offen.
