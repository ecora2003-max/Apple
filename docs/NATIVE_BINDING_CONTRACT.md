# Native Integrationsschicht (Fortsetzungsphase 2)

Stand: verifizierte Atmos-Arbeitsbasis 7.0.0 / 1614, ARMv7. Die folgenden Verträge sind implementiert, kompiliert und auf Modellebene getestet. Native Seitenadapter, ihre tatsächliche Laufzeitfunktion und die 52 Abnahmen bleiben offen.

## Eingabe und Lebenszyklus

Der geprüfte AppCompat-Einstieg ist `Lk/d;->dispatchKeyEvent(Landroid/view/KeyEvent;)Z` in `classes.dex`. Er ist final; MainActivity darf ihn nicht überschreiben. Der Build-Werkzeugpatch setzt einen sieben Code-Units langen Eingangsblock davor, der ausschließlich bei einem tatsächlich beanspruchten TV-Eingabeereignis `true` zurückgibt. Ansonsten werden sämtliche ursprünglichen Instruktionen und deren Verzweigungen unverändert ausgeführt. Nur die Debug-Metadaten der gepatchten Methode wurden beim Neuaufbau entfernt, weil die APKEditor-Version deren anonyme Parameter nicht korrekt serialisiert. Der Build prüft den restlichen DEX-Disassembly-Digest und die vollständige Instruktionsfolge des Originaldispatchs.

`AndroidWindowNavigation` erzeugt für die echte MainActivity bei der ersten TV-Eingabe im fokussierten, angehängten Fenster eine gemeinsame Session; derselbe Host ist über `forActivity(Activity)` für native Owner erreichbar. Der Decor-Detach beendet die Session. Bei Nicht-TV, nicht fokussierten Fenstern, beendeten Activities, aktivierter Touch Exploration und ausdrücklich vom Owner deklarierten nativen Handoffs werden keine neuen Eingabesequenzen übernommen. Die Originalpfade bleiben erhalten. Die bisher unregistrierten Seiten bleiben deswegen absichtlich unverändert; das ist **keine fertige TV-Navigation und kein freigegebener Fallback**.

`BoundNavigationSession` verwaltet pro Fenster einen InputRouter, FocusController und NavigationHistory. Die Methode `enter` verlangt explizit den Graphen, Adapter, gegebenenfalls Scoped-Back, Eingabemodus und Restore-Frame. Der Scope-Handle ist ein Identitätstoken. Änderungen derselben Modellseite verwenden `update`, Verlassen `leave`; veraltete Owner dürfen keinen aktuellen Scope überschreiben. Der aufrufende native Owner verwaltet den Übergang in Modals mittels zugehöriger Frames. Native IME-/Systemübergänge verwenden `setNativeInput(true)`, Rückkehr erst nach tatsächlichem Lifecycle `setNativeInput(false)`. Ein während der Suspendierung deklarierter Scope wird erst beim Wiederaufnehmen fokussiert.

## Binding-Aufgaben je echtem Seitenowner

