# P7 · Bildausschnitt und lokales Speichern

Spezifikation §§ 4.3 und 9, anschließend an die [Fotoquellenauswahl](p7-cover-photo-source.md). Für den TV-Bildeditor ist bislang keine Richtungsaktion für das Verschieben oder Zoomen belegt. Der vorhandene Menüpunkt „Speichern“ hat einen vollständigen nativen Aktionspfad. W19-Gerätenachweise zu seiner Erreichbarkeit und zum Rückfokus stehen aus.

## Welches Fenster den Ausschnitt bearbeitet

Das Playlist-Cover übergibt seinen Fragmentbesitzer an den Fotoquellen-Controller. Auch der Social-Light-Identity-Editor benutzt diesen Controller. Die gemeinsamen Kamera- und Picker-Rückrufe `Rb.n1.d` und `Rb.m1.d` erzeugen bei passendem Ergebnis einen Intent für die eigenständige `ChoosePictureActivity`. Beide setzen `Mode=2` und `Image` sowie gegebenenfalls `titleOfPage`. Die Activity verwendet Modus 2 für den quadratischen Ausschnitt. Der Modus kann die aufrufende Playlist nicht identifizieren. Der optionale Anzeigetitel ist kein stabiler Routenschlüssel.

Das Layout `fragment_choose_picture` bindet die `PanningZoomView` an `choosepicture_zoom`; im Modus 2 wird die separate `WidthSquareView` als quadratische Maske eingeblendet. Das Layout definiert keine Fokusziele für vier Pan-Richtungen oder zwei Zoomstufen. Die Activity besitzt eine lokale AppCompat-Toolbar und ein eigenes Fenster. Die Fokusregistrierung der TV-MainActivity erfasst diesen Bildeditor nicht.

## Native Gesten und Speicheraktion

- In `PanningZoomView.onTouchEvent` ergeben sich Verschiebungen aus tatsächlichen Pointerkoordinaten. Die View verschiebt die Matrix, korrigiert die nativen Grenzen und zeichnet neu. Der Zoomlistener liest Skalierungsfaktor und Gestenmittelpunkt aus dem `ScaleGestureDetector`. Bei Gestenende kann er eine native Korrekturanimation starten.
- `setXPos`, `setYPos` und `setScaleFactor` schreiben einzelne Matrixwerte. Ihre Nutzung als Eigenschaften des `ObjectAnimator` ist im Original belegt. Die Setter allein prüfen weder Grenzen noch Bereitschaft und zeichnen nicht neu. Die Grenzkorrektur `a(boolean)` und die Ausschnittberechnung `b(Rect)` nehmen keine Richtung entgegen. Die View deklariert keine eigene Tasten- oder Accessibility-Aktion für die Bildbearbeitung.
- Die Activity aktiviert die Up-Navigation ihrer lokalen ActionBar. Die eingebundene `toolbar_actionbar` enthält die im XML fokussierbaren Textviews `main_title` und `right_text_view`. Letztere ist initial ausgeblendet. Die im XML explizit gesetzten horizontalen Fokusverweise verbinden diese beiden Textviews. Sie identifizieren weder den nativen Up-Knopf noch das Speichern.
- `BaseActivity.onCreateOptionsMenu` inflatiert die von der Activity gelieferte Ressource `activity_userprofile_edit`. Deren einziges Item, `menu_item_userprofile_save` (`0x7f0a0775`), trägt `showAsAction=always`. Die AppCompat-`ActionMenuItemView` übernimmt die ID, Sichtbarkeit und den Enabled-Zustand des tatsächlichen Menümodells. Ihr Original-Klick übergibt genau dieses Item an den Menü-Invoker.
- Der Activity-Handler prüft die Menü-ID, den abgeschlossenen Ladevorgang und einen bereits laufenden Speicherauftrag. Bei gültiger Nutzeraktion korrigiert er den Ausschnitt, liest das native Rechteck, sperrt die Crop-View und setzt das Task-Feld vor dem Start des asynchronen Speicherns. Der reguläre, nicht abgebrochene Ergebnisweg liefert `imageUri` an den Aufrufer und beendet die Activity. Eine spätere Bestätigung des Playlist-Entwurfs ist ein eigener Vorgang.

Daraus folgt derzeit keine neue Eingabebindung. Ein Editor-Patch über den gemeinsamen Modus würde auch die Profilroute erfassen. Für einen späteren gezielten Toolbar-Eingriff ist zunächst der tatsächliche D-Pad-Fokus im Crop-Fenster mit einem eigens gewählten Testbild zu beobachten. Geprüft werden müssen der sichtbare Up-/Save-Fokus, die Übergänge zwischen beiden und Back ohne Speicheraktivierung. Eine richtungsbasierte Crop-Bearbeitung erfordert zusätzlich einen belegten Original-Editierpfad. Fokusnavigation, native Fotorechte, das Lesen persönlicher Bilder und tatsächliche Persistenz wurden mit dieser Prüfung nicht ausgeführt.

## Reproduzieren

`tools/verify_picture_crop_contract.py` vergleicht drei binäre XML-Ressourcen einschließlich ihrer Variantenmenge mit der SHA-256-gepinnten Original-`base.apk`. In den ersten drei DEX-Dateien vergleicht es die nativen Editor- und Gestenklassen, die beiden Quellen-Launcher, die zugehörigen Cover-/Profilaufrufe und die lokale Menübehandlung. Beim Vergleich werden DEX-Poolindizes und absolute Datei-Adressen ausgeblendet. Register, Sprungziele, rohe Switch-Payloads und Catch-Ziele bleiben Teil des Vertrags. Für die aufgeführten Methoden müssen Signatur und vollständiger Befehlskörper vorliegen. Geerbte Eingabehandler außerhalb der geprüften Methoden und die separate Registrierung der ActivityResult-Launcher sind nicht Teil dieses Vergleichs. Die Prüfung liest ausschließlich die angegebenen privaten APKs.

```sh
python tools/test_picture_crop_contract.py
python tools/verify_picture_crop_contract.py --build-tools "$ANDROID_BUILD_TOOLS" "$STOCK_BASE_APK" "$TV_APK"
```

Drei synthetische Regressionstests prüfen unter anderem einen zusätzlich deklarierten Key-Handler, veränderte Switch-Payloads und Catch-Ziele sowie eine hinzugekommene Landscape-Layoutvariante. Die statische Prüfung wurde gegen W19 unsigned und die separat signierte W19-Datei ausgeführt. Der veröffentlichbare Bestand enthält keine Originalressourcen, Bilder oder DEX-Ausgaben.
