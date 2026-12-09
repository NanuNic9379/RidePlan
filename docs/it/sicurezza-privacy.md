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
controllo degli aggiornamenti da GitHub, le previsioni meteo di Open-Meteo quando tocchi "Previsioni"
nella scheda del giro (solo le soste arrotondate a 5-10 km) e, solo se lo attivi tu, i relay Nostr (anche per la
posizione condivisa con il gruppo, cifrata, vedi sotto). Ogni server contattato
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
| `TURN_SCREEN_ON` | Risparmio batteria: riaccende lo schermo prima della svolta successiva | Durante la navigazione, solo con il risparmio batteria attivo |
| `RECORD_AUDIO` | Comandi vocali, riconosciuti solo sul telefono | Solo se attivi i comandi vocali; il microfono si apre solo dopo un tocco o una pressione del tasto dell'auricolare (quello dell'interfono se collegato) |
| `REQUEST_INSTALL_PACKAGES`, `FOREGROUND_SERVICE_DATA_SYNC`, `RECEIVE_BOOT_COMPLETED` | Scaricare e installare un aggiornamento dalle Release di GitHub, controlli periodici facoltativi | Solo versione GitHub; Android chiede sempre conferma prima di installare |

Non c'è posizione in background fuori dalla navigazione. La condivisione della posizione con il
gruppo non chiede permessi in più: gira nel servizio della navigazione. La CI confronta i permessi dell'APK con gli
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
navigazione o premi il tasto multimediale dell'interfono, per un solo comando breve, e si chiude subito.
Con un interfono o auricolare Bluetooth collegato si usa il suo microfono per quel comando, e intanto la
musica si ferma. "Condividi la posizione" e "smetti di condividere" valgono solo nei giri con un gruppo
e fanno esattamente quello che fa l'interruttore sullo schermo. Il riconoscimento lo fa Android sul
telefono: servono Android 12 o successivo e il pacchetto vocale offline della lingua. RidePlan non usa
mai il riconoscimento online; nessun audio viene registrato, salvato o inviato.

## Condivisione e Nostr

Zone private, taglio del primo e dell'ultimo km e anteprima valgono per ogni modo di condividere (file
GPX, QR, link e Nostr). La pubblicazione su Nostr è spenta in partenza ed è pubblica: il giro viene
copiato su relay gestiti da altri e non si può cancellare davvero; l'app lo dice prima di pubblicare. La
chiave privata Nostr resta in un'app di firma esterna (come Amber); RidePlan salva solo la chiave
pubblica.

### Gruppo del giro ("Giro insieme")

