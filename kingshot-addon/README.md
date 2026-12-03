# JARVIS Kingshot Intelligence v0.1
Prototype, niet gebouwd of getest. Importeert handmatig gemaakte screenshots, herkent Latijnse tekst lokaal met gebundelde ML Kit, laat correcties toe en deelt JSON via Android. Geen internetpermissie, geen game-integratie, geen automatische acties. Scans bestaan alleen in het geheugen van de huidige Activity; deel vóór afsluiten of draaien van het scherm. Geen automatische veldextractie of live schermopname in deze versie. Controleer de spelvoorwaarden voordat je de app gebruikt.

## Bouwen
Open deze map in Android Studio met JDK 17, Android SDK 35 en Gradle 8.9 (lokale installatie; wrapper niet meegeleverd). Synchroniseer Gradle en kies Build APK(s), of voer `gradle assembleDebug` uit. APK verwacht in app/build/outputs/apk/debug/app-debug.apk. Installeer uitsluitend een zelfgebouwde APK uit vertrouwde bron.

## Gebruik
Maak een screenshot in Kingshot, open JARVIS, selecteer categorie en screenshot, controleer tekst, voeg scan toe. Herhaal en deel JSON naar ChatGPT of een tekstbestand. Geen wachtwoord nodig. Herkende tekst kan fouten bevatten; controleer cijfers altijd.
