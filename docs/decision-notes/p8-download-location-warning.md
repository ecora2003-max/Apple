# P8 · Originalhinweis für laufende Downloads

Unter der ursprünglichen Bedingung „Download läuft“ zeigt `DownloadLocationSettingsFragment.PageContent` einen eigenen Compose-Dialog. Der bestehende Fenstereinstieg erkennt diesen Hinweis anhand der exakten Dismiss-Closure. Die separat bestätigte native TextButton-Closure `settings2.fragment.x` ist die einzige Aktion. Sie verweist wie Back auf `DownloadLocationSettingsViewModel.onDownloadInProgressDialogDismissed`.

Der vorhandene modale Host hält den markierten Ursprung fest. Beim erstmaligen tatsächlichen TV-Fensterfokus fordert der Owner den Fokus auf die vorhandene Bestätigung an. OK, Back, der ursprüngliche Schutz bei laufenden Downloads und alle Speicheraktionen folgen weiterhin dem Original. Die einzelne Aktion braucht keine zusätzlichen Pfeilkanten.

Für die Bindung genügen die bestehenden, bereits verifizierten Fenster- und TextButton-Einfügungen. JVM-Suite und Android SDK/D8 API 30 bestanden. Die native Bedingung, der Dialog und sein Rückkehrfokus sind ohne reale Download- und Speicherzustände auf TV nur statisch belegt. Bezug zu §10.1–10.2 und M01/M07.
