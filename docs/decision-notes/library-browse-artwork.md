# Fokusdarstellung in Mediathek-Unterseiten

Das Philips-Foto zeigt runde Künstlerbilder mit jeweils eigener Beschriftung. Der native Renderer setzt die Bildform. Die bestehende TV-Bindung skaliert bereits den vollständigen Artikel-Holder auf 1,07 und nimmt dabei Bild, Text und native Marker zusammen mit. Dadurch bleibt die Schrift am zugehörigen Bild und behält ihre native Größe relativ zum Bild, Zeilenanzahl und Ellipse. Die alte Darstellung setzte keine eigene Zeichenhöhe. Bei überlappenden flachen Grid-Haltern konnte deshalb der später gezeichnete Nachbar vor dem fokussierten Rand erscheinen.

## Abgrenzung

Es gilt der geprüfte Top-Library-Browse-Vertrag für Playlists, Künstler:innen, Alben, Titel und TV & Filme im normalen LibraryDetailsPageFragment. Dieser Darstellungszusatz erfordert außerdem einen einspaltig belegten Medienplatz im mehrspaltigen Grid, den zugehörigen skalaren Z6.d$b-Holder als direktes Kind des tatsächlichen Recyclers und eine der beiden nachgewiesenen Original-Bildbindungen. Die Native-Listenzeile etwa für Titel hat ihren eigenen Renderer. Quelladapter, die denselben Z6.d-Mechanismus unter einem anderen Fragment verwenden (etwa Charts), qualifizieren sich durch das Teilen des Adapters allein nicht.

## Native Bindung

U22: Z6.d.n fragt die Original-Layoutauswahl ab und speichert das ViewDataBinding unter Holder.u. Recycler-Item und ViewDataBinding.d weisen auf denselben Originalroot. LibraryDetailsPageFragment.B1 installiert den Grid-Selektor i9.a, der für weitere Typen an kc.g weitergibt. Die BinderMapper-Abbildung und beide Konstruktoren bestätigen:

| Originallayout | Konkretes Binding | Tatsächliches Hauptbild |
| --- | --- | --- |
| grid_a_c | q8.O5 | XML binding_1, transition_artwork 0x7f0a0b17, vererbt als q8.N5.b0 |
| grid_b | q8.P5 | XML binding_1, ohne eigene numerische View-ID, q8.P5.b0 |

Beide b0-Felder sind öffentliche feste Referenzen auf com.apple.android.music.common.CustomImageView. Die früheren IDs image und image_view ergeben in diesen beiden Familien kein Primärbild. LibraryGridMedia prüft Holder, Bindingklasse und identischen Root direkt. Medien-, Beschriftungs-, Badge- und Monogrammansichten werden nicht anhand ihrer Reihenfolge erraten.

Nur eine aktiv fokussierte, flache Rasterkarte erhält einen physischen Pixel translationZ über den ebenfalls flachen Geschwistern. Fokusverlust, Wechsel des Zieltyps, Detach und Recycling geben diese eigene Änderung zurück. Bereits vorhandene Elevation, Translation und zwischenzeitliche native Änderungen werden respektiert. Es gibt keinen Eingriff in Clip, Zeichenmaske, Outline oder Hit-Target. Die stärkere Dimmung (vorläufiger Faktor 0,65) filtert ausschließlich die RGB-Kanäle des konkret gebundenen Primärbilds. Bildalpha, die Originalrundung sowie separate Texte und Statusanzeigen bleiben eigenständig. Ein nativer Bildtint oder fremder Drawable-Filter hat Vorrang. Monogramm-Platzhalter und andere Bild-Overlays behalten ihre Originaldarstellung.

Der JVM-Test prüft Z-Übergabe und Freigabe bei Fokusverlust, Wiederverwendung und externem Eingriff. Die Original-Datenverträge wurden am authentifizierten U22-DEX und an den zugehörigen binären XML-Ressourcen geprüft. SDK 35 und D8 API 30 bestanden. Ob die skalierte Schrift und der vorläufige Bildkontrast bei langen Namen am tatsächlichen Philips aus Sitzabstand ausreichen, benötigt eine Geräteprüfung. Das Foto belegt die ursprüngliche Darstellung.

U22 unterscheidet innerhalb des Details-Fragments erkennbar zwischen Grid- und Listenkonfiguration. Künstler:innen und Playlists fragen die native Tablet-Konfiguration ab. Alben gehen in die Grid-Konfiguration, Titel in die Listenkonfiguration. Bei TV & Filme entscheidet der aktuell verwendete Inhaltstyp zusätzlich über den tatsächlichen Holder. Eigene Folgeansichten wie Staffel- und Episodenlisten erfüllen die Scope-Prüfung nicht automatisch. Eine separate Hostprobe des unveränderten Lookup-Codes akzeptierte beide Original-Bindingformen mit passendem Root und lehnte fremden Root, anderen Bildtyp, unbekannten Binder und fremden Holder ab.
