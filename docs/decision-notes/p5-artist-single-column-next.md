# P5 Compose-Künstlerseite · einspaltige Stacked-Abschnitte

Ergänzt die mehrspaltige W14-Bindung für reguläre Künstlerabschnitte auf ARMv7, App 7.0.0 / 1614. Dieselbe Abschnitts-ID und dieselben Medien-IDs bleiben bei veränderter Spaltenzahl verwendbar. [Native Rasterzeilen](p5-artist-grid-next.md)

Im einspaltigen Zweig von `Rb.S3.a` deklariert `LU.H.c` je Entität einen Lazy-Eintrag. `Rb.L3` Variante 0 erhält den Originalabschnitt und dieselbe Liste wie `Rb.P3`. `Rb.P3` übergibt über `Rb.O3` die Liste, den Einzelindex und `la.n` an den Artist-Lockup. `ArtistContentOwner.tracks` führt diese konkrete Callback-Variante in die bestehende Stacked-Registrierung. Sie verwendet `Rb.L3.invoke(index)` zur Bestimmung jedes nativen Zeilenschlüssels und registriert Up/Down in Originalreihenfolge. Die vorhandene Titelbindung erkennt die bedingte `la.m`-Überschrift. Die Kartenbindung vergleicht denselben `la.n`-Callback und die ursprüngliche Liste. RowBottom verwendet die gemessene native Zeile.

Die bestehende DEX-Kette liefert alle benötigten Tupel. Code-Unit-Adressen und registergenaue Argumente wurden auf der privaten Wave-13-Fixture und der eingefrorenen P5-Grid-Kette geprüft.

| DEX | Originalmethode | Adresse | Hook und Register |
| --- | --- | --- | --- |
| `classes3.dex` | `Rb.S3.a` | `0x5e` | `title(v0, v13)` |
| `classes3.dex` | `Rb.S3.a` | `0x8c` | `tracks(v0, v9, v1)` |
| `classes3.dex` | `Rb.N3.invoke` | `0x32` | `decorateTitle(v0, v4, v5)` |
| `classes2.dex` | `la.x1.a` | `0x1b6` | `decorateTrack(v11, v5, v6)` |

Hosttests und Android SDK 35/D8 API 30 bestanden. Die neue Regression prüft die Wiederherstellung derselben Karten-ID beim Wechsel von zwei Spalten auf eine, das optionale Titelziel und die vertikale Reihenfolge. Native Bewegung, visuelle Darstellung und Konto-/Geräteerreichbarkeit bleiben offen.

Priorität der übrigen Originalpfade. Spotlight und Featured können vor den gebundenen Abschnitten liegen und benötigen echte Aktionsbindungen. Der eigenständige `la.S`-Header braucht ein eigenes Modell für die verfügbaren Hauptaktionen. Artist-See-All-Zielseiten benötigen eine Prüfung ihrer tatsächlichen Zielansicht und des Rückkehrpfads.
