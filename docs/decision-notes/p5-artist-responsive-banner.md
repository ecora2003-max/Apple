# P5 Künstlerseite · Banner in den responsiven Identitätsheadern

Die Original-Header `la.T` und `la.U` erzeugen `la.C0` im deklarierten `artist-identity`-Slot. Der bestehende Headerhook ordnet genau diese Modellinstanz über den Originalcallback dem aktiven Artist-Fragment zu. `la.T` zeichnet über `la.I0.d`. `la.U` verwendet je nach nativer Konfiguration `la.I0.f` oder `la.X0.h` mit der Originalausrichtung Landscape bzw. Portrait. Alle drei Renderer verwenden vor der Aktionszeile denselben Banner-Clickable wie NAV-098. Dafür prüft jeder Producer zuerst den vorhandenen Bannertext und übergibt den Callback aus demselben Modell.

| Renderer in classes2.dex | Aufrufposition in W17 | Modell / Originalcallback |
| --- | --- | --- |
| `la.I0.d` | `0xcc` | `v0 / v4` |
| `la.I0.f` | `0xec` | `v0 / v4` |
| `la.X0.h` | `0x121` | `v2 / v8` |

`PatchComposeArtistResponsiveBanner` fügt an jedem Originalaufruf genau die vorhandene W17-Bridge ein. `ArtistContentOwner` löst das registrierte Originalmodell auf, prüft den Callback per Identität und verwendet denselben tatsächlichen Compose-Clickable, FocusRequester und Lifecycle. Für den separaten S-Header gilt weiterhin die Callbackkette aus NAV-092. `la.X0.h` ruft anschließend `la.X0.a` mit demselben Modell auf. Damit bindet auch diese responsive Variante ihre tatsächlich vorhandenen Info-, Play- und Favoritenbuttons. Ein Banner ohne Callback bleibt statisch. Die Reihenfolge, RTL-Kanten und Grenzen zu nativen Folgeabschnitten verwenden den bestehenden Artist-Graphen.

Die drei Aufrufpositionen, Originaldeskriptoren, Registerzahlen und Argumentbereiche wurden in der privaten W17-Fixture gelesen. Der Patcher kompiliert, der Verifier lädt, neun JVM-Szenarien für den Artist-Graphen bestanden. Der separate DEX-Verifier prüft im Integrationslauf die drei Einfügungen, alle übrigen Instruktionen, Sprungziele und Methodenkontrakte. Laufzeitdarstellung, Zustellung des Klicks, Rückkehr und modellabhängige Erreichbarkeit stehen aus. Spotlight, Featured und Artist-See-All haben eigene Renderer.
