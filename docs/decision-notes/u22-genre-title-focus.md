# Suchraster · native Titelabdunkelung

Ergänzt NAV-126 für das Genre-Raster. `search_landing_tile` enthält neben `search_landing_tile_image` (`0x7f0a097c`) das direkte Kind `search_landing_tile_title` (`0x7f0a097d`) mit expliziter, nicht zustandsgebundener Textfarbe `color/white`. `q8.kc` bindet beide Kinder separat, `q8.lc.l()` befüllt den Titel über den nativen Textsetter. Das geprüfte Original-Layout enthält keine Status-Badges.

`SearchLandingOwner` dämpft bei Fokus auf einer anderen Kachel sowohl das Artwork als auch den RGB-Wert des vorhandenen Titels auf Faktor 0,8. Die Deckkraft bleibt erhalten. Die Bindung stellt beim Verlassen den ursprünglichen `ColorStateList` wieder her, sofern ihre eigene Farbe noch gesetzt ist. Neue native Farben und zustandsgebundene Farbvarianten bleiben geschützt. Die native Kachelfokussierung, 107-%-Skalierung, Header-/Grid-Grenzen und Scrollplanung verwenden die bestehenden Pfade.

Die Titelidentität ist statisch in Ressourcen und integriertem U21-DEX belegt. `GenreTileTitleColorTest` prüft native Weißwerte, Teiltransparenz und Rücksetzung des Farboperators. Dynamischer Bild- und Gerätebeleg stehen aus.
