# P6 · Originales Untertitelmenü im Vollbildvideo

**Geltung:** Apple Music 7.0.0 / 1614, Soll § 8.5. Ergänzt den Dialog-Owner für Audiosprache und Untertitelsprache.

- Der Owner registriert ausschließlich das tatsächliche `player2.s`-Array mit den Originaleinträgen Ein, Aus und Sprache. Das Original fügt Stil nur hinzu, wenn Android `CAPTIONING_SETTINGS` auflösen kann. Der Fokus folgt der Reihenfolge des Originalarrays, unabhängig vom nativen Auswahlzustand.
- `PatchVideoSubtitleSettings` bindet ausschließlich den ursprünglichen Modifier und `Ra.d0`-Callback in `player2.s.invoke`. `Aa.p` ruft für Ein/Aus den vorhandenen Untertitelpfad `ja.l.c` auf und wechselt für Sprache die native Menü-ID. Stil führt mit den vorhandenen Intent-Argumenten in die Android-Untertiteleinstellungen. Der TV-Owner greift dort nicht ein.
- Statische Prüfung vergleicht die beiden Einfügungen bei `0x96` und `0x9a` sowie sämtliche unveränderten ursprünglichen Instruktionen, Verzweigungen und Methoden. JVM prüft Originalreihenfolge, optionale Stilzeile und Menütrennung. Sichtbare Auswahl, tatsächliche Untertitel und Rückkehr aus den Android-Einstellungen benötigen Geräteabnahme.
- Der gemeinsame Material3-Hook merkt Dialogkandidaten pro originalem Decor-Objekt. Erst eine gezeichnete, verifizierte Originalzeile derselben Compose- und Fensterinstanz installiert den Tastenlistener. Ein weiteres Material3-Fenster kann die Bindung des bestehenden Video-Dialogs dadurch nicht ablösen. Beim Detach werden ausschließlich der eigene Listener und die zugehörigen Controls entfernt.
