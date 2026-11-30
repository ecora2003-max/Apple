# Entscheidungsregister

Das Register erklärt konkrete Implementierungsentscheidungen. Die [Spezifikation](docs/APPLE-MUSIC-TV-SPEZIFIKATION.md) definiert das Soll, der [Implementierungsstand](docs/IMPLEMENTATION_STATUS.md) dokumentiert ausgeführte Prüfungen und Abnahmen. [Native Verträge](docs/NATIVE_BINDING_CONTRACT.md), [Original-Owner](docs/NATIVE_SURFACES.md) und [Ausgangsbasis](docs/BASELINE.md) liefern die Integrationsdetails.

NAV-001 bis NAV-009 beziehen sich auf den geprüften Commit `4a8b3f8`. **Modellgeprüft** und **statisch geprüft** benennen den jeweiligen Nachweis im Implementierungsstand. Die Geräteabnahme bleibt offen. Nachfolgende Änderungen sind unter [Fortsetzungsphase 2](#fortsetzungsphase-2) mit ihrem eigenen Prüfstand verlinkt.

| ID | Einstieg | Suchbegriffe |
|---|---|---|
| [NAV-001](#nav-001--modellreihenfolge-und-rückkehr) | Graph und Wiederherstellung | Stable ID, Cursor, Grid, Column Shelf, Main-Rückkehr |
| [NAV-002](#nav-002--tastenbesitz-und-fenstergrenze) | Dispatch und Lifecycle | Press, Hold, Back, Repeat, Modal, IME, AndroidWindowNavigation |
| [NAV-003](#nav-003--bestätigter-fokus-und-versionsgebundene-bindung) | Komponenten und Materialisierung | Binding, RecyclerView, FocusRequester, Modellindex, Generation |
| [NAV-004](#nav-004--fokusdarstellung-und-originalzustand) | Darstellung und Auswahl | Scale, Dimming, Playback, Pressed, Blue Tab, Focus Bubble |
| [NAV-005](#nav-005--viewport-anker-und-bewegung) | Position und Clipping | Safe Area, Genre Clip, Shelf, RTL, Reduced Motion |
| [NAV-006](#nav-006--obere-navigation-und-toolbar) | Hauptleiste und Seitenaktionen | Back, Overflow, TopBar, Such-Tab, lokale Toolbar |
| [NAV-007](#nav-007--seitenübergänge-und-visuelle-shelves) | Mediathek, Feed und Details | erste Trackzeile, Play, Kontext, Shelf-Überschrift |
| [NAV-008](#nav-008--suchübersicht-verlauf-und-ime) | Suche | Epoxy, Clear, Embedded Back, SearchAutoComplete, Submit |
| [NAV-009](#nav-009--native-bearbeitungs--und-medienmodi) | Regler, Queue, Video, Lyrics | Preview, Rollback, Reorder, Reveal, Auto-Scroll |

### NAV-001 · Modellreihenfolge und Rückkehr

**Modellgeprüft.** `NavigationGraph.Key` identifiziert eine Instanz durch Gruppe und Item im Route-/Scope-Graphen. `move` löst bei kurzer Eingabe zuerst die Item-Kante, dann den Layoutnachbarn, dann die Gruppengrenze auf. Hold-Kanten werden separat und nur bei gültigem Ziel aufgelöst. `Group.grid` bleibt horizontal in der Zeile und wählt vertikal die nächste belegte Zeile mit der nächstliegenden **logischen** Spalte, bei Gleichstand die niedrigere. `columnShelf` verwendet vertikal dieselbe Spalte und horizontal dieselbe Zeile. Damit bleiben Ergebnisse bei anderem Viewport und lokalisierten Labels stabil. Pixelranking, Scrollsuche und persistente Positionsnummern wurden verworfen.

`NavigationGraph.restore` verwendet die exakte ID, dann den ersten überlebenden Nachfolger beziehungsweise Vorgänger aus der vorigen Gruppenordnung, dann einen gültigen Gruppen-/Seiteneintritt. `NavigationHistory.Frame.matches` begrenzt Frames auf Route und Scope. `FocusController.move` speichert beim Zonenwechsel bestätigte ID und Container-Offsets für `Edge.returnTo`. Leere Gruppen erzeugen kein Phantomziel. Abhängigkeiten [NAV-003](#nav-003--bestätigter-fokus-und-versionsgebundene-bindung) und [NAV-005](#nav-005--viewport-anker-und-bewegung).

**Nachweis** `NavigationCoreTest.useDeclaredOrderingAndExplicitEdges`, `retainStableIdentityAndChooseLogicalFallback`, `returnFromTopToExactContentAcrossGroups`, `restoreMatchingRouteAndNestedModalHistory`. Soll §§ 2, 12 und D01–D03.

### NAV-002 · Tastenbesitz und Fenstergrenze

**Modellgeprüft und statisch geprüft.** `InputRouter.begin`, `release` und `onHoldDeadline` trennen Kurzdruck beim Loslassen und reservierten Hold (Startwert 500 ms). Ein neuer beanspruchter Druck ersetzt den offenen Hold. Bestätigung und Back dispatchen einmal. `setContext` und `cancelActivePresses` entwerten Aktionen und Timer, während der Router die bereits übernommenen Repeat-/Up-Ereignisse bis zum Ende behält. Der oberste Modal-Scope und sein Modus haben Vorrang. Native Oberfläche und nicht beanspruchte Events behalten den Originalpfad. Ein frühzeitiger Kurzschritt für reservierte Richtungen wurde verworfen, weil er den Grenzsprung doppelt bewegen würde.

`tools/PatchNavigationDispatch.java` setzt einen Opt-in-Präfix in die finale Methode `Lk/d;->dispatchKeyEvent(Landroid/view/KeyEvent;)Z` in `classes.dex`. Ein Activity-Override ist dort technisch ausgeschlossen. `AndroidWindowNavigation.dispatch/forActivity/updateOwnership` teilt die Session je Aktivitätsfenster. Decor-Detach beendet sie. TV-Modus, angehängtes und fokussiertes Fenster, Aktivitätslifecycle, Touch Exploration und nativer Handoff begrenzen die Übernahme. `BoundNavigationSession.enter/update/leave` verwenden Scope-Identität, `suspend/resume` verschieben den Fokusaufbau während eines Handoffs. Unregistrierte Routen beanspruchen keine neue Sequenz.

**Nachweis** `InputRouterTest.shortReleaseAndHoldTimerAreExclusive`, `contextChangeAndFocusLossInvalidateClaimedSequences`, `onlyTheTopModalAndItsOwnModeReceiveInput`, `BindingIntegrationTest.stageNewScopeDuringNativeHandoff`, `tools/build_navigation_fixture.py`. Soll §§ 4.1–4.2, M01 und M07.

### NAV-003 · Bestätigter Fokus und versionsgebundene Bindung

**Modellgeprüft und statisch geprüft.** `FocusController.request` versucht zunächst Fokus auf dem aktuellen Control. `NOT_REALIZED` löst eine Indexmaterialisierung aus, `PENDING_NATIVE` wartet auf echte Bestätigung. `finishFocus` positioniert erst nach bestätigtem Fokus. Schnelle Eingaben rechnen von `logicalFocus()` weiter. `activate()` verlangt dagegen einen bestätigten, weiterhin verfügbaren Knoten. `RegisteredComponentAdapter.setModel/bind/isCurrent/completeFocus/activate` verbindet stabile IDs mit `Slot(container,index)` und einer eindeutigen Holder-Bindung. `IndexedContainer.onItemBound` schließt nur den passenden Key/Index ab. UI-Thread, Model- und Scope-Lifecycle begrenzen verspätete Callbacks. Klick, visueller Fokus und Erfolg eines bloßen Request-Aufrufs sind kein Fokusnachweis.

`PinnedRecyclerLayout.realizeIndex/cancel` bindet die verifizierten RecyclerView-Methoden `q0(int)` und `y0()`. `PinnedComposeRequester` bindet `T0.A.a(T0.A):boolean`. `NativeComposeControl.onFocusChanged` und der registrierte Requester gehören zum selben nativen Modifier. Pending-Fokus hat ein einmaliges Timeout. Holder-Rebind oder Compose-Disposal schließen die alte Control-Identität. Polling und Koordinatensuche würden alte Holder oder falsche Ziele bestätigen und sind ausgeschlossen. Die gepinnten Signaturen gelten für 7.0.0/1614, die konkreten Originallayout-Owner und Lazy-Operationen sind in diesem Stand offen.

**Nachweis** `BindingIntegrationTest.directModelIndexAndPositionAfterFocus`, `staleBindingCannotActivateRecycledItem`, `stalePlanDoesNotAnimate`, `wrongIndexCannotCompleteRealization`, `asyncNativeRejectionDoesNotPosition`, `tools/build_navigation_fixture.py`. Soll § 2.4, F04 und D01–D02.

### NAV-004 · Fokusdarstellung und Originalzustand

**Modellgeprüft.** `FocusStyle.resolve` erzeugt für normale fokussierte Komponenten formgerechte Graufüllung. `PRIMARY_FILLED` und `MEDIA` skalieren im Zeichenlayer auf 1,07. Der Helligkeitsfaktor 0,8 wirkt nur auf die berechtigten Peers der aktuellen Gruppe. `NativeFocusBinding.present` liest ursprüngliche Zustände und prüft Binding-/Gruppenidentität. `FocusPresentationGroup.onNativeFocusChanged/refreshItem` reagieren auf realen Fokus und separate Modelländerungen. Die Originalfüllung einer Primäraktion sowie ausgewählte, aktive, gedrückte, deaktivierte und laufende Zustände bleiben als eigene Signale verfügbar. Statische Elemente und Placeholder haben keine Fokusrolle. Overlay und `setSelected` als Fokus-Ersatz wurden verworfen, weil sie Komponenten- und Auswahlzustand entkoppeln würden.

`TopTabBubble.resolve` verwendet nativen Tabfokus für deutliche und bestätigte Tab-Auswahl für gedämpfte Hervorhebung, wenn der Fokus die Tabs verlässt. `Frame.interpolate` unterstützt eine Neuausrichtung aus der aktuellen Animationsposition. Blaue Tab-Auswahl folgt ausschließlich dem Modell. Die tatsächlichen Compose-Zeichenlayer und die TV-Kalibrierung sind für diesen Stand offen.

**Nachweis** `FocusPresentationTest.keepsOriginalStateWhileFocusMoves`, `dimsOnlyTheAffectedNativeGroup`, `showsBubbleFromNativeTabState`, `retargetsBubbleFromItsCurrentFrame`, `FocusPresentationGroupTest`. Soll §§ 3.1–3.4 und F01–F06.

### NAV-005 · Viewport, Anker und Bewegung

**Modellgeprüft, Android-Port statisch geprüft.** `PositionPlanner.contentViewport/genreClip` schneiden den gemessenen Safe-Area-Bereich an stationären Header-/Footer-Kanten, Genres zusätzlich ab Suchfeld-Unterkante plus echtem Grid-Gap. `artworkCenter` zentriert das Artwork im nutzbaren Raum. `rowBottom/visualGroupBottom` berücksichtigen den unteren Gap, bei zu großer Shelf-Einheit genügt das sichtbare Fokusziel. `shelfLeading` arbeitet in Lesereihenfolge, die der RTL-Adapter liefern muss. `recentThird` lässt die ersten drei Zeilen am natürlichen Start, soweit sie passen, und bewegt die letzte nur zur Sichtbarkeit. Alle Kandidaten werden auf den natürlichen Scrollbereich begrenzt. Fixe Bildschirmkoordinaten, künstliches Nachlauf-Padding und skalierte Ankermaße wurden verworfen.

`RegisteredComponentAdapter.position` übergibt den Plan nach bestätigtem Fokus an `PositionController.begin/position/cancel`. Je Revision ist ein Plan zulässig. Nur betroffene Achsen bewegen sich, identische laufende Ziele werden beibehalten, reduzierte Bewegung setzt direkt. `NativeScrollAxis` nutzt einen nativen animierten Offset. Owner müssen Auto-Scroll koordinieren sowie Offset, Clip, Gap und scrollbare Grenzen aus dem echten Layout liefern. Der Planer darf daraus keine Navigationsnachbarn ableiten.

**Nachweis** `PositionFixtureTest.usesMeasuredViewportAndGenreClip`, `anchorsShelfHeaderAndContentsAsOneGroup`, `usesTheThirdHistoryRowAndNaturalEnd`, `replacesAndCancelsNativeMoves`, `keepsUnchangedTargetsAndUnaffectedAxes`. Soll §§ 5, 6.3–6.4 und N27.

### NAV-006 · Obere Navigation und Toolbar

**Modellgeprüft.** `TopToolbar.shared/focusOrder` bildet eine horizontale Gruppe aus tatsächlichen führenden Aktionen, Back direkt an der mittig bleibenden Hauptleiste, Originalmenü/Tabs, nachfolgenden Aktionen und zuletzt nativem Overflow. Suche wird bei sichtbarem Such-Tab dedupliziert. Versteckte oder nicht bedienbare Actions fehlen in der Fokusfolge. `place` misst gemeinsamen Gap, Durchmesser und Mittelachse. Bei zu wenig Raum fordert es eine neue native Responsive-/Overflow-Entscheidung an. Synthetische Back-Slots, verschobene Hauptleistenmitte und eigene Buttons für Menüeinträge wurden verworfen.

`ToolbarRegistration.registerShared` liefert den echten aktiven Tab als Top-Eintritt. Down kehrt über den Main-Frame zurück, mit der expliziten Ausnahme aktiver Such-Tab ↔ vorhandenes Übersichts-Suchfeld. `registerLocal` hält einsame Toolbar-Ziele im lokalen Scope. `MusicContentFragment.h1/f1/g1` und `Aa.C.a` sind die identifizierten nativen Renderpfade. Reale Seitenaktionen und gemeinsames Layout brauchen einen Owner-Nachweis. Abhängigkeiten [NAV-001](#nav-001--modellreihenfolge-und-rückkehr), [NAV-004](#nav-004--fokusdarstellung-und-originalzustand), [NAV-008](#nav-008--suchübersicht-verlauf-und-ime).

**Nachweis** `TopToolbarTest.detailActionsShareOneRow`, `conditionalActionsUseActualBindings`, `layoutAcceptsNativeOverflowResolution`, `ToolbarRegistrationTest.enterAtSelectedTabAndRestoreFromEachSide`, `connectOnlyTheActiveSearchTab`. Soll § 4.3 und N29–N34.

### NAV-007 · Seitenübergänge und visuelle Shelves

**Modellgeprüft.** `MainContentNavigation.registerLibrary` registriert optionalen festen Header, Kategorien und Cover in Originalreihenfolge. Up am oberen Grid-Rand verwendet `Edge.toStart` zur letzten verfügbaren Kategorie. `registerFeed` übernimmt die Blockreihenfolge und nutzt `ContentSections` für getrennte anklickbare Shelf-Überschrift und Karten mit gemeinsamer vertikaler Positionierung. Statischer Titel bleibt Teil der visuellen Einheit. `DetailNavigation.register/registerOptions` setzt Play als bevorzugten Einstieg, hält Track-Optionen im zugehörigen Zeilenkontext und unterstützt explizite asymmetrische Kanten zwischen Aktionen und Tracks. Fehlende native Aktionen oder Gruppen werden übersprungen. Geometrisches Kopplungsraten und künstliche Aktionen auf statischen Titeln wurden verworfen. Abhängigkeiten [NAV-001](#nav-001--modellreihenfolge-und-rückkehr) und [NAV-005](#nav-005--viewport-anker-und-bewegung).

**Nachweis** `MainContentNavigationTest.crossesTheLibraryGridBoundaryOnce`, `navigatesFeedHeadingsShelvesAndOptionalGroups`, `DetailNavigationTest.selectsPlayAndKeepsAsymmetricHeaderEdges`, `routesOptionsInTheirTrackContext`, `sharesAVisualShelfAndEntersItsRealTitle`. Soll §§ 6.1–6.2, 7 und N27–N28.

### NAV-008 · Suchübersicht, Verlauf und IME

**Übersicht/Verlauf modellgeprüft, IME-Bindungspunkt statisch identifiziert.** `SearchNavigation.registerOverview` trennt das feste Suchfeld und das Raster; der Owner liefert echte Modellzeilen/-spalten. `registerRecent/registerTitleActions` halten eingebetteten Back, optionalen Clear-Header und Titel-Kontextaktionen in ihren nativen Gruppen. Kein Clear-Ziel ohne tatsächlich vorhandene Aktion. Der Fokus nach Entfernen von Einträgen nutzt die stabile Wiederherstellung. Die eigenständige Eingaberoute und die Übersicht dürfen trotz ähnlicher Feldansicht keine IDs und Aktionen vermischen.

`NativeImeRequest.openWhenReady` ist ein Lebenszyklus-Port. Der identifizierte Aufruf in `SearchActivityBaseFragment$a.onLayoutChange` expandiert über `SearchView.setIconified(false)`, fordert Editorfokus und öffnet die IME. Ein späterer Hook muss Expansion und Editorfokus erhalten und darf nur die automatische IME-Anforderung im übernommenen TV-Zweig zeitlich verschieben. Native Submit- und Pre-IME-Back-Pfade bleiben maßgeblich. Der Hook in `classes3.dex` ist im Bezugsstand offen; bei Änderungen muss die Atmos-Zielmethode erneut statisch verglichen werden. Exakte Signaturen und Auditbefunde stehen unter [Suchfeld, IME und Zurück](docs/NATIVE_SURFACES.md#suchfeld-ime-und-zurück).

**Nachweis** `SearchNavigationTest.searchTabAndEverySideActionUseTheirOwnDownEdge`, `walksTheRecentTitlesBeforeClearAndField`, `skipsAnUnavailableClearAndRestoresFieldAfterRemoval`. Soll §§ 6.3–6.5, 10.3 und M07. Geräte-Nachweise insbesondere Headerlage, IME-Fokus, Submit und Back.

### NAV-009 · Native Bearbeitungs- und Medienmodi

**Modellgeprüft.** `NativeEditMode.begin/move/finish` verlangt explizite Aktivierung und arbeitet auf stabiler nativer Ziel-ID mit Modellrevision, Clamp und modusspezifischer Repeat-Kadenz. Ein sofort angewandter nativer Wert bleibt nach Back bestehen. Rollback und Commit gelten nur bei echter nativer Vorschau. `VideoControlsInput.revealControls/revealReady` verbraucht die erste Richtung auf versteckter Leiste für die Anzeige, fasst offene Reveal-Anfragen zusammen und restauriert nach Bestätigung den Control-Fokus. `LyricsScrollMode` steuert die manuelle Nachführung unabhängig vom Wiedergabestatus. Implizite Änderung durch Pfeiltasten im normalen Fokusmodus oder ein fingiertes Undo wurden verworfen.

**Nachweis** `NativeEditModeTest.immediateChangesStayAppliedAfterBack`, `reorderTracksStableTargetAcrossOwnUpdates`, `missedModelCallbackCannotApplyStaleWrite`, `MediaInputTest.videoFirstPressOnlyRevealsAndRestores`, `lyricPauseDoesNotChangePlaybackState`. Soll §§ 8–10 und M02–M06.

## Fortsetzungsphase 2

Die Anhänge erfassen die Änderungen nach `4a8b3f8`. Ihr Prüfstand bezieht sich jeweils auf den beschriebenen Teil. Der kombinierte Fixture-Build und der Gerätebefund gehören in den Implementierungsstand.

| ID | Entscheidung und Abhängigkeit | Prüfstand und Detailnachweis |
|---|---|---|
| NAV-010 | Fenster-/Scope-Besitz, nativer Fokusverlust, Modellwechsel und verzögerte Platzierung präzisieren NAV-002, NAV-003 und NAV-005. | Modellgeprüft. [Kern und Lifecycle](docs/decision-notes/core.md) |
| NAV-011 | Der gepinnte Compose-Pilot bindet die tatsächlich gerenderten Menü-/Tab-Aktionen. NAV-006 bleibt Soll für die vollständige obere Navigation. | Modellgeprüft und Hook statisch geprüft. [Compose-Pilot](docs/decision-notes/compose.md) |
| NAV-012 | Suchübersicht an Original-Header, Epoxy-Modell und aktive Holder binden. Abhängigkeiten NAV-003, NAV-005 und NAV-008. | Modellgeprüft und Hook statisch geprüft. [Genre-Owner](docs/decision-notes/genres.md), [Such-Audit](docs/decision-notes/search-audit.md) |
| NAV-013 | Gepinnte Dispatch-, Refresh- und Owner-Patches komponieren. Neue Such-Lifecycle-Hooks ändern `classes3.dex`; die Atmos-Zielmethode wird weiterhin separat verglichen. | Owner-Patches einschließlich Negativkontrollen statisch geprüft. [Patch-Komposition](docs/decision-notes/integration.md), [DEX-Prüfung](docs/decision-notes/dex-verification.md) |
| NAV-014 | Reproduzierbare Android-TV-Laufzeitprüfung: zuerst echte ARMv7-JNI-Sonde, anschließend autorisierte private Fixture; separate Nachweisstufen und exclusive Runner. | Host-/statisch geprüft; CI 46313610631 Hosttests/KVM bestanden, SDK-Setup fehlte, CI 46314357318 SDK und KVM bestanden, QEMU fehlt libpulse.so.0. Hostbibliotheken explizit bereitgestellt. **CI 46314883629 TV+ARMv7-JNI tatsächlich bestanden**; Apple-Music-Laufzeit offen. [Teststrategie](docs/ANDROID_TV_TESTING.md), [Entscheidung](docs/decision-notes/emulator.md) |
| NAV-015 | Parallelstrategie: gemeinsame Top/Main/Bottom-Routenbindung und P8 als kritischer Pfad; native Owner mit separaten Methodengrenzen, zentraler Patch-/Testintegration. | [Strategie](docs/decision-notes/strategy.md), laufende Implementierung. |
| NAV-016 | Ein gemeinsamer Routen-/Fenstergraph mit realen Ownern, zusammengesetzten Kanten, exakt gebundenem Handoff und Wiederherstellung; erweitert NAV-010/015. | Elf Cross-Region- und sechs Modal-Modellszenarien bestanden; Auditkorrekturen dokumentiert. [Fenstergraph](docs/decision-notes/route-coordinator.md); native Integration/Laufzeit offen. |

| NAV-017 | Erweiterte reale Top-Owner/seitliche Actions und natives Layout. | [P4 Toolbar](docs/decision-notes/p4-toolbar.md); statisch/Modell, Gerät offen. |
| NAV-018 | Suche: native Eingaberoute, Recent, IME/PreIME-Back und positionsgebundenes Clipping. | [P4 Suche](docs/decision-notes/p4-search.md); statisch/Modell, Gerät offen. |
| NAV-019 | Mediathek: reale Kategorien, Pins, Artwork, LazyGrid-Indizes. | [P4 Mediathek](docs/decision-notes/p4-library.md); statisch/Modell, Gerät offen. |
| NAV-020 | Reale Epoxy-Header/Track-/Shelf-Owner für definierte Home-/Legacy-Detailvarianten. | [P4/P5](docs/decision-notes/p4-home-p5-legacy.md); statisch/Modell, weitere Varianten und Gerät offen. |
| NAV-021 | Native Mini-Player-Controls und exklusiver Panel-Handoff. | [P6](docs/decision-notes/p6-player.md), [Fensterkoordination](docs/decision-notes/route-coordinator.md); statisch/Modell, Gerät offen. |
| NAV-022 | Native Standard-ActionSheets mit Vor-Show-Frame, echter Liste und Modalstack. | [P8](docs/decision-notes/p8-modals.md); statisch/Modell, Gerät offen. |

| NAV-023 | P6 expandierter Song-Pane mit echten Steuerungsgruppen und nativem Seek-Modus (sofortige Änderung, kein fingierter Rollback). | [P6 Player](docs/decision-notes/p6-player.md); Modell/SDK/DEX, Laufzeit offen. |
| NAV-024 | P4 tatsächliche New/Radio Retry-Aktion ausschließlich am modellbestätigten Fehlerfall. | [P4 Feed](docs/decision-notes/p4-feed.md); statisch, Normalfeed offen. |
| NAV-025 | Native Cloud-Suchvorschläge, Scope-Tab und ursprüngliche Query-Epoch, im gemeinsamen Editor-Owner. | [P4 Vorschläge](docs/decision-notes/p4-search-hints.md); statisch/Modell, weitere Ergebnisse/Laufzeit offen. |
| NAV-026 | Dynamische visuelle Abnahme und echte aufgezeichnete Frames, animationsaktiviert; separate öffentliche synthetische und private App-Nachweise. | [Abnahmevertrag](docs/VISUAL_ACCEPTANCE.md), [Messentscheidungen](docs/decision-notes/visual-testing.md), Hosttests; TV-Recording-CI in Arbeit. |

| NAV-027 | Native Mediathek-Unterlisten: deklarierte Z6.d-Modellreihenfolge, absolute Adapterindizes und bestätigte Medien-ID, keine Bildschirmzielsuche. | [P7 Listen](docs/decision-notes/p7-library-lists.md); Modell/DEX, aktuelle Bindung und Laufzeit offen. |
| NAV-028 | Native Search-Result-Kategorien mit exakter Adapterreihenfolge, TabView-Aktion und Auswahlindikator. | [P4 Kategorien](docs/decision-notes/p4-results-categories.md); Modell/DEX, Result-Body und Laufzeit offen. |
| NAV-029 | Native Queue-Titel/History und echte Medien-Instanz-ID; unabhängiger Panel-Lifecycle. | [P6 Player](docs/decision-notes/p6-player.md); Modell/DEX, Reorder/Context und Laufzeit offen. |
| NAV-030 | Einspaltiger echter Radio-Sendeplan mit Lazy-State und verifiziertem Lockup-Callback. | [P4 Feed](docs/decision-notes/p4-feed.md); DEX, weitere Layouts und Laufzeit offen. |
| NAV-031 | Abnahme-Inventar mit 52 Spezifikations-IDs; bestanden nur mit nach Art differenziertem tatsächlichen Nachweis. | [Statusmatrix](docs/acceptance-status.json), `python3 tools/check_acceptance_coverage.py`; aktuell kein tatsächlicher Apple-Music-/Philips-Pass. |

| NAV-032 | Normale Radio-CTA-Spalte und Neu-Regale mit einem tatsächlichen Pager-Item pro Seite. | [P4 Feed](docs/decision-notes/p4-feed.md); SDK/DEX geprüft. Teilgrenzen durch NAV-035 ergänzt; vollständige Feed-Graphen und Laufzeit bleiben offen. |
| NAV-033 | Native Kurz-/Lang-OK-Sequenz nur für explizit registrierte, real bestätigte CombinedClickable-Keys; ausstehende Realisierung verbraucht OK ohne Aktion. | [Window-Vertrag](docs/decision-notes/route-coordinator.md), 12 Cross-Region-Regressionen bestanden. |
| NAV-034 | Lifecycle-/Holder-Recovery in Mediathek: echter resumed/visible Scope, vorhandener Holder via N(View)/J(index) und aktuelle Modell-ID statt Zielsuche. | [P7 Listen](docs/decision-notes/p7-library-lists.md); SDK/JVM geprüft, Gerät offen. |

| NAV-035 | Explizite Delegation an ungebundener Richtungsgrenze nur bei nachweislich bestätigtem Fokus und ohne vorhandene kurze Modellkante/Long-Hold. Behebt NAV-032-Integrationsbefund, keine heuristische Zielsuche im eigenen Graph. | [Feed-Grenzen](docs/decision-notes/p4-feed.md); 13 Cross-Region-Szenarien, SDK/DEX; Geräteabnahme offen. |
| NAV-036 | Native Ergebnis-Körper und Mediathek-Suchvorschläge streng an Original-query generation, Pager-, Callback- und Antwortobjektidentität. | [Result Body](docs/decision-notes/p4-result-body.md), [Library Hints](docs/decision-notes/p4-library-hints.md); JVM/SDK/DEX, unklare Varianten nativ und runtime offen. |
| NAV-037 | Originaler Kategorie-Editor mit nativer Checkbox und tatsächlich vorhandener Done-Toolbar-Aktion; keine fingierte Bearbeitungs-/Undo-Semantik. | [P7 Editor](docs/decision-notes/p7-library-category-editor.md), [Top](docs/decision-notes/p4-toolbar.md); JVM/SDK/DEX, Reorder/Pins und Laufzeit offen. |
| NAV-038 | Native synchronisierte Lyrics-Zeilen mit originaler Song-/TTML-ID und schmalem Positions-Follow-Guard; Highlight unverändert. Nativer Cast-Dialog mit bestätigtem Session-/Volume-Handler, explizitem Edit-Modus und echtem Modal-Lifecycle. | [P6 Player](docs/decision-notes/p6-player.md); JVM/SDK/DEX, echte Wiedergabe, Lyrics Share, Video und weitere Dialoge offen. |
| NAV-039 | Native einzelne Einstellungsoptionen an tatsächlichem Ra.P-Modell, originalen Selectable und nativem Auswahlcallback. | [P8 Präferenzoptionen](docs/decision-notes/p8-preference-options.md); JVM/SDK/DEX, Hauptsettings/Regler und Laufzeit offen. |

| NAV-040 | Nativer Pin-Editor: stabile IDs im tatsächlichen Originalmodell, echte Entfernung und Done; kein erfundenes Reorder. | [P7 Pins](docs/decision-notes/p7-library-pin-editor.md); JVM/SDK/DEX, weitere Verwaltung/Laufzeit offen. |
| NAV-041 | Vertikale Nachbarschaft nativer Neu-Regale mit tatsächlichen LazyColumn-Slots, gemeinsamer Owner und erinnerte Karten. Ungebundene Varianten werden nicht übersprungen. | [P4 Feed](docs/decision-notes/p4-feed.md); JVM/SDK/DEX, anklickbare Titel und Laufzeit offen. |
| NAV-042 | Original-Artist-Header und tatsächliche Top-Songs-Modellzeilen/Spalten mit gebundenen nativen Klickaktionen. | [P5 Artist](docs/decision-notes/p5-compose-artist.md); JVM/SDK/DEX, weitere Compose-Detailvarianten und Laufzeit offen. |
| NAV-043 | Sleep-Timer im echten modalen Scope mit Originalmodell und Bestätigungsaktion; keine fingierten Timerzustände. | [P6 Player](docs/decision-notes/p6-player.md); JVM/SDK/DEX, echte Laufzeit offen. |

| NAV-044 | Vollständiger privater Bedienablauf per separatem durchgehendem Screenrecord (180-s-Grenze), Guard- und Input-Zeitbezug; isolierte visuelle Assertions bleiben eigenständig. | [Android-TV-Harness](docs/ANDROID_TV_TESTING.md#vollständige-bedienfolge-am-stück-aufnehmen); Hosttests, echter privater Videolauf offen. |

| NAV-045 | Anklickbare Neu-Shelf-Überschrift und zugehörige Karten anhand echter native LazyColumn-Slots getrennt fokussieren und als gemeinsame Gruppe weiterführen. | [P4 Feed](docs/decision-notes/p4-feed.md); JVM/SDK/DEX, visuelle Abnahme offen. |
| NAV-046 | Nativer Playlist-Picker mit festen realen SearchView-Eingabefeld und bestätigter Modellaktion, IME-Handoff. | [P7 Playlist Choice](docs/decision-notes/p7-playlist-choice.md); JVM/SDK/DEX, DialogHost-Variante/Laufzeit offen. |
| NAV-047 | Haupteinstellungen/Crossfade-Optionen und Atmos-Preference-Liste an echte Originalmodelle/Adapterindizes binden. EQ-Systempanel bleibt Original-Intent, kein fingierter Ersatz. | [P8 Settings](docs/decision-notes/p8-settings-list.md); JVM/SDK/DEX, eigener Crossfade-Edit-Mode und private Laufzeit offen. |

| NAV-048 | Visuelle Abnahme erfordert echte funktionsbezogene, vollständig abgetastete Video-Assertions; Rohaufnahme oder synthetischer Test zählt nicht. Das öffentliche Gate prüft nur Metadaten, private Inhalte werden unabhängig abgenommen. | [Abnahme-Gate](docs/VISUAL_ACCEPTANCE.md#nachweis-gate-des-abnahmeregisters), vier Hostregressionen einschließlich Negativkontrollen; 0 tatsächliche App-/visuelle/Philips-Pässe. |

| NAV-049 | Synthetisches begrenztes Recorder-Warmup ohne Navigationszustandsänderung; Export ausschließlich bekannter Farbmasken und Zeitreihen nach vollständigem Pass. Kontextmodus protokolliert pro Schritt bestätigtes Ende/Frame-Abdeckung und `visual_assertions=not-run`. | [Visual-Testläufe](docs/decision-notes/visual-testing.md), [Harness](docs/ANDROID_TV_TESTING.md); CI 46319534505 synthetisch tatsächlich bestanden, private UI offen. |

| NAV-050 | Priorisierte App-spezifische Szenariogerüste sind erst nach realer privater UI-Kalibrierung ausführbar; deklarierte Test-IDs zählen niemals als tatsächliche Abnahme. | [Private Prüffälle](docs/PRIVATE_VISUAL_SCENARIOS.md); zwei Hostregressionen, Android-Lauf offen. |

| NAV-051 | Private CI-Übergabe als inaktives Template, doppelte Privatheitsprüfung, manuelle Ausführung, feste autorisierte private Fixture-Assets, optionale private Artefakte. | [Vorlage](tools/private-tv-ci/README.md); noch kein privater Runner oder App-Lauf. |

| NAV-052 | Native Radio-Aktionsgruppen, echte Lazy-Intervalle und breite Sendeplan-Raster in Originalmodellreihenfolge; keine Überspringung nicht angebundener Modelle. | [P4 Feed](docs/decision-notes/p4-feed.md); JVM/SDK/DEX, visuelle Abnahme offen. |
| NAV-053 | Native fünf Video-Aktionen in eigenem FullScreenVideoActivity-Owner, erster Input bei verborgenen Controls öffnet sie. | [P6 Player](docs/decision-notes/p6-player.md); JVM/SDK/DEX, Slider/Track-Auswahl und Laufzeit offen. |
| NAV-054 | Nativer DialogHost für Downloadstatus und tatsächlich vorhandene globale Pause/Resume/Cancel-All-Aktionen, passive Track-Zeilen bleiben passiv. | [P7 Downloading](docs/decision-notes/p7-downloading.md); JVM/SDK/DEX, echte Storageverwaltung und Laufzeit offen. |
| NAV-055 | Crossfade-Dauer als explizites Edit-Panel mit 1-s-Schritten nur über native aktuelle Callback-/VM-Bindung, kein erfundenes Undo. | [P8 Crossfade](docs/decision-notes/p8-crossfade-duration.md); JVM/SDK/DEX, echte Laufzeit offen. |
| NAV-056 | Charts/Rooms und Account-Formulare: konkrete Originalpfade und Grenzen untersucht, keine fingierten Row-IDs oder umgangene Sicherheits-/Kontofunktionen. | [Chart/Room-Audit](docs/decision-notes/p5-charts-rooms-audit.md), [P8 Audit](docs/decision-notes/p8-account-forms-audit.md); statisch, Routenabdeckung offen. |

| NAV-057 | Compose-Album-Header und tatsächliche Paging-Track-Slots einschließlich optionaler nativer Vollalbum-Aktion; gültige Fragment-/Modell-IDs und ursprüngliche Actions. | [P5 Compose Album](docs/decision-notes/p5-compose-album.md); JVM/SDK/DEX, Related-Shelves, Options und Laufzeit offen. |
| NAV-058 | Account-/Restriction-Listen nur über die bereits etablierte Standard-Preference-Modellbindung; native Formulare, Presets und Sicherheitslogik unverändert. | [Account-Audit](docs/decision-notes/p8-account-forms-audit.md); JVM/SDK/DEX, tatsächliche Konto-/Geräterouten offen. |

| NAV-059 | Echter Video-Seek mit ursprünglichen Preview-/Commit-Callbacks, 5/15-s-Editmodus und expliziter Fokusabgabe an ungebundene Originalcontrols; behebt NAV-053-Handoff-Risiko. | [P6 Player](docs/decision-notes/p6-player.md), sieben Modellszenarien, SDK/DEX; Laufzeit offen. |
| NAV-060 | Modernes Speichermanagement nur an echten DownloadedMusic-IDs, nativen Browse-/Edit-Checkbox-Actions; Löschdialog und bedingte Toolbar unverändert. | [P7 Storage](docs/decision-notes/p7-downloaded-music-rows.md); JVM/SDK/DEX, Legacy und Laufzeit offen. |
| NAV-061 | Statische Lyrics mit Original-Recycler als bewusst aktiviertem Lesemodus und echter Report-Aktion, bestehende Panel-Ownership wiederverwendet. | [P9](docs/decision-notes/p9-special-routes.md); JVM/SDK/DEX, Toolbar/Laufzeit offen. |
| NAV-062 | Native Abgabe an fehlende Regionen ausschließlich bei bestätigtem, real fokussiertem Ziel ohne PendingRequest. Korrigiert mögliche falsche Weiterleitung während des Fokuswechsels. | `WindowRouteCoordinatorTest.absentRegionBoundaryRequiresConfirmedNativeTarget`; positive JVM-Prüfung sowie unveränderte Altversion nachweislich fehlgeschlagen. |
| NAV-063 | Geplante Shelf-Anker nicht als erreicht markieren: bei neuer tatsächlicher Fokussierung aktuelle Gruppe erneut messen und am bereits erreichten Ziel keine weitere vertikale Bewegung. Mediathek-Unterlisten schneiden ihren Viewport an realen Top-/Mini-Player-Grenzen. | `PositionFixtureTest.remeasuresShelfAfterCanceledVerticalMotion`, `LibraryListPositionTest`, [P7](docs/decision-notes/p7-library-lists.md); JVM/SDK, visuelle Abnahme offen. |

| NAV-064 | Compose-Album-Shelf: tatsächliche Native-Überschrift/Pager/Karten als eine vertikale Positionseinheit, bestätigte Karten-ID und gemerkter Pager; keine erneut vertikal ausgerichtete Gruppe beim Kartenwechsel. Credit-Footer und separate Titeloptionen bleiben Originalpfad. | [P5 Shelves](docs/decision-notes/p5-compose-album-shelves.md); JVM/SDK/DEX, private Videoabnahme offen. |
| NAV-065 | GiftCard-Dialog: native Feld-/Validierungs- und Submit-Verfügbarkeit, Modal-Scope, IME nur auf aktivierte Eingabe im TV-Modus; keine automatische Transaktion und keine Änderung der Sicherheits-/Billinglogik. | [P8 GiftCard](docs/decision-notes/p8-gift-card-dialog.md); JVM/SDK/DEX, private Laufzeit offen. |
| NAV-066 | Neu/Radio: vor Originalaktion Ursprung im tatsächlich bestätigten Modell sichern; Restore nur im selben sichtbaren nativen Fragment/Fenster, bekannte aktuelle ID erforderlich. Fokusverlust allein ist kein Seitenwechsel. | [P4 Feed-Ursprung](docs/decision-notes/p4-feed-origin.md), `FeedReturnPointTest`; JVM/SDK/DEX, private Laufzeit offen. |
| NAV-067 | Auch der Legacy-Epoxy-Content-Owner schneidet seinen Viewport mit tatsächlich gemessener Top-/MiniPlayer-Schnittmenge im selben Fenster; kein globaler Pixel- oder Bildschirmzielscan. | `PinnedEpoxyPage.java`, Position-/SDK-Prüfung; Abstände und Übergänge am Gerät offen. |

| NAV-068 | Circle-Cover, Power-Swoosh und SuperHero an tatsächlichen ListenNow-Produzenten, exakten Modell-/Callback-Klassen, Epoxy-ID und nativer Klickfläche binden. Kein neuer DEX-Hook. | [P4 Home](docs/decision-notes/p4-home-expanded.md), 16 Modellassertions, native Produzenten/Layout, SDK/D8; Laufzeit offen. |
| NAV-069 | Separate Albumtiteloption aus Original-Clickable und echtem Event/Paging-Wrapper, eigene optionale Gruppe, Links zur Zeile, gemeinsame Slot-/RowBottom-Position. | [P5 Optionen](docs/decision-notes/p5-options-next.md), JVM/SDK/DEX; reale Modalkette offen. |
| NAV-070 | Native AudioQuality-, CellularData-, Motion- und Notification-Listen sowie konkrete Quality-Optionen über vorhandene Settings-Owner und Originalauswahl. | [P8 Settings](docs/decision-notes/p8-next.md), JVM/SDK/DEX; Bestätigung/Playerwirkung offen. |

| NAV-071 | Native Home-Kurz-/Lang-OK aus tatsächlich bestätigter Medienkartenbindung; Originalsequenz vollständig an Original-Listener, nur einmal Ursprungsframe, keine Aktion bei Pending oder stale Holder. | [P4 Home](docs/decision-notes/p4-home-expanded.md), `WindowRouteCoordinatorTest.nativeCombinedClickOnlyAtConfirmedKey`; JVM/SDK/DEX, Laufzeit offen. |
| NAV-072 | Queue-Verschiebegriff und Vorschau/Commit über native Queue-Instanz, kohärenten Abschnitt und Originalhandler; normaler Song-/Queue-Input bleibt außerhalb Edit aktiv. | [P6 Queue](docs/decision-notes/p6-next.md), `PlayerEditInputTest` und `QueuePanelNavigationTest`; JVM/SDK/DEX, tatsächliches Queue-Update und Video offen. |
| NAV-073 | Reguläres Playlist-Titelfeld: echte Compose-Textkette, IME erst bei Aktivierung, originale Validierung/Speicherung, keine fingierte Modal-/Editorabdeckung. | [P7 Playlist](docs/decision-notes/p7-next.md); SDK/DEX, private Sicht- und IME-Prüfung offen. |
| NAV-074 | Download-Speicherort als native APPSPACE/SDCARD-Option; Originaländerung und Dialoglogik unverändert. | [P8 Speicherort](docs/decision-notes/p8-download-location.md); JVM/SDK/DEX, tatsächlicher Speichervorgang offen. |
| NAV-075 | Replay und modal dargestellte Künstlerinfo an tatsächliche Original-Schließenaktionen, natives Dialogfenster und bestätigten Fokus binden; keine Webinhalt-/Body-Steuerung fingieren. | [P9 Dialoge](docs/decision-notes/p9-next.md); JVM/SDK/DEX, tatsächliche Rückkehr offen. |
| NAV-076 | AudioQuality-Bestätigung: tatsächlicher Compose-Dialog und Originalcallbacks, initial Abbrechen, Material-FlowRow weiterhin nativ; keine simulierte Audiokonfiguration. | [P8 Bestätigung](docs/decision-notes/p8-audio-quality-confirmation.md); JVM/SDK/DEX, deklarierte FlowRow-Kanten und Geräteprüfung offen. |

| NAV-077 | Lokaler TCG-TV-Start ist keine KVM-Abnahme: Kernel und Android-Systemdienste erreicht, ADB offline; offizielle saubere Dateninitialisierung blockiert am Speicherplatzbedarf. Öffentliche Tests bleiben synthetisch. | [Laufzeitdiagnose](docs/decision-notes/runtime-next.md); 8 Hosttests, 0 App-Installationen oder Video-Nachweise; private KVM-Übergabe erforderlich. |

| NAV-078 | Gemeinsame obere Compose-Aktion: geprüfter LEADING-Tag vom Originalcallback auf tatsächlichen nativen Wrapper übertragen, ohne die Originalaktion zu ändern. | [Leading](docs/decision-notes/p4-toolbar-leading.md); sechs Hostassertions, positive und negative DEX-Verifikation; Laufzeit offen. |
| NAV-079 | Native Artist-Pager und mehrspaltiges Artist-Raster über tatsächlichen Abschnitt, Entitätenliste, Spaltenzahl und native Slot-IDs; ungedeckte Intervalle bleiben erkennbar. | [Pager](docs/decision-notes/p5-artist-pager-next.md), [Raster](docs/decision-notes/p5-artist-grid-next.md); JVM/SDK/DEX, tatsächliche Position/Rückkehr offen. |
| NAV-080 | Originale Video-Overflow-, Audiosprache- und Untertitel-Aktionen als konditionale native Kontrollzeile; Auto-Hide suspendieren, Original-Sheet besitzt Eingabe. | [Video-Spurauswahl](docs/decision-notes/p6-video-track-options.md); JVM/SDK/DEX; Auswahlzeilen und private Laufzeit offen. |
| NAV-081 | Kategorien in explizitem TV-Verschiebemodus über die tatsächlichen Lazy-Slots und den nativen Drag-Callback; originale Checkbox und Fertig-Aktion behalten. | [P7 Kategorien](docs/decision-notes/p7-next.md#p7--kategorien-umordnen); SDK, Original-DEX-Vertrag; tatsächlicher Entwurf und Bewegung offen. |
| NAV-082 | Diagnose-Lesemodus an den tatsächlichen nativen ScrollState, SDK-Linked-App-ID nur im Original-Editzustand binden; nativen Widerruf nicht automatisieren. | [P8 Diagnose/SDK](docs/decision-notes/p8-diagnostics-linked-apps.md); JVM/SDK/DEX, Account-/Geräteabnahme offen. |

| NAV-083 | Ressourcen-Leases für gemeinsamen Integrationsbuild und ADB; GitHub für eigene unbedenkliche Dateien, private Drive-Ablage für geschützte und große Artefakte, Integritäts- und Rückabrufprüfung vor lokaler Bereinigung. | [Ressourcen und Transfer](docs/decision-notes/resource-management.md); nachgewiesene flock-Konkurrenz/Reacquire, 2 private byteidentische Transfers und 36 synthetische FFmpeg-Frames; keine App-Abnahme. |

| NAV-084 | Kurze Home-Kanten an nicht gebundenen tatsächlichen Slot-Lücken stoppen; belegte passive Titel bleiben transparent; Held-Kanten und Topologie-Rebuild unverändert korrekt. | [Home-Grenzen](docs/decision-notes/p4-home-boundaries.md); 3 Szenarien, Negativkontrolle alter Sprung; D03-Meldung/unsupported, nicht volle Routenabdeckung. |
| NAV-085 | Künstler-Einspaltenlayout verwendet dieselben nativen Karten-IDs und bestehenden Bindehooks wie das Raster, nur echte responsive Slotordnung ändert sich. | [P5 Einspaltig](docs/decision-notes/p5-artist-single-column-next.md); JVM/SDK/DEX-Vertrag, echte Scroll- und Fokusprüfung offen. |
| NAV-086 | Native Video-Sprachauswahl und Subtitle-On/Off/Language/Style an tatsächliche Dialog-Decor-, Listen- und Callback-Identität binden; Audio-Originalcallback schließt nur. | [Track-Sheet](docs/decision-notes/p6-video-track-sheet.md), [Subtitle](docs/decision-notes/p6-video-subtitle-settings.md); JVM/SDK/DEX, tatsächliche Trackänderung und OS-Rückkehr offen. |
| NAV-087 | Shared Pin-/Kategorie-Verschiebemodus schützt unmittelbare/verzögerte Original-Aktionen mit aktuellem Fenster-/Handoff-Besitz, exakten Slots und stabilen IDs; ersetzt die frühere private Kategorien-Bindung, keine geänderte native Speicherung. | [P7 Pins](docs/decision-notes/p7-next.md#p7--pins-umordnen-und-fensterzuständigkeit); negative Fenster-/Arity-Tests, JVM/SDK/DEX, Geräteprüfung offen. |
| NAV-088 | AudioQuality-Bestätigung folgt tatsächlich abgeschlossenen Material-FlowRow-Layoutgruppen und RTL; Download-in-progress-Warnung besitzt genau ihre Original-Aktion. | [FlowRow](docs/decision-notes/p8-audio-quality-flow.md), [Download-Warnung](docs/decision-notes/p8-download-location-warning.md); JVM/SDK/DEX; bedingte Darstellung, Laufzeit offen. |

| NAV-089 | Für alle 52 Abnahmekriterien fachliche Szenarien und konkrete Oracles priorisieren; tatsächliche Guard-/Video-Kalibrierung erst an autorisierter echter UI. | [Abnahmematrix](docs/decision-notes/acceptance-next.md); 52 eindeutige IDs und 25 Links geprüft; keine Abnahme-Pässe. |

## Pflege

Die [Arbeitsanweisung](AGENTS.md#5-entscheidungsregister-und-parallele-änderungen) regelt die Integration. Ein neuer Eintrag erhält eine fortlaufende `NAV-xxx`-ID und einen Indexeintrag. Status, Bezugsstand, Codepfade und Methoden, Begründung und verworfene Optionen, Abhängigkeiten, Sonderfälle sowie konkrete Nachweise sind Pflicht. Bei Ablösung bleiben beide IDs auffindbar und verweisen aufeinander. Für Änderungen am selben Beschluss werden der bestehende Eintrag und sein Bezugsstand aktualisiert, solange die Entscheidung weitergilt.