Se attivi "Giro insieme" quando condividi un giro come QR e link, l'app crea una chiave di gruppo
casuale (32 byte) e la aggiunge al link, dopo il segno `#`: il browser non la manda a nessun server, e
non viene mai pubblicata su Nostr né messa in un file GPX. Chi apre il link sceglie se entrare nel
gruppo e con quale nome (all'inizio quello del profilo). Chiave e nome restano solo sul telefono, nello
stesso file delle impostazioni Nostr, fuori dal backup. Uscire dal gruppo o cancellare il giro cancella
la chiave. Entrare in un gruppo, da solo, non invia niente.

### Condividere la posizione con il gruppo

Navigando un giro che ha un gruppo, la schermata di navigazione offre **Condividi la mia posizione con
il gruppo**. È **spenta** a ogni partenza: la accendi tu, per quel giro, e solo allora la posizione
esce dal telefono.

- **Cosa parte.** Circa ogni 15-60 secondi (più spesso andando veloce o in curva, una volta al minuto
  da fermo o piano): la posizione arrotondata a circa 11 m, la velocità a fasce di 10 km/h, la
  direzione in 16 settori, se sei fermo, il nome scelto per il gruppo, un contatore e l'ora. Niente
  storico, niente nome del giro, niente percorso.
- **Cifrata da un capo all'altro** sul telefono con NIP-44 v2, con una chiave ricavata dalla chiave del
  gruppo: solo i telefoni che hanno il link del giro possono leggerla.
- **Dove va.** Ai relay Nostr della tua lista, come eventi *effimeri* che i relay inoltrano al gruppo e
  non conservano. RidePlan non ha server.
- **Cosa vedono i relay.** Il tuo indirizzo IP, quando parte ogni messaggio e quanto è grande, un tag
  di argomento che cambia ogni 10 minuti e una chiave di firma creata per questa condivisione e poi
  buttata (mai la tua identità Nostr). Non possono leggere posizione, nome o velocità.
- **Zone private.** Dentro una tua zona privata non parte nessuna posizione: lo schermo lo dice, e
  l'invio riprende quando ne esci.
- **Si ferma da sola** all'arrivo, quando la navigazione finisce e al massimo dopo 8 ore. **Smetti di
  condividere** è sempre sullo schermo di navigazione e nella sua notifica finché condividi.
- **Ricevere.** Con un giro di gruppo aperto o in navigazione l'app ascolta l'argomento del gruppo sui
  tuoi relay per mostrare gli amici sulla mappa; così non invia nessuna tua posizione. Le posizioni
  degli amici restano solo in memoria.
- **Link per chi segue da casa (spento di default).** Nel menu del gruppo, in navigazione, puoi
  accendere "Link per chi segue da casa" e condividere un link a una pagina web dove chi è a casa vede le
  posizioni del gruppo. Il link porta una chiave di sola lettura derivata da quella del gruppo (mai la
  chiave del gruppo), i relay, il nome e il percorso senza le tue zone private, tutto dopo il `#`, che
  il browser non manda a nessun server. La pagina ascolta e decifra nel browser, senza tracker. Chi ha
  il link segue le posizioni finché le condividete, fino a un nuovo gruppo; la chiave è simmetrica, quindi
  potrebbe anche falsificarle: mandalo solo a persone fidate.

I dettagli sono nella sezione "Sharing your position with the group" di [PRIVACY.md](../PRIVACY.md).

## Segnalazioni di sicurezza e verifica

- Una falla di sicurezza si segnala solo con "Report a vulnerability" nella scheda Security del
  repository. Risposta entro 7 giorni; correzione o piano entro 90 giorni. Mai per email e mai in una
  issue pubblica.
- Bug normali e suggerimenti: rideplan.app.assistance@gmail.com o una issue pubblica.
- Gli APK ufficiali sono firmati con il certificato la cui impronta SHA-256 è in
  [SECURITY.md](https://github.com/NanuNic9379/RidePlan/blob/main/SECURITY.md); si verifica con
  `apksigner verify --print-certs`.
- Prima di passare l'APK all'installatore Android, l'aggiornamento verifica lo SHA-256 del manifest e
  la cronologia dei certificati rispetto all'app installata; Android ricontrolla la compatibilitÃ .
- Catena di fornitura: verifica delle dipendenze Gradle (`gradle/verification-metadata.xml`), azioni di
  GitHub fissate per SHA, permessi minimi nei workflow, approvazione del proprietario su ogni modifica
  (CODEOWNERS).

## Licenze e attribuzioni

| Elemento | Licenza |
|---|---|
| RidePlan | PolyForm Noncommercial 1.0.0, licenza commerciale su richiesta ([LICENSE](https://github.com/NanuNic9379/RidePlan/blob/main/LICENSE), [COMMERCIAL.md](https://github.com/NanuNic9379/RidePlan/blob/main/COMMERCIAL.md), in inglese); le release fino alla v0.1.512 restano sotto GPL-3.0 |
| Librerie | Elencate con le licenze nell'app, generate da `Licences.kt` e controllate da `data/test_licences.py` |
| Dati di mappa e strade | Contributori di OpenStreetMap, ODbL 1.0; estratti da openstreetmap.fr e Geofabrik |
| Tile della mappa | OpenFreeMap (OpenMapTiles); il credito OSM è mostrato sulla mappa |
| Confini dei paesi | Natural Earth, pubblico dominio |
| Previsioni meteo | Open-Meteo.com, CC BY 4.0, chieste solo su richiesta |

## Servizi esterni e limiti d'uso dei dati

- **OpenFreeMap:** il download della mappa di un giro segue le loro regole per l'uso offline: al massimo
  quattro richieste in parallelo, uno user agent che identifica l'app e un tetto di 3.000 tile e 50 MB
  per giro.
- **Dati OpenStreetMap:** ai dati stradali pubblicati si applicano attribuzione e condivisione allo
  stesso modo (share-alike).
- **Autovelox:** i dati degli autovelox fissi si usano solo dove la legge lo consente (oggi l'Italia);
  vedi [pass-closures-and-speed-cameras.md](../pass-closures-and-speed-cameras.md), in inglese.
- **Link di Google:** di un link breve incollato si leggono solo i reindirizzamenti, non la pagina.
- **Open-Meteo:** API gratuita per uso non commerciale (meno di 10.000 chiamate al giorno), senza
  chiave né account; dati CC BY 4.0, attribuiti accanto alle previsioni e nelle licenze dell'app.
  Riceve solo le soste arrotondate e i giorni del giro.
- **GitHub:** le Release ospitano APK e dati; GitHub vede l'indirizzo IP e l'ora della richiesta.
- La verifica delle licenze e dei termini delle fonti di dati è in corso (#180): la tabella qui sopra
  descrive la pratica attuale e non è un parere legale.
