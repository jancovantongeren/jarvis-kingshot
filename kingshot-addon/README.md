# JARVIS Kingshot Intelligence v0.4

Android-app met handmatige screenshots en live MediaProjection met lokale ML Kit OCR. OCR draait lokaal. De app voert geen spelacties uit. Selecteer in Android uitsluitend Kingshot als één app, niet het hele scherm. Android 14+ is vereist voor live modus; de beschikbaarheid van app-selectie hangt af van Android-versie en fabrikant. Android toont een blijvende melding en vraagt toestemming om het scherm te delen. Stop via die melding of in de app.

## Automatische live-synchronisatie

Koppel JARVIS eenmalig vanuit de app en meld je aan via Cloudflare Access. Tik daarna op Start live scan en accepteer het Android-schermdeelvenster. Zodra de scan loopt, herkent ML Kit tekst elke vijf seconden en stuurt de app nieuwe OCR-tekst automatisch naar de privé Worker. De scan blijft lopen totdat je hem stopt of Android hem beëindigt. Er worden geen screenshots geüpload. De laatste twintig unieke live teksten blijven lokaal en worden elke vijftien seconden gesynchroniseerd; de live kopie in KV verloopt vijftien minuten na de laatste upload. Het MCP-gereedschap `lees_scans` leest live OCR en goedgekeurde scans. Bij een verlopen Access-sessie toont Android een melding om opnieuw aan te melden.

OCR kan alle zichtbare tekst op Kingshot bevatten, waaronder chatregels of spelersnamen. Bekijk daarom de geselecteerde app en scherm voordat je toestemming geeft. De app heeft alleen leesgedrag en bestuurt Kingshot niet.
## Advies vragen

Voor live advies open je dit gesprek en vraag je bijvoorbeeld: "Analyseer mijn live Kingshot-gegevens voor Bear Hunt." JARVIS leest de recente OCR-tekst via het privé MCP-gereedschap. De live kopie kan maximaal vijftien minuten na de laatste upload beschikbaar blijven.

Voor handmatige screenshots selecteer je de afbeelding, controleer je de herkende tekst en tik je op Scan toevoegen. Kies Vraag advies aan JARVIS om een handmatige vraag te delen.

Voor privéopslag kies je Deel met JARVIS via Cloudflare. De app kopieert de selectie. Plak die na aanmelding op de importpagina en bevestig het vervangen van de cloudkopie. De MCP-functie lees_scans leest de laatste opgeslagen selectie. Lokaal wissen verwijdert alleen de gegevens op het toestel.

De Worker gebruikt de KV-binding SCANS en Cloudflare Access-doelgroep IMPORT_AUD voor /import. De hoofdapp-doelgroep MCP_AUD beschermt /mcp, /connect, /session en /live. Alleen de eigenaar krijgt toegang. De app bewaart de Access-sessie versleuteld met Android Keystore.


Build: behoud de werkende GitHub Actions workflow, Java 17, SDK 35 en Gradle 8.9. Download de nieuwe debug APK uit de Actions-artifact. Omdat GitHub-runners een nieuwe debug signing key kunnen genereren, kan Android een update weigeren: bewaar eerst via JSON delen een kopie van je goedgekeurde scans buiten de app. Controleer die kopie. Concepten worden niet geëxporteerd. Gebruik JSON terugzetten om de export weer toe te voegen.

Controleer Kingshot-spelvoorwaarden voor schermherkenning. Er is geen uitgeverstoestemming bevestigd.
