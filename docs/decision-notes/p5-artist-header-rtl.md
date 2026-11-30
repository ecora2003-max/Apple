# P5 Künstler-Header · physische Links-/Rechts-Reihenfolge

Die Original-Aktionszeile folgt der aufgelösten Layout-Richtung des Artist-Hosts. `ArtistContentOwner` übernimmt diese Richtung beim Aufbau des Graphen und bei ihrer Änderung. `ArtistNavigation` kehrt die horizontale Reihenfolge für RTL um. Play bleibt bevorzugter Einstieg. Fokus-IDs, Originalaktionen und vertikale Kanten behalten ihre Zuordnung.

Die gezielte `ArtistNavigationTest`-Regression bestätigt LTR und RTL, beide physischen Richtungen, den natürlichen Rand, den Abstieg zu den Titeln sowie die stabile Wiederherstellung nach einem Richtungswechsel. Sechs Artist-Modellszenarien sowie `git diff --check` sind bestanden. W16 SDK-Companion-Build und Modell-CI bestanden; visuelle RTL-Geräteprüfung offen.
