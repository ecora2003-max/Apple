# U19 · Compose-Lebenszyklus der Mediathek

Der am Philips beobachtete Rückfall auf die native Fokusdarstellung und -reihenfolge hat in der Compose-Mediathek eine konkrete Ursache. Hauptgitter, Kategorie- und Pin-Editor sowie Playlist-Titelfeld und Cover-Indikatoren behandelten die Abmeldung `f()` wie einen Mount und die Anmeldung `d()` wie eine Abmeldung. Damit räumte die erste echte Anmeldung die Bindungen ab, bevor sie in die Fokusdarstellung oder das deklarierte Modell gelangten.

`H0.p.b()` und `H0.p.c()` in Klassen-DEX 1 belegen die Reihenfolge direkt: `Compose:abandons` ruft `z0.Z0.e()` auf, `Compose:onForgotten` ruft `f()` auf und `Compose:onRemembered` ruft `d()` auf. Die bereits korrekt arbeitende obere Compose-Leiste und die fünf Mediathek-Owner verwenden dafür jetzt dieselben versionierten Konstanten. Die Erzeugung vorhandener Controls, ihre Modellreihenfolge, Originalaktionen und Scrolloperationen bleiben in ihren eigenen Bindungen. Die Buildprüfung prüft zusätzlich die tatsächlichen Dispatcher-Anker im Original-DEX.

Quellprüfung mit `bash tools/test-navigation.sh`, Android-SDK 35 und D8 API 30 sowie Original-DEX-Dispatcherprüfung. Kein Lauf auf dem Philips mit diesem Patch. Die tatsächliche Aktivierung der Owner und die daraus folgende Änderung der Darstellung oder Tastenreihenfolge sind dort noch zu messen.

## Album und Künstler

Die vorhandenen Compose-Owner beobachteten den echten Fokus, gaben ihn aber an keinen Renderer weiter. Die jeweiligen nativen Wrapper erhalten jetzt nach der unskalierten Platzierungsbeobachtung eine eigene Zeichendekoration. Echte Play-Aktionen und die registrierten Medienzeilen und -karten werden über den nativen Grafiklayer auf 1,07 skaliert. Die registrierten Nebenaktionen und Links erhalten eine graue Hinterlegung innerhalb ihres Zeichengebiets. Native Farbe der Primäraktion, Klickpfad und Medienzustände stammen weiterhin aus dem Originalrenderer. Bei pausiertem Fenster, Touch-Modus, nicht beanspruchter Region und Entsorgung wird die Darstellung zurückgesetzt.

Die Key-/Modellregistrierung und die Scrolloperationen bleiben in den bestehenden Ownern. Die Grafikschicht verändert keine Layoutmaße. Vergleichbare bekannte Neu- und Radio-Renderer besitzen bereits eine eigene Skalierung oder Fokusfüllung. Home und Suchresultate sind über ihre View-/Epoxy-Owner getrennt angebunden.

Der Detailrenderer dunkelt derzeit keine vollständige Compose-Zeile ab, weil ihre Wiedergabe- und Downloadmarker im Original zum selben Zeichenbaum gehören. Separate Dekorationen für Medienbeschriftung bzw. Artwork, tatsächliche Sichtbarkeit der grauen Füllung bei verschiedenen nativen Hintergründen und Clipping der Vergrößerung bleiben als UI-Nachweise offen.
