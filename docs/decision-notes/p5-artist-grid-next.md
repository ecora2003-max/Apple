# P5 Compose-Künstlerseite · native Rasterzeilen

Ergänzt NAV-056 und die [horizontalen Pager-Shelves](p5-artist-pager-next.md) für die ARMv7-App 7.0.0 / 1614. Dieser Teil betrifft die regulären gruppierten Artist-Abschnitte nach § 7.2.

`la.z.invoke` ruft für die reguläre Stacked-Variante `Rb.S3.a` mit der aus dem Originallayout bestimmten Spaltenzahl auf. Dessen Mehrspaltenzweig meldet `Rb.R3`, `Rb.M3` und die ursprüngliche Zeilenanzahl. `Rb.Q3` rendert mit einer nativen horizontalen Row die Medienliste an `row * columns + column`. Der Owner überprüft dieselbe Liste, Spaltenzahl und Anzahl deklarierter Lazy-Items und ruft die originale `Rb.M3`-Schlüsselfabrik je Zeile auf. Fokusziele verwenden stabile Medien-IDs und den exakten nativen Zeilenindex/-schlüssel. Ungültige oder mehrdeutige IDs begrenzen die verwaltete Folge.

`Rb.N3` deklariert die bedingte Überschrift als separates Outer-Item. Bei einem tatsächlichen `la.m`-Callback verifiziert der Owner die Zugehörigkeit zum Originalabschnitt. Eine statische Überschrift bleibt ohne Fokusziel. Die Karten-Bindung verwendet die vorbestehende `la.x1.a`-Dekoration und vergleicht beim konkreten `la.s1`-Wrapper die `la.n`-Callbackinstanz, ihre Originalentitätenliste und den nativen Index. OK und Langdruck laufen über das vorhandene native CombinedClickable. Die gepinnte `la.a0`-Impression ist rein dekorativ. Ein unbekannter Abschnitt hält den bisherigen nativen Übergang offen.

Links/rechts bleibt in derselben stationären Zeile. Hoch/runter folgt den tatsächlichen Rasterpositionen und wählt bei einer kürzeren letzten Zeile die nächstgelegene belegte Spalte. Die Positionierung misst die realisierte Originalzeile als RowBottom.

Die ergänzte Hostregression prüft eine native Überschrift, gemeinsame Outer-Indexzeilen, Nachbarschaft und das unvollständige Rasterende. JVM-Harness und Android SDK 35/D8 API 30 geprüft. `PatchComposeArtistGrid` folgt `PatchComposeArtistShelves`; der genaue DEX-Vergleich prüft die zwei erlaubten Einfügungen einschließlich erhaltenem Sparse-Switch.

Offen sind reguläre einspaltige `Rb.P3`-Abschnitte mit `la.n`, der Spotlight-/Featured-Zweig, der getrennte `la.S`-Header und die Ziele von Artist-See-All. Ohne private Gerätesitzung ist die tatsächliche Verfügbarkeit jedes Abschnitts, die Fokusdarstellung, Scrollbewegung und Rückkehr offen.