1. Den tatsächlichen Daten-/Layoutgraphen aus den Originalmodellen bilden; keine Sichtbarkeits- oder Koordinatensuche. Für jeden Key den exakten nativen Container und Adapterindex in `RegisteredComponentAdapter.Slot` speichern. Nach Modelländerungen `setModel` und `session.update` im selben UI-Thread-Auftrag ausführen. Veraltete Holder vorher abmelden.
2. In den tatsächlichen Bind-/Attach-Ereignissen des Owners pro Key ein `NativeViewControl` oder `NativeComposeControl` anlegen. Der Original-Actioncallback wird nur für OK übergeben. Im Recycler muss beim Rebind der alte Control-Handle geschlossen werden, auch wenn dieselbe View wiederverwendet wird. Bei Compose muss das echte Disposition-/Disposal-Ereignis den Control schließen.
3. Bei View-/Epoxy-Listen kann `IndexedContainer` mit `PinnedRecyclerLayout` verwendet werden: Die verifizierten Originalmethoden `RecyclerView.q0(int)` (direkt über den LayoutManager zum Index) und `RecyclerView.y0()` (native Scrollanimation abbrechen) werden über exakt gepinnte öffentliche Methoden aufgerufen. Der Owner ruft erst **nach** Registrierung und tatsächlicher Realisierung des zielgenauen Keys/Index `onItemBound` auf. Bei Fehler/Timeout/Layoutwechsel `unavailable(request)` oder Scope-Abbruch signalisieren. Keine Polling-Schleife. Layoutmanager-Auto-Scroll und genaue Positionierung sind an der konkreten Route zu koordinieren.
4. Compose verwendet `PinnedComposeRequester` für den nativen FocusRequester `T0.A.a(T0.A):boolean`. Der Owner muss das echte, im Modifier gebundene Requester-Objekt und seinen tatsächlichen `onFocusChanged`-Zustand liefern. Ein erfolgreicher Request allein ist kein Fokusnachweis. Der Control bestätigt nur den aktuellen Auftrag mit realem Fokus; ein einmaliges Zeitlimit beendet nicht bestätigte Requests. Der Owner liefert die konkrete LazyList-/LazyGrid-Indexoperation (suspendierende Originalmethoden in U.P / V.Y) über seinen nativen Layoutzustand; diese Layoutzustände sind noch nicht statisch eingehängt.
5. `bindPresentation` verbindet Views beziehungsweise Compose mit der vorhandenen `FocusStyle`-Matrix. Der Owner liefert echte Zeichen-/Modifier-Layer, native Auswahl-, Playback-, Busy-, Pressed- und Editing-Zustände. `FocusPresentationGroup` aktualisiert nur die registrierten Peers einer Gruppe. Keine Overlay-Grafik und keine Veränderung des Auswahlmodells durch die Fokussierung. TopTabBubble benötigt noch seine native Toolbar-Bindung.
6. Nach bestätigtem Fokus liefert der Container **einen** `RegisteredComponentAdapter.Plan` mit gemessenen und begrenzten Zielpositionen. `PositionController` verwaltet die Revisionen und Animationen; `NativeScrollAxis` bewegt echte Scrollcontainer mit einer ValueAnimator-Animation ohne Layout-Reflow. Clipping, Gap, koordinierte Auto-Scroll-Unterdrückung, tatsächliche Offsets und die Anker für visuelle Shelf-Einheiten müssen vom jeweiligen Owner anhand seiner Layoutparameter geliefert und am Gerät bestätigt werden.
7. Native Focus-Callbacks aus nicht aktuellen Adapter-/Binding-Identitäten, veralteten Aufträgen und disposeten Komponenten dürfen nicht aktivieren. Ein Fokuswechsel darf niemals den Original-Actioncallback auslösen. Der Owner muss ausschließlich die eigene aktuelle Eingabefläche registrieren und Scope-Verlassen, Modals, Fokusverlust an nicht registrierte Controls und native Handoffs explizit melden.

## Nächster konkreter Anschluss

- P4: Hauptleiste und bedingte seitliche Top-Actions an die tatsächlichen Compose-Renderer der App anschließen (MusicContentFragment, Aa.C); TopTabBubble und native modale Menu-Actions, aktiver Tab und Rückkehrframe.
- P4: SearchLandingEpoxyController (Genre-Modelle/Holder) sowie die native Header-/IME-Kette und RecentlySearchedEpoxyController; LibraryComposeContentFragment und seine Kategorien-/Grid-Modelle.
- P4/P5: native Listen/Shelves/Details nach dem gleichen Vertrag und die exakten positionsbezogenen Layoutregeln; dann P6–P9. Ohne diese Owner-Verbindungen sind die Komponentenports nicht aktiv und ist der Build lediglich ein statisch überprüftes Integrationsfixture.

## Reproduktion

```sh
bash tools/test-navigation.sh
bash tools/check-navigation-android.sh "$ANDROID_JAR" "$ANDROID_BUILD_TOOLS"
python3 -B tools/build_navigation_fixture.py "$ATMOS_APKM" "$UNSIGNED_NAVIGATION_FIXTURE" \
  --apkeditor "$APKEDITOR_JAR" --build-tools "$ANDROID_BUILD_TOOLS" --android-jar "$ANDROID_JAR"
```

Der Builder erstellt erneut die gepinnte Refresh-Basis, prüft den Dispatch-Patch und die konkreten RecyclerView-/Compose-API-Verträge und kompiliert alle eigenen Navigation-Klassen gemeinsam mit dem Refresh-Helper nach `classes5.dex`. Er verifiziert ZIP-Inhalt, Alignment sowie die unveränderten übrigen Payload-Dateien. Kein Release, keine Signierung, kein Drive-Upload.
