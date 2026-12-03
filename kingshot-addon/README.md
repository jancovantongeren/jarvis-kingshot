# JARVIS Kingshot Intelligence v0.2

Android prototype: handmatige screenshots en live MediaProjection met lokale ML Kit OCR. Geen netwerk, geen spelacties, geen interne speldata. Selecteer in Android uitsluitend Kingshot als één app, niet het hele scherm. Android 14+ is vereist voor live modus; de beschikbaarheid van app-selectie hangt af van Android-versie en fabrikant. Stop via de melding of in de app. De sessie stopt automatisch na tien minuten. Concepten (max. 20 verschillende teksten per lokale buffer) worden lokaal opgeslagen; controleer en categoriseer elk concept voor JSON-export. Handmatige screenshots blijven beschikbaar. Wis lokale gegevens via de app. Geen cloudsync.

Build: behoud de werkende GitHub Actions workflow, Java 17, SDK 35 en Gradle 8.9. Download de nieuwe debug APK uit de Actions-artifact. Omdat GitHub-runners een nieuwe debug signing key kunnen genereren, kan Android een update weigeren: exporteer bestaande scans eerst, verwijder v0.1 uitsluitend indien nodig, installeer v0.2. Geen APK of praktijktest inbegrepen in deze broncode-update.

Controleer Kingshot-spelvoorwaarden voor schermherkenning. Er is geen uitgeverstoestemming bevestigd.
