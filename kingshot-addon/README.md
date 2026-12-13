# JARVIS Kingshot Intelligence v0.3

Android prototype: handmatige screenshots en live MediaProjection met lokale ML Kit OCR. OCR draait lokaal. De app voert geen spelacties uit. Selecteer in Android uitsluitend Kingshot als één app, niet het hele scherm. Android 14+ is vereist voor live modus; de beschikbaarheid van app-selectie hangt af van Android-versie en fabrikant. Stop via de melding of in de app. De sessie stopt automatisch na tien minuten. Concepten (max. 20 verschillende teksten per lokale buffer) worden lokaal opgeslagen; controleer en categoriseer elk concept voor JSON-export. Handmatige screenshots blijven beschikbaar. Wis lokale gegevens via de app.
## Advies vragen

Selecteer na Scan toevoegen de knop Vraag advies aan JARVIS. Kies goedgekeurde scans en een vraag. Deel de tekst via ChatGPT of kopieer hem naar een gesprek. Controleer en verstuur het bericht zelf.

Voor privéopslag kies je Deel met JARVIS via Cloudflare. De app kopieert de selectie. Plak die na aanmelding op de importpagina en bevestig het vervangen van de cloudkopie. De MCP-functie lees_scans leest de laatste opgeslagen selectie. Lokaal wissen verwijdert alleen de gegevens op het toestel.

De Worker gebruikt de KV-binding SCANS en aparte Cloudflare Access-doelgroepen IMPORT_AUD voor /import en MCP_AUD voor /mcp. Alleen de eigenaar krijgt toegang. De plugin gebruikt OAuth via Cloudflare Access.


Build: behoud de werkende GitHub Actions workflow, Java 17, SDK 35 en Gradle 8.9. Download de nieuwe debug APK uit de Actions-artifact. Omdat GitHub-runners een nieuwe debug signing key kunnen genereren, kan Android een update weigeren: bewaar eerst via JSON delen een kopie van je goedgekeurde scans buiten de app. Controleer die kopie. Concepten worden niet geëxporteerd. Gebruik JSON terugzetten om de export weer toe te voegen.

Controleer Kingshot-spelvoorwaarden voor schermherkenning. Er is geen uitgeverstoestemming bevestigd.
