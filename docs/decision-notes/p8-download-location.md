# P8 · Speicherort für Downloads

Der gepinnte `DownloadLocationSettingsFragment.PageContent` meldet seine originale Liste direkt vor `Rb.m2.a`. Der vorhandene Settings-Owner nutzt die tatsächlichen verfügbaren Zeilen und den nativen LazyColumn-Index. Die Aktionen für App-Speicher und SD-Karte teilen dieselbe Callback-Klasse. Ihre stabilen Fokus-IDs stammen daher aus dem jeweiligen Original-Enum im exakten `Ra.f`-Callback für das `DownloadLocationSettingsViewModel`. Mehrdeutige oder unbekannte Bindungen ergeben eine native Navigationsgrenze.

Native Zeilenauswahl, Verfügbarkeitsstatus, Verzeichnisauswahl, Bestätigungen und tatsächlicher Dateitransfer bleiben am Original. Das Fokussieren löst keine Datenänderung aus. Bezug zu NAV-047 und Spezifikation §10.2, F05 und M02. Laufzeitprüfungen für Geräte mit und ohne gültigen externen Speicher sowie Fortschrittsdialog und TV-Rückkehr stehen aus.

JVM-Suite, Android-SDK-Kompilierung und D8 für API 30 bestanden. Der gepinnte Patch und `verify_download_location_preference_owner` bestätigten die einzelne Einfügung und den unveränderten übrigen Bytecode in Wave 11 `classes3.dex` nach dem Playback-Settings-Patch. Der ursprüngliche `Ra.f`-Pfad zu `onLocationSelected` wurde statisch verfolgt.
