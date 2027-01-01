# Vigor

App Android di nutrizione e allenamento basata sugli studi scientifici, in stile gioco di ruolo pixel art.

- Diario alimentare con obiettivi che si adattano al tuo peso reale (TDEE adattivo)
- Coach giornaliero senza internet né abbonamenti: messaggio del mattino, riepilogo della domenica, varianti più dure quando l'esercizio diventa facile, adattamento allo sport del giorno prima, a orari ed esami
- Backup e ripristino di tutti i dati in un file
- Stima dei pasti da foto con il coach AI (chiave API Claude personale, opzionale)
- Programma di allenamento a corpo libero, casa e parco, con sport (es. judo) come allenamento vero
- Collegamento a Samsung Health / Galaxy Watch tramite Health Connect (sola lettura)
- Missioni, livelli, ranghi e una compagna che cresce con te

## Aggiornamenti automatici

L'app controlla questo repository:

- **Release**: l'ultima release con un file `.apk` allegato viene proposta come aggiornamento se il tag (es. `v1.1`) è più nuovo della versione installata.
- **`coach.json`**: parametri del coach e consigli extra, letti dal ramo `main` e applicati subito senza reinstallare l'app. Il file deve contenere tutti i campi.

## Build

```
./gradlew assembleRelease
```

Richiede JDK 21 e Android SDK 36. Gli aggiornamenti devono essere firmati con la stessa chiave della versione installata.
