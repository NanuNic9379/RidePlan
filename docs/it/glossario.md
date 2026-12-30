---
title: Glossario
lang: it
---

# Glossario

Le parole di questo manuale e dell'app. Tra parentesi il termine usato nelle pagine in inglese.
Decisioni di architettura e lacune note sono nei [riferimenti in inglese](../handbook/reference.md).

| Termine | Significato |
|---|---|
| Area (*area*) | Un'unità pubblicata di dati stradali (per esempio Italia, Alpi), con la sua build, la sua Release e il suo `cells.json`. |
| Cella (*cell*) | Un quadrato di 1 grado (circa 100 km) di dati stradali. L'app scarica solo le celle intorno a un giro. |
| Pacchetto (*pack*) | Un file di tile di Valhalla dentro un insieme di celle. |
| `cells.json` | Il manifest di un'area: versione di Valhalla, identificativo della build, celle e pacchetti. |
| Valhalla | Motore di calcolo dei percorsi open source, eseguito sul telefono con il profilo per moto. |
| MapLibre | Motore di visualizzazione della mappa open source; salva anche le mappe offline dei giri. |
| OpenFreeMap | Servizio gratuito di tile vettoriali usato per la mappa. |
| Mappa del giro (*ride map*) | La mappa offline temporanea di un tratto della strada, scaricata durante la navigazione. |
| Tratto (*stretch*) | Circa 40 km del percorso calcolato: l'unità scaricata in background durante la navigazione. |
| Modalità di guida (*riding mode*) | Veloce, Equilibrato, Curve o Touring: un tocco imposta tutte le opzioni del percorso. |
| Zona privata (*private zone*) | Un cerchio intorno a un luogo (casa, garage) tolto da tutto ciò che condividi. |
| Tipo di tappa (*stop kind*) | Quanto conta il punto esatto di una tappa: fermarsi lì, passare esattamente da un punto trascinato sulla mappa, o solo attraversare un paese. |
| Versione del giro (*ride version*) | Un aggiornamento numerato di un giro ("v3: frana sulla SP12"). |
| Ricevuti (*Received*) | L'elenco in cui un giro di qualcun altro aspetta finché non lo tieni o lo scarti. |
| Gruppo (*group*) | Amici che si vedono sulla mappa, uniti con un link o un codice QR. |
| Uscita (*outing*) | Una volta in cui un giro è stato percorso, o una registrazione a sé, con la traccia registrata. Le uscite sono nel diario. |
| ZTL | Zona a traffico limitato, come segnata su OpenStreetMap. L'app dice solo che può essere limitata. |
| Variante (*flavor*) | Versione di Android: `github` (si aggiorna dall'app) o `fdroid`. |
| Nostr | Protocollo aperto di eventi firmati su relay pubblici, usato per la pubblicazione facoltativa dei giri. |
| App di firma (*signer*) | App separata (come Amber) che custodisce la chiave privata Nostr. |
| ABI | Tipo di processore di un APK (`arm64-v8a`, `armeabi-v7a`, `x86_64`). |
