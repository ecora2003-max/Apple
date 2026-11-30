# Menüöffnung und erster bedienbarer Eintrag

Bezug sind die Nutzerentscheidung vom 30.11.2026, M01/M07 und die U22-Test-APK mit SHA-256 `883cf19a5a4178205fbbfd68b30d59a79aea5da0d1069023fd3429c05b2124ea`. Bei jedem neuen Menü gehört der erste Fokus dem obersten verfügbaren Befehl in Modellreihenfolge. Kopfzeilen und deaktivierte Einträge werden übersprungen. Das Öffnen führt keinen Befehl aus. Haken und ausgewählte Werte behalten ihren nativen Zustand.

## Kontextmenü einer Medienkachel

Der bisherige `PinnedActionSheetOwner` akzeptierte nur identische Anzahlen von Befehlen und Adapterzeilen. U22 belegt in `actionsheet.t.getItemCount/getItemAtIndex` zwei Varianten. Bei Inhaltstyp 55–58 beginnt die Befehlsliste auf Position 0. Bei Medien mit Kopfzeile gibt Position 0 genau das native Medienobjekt aus `t.b` zurück, und die übrigen Positionen verweisen um eins versetzt auf `t.c`. `actionsheet.e.z` bildet beim Klick denselben Adapterindex auf die bestätigte Handlerliste `e.U` ab. Die Kopfzeile im Album-Kontextmenü führte daher zum vollständigen Ausstieg des früheren Owners.

Der neue Owner prüft Anzahl und Kopfobjekt-Identität, bindet die tatsächlichen Adapterpositionen an Befehle und ermittelt den ersten aktivierten Eintrag aus dem Originalmodell. Der Fokus wird angefordert, sobald Fenster und Zeile verfügbar sind. Eine nach einem abgelaufenen Materialisierungsauftrag gebundene erste Zeile kann den Startfokus ohne Tastendruck nachholen. Nach der Bestätigung führt ein Layout- oder Datenereignis den Nutzer nicht an den Listenanfang zurück. Beim Öffnen wird der bestätigte Ursprungsknoten für die vorhandene Modal-Rückkehr erfasst. Die vorhandene Originalaktion wird ausschließlich bei bewusster Bestätigung benutzt.

Für den separaten „Mehr davon“-Zweig zeigt `ActionSheetDialogFragment.onCreateView` das konkrete Tripel `M7.b/a/c`. Der Adapter `Z6.b` und der Binder `Z6.d.y` sind dieselben wie im Standardzweig. Die Quelle liest die Befehle aus `M7.b.h`, der Handler aus `M7.a.U`, jeweils ohne Kopfversatz. Der Standardzweig unterstützt neben Enum-Befehlen die in `t.a` nachgewiesene Konzert-Ticketaktion `actionsheet.D` mit Medienidentität und Ticketindex. Die endgültige Zuordnung wird vor OK am tatsächlichen Holder, seinem Modell und seinem Listener geprüft.

## Auswahllisten

- Die nativen Compose-Optionsseiten für ListPreference und Audioqualität verwenden jeweils ihren ersten registrierten Selectable-Eintrag. Das Quellmodell mit aktuellem Wert bleibt beim originalen Renderer. Der Eintritt gehört zur Fragment-View und wird beim Austausch ihrer Callback- oder Zeilenobjekte nicht erneut ausgelöst. Layout- und Fensterereignisse erlauben den Einstieg auch bei einem verzögert sichtbaren Fenster.
- Der Sleep-Timer beginnt beim ersten verfügbaren nativen Optionsmodell. Die bisherige Priorisierung des markierten Timerwertes entfällt. Bereits vorhandene stabile Option-IDs tragen den Fokus bei Modellupdates weiter.
- Der Cast-Chooser fordert beim ersten verfügbaren Gerät einmal Listenfokus an und verwendet die native Reihenfolge der verfügbaren Geräte. Weitere Discovery- und Layout-Ereignisse erhalten die gewählte Routen-ID. Im Touch-/Screenreaderbetrieb gilt die vorhandene systemeigene Behandlung.
- Video-Spur- und Untertitel-Auswahllisten verwenden im bestehenden Graphen bereits den ersten identifizierten Eintrag. Der separate Compose-Toolbar-Overflow und Such-Dropdowns verwenden andere Fenster bzw. Renderer. Deren Nachweis gehört zu den jeweiligen Ownern.

## Prüfung

`bash tools/test-navigation.sh` prüft Kopfzeile plus deaktiviertem Erstbefehl, echte Adapterindizes, Fokus ohne vorherigen D-Pad-Druck, null Aktivierungen beim Öffnen und Erhalt des zweiten Befehls nach einer Aktualisierung. Der Sleep-Timer-Test prüft einen deaktivierten Vorläufer und eine weiter unten angehakte Option. Die bestehenden Cast-, Options-, Video- und Modaltests laufen mit. `tools/check-navigation-android.sh` kompiliert den Companion mit SDK 35 und D8 für API 30. Hierfür werden keine Original-DEX geändert.

Für den Gerätenachweis das Kontextmenü eines Albums öffnen und den ersten fokussierten Befehl **vor jedem weiteren Tastendruck** erfassen. Nach Down und einer Aktualisierung denselben aktiven Befehl, nach Hardware-Zurück die Ursprungskachel prüfen. Entsprechende Läufe für eine angehakte Auswahl unterhalb der ersten Zeile, ein Untermenü und eine verzögert geladene Liste stehen aus.
