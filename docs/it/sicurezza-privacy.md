---
title: Sicurezza e privacy
lang: it
---

# Sicurezza e privacy

I documenti di riferimento sono [PRIVACY.md](../PRIVACY.md) e
[SECURITY.md](https://github.com/NanuNic9379/RidePlan/blob/main/SECURITY.md), in inglese; questa pagina
li riassume e rimanda a loro. In caso di differenze valgono quelli.

## La privacy in breve

RidePlan non raccoglie dati: niente account, pubblicità, statistiche d'uso o invio automatico degli
errori. Giri, tappe e impostazioni restano sul telefono. Il percorso viene calcolato sul telefono e la
posizione si legge solo durante la navigazione. Quando tocchi Segna come fatto, la strada percorsa
davvero (posizioni con tempo, velocità e quota) e le cifre dell'uscita vengono salvate nel profilo sul
telefono e nel backup che fai tu; se Curve e piega è attivo, anche la piega e le curve stimate dai
sensori e qualche byte su quanto bene è stata registrata l'uscita. Con Curve e piega attivo, posizioni e
letture grezze dei sensori finiscono anche in un file temporaneo nella memoria privata dell'app, escluso
da ogni backup, che si cancella a fine navigazione (o al riavvio successivo se l'app è stata chiusa a
forza); solo l'opzione "Conserva i dati grezzi dell'ultimo giro", spenta di base, ne tiene una copia,
sostituita a ogni giro, finché non la condividi o la elimini. L'app non invia mai niente di tutto
questo: esce dal telefono solo se lo esporti o condividi tu (vedi "Your recorded outings" in
[PRIVACY.md](../PRIVACY.md)). La rete si usa solo nei casi elencati in
[PRIVACY.md](../PRIVACY.md): tile della mappa, importazione dei link di Google Maps, dati stradali e
controllo degli aggiornamenti da GitHub e, solo se lo attivi tu, i relay Nostr. Ogni server contattato
vede l'indirizzo IP del telefono e l'ora della richiesta, come per qualsiasi pagina web.

## Permessi

| Permesso | Perché | Quando |
|---|---|---|
| `INTERNET`, `ACCESS_NETWORK_STATE` | Gli usi della rete elencati sopra; download solo con il Wi-Fi | Sempre dichiarati |
| `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` | Navigazione svolta per svolta | Chiesti a Naviga; la posizione si legge solo durante la navigazione |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION` | La guida continua a schermo spento | Durante la navigazione |
| `POST_NOTIFICATIONS` | Notifica della navigazione, avvisi di aggiornamento facoltativi | Android 13 o successivo |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Esenzione facoltativa dal risparmio batteria, così la guida non viene chiusa | Spiegato alla prima navigazione; facoltativo |
| `CALL_PHONE`, `SEND_SMS`, `READ_PHONE_STATE`, `USE_FULL_SCREEN_INTENT` | SMS e chiamate ai tuoi contatti di emergenza dopo una caduta | Solo se attivi l'allarme caduta |
| `VIBRATE`, `WAKE_LOCK` | Allarme e rilevamento della caduta attivo a schermo spento | Durante la navigazione |
| `RECORD_AUDIO` | Comandi vocali, riconosciuti solo sul telefono | Solo se attivi i comandi vocali; il microfono si apre solo dopo un tocco |
| `REQUEST_INSTALL_PACKAGES`, `FOREGROUND_SERVICE_DATA_SYNC`, `RECEIVE_BOOT_COMPLETED` | Scaricare e installare un aggiornamento dalle Release di GitHub, controlli periodici facoltativi | Solo versione GitHub; Android chiede sempre conferma prima di installare |

Non c'è posizione in background fuori dalla navigazione. La CI confronta i permessi dell'APK con gli
elenchi consentiti in
[`androidApp/permissions/`](https://github.com/NanuNic9379/RidePlan/tree/main/androidApp/permissions).

## Allarme caduta

È spento finché non lo configuri. Durante la navigazione, dopo un urto forte con il telefono fermo e
ribaltato e la moto ferma, suona un allarme con un conto alla rovescia; se non tocchi "Sto bene",
RidePlan manda per SMS la tua posizione ai contatti scelti e li chiama uno alla volta, da questo
telefono e senza server in mezzo. Non è un servizio di emergenza né un eCall: può non accorgersi di una
caduta o scattare per errore. I numeri di emergenza come il 112 non vengono chiamati in automatico. I
contatti scelti restano solo sul telefono.

## Comandi vocali

Sono spenti finché non li attivi. Il microfono si apre solo quando tocchi il pulsante nella schermata di
navigazione, per un solo comando breve, e si chiude subito. Il riconoscimento lo fa Android sul
telefono: servono Android 12 o successivo e il pacchetto vocale offline della lingua. RidePlan non usa
mai il riconoscimento online; nessun audio viene registrato, salvato o inviato.

## Condivisione e Nostr

Zone private, taglio del primo e dell'ultimo km e anteprima valgono per ogni modo di condividere (file
GPX, QR, link e Nostr). La pubblicazione su Nostr è spenta in partenza ed è pubblica: il giro viene
copiato su relay gestiti da altri e non si può cancellare davvero; l'app lo dice prima di pubblicare. La
chiave privata Nostr resta in un'app di firma esterna (come Amber); RidePlan salva solo la chiave
pubblica.

## Segnalazioni di sicurezza e verifica

- Una falla di sicurezza si segnala solo con "Report a vulnerability" nella scheda Security del
  repository. Risposta entro 7 giorni; correzione o piano entro 90 giorni. Mai per email e mai in una
  issue pubblica.
- Bug normali e suggerimenti: rideplan.app.assistance@gmail.com o una issue pubblica.
- Gli APK ufficiali sono firmati con il certificato la cui impronta SHA-256 è in
  [SECURITY.md](https://github.com/NanuNic9379/RidePlan/blob/main/SECURITY.md); si verifica con
  `apksigner verify --print-certs`.
- L'aggiornamento dall'app installa solo un APK il cui SHA-256 corrisponde al manifest pubblicato, e
  Android richiede lo stesso certificato di firma.
- Catena di fornitura: verifica delle dipendenze Gradle (`gradle/verification-metadata.xml`), azioni di
  GitHub fissate per SHA, permessi minimi nei workflow, approvazione del proprietario su ogni modifica
  (CODEOWNERS).

## Licenze e attribuzioni

| Elemento | Licenza |
|---|---|
| RidePlan | GPL-3.0 con un permesso aggiuntivo per la distribuzione negli store ([LICENSE](https://github.com/NanuNic9379/RidePlan/blob/main/LICENSE), [LICENSE-STORE.md](https://github.com/NanuNic9379/RidePlan/blob/main/LICENSE-STORE.md)) |
| Librerie | Elencate con le licenze nell'app, generate da `Licences.kt` e controllate da `data/test_licences.py` |
| Dati di mappa e strade | Contributori di OpenStreetMap, ODbL 1.0; estratti da openstreetmap.fr e Geofabrik |
| Tile della mappa | OpenFreeMap (OpenMapTiles); il credito OSM è mostrato sulla mappa |
| Confini dei paesi | Natural Earth, pubblico dominio |

## Servizi esterni e limiti d'uso dei dati

- **OpenFreeMap:** il download della mappa di un giro segue le loro regole per l'uso offline: al massimo
  quattro richieste in parallelo, uno user agent che identifica l'app e un tetto di 3.000 tile e 50 MB
  per giro.
- **Dati OpenStreetMap:** ai dati stradali pubblicati si applicano attribuzione e condivisione allo
  stesso modo (share-alike).
- **Autovelox:** i dati degli autovelox fissi si usano solo dove la legge lo consente (oggi l'Italia);
  vedi [pass-closures-and-speed-cameras.md](../pass-closures-and-speed-cameras.md), in inglese.
- **Link di Google:** di un link breve incollato si leggono solo i reindirizzamenti, non la pagina.
- **GitHub:** le Release ospitano APK e dati; GitHub vede l'indirizzo IP e l'ora della richiesta.
- La verifica delle licenze e dei termini delle fonti di dati è in corso (#180): la tabella qui sopra
  descrive la pratica attuale e non è un parere legale.
