# P7 · Titelfeld im regulären Playlist-Editor

Spezifikation §§4.1, 9 und 10.3, NAV-003, NAV-046 und NAV-065. Der Create-Pfad in `MainActivity` verwendet `PlaylistEditFragment`. `W0.invoke` liefert `b9.b` mit Variante 2 und derselben Fragmentinstanz an `PlaylistEditFragment.v1` und `w7.w.c`. Die gepinnte Bindung fügt der ursprünglichen Titelfeld-Komponente einen Compose-Fokus für die Fernbedienung hinzu. Deren graue Form sitzt direkt im Modifier der Komponente. Der Entry ist der native Titelbereich. Richtungen an dessen Grenzen werden an die weiterhin vorhandenen Originalcontrols übergeben. Dabei gelten bestätigter Fokus, derselbe sichtbare Fragment-/View-Lifecycle und TV-/Accessibility-Gates.

OK auf bestätigtem Titel startet die echte Eingabe. Der Bindungspunkt vor `b0.J.b` in `Wb.n.invoke` prüft den konkreten `w7.o`-Wrapper seines Originalcallbacks. Er begrenzt die Freigabe der nativen Eingabekomponente während der TV-Navigation. Sobald der gleiche Renderer die Eingabe freigegeben hat, fordert ein zweiter Compose-Requester den ursprünglichen Textfokus an. Die native Compose-Textkette übernimmt Cursor, IME und die ursprüngliche Titeländerung. Echte IME-Sichtbarkeit beziehungsweise ein begrenzter Öffnungsversuch steuern die Rückkehr. Der Original-Back-Handler erhält nur eine vorgelagerte Abfrage für den noch aktiven Eingabemodus ohne sichtbare Tastatur. Die ursprünglichen ViewModel-, Validierungs-, Speicher- und Verwerfungsabläufe bleiben maßgeblich.

Der modale `DialogHostFragment` verwendet ein separates Eingabefenster und ist in diesem Slice nicht angebunden. Beschreibung, Cover, Musikauswahl, Toolbar, Titelliste und Umordnen wurden durch diesen Titel-Slice nicht registriert. Private Laufzeit- und Sichtprüfung für initialen Feldfokus, Einzeldruck, native Eingabe, IME/Back, Fenster-/Fragmentwechsel und die bevorzugte graue Darstellung stehen aus.

## Prüfung

- `bash tools/test-navigation.sh` und `bash tools/check-navigation-android.sh "$ANDROID_JAR" "$ANDROID_BUILD_TOOLS"`.
- `PatchPlaylistTitleOwner title` nach der bisherigen letzten `classes2.dex`-Stufe und `PatchPlaylistTitleOwner editor` nach der bisherigen letzten `classes3.dex`-Stufe. `verify_playlist_title_owner` und `verify_playlist_title_editor` prüfen die exakten Einhängepunkte und den unveränderten verbleibenden DEX-Code mit ursprünglichen Sprungzielen.
