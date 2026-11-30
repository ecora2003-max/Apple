# P6 · Tatsächlicher Holder der Lyrics-Auswahl

W17 und W18, Apple Music 7.0.0/1614. Ergänzt [NAV-100 und den Dialogvertrag](p6-lyrics-share-next.md). Der Nachweis betrifft den ursprünglichen Picker `q8.w5.g0`, seine angewandte Liste und den Originalklick.

| Schritt | Geprüfter Vertrag |
| --- | --- |
| Quelle | `ShareLyricsActionSheetFragment.onCreateView` bindet bei PC `0x175` den gerade erzeugten Controller an genau den Lyrics-Recycler. Das Feld `V` erhält dieselbe Controller-Instanz. |
| Modell | `ShareLyricsEpoxyController.buildModels` bildet aus Song-Adam-ID und `getLineId()` über `b1.N` den Epoxy-Schlüssel. Die separate Auswahl kommt aus dem nativen Set. `b1.k` enthält den Binder mit Controller und nativer Zeile. Die einzelnen IDs müssen beim Producer oder aus gesicherter gleichwertiger Quelle erfasst werden. Ein Hash allein erlaubt keine sichere Rekonstruktion. |
| Angewandte Liste | `e.b(generation,list)` veröffentlicht bei akzeptierter Generation die unveränderliche Listenansicht in `e.f`. `s.x()` gibt sie zurück. `f.y(index)` liest genau das Modell an diesem Index. Die Position einer TTML-Zeile vor der Anwendung durch den Adapter genügt nicht. |
| Ursprünglicher Binder | `K.t` ruft bei `0x58` den Postbind des Modells auf. `b1.a` delegiert an `ShareLyricsEpoxyController$a.onModelBound`. Diese Methode installiert `m` auf der echten `yc.c0`-Karte. Zu diesem Zeitpunkt kann `K.u` noch den vorherigen Holderinhalt enthalten. |
| Später Controller-Callback | Nach Rückkehr vom Modellbinder schreibt `K.t` bei `0x5b` das Modell nach `K.u`. `f.A` kehrt vom Aufruf `K.t` bei `0x3b` zurück und ruft auf dem Controlleradapter bei `0x9f` den öffentlichen virtuellen `r.onModelBound(holder,model,index,previous)` auf. Dessen Basismethode ist leer. Der Controller-Callback ist der geeignete spätere Ort, um eine Holderzuordnung zu erfassen. Ein angehängter, fokussierter Karten-View folgt aus diesem Callback noch nicht. |
| Klick | Der Original-Listener `m.onClick` nimmt seine native Zeilen-ID aus dem beim Bind erfassten Objekt und den Auswahlparameter aus `yc.g0`. Bei PC `0x16` geht der Aufruf an die native Auswahloperation; die Originalmetrik folgt. Fokussieren darf diesen Klick niemals simulieren. |

Die generierte Methode `b1.equals` unterscheidet für `k` ausschließlich „vorhanden“ und „nicht vorhanden“. Zwei Modelle können trotz unterschiedlicher Binder und nativer Objektinstanzen gleich sein. Ein D-Pad-Owner darf daher eine gleichwertig aussehende, neu angewandte Zeile nicht allein über `equals` mit dem tatsächlich gebundenen Listener gleichsetzen. Reine Objektidentität mit dem neuen Listenmodell ist ein sicherer Ablehnungsgrund bei Abweichung, kann aber weiterhin gültige, unverändert gebliebene Holder ausschließen.

Für einen produktiven OK-Pfad müssen Original-Bindung, eindeutige Song-/Zeilenidentität, aktiver Dialog, genaue Recycler-/Adapterinstanz, aktueller Index sowie der Fokus auf derselben Karte am Tastendruck und beim Loslassen übereinstimmen. Modellgeneration, Rebind, Fokusverlust und Fensterwechsel müssen den bereits begonnenen Druck entwerten. Ein lokaler Tastatur-Listener allein kann die Freigabe der Taste bei inzwischen gewechseltem Fokus nicht koordinieren. Solange dies auf Dialogebene nicht zusammengeführt ist, bleibt die Zustellung beim Original. Auch eine spätere Zeilenbindung begründet keine Kanten zu Plattform- oder Share-Zielen.

Reproduktion mit den privaten `classes.dex` und `classes2.dex` desselben APK-Builds:

```sh
python3 -B tools/verify_lyrics_share_line_contract.py --build-tools "$ANDROID_BUILD_TOOLS" "$FRAMEWORK_DEX" "$ROWS_DEX"
python3 -B tools/test_lyrics_share_line_contract.py
```

Der Prüfer vergleicht 13 methodenspezifische DEX-Fingerabdrücke. Für die vollständige Fragmentmethode berücksichtigt er ausschließlich die exakt bekannte W18-Window-Bridge bei PC `0x244` und übersetzt die Sprungadressen zurück. Dadurch wird unter anderem das Null-Binding-Ziel von PC `0x171` von `0x26b` auf `0x268` zurückgeführt. Alle 321 ursprünglichen Instruktionen der Methode stimmen dann für W17 und W18 überein. Die synthetischen Gegenproben decken vertauschte Holder-Veröffentlichung und Callback, geänderten Listener, fehlende Instruktion, verschobene Instruktionspositionen und unabhängige Änderungen außerhalb eines Testabschnitts ab. Eine zusätzliche Gegenprobe unterscheidet die exakte W18-Einfügung von einer fremden Bridge, einem Sprung in die Einfügung und einem falsch verlegten Sprungziel. Ein erfolgreicher DEX-Nachweis belegt keine tatsächliche Eingabe oder Geräteabnahme.
