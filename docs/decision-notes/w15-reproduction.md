# Vollständiger W15-Reproduktionsvergleich

Der vollständige Baseline-Neuaufbau verwendete exakt den eingefrorenen W15-Quellbaum aus Commit `96c1768dc7d4efa6dadda726dc2026f2f494a64f` (427 verifizierte tracked Dateien) und dieselbe gepinnte private Atmos-APKM. Der exklusive Integrations-Lock, der 650-MiB-Platzguard und ein 25-min-Zeitlimit waren aktiv. Der Lauf beendete sich erfolgreich nach rund 23 min 54 s (Logspanne), vor dem Guard; das temporäre Arbeitsverzeichnis wurde freigegeben.

| Nachweis | Beobachtung |
| --- | --- |
| Stufen und Companion | 82 DEX-Arbeitsdateien, alle eingebauten Native-Verifier, SDK/D8, 194 exakte Bridge-Deskriptoren |
| W15 Referenz unsigniert | SHA-256 `17244c93c36b208e50e48cefb6bc6f3d6b4ad4ac733464c924d6ea48957e3160` |
| W15 Neuaufbau unsigniert | SHA-256 `6dd5626caba9458bf88f5b87733937bc2628859903d8b4bfeb70a8d7dd9067f0` |
| Beide Archive | 94.399.526 Bytes; 6.436 eindeutige Eintragsnamen in identischer Reihenfolge; Uncompressed SHA-256 aller Einträge identisch |
| DEX/ARMv7 | Alle fünf DEX-Payloads und alle 25 ARMv7-Libraries byteidentisch |
| Archiv | Gleiches Kompressionsverfahren, komprimierte Größen und 16-KiB-Alignment für beide Dateien; ZIP-Integrität bestätigt |
| Raw byte diff | Genau sechs unterschiedliche Bytes, ausschließlich DOS-Zeitstempelfelder des selbst erzeugten `classes5.dex` im lokalen und zentralen ZIP-Header |

Damit ist die inhaltliche Reproduzierbarkeit der W15-Payloads vollständig nachgewiesen. Der Gesamtdatei-Hash ist nicht identisch; der belegte Unterschied wird separat durch eine spätere deterministische Metadatenregel adressiert. Kein Emulatorlauf, keine visuelle App-Abnahme und kein Philips-/Atmos-Ausgabenachweis durch diesen Build. Die privaten APKs und Rohvergleichsdateien bleiben geschützt.
