# Suchfokus nach Philips-Rückmeldung zu U19

Quellkandidat `6763976`. Betrifft die Suchübersicht und den nativen Suchverlauf auf der gepinnten ARMv7-Basis 7.0.0. Bezug zu NAV-003, NAV-004, NAV-008 und NAV-012 sowie N13–N15, N19–N21 und F04.

## Genres

Das Originalmodell `Y0` vergleicht in `equals` die Medien-ID-Liste und die Existenz der Tile-Liste. Ein neuer gleichwertiger Epoxy-Snapshot kann daher neue Tile-Views enthalten, während derselbe Recycler-Holder seine bisherigen Views behält. `Epoxy.K.u` speichert das Modell nach dem tatsächlichen nativen Bind. Der bisherige Owner hatte nur die Tile-Identitäten der bereits verarbeiteten Snapshots. Wenn ein solcher Snapshot durch zusammengefasste Aktualisierungen übersprungen wurde, konnte ein korrekt montiertes Tile ohne historischen Nachweis den gesamten Suchscope freigeben.

Der Owner akzeptiert nun auch den exakten View aus dem eigenen Modell des montierten Holders. Er verlangt den aktuellen Adapterindex, dieselbe native Zeilen-ID, übereinstimmende Spalte und Medien-ID sowie die erwartete Klickbarkeit. Eine nachweisbar widersprüchliche Zuordnung bleibt abgelehnt. Eine gleichartige View mit anderer Objektidentität liefert keinen neuen Nachweis. Modellreihenfolge und Originalaktion bestimmen weiterhin Navigation und Aktivierung.

Das vorhandene `search_landing_tile` vereint Artwork und Titel in einer nativen View. Die 7-%-Fokusskalierung wirkt auf diese Kachel, die Abdunkelung weiter auf ihr Artwork. Der vorhandene Recycler-Clip unter Suchfeld plus Rasterabstand, der ArtworkCenter-Anker, unskalierte Layoutmaße und die Scrollanimation sind unverändert. Sichtbarkeit der vollständig skalierten Kachel an natürlichen Grenzen bleibt am Gerät zu prüfen.

## Suchverlauf und Suchheader

Die U19-Ressourcen zeigen einen transparenten Hintergrund für `btn_back` in `search_layout` und keinen Hintergrund am `menu_action_button` in `search_list_a`. Das Menü-Control stammt aus dem originalen `Ea.c.i()`-Holder. Die Verlaufaktion zum Löschen verwendet das native `selectableItemBackground`. Die jeweiligen Controls verwenden die ergänzte native Fokusdarstellung für leere bzw. reine Ripple-Hintergründe. Back und Menü erhalten eine ovale Füllung, Löschen eine abgerundete Rechteckfläche. Der vorhandene Ripple, Warntext und Klickhandler bleiben auf ihren Original-Views.

## Nachweis

- Geprüft gegen die ursprünglichen DEX-Verträge von `Y0`, `Epoxy.K` und `Ea.c.i()` sowie die betreffenden XML-Ressourcen der U19-Fixture.
- `bash tools/test-navigation.sh` bestanden. `GenreTileEvidenceTest` prüft den zuvor unbeobachteten, exakt attestierten View und lehnt abweichende View- und Medienidentitäten ab.
- Android-SDK-Kompilierung und D8 API 30 mit der neuen gemeinsamen `AndroidViewFocusTint`- und `AndroidViewFocusBackground`-Implementierung bestanden. Kein APK-Neubau für diese Einzelprüfung.
- Kein privater App-Richtungstest und keine Philips-Abnahme für diesen Kandidaten. Die Sichtbarkeit der Füllung, die Richtungswechsel per Fernbedienung und die Kachelgrenzen bleiben echte Laufzeitprüfungen.
