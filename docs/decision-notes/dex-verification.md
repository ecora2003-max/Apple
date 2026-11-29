# DEX-Verifikation der ersten nativen Seiten-Owner

Stand 29.11.2026, Arbeitsbasis Apple Music 7.0.0 / 1614, ARMv7.

## Reihenfolge und Verträge

- `PatchNavigationDispatch.java` und `verify_dispatch` prüfen den Eingabepräfix in `classes.dex` vor dem Compose-Patch. `PatchLibraryRefresh.java` und `verify_patched_call` prüfen den Refresh-Aufruf in `classes2.dex` vor dem Compose-Patch. `PatchComposeTopOwner.java` akzeptiert ausschließlich die beiden geprüften Zwischenstände.
- `verify_compose_owner(build_tools, original1, patched1, original2, patched2)` identifiziert fünf Methoden über Klasse, Name und vollständigen Deskriptor. Es vergleicht Zugriff, Register, Eingänge, maximale Aufrufargumente und die Abwesenheit von Ausnahmebereichen. Der Verifier prüft alle sechs Hook-Aufrufe einschließlich Register, Rückgaberegister und ggf. `check-cast`. Er vergleicht jede ursprüngliche Instruktion samt auf ursprüngliche DEX-Code-Units zurückgerechneten Sprungzielen. Keiner der originalen Sprünge zielt auf einen Einfügepunkt. Ein Sprung in neu eingefügte Instruktionen wird abgewiesen.
- `verify_owner` prüft in `classes3.dex` das Such-`attach` nach `setController` bei `0x49` und `detach` am ursprünglichen Beginn von `onDestroyView`. Die beiden Nullzweige `0x3c`/`0x40` führen im Patch zum ursprünglichen Nachfolger bei `0x4c`; mit `attach` bei `0x49` umgehen sie die neuen Instruktionen. Beide Methoden haben keine Exception-Handler.
- Der Vergleich der normalisierten Disassemblierung erfasst auch vorherige Hooks und den unveränderten Atmos-Aufruf. Das DEX-Layout und Referenzindizes können sich bei der Serialisierung verschieben. Die Debug-Metadaten der Zielmethoden sind von der Gleichheitsprüfung ausgenommen. Der Build prüft DEX-Header einschließlich SHA-1 und Adler-32 sowie die exakten ZIP-Payload-Hashes und das 16-KiB-Alignment. Die 25 ARMv7-Bibliotheken behalten ihre ursprünglichen Bytes.

## Reproduktionswerte

| DEX | SHA-256 unmittelbar vor dem jeweiligen Owner-Patch | SHA-256 des geprüften Owner-Patches |
|---|---|---|
| `classes.dex` nach TV-Eingabepräfix | `f0cb686a42984083475f243aea1693e76b19fae5102aa440173396b83c207b1b` | `67d9a1f38a7d5223dcfc58f86c48da1e08d6486060bd4e6c9b914f9f4ee82788` |
| `classes2.dex` nach Mediathek-Refresh | `a04cceab189f20021c048577c45cc700a78a1844cf5e33568b30a6c427e54f18` | `8509dbdf1e020970b7cdc2d23887d14a41c5f2411565c14f26b95227ae5b6aa1` |
| `classes3.dex` nach Atmos-Patch | `3db9d6910041c0feccfeef32dec84fcc94a2e424aadd63a9f813ac09ef1189df` | `0ba8615c3c8dad34ad0b47bf56de99d3a50b8be7a6f098747cc85e4a03a5fde0` |

`dexdump` aus den Android Build Tools 35 las die gepatchten und ursprünglichen DEX-Dateien erfolgreich. Beide Verifier akzeptierten ihre geprüften Patchpaare. Die unveränderten Eingaben wurden als Negativkontrollen wegen fehlender Hooks abgewiesen. Eine frühe Such-DEX-Variante scheiterte, weil ihre Nullzweige in `attach` sprangen. Der separat gelesene Atmos-MIME-Verweis war in der gepatchten Such-DEX weiterhin `audio/eac3`.

Die Prüfung ist statisch. ART-Verifikation bei Installation, echte Compose-Rekomposition, Fokus, Suche/IME, Wiedergabe und Atmos-Ausgabe bleiben für den Gerätetest offen.
