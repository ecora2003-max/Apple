# Erstfokus im Toolbar-Dropdown

Für die Bibliotheks-Toolbar und das kompakte gemeinsame Toolbar-Menü fordert der TV-Companion beim Öffnen Fokus für die erste sichtbare, bedienbare Originalaktion an. OK, Pfeiltasten und Zurück laufen weiterhin über das geöffnete native Popup. Der Companion ruft keine Menüaktion auf.

## Herkunft der Menüzeile

Im signierten U22 erzeugt `Aa.U` die Bibliothekszeilen in der Reihenfolge der registrierten Originalliste. Der Callback `Aa.N` im Zweig 0 enthält das Originalmodell. Bei leerer Liste ist `Aa.O` im Zweig 0 mit dem Kontext derselben Activity die erste fest vorhandene Aktion. Der Trennstrich besitzt keinen Zeilen-Callback.

Für die gemeinsame Toolbar übernimmt `Aa.B` die Originalmodelle in Reihenfolge und hängt optional eine echte weitere Aktion an. `Aa.J` erzeugt für jede Zeile einen `Aa.G` im Zweig 0, der den Zustand des konkreten Menüs und das Modell enthält. Ist die ursprüngliche Liste leer, identifiziert der Companion die ergänzte Aktion an der Identität ihres ursprünglichen Callbacks. Alle zugeordneten Zeilen verwenden den nativen Standard für aktiviert. Der Adapter prüft zusätzlich den effektiven Wert aus dem Clickable.

## Öffnen und Schließen

Die einzige neue DEX-Stelle liegt in `classes.dex`, `w0.l2.b`, Adresse `0x00d3`. Der erweiterte Modifier geht an das bestehende `K.S.b`. Der Original-Callback, die Aktivierungseigenschaft und die übrigen Argumente bleiben im selben Register. Die Zuordnung benötigt das registrierte offene Toolbar-Menü, die identische Eltern-View aus `S1.K.y` sowie übereinstimmende Anwendungstoken von Popup, Eltern-View und Activity.

Die Zeile muss platziert sein und das native Popup den Fensterfokus haben. Ein vorhandener fokussierter Compose-Nachkomme oder ein zwischenzeitlicher Fokusverlust verbraucht die Gelegenheit für dieses Fenster. Eine erneute Komposition setzt sie nicht zurück. Beim Abhängen des Popup-Fensters endet sein Lebenszyklus. Touch-Erkundung, Touch-Modus, fremde Fenster und unbekannte Renderer behalten ihr natives Verhalten. Für andere Menüs, einschließlich eigenständig implementierter Suchfilter, gilt dieser Vertrag nur bei nachgewiesener Nutzung derselben Toolbar-Produzenten.

Der U22-Requester `T0.A.a` liefert ein boolesches Ergebnis. Bei leerem Knotenvektor `T0.A.a → B0.c.c` meldet er an Adresse `0x001b` ausdrücklich `false`. Nach bestätigtem Fensterfokus wartet der Companion höchstens sechs Zeichenzyklen auf Platzierung und einen gebundenen Requester. Bei einer tatsächlichen Ablehnung versucht er es im folgenden Zeichenzyklus noch einmal. Vor jedem Versuch prüft er Fenster, ursprüngliche erste Aktion, Sichtbarkeit und bestehenden Fokus erneut. Dieselbe Popup-Instanz teilt das Budget über neu gebundene Zeilen hinweg. Ein erfolgreicher Fokus, ein fokussierter Nachkomme, der Öffnungsabbruch und ein Fensterfokusverlust beenden den Vorgang.

## Verifikation

`PatchToolbarMenuEntry.java` akzeptiert den exakten U22-Eingang mit SHA-256 `de8811fb0ebb596783fd21bc1b3e4db5208b3d8219d3b2934a93180770681bb1`. Der unabhängig disassemblierte Ausgang hat SHA-256 `5288778c9768737460bf4088189fb562098bce975665ccd480e4f0243a45d917`. `verify_toolbar_menu_entry.py` vergleicht alle Außenmethoden und sämtliche ursprünglichen Anweisungen, Sprungziele und Register der geänderten Methode. Eine zweite Anwendung auf den Ausgang wird abgewiesen. Hosttests prüfen Reihenfolge, Identitäten, Fensterwechsel, ausbleibende Platzierung, native Ablehnung und höchstens eine erfolgreiche Anforderung. Die sichtbare erste Markierung und die Bedienung nach erneutem Öffnen benötigen einen TV-Lauf.
