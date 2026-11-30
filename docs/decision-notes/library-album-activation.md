# Mediathek · Kurzes OK und Rückkehr zur Ursprungskachel

Der Philips-Befund zeigt nach kurzem OK auf ein Album das Kontextmenü. Bezug sind N22 und N23, die gepinnte U22-Testversion 1624 und der Quellstand `f2f9603`.

## Native Tastenbelegung

Die U22-APK mit SHA-256 `883cf19a5a4178205fbbfd68b30d59a79aea5da0d1069023fd3429c05b2124ea` belegt den Fehler im Raster „Zuletzt hinzugefügt“. In `library3.n0.k` erhält die eigene Bridge bei PC `0x223` das Objekt H aus v6. Der originale Combined-Click-Aufruf bei `0x229` erhält zusätzlich I aus v4. H reicht dasselbe Medienobjekt über `Ba.c` an `w0.q` für das Kontextmenü weiter. I verwendet `S.t` und `w0.i` für die primäre Aktion des konkreten Medientyps. Das native Compose-Element `K.S.e → K.W → K.X` speichert H im Long-Click-Feld `K.X.o0`. In `K.X.E2(KeyEvent)` ruft ein kurzes Loslassen das primäre Feld `K.b.Y` auf. Nach abgeschlossenem Langdruck unterbleibt dieser Aufruf. Die zuvor in der TV-Bridge direkt ausgeführte H-Aktion erklärt das gezeigte Menü.

Der TV-Koordinator gibt für die Recent-Keys die gesamte OK-Sequenz an das native Combined-Click-Element. Dazu müssen logischer Fokus, bestätigter nativer Fokus, aktuelle Modellbindung und sichtbarer Content-Owner dasselbe Ziel bestätigen. Der Bridge-Klick auf H entfällt. Kategorien und Pins behalten ihre jeweiligen nativen Primäraktionen. Es gibt keinen zusätzlichen Zeitgeber oder manuellen Klick beim Loslassen. Der Original-DEX-Hook und seine Register bleiben verwendbar.

## Rückkehr beim Hardware-Zurück

Vor der Aktivierung sichert der Owner den bestätigten nativen Schlüssel sowie den ersten sichtbaren LazyGrid-Index und dessen Pixeloffset. Für Recent bildet die native Key-Funktion den Schlüssel aus Content-Typ und dauerhafter Medien-ID. Ohne dauerhafte Medien-ID entfällt die Wiederherstellung dieses Objekts. Der Rückkehrpunkt gehört zur konkreten Fragmentinstanz und ihrem Fenster. `onHiddenChanged(true)` oder `onDestroyView` markieren das Verlassen. Der Punkt überlebt das erneute Erzeugen der Fragment-View. Die Hardware-Zurücktaste bleibt beim Original.

Beim erneuten Sichtbarwerden hat die identische Inhalts-ID Vorrang, auch nach einer Umsortierung. War der native Recent-Datenstand noch null, wartet der Owner. Erst ein publizierter Datenstand erlaubt den vorhandenen Modell-Fallback bei entfallenem Schlüssel. Der Koordinator bevorzugt einen früheren Nachfolger, anschließend einen Vorgänger und danach den definierten Gruppeneinstieg bzw. Seiteneinstieg. Der gespeicherte Viewport wird bei identischer Fenstergröße, Spaltenzahl und stabiler Distanz zwischen Anker und Ziel wiederhergestellt. Nach Strukturänderungen verwendet das Ziel die reguläre Sichtbarkeitspositionierung.

## Nachweis

- `bash tools/test-navigation.sh` prüft beide OK-Sequenzen über den produktiven Mediathek-Graphen, je eine Erfassung bei Down und null zusätzliche Bridge-Klicks. Die Herkunftstests prüfen geänderte Datenposition, entfernten Ursprung, geänderte Spalten, Offset und abweichende Fenster bzw. Fragmente.
- `bash tools/check-navigation-android.sh "$ANDROID_JAR" "$ANDROID_BUILD_TOOLS"` prüft den Android-Companion mit SDK 35 und D8 für API 30.
- Am befüllten Philips separat den kurzen und den gehaltenen OK-Druck auf dasselbe Album testen. Beim kurzen OK genau einen Detailwechsel und anschließend Hardware-Zurück zum selben Medienobjekt mit seinem vorherigen sichtbaren Ausschnitt prüfen. Langdruck und Loslassen dürfen nur das Kontextmenü öffnen. Die Änderung ist weder eine Gerätemessung noch eine Abnahme von N22 oder N23.
