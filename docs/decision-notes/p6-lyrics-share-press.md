# P6 · Tastendruck auf eine Lyrics-Auswahlzeile

**W17/W18, Apple Music 7.0.0/1614.** Der [Holdervertrag](p6-lyrics-share-holder.md) legt die Reihenfolge von Listenanwendung, Modellbinder, Holder-Veröffentlichung und Controller-Callback fest. Der zusätzliche JVM-Test bildet die notwendigen Bedingungen für einen künftigen Zeilenklick ab. Er liegt vollständig unter `src/test`.

## Statisch identifizierte Bindestellen

| Zeitpunkt | Beobachtung an den privaten DEX-Dateien |
| --- | --- |
| Modell erzeugt | Unmittelbar nach `b1.N` bei PC `0x195` in `ShareLyricsEpoxyController.buildModels` sind Controller (`v0`), Modell (`v2`), Song-Adam-ID als String (`v3`), native Zeilen-ID (`v4`) und das native Zeilenobjekt (`v8`) gleichzeitig verfügbar. Die beiden Zustandsfelder werden erst danach geschrieben. |
| Zustände gesetzt | Das Ergebnis der Auswahlprüfung geht bei `0x1bf` nach `b1.L`. Das Ergebnis des Längenvergleichs geht bei `0x1cb` nach `b1.H`. Voll- und Teilbindung übertragen H über BR 204 nach `yc.g0` und L über BR 253 nach `yc.h0`. Ein negatives Längenergebnis allein reicht nicht für eine Entscheidung, ob das Original eine Zeile abwählen darf. |
| Listener installiert | Im Erfolgszweig von `ShareLyricsEpoxyController$a.onModelBound` installiert der Aufruf bei `0x1f` den neuen Listener `m` auf der gebundenen `yc.c0`-Karte. Unmittelbar danach bezeichnen `v0`, `v1`, `v2` die Karte, das Binding und den gerade installierten Listener. Die Erfassung müsste an diesem Erfolgszweig erfolgen. Die bedingten Rücksprünge teilen sich den Methodenabschluss. |
| Holder veröffentlicht | Erst der spätere virtuelle Controller-Callback aus `f.A` bei `0x9f` kann Modell, bereits geschriebenes `K.u`, Holder und konkrete Listenerinstallation zusammenführen. Ein erneuter Callback und jede neue Listenerinstallation bilden jeweils eine neue Bindung, auch wenn dieselben Objekte wiederkehren. |
| Originalklick | `m.onClick` liest die ID des gebundenen nativen Zeilenobjekts und die aktuelle Längeignung aus `m.c.g0`. Seine ursprüngliche Auswahlprüfung und Metrik gehören zusammen. Der Test verwendet einen Zähler als Stellvertreter. |

Das Modell prüft die rohe Song-/Zeilenidentität, die konkrete Listener- und Modellinstanz, das tatsächlich angewandte Listenelement und den dazugehörigen Holder. Ein neues, per `equals` gleiches Modell hat keine gesicherte Zuordnung zum alten Listener. Bei mehrfach besetztem Song-/Zeilenschlüssel bleibt die Aktion ebenfalls beim Original. Die synthetische Liste enthält Provenienzdatensätze für bekannte Zeilen. In der App müsste die Zuordnung zum rohen angewandten Modell nach Objektidentität erfolgen.

Der Hosttest modelliert einen Druck im Dialogfenster. Die Freigabe muss dasselbe Gerät, dieselbe Eingabequelle, Taste und Down-Zeit tragen. Vor der simulierten Aktion werden Fokus, Generation, Index, Holder, Listener und beide unabhängigen Bindungsflags erneut geprüft. Claim und Handlerzustand werden vor dem Aufruf freigegeben. Bereits beanspruchte Wiederholungen und eine passende Freigabe im selben Fenster werden nach einer Entwertung noch konsumiert. Fremde Fenster, Back und isolierte Freigaben behalten ihre eigene Zustellung. Ein Fokusverlust mit unmittelbar anschließender Rückkehr erfordert eine beobachtete Entwertung zwischen den beiden Ereignissen.

Die Lyrics-Factory `onCreateDialog` gibt bei PC `0x20` die zuvor angelegte Instanz von `common.actionsheet.v` zurück. Der bestehende [Fenstervertrag](p8-modals.md) pinnt für diese Dialogklasse den geerbten finalen AppCompat-Dispatch bis zu `android.app.Dialog.dispatchKeyEvent`. Die geprüfte Lyrics-Fragmentklasse setzt selbst keinen Dialog-Key-Listener. Damit ist ein konkreter dialogeigener Eingabeeinstieg bekannt.

**Offene Integration.** Der Test spezifiziert je Dialogfenster höchstens eine gleichzeitig beanspruchte Sequenz. Die tatsächliche Geräte-/Quellenfreigabe, Long-Click-Behandlung, Eingabemethode, aktive Touch Exploration und Zustellung bei überlappenden oder unterbrochenen Sequenzen müssen vor einem produktiven Hook am Original geklärt werden. Ebenso offen sind die durchgängige Beobachtung kurzer Fokus-/Fensterwechsel, der Abbau bzw. Wechsel der Adaptergeneration, die konfliktfreie Weiterleitung zum bestehenden Dialog-Key-Handler und die tatsächliche Auslösung genau eines Kartenklicks. Ein produktiver Hook, eine D-Pad-Abnahme und Übergänge zu Share-Zielen gehören nicht zum Ergebnis dieses Tests.

Hosttest:
```sh
bash tools/test-navigation.sh
```
