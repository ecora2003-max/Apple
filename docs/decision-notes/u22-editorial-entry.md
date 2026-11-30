# Neu · Erster Einstieg aus der Hauptleiste

## Befund und Geltungsbereich

Nach U21 war „Neu“ der bestätigte Starttab. Die tatsächlichen Down-Läufe belegten keine konkrete Zielidentität. Im Quellstand `c09eb9a` registrierte `NewEditorialPage` auch ein bereits gebundenes erstes Regal erst nach einem nativen Inhaltsfokus oder einem expliziten Restore. Solange nur die Hauptleiste Fokus hatte, konnte `WindowRouteCoordinator` keinen modellierten Down-Einstieg in das Regal anbieten. Ein vorhandener, aber erst nach einer unbekannten Vorstufe gebundener Abschnitt konnte umgekehrt als pauschales Startziel dienen. Beide Pfade sind im Quellcode nachweisbar. Welcher im konkreten U21-Lauf aktiv war, ist offen. [U21-Befund](philips-u19-visual-regression.md)

Der neue frühe Einstieg gilt für den Originalrenderer `newtab.e.a`/`O9.h` und dessen belegte `O9.n`/`Rb.K4`-Regale. Er setzt eine exakte Zuordnung zum sichtbaren, fortgesetzten Originalfragment, den ersten Originalslot nach dem bereits geprüften nicht interaktiven Vorspann und dessen aktiv gebundenen nativen Eintritt voraus. Bei einem verlinkten Titel ist der Titel der Eintritt, sonst die erste Karte. Wird die Leiste fokussiert, kann der Owner diesen Eintritt ohne Fokusauftrag, Klick oder Scrollbewegung registrieren. Eine ausschließlich so registrierte Region wird entfernt, wenn die Voraussetzungen vor der ersten Nutzung entfallen. [Originalvertrag](p4-feed.md)

Bei einem unbekannten Vorspann oder fehlendem ersten Abschnitt verlangt die obere Down-Kante einen bestätigten, weiterhin verfügbaren Originalschlüssel aus demselben Seiten-/Scope-Speicher. Ein gültiger alter Rahmen kann dessen gespeicherte Scrollwerte weiterverwenden. Ohne exakten Schlüssel behandelt die Original-App die Richtung ab eindeutig bestätigtem nativen Top-Fokus. Der Graph setzt hier weder eine benachbarte Karte noch die erste bekannte spätere Karte als Ersatz ein. Explizite Such- und vollständige Seitenkanten sowie Index-Materialisierung und Positionspläne behalten ihre bisherigen Verträge. [Fenstergraph](route-coordinator.md) · [Nutzerevidenz und Priorität](philips-u19-visual-regression.md)

## Nachweis

- `EditorialShelfOrderTest` prüft die echte Slotbedingung, die Ablehnung eines unbekannten Vorspanns und die gemeinsame Graph-/Adapter-Kette für den Eintritt auf verlinktem Titel oder erster Karte. Die passive Registrierung setzt keinen Fokus und startet keine Positionierung. Der erste bestätigte Down erzeugt genau einen Fokusauftrag, keine Materialisierung und den üblichen Positionsplan ohne zusätzliche Achsenbewegung.
- `WindowRouteCoordinatorTest` prüft die Weitergabe bei unbekanntem Einstieg, exakte Wiederherstellung mit bestehenden Scrollwerten, eine verschwundene ID, getrennte Routenhistorie und den weiterhin modellierten Einstieg vollständiger Seiten.
- Die JVM-Suite (`tools/test-navigation.sh`) und die Android-SDK-35-Kompilierung mit D8 für API 30 (`tools/check-navigation-android.sh`) bestanden im gemeinsamen Arbeitsstand.
- Die tatsächliche geladene „Neu“-Ansicht, die sichtbare Fokushervorhebung am ersten Element und die Wirkung auf dem Philips bleiben ohne aufgezeichnete App-/Gerätefolge offen. Es wurde kein neuer Abnahmepass eingetragen.

Die getestete Scrollwertübergabe ist ein Modellnachweis am Testcontainer. Das unveränderte native `Shelf.position` und die Materialisierungssequenz garantieren in dieser Teilroute noch keine vollständige Wiederherstellung des tatsächlichen horizontalen Index/Offsets. Der reale Positionsvergleich bleibt Pflicht; keine Änderung der bisherigen Scrollimplementierung in U22.
