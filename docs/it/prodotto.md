---
title: Prodotto
lang: it
---

# Prodotto

## Cos'è RidePlan

Un'app Android con il codice pubblico (source available, non open source), gratis per uso personale e non commerciale (in beta), per pianificare un giro in moto, percorrerlo con la guida
svolta per svolta e condividerlo con altri motociclisti. I principi (da [PROJECT.md](../PROJECT.md), in
inglese): da motociclista a motociclista senza server nostri, prima di tutto offline, formati aperti
(GPX), nessun dato raccolto, licenza PolyForm Noncommercial 1.0.0 con licenza commerciale su richiesta, pensata per tutto il mondo.

## Piattaforme

| Piattaforma | Stato |
|---|---|
| Android 8.0 o successivo | È l'app distribuita. Gli APK firmati, uno per tipo di processore (`arm64-v8a`, `armeabi-v7a`, `x86_64`), sono pubblicati nelle [Release di GitHub](https://github.com/NanuNic9379/RidePlan/releases) a ogni modifica dell'app unita come beta al massimo una volta al giorno. |
| Android, versione `fdroid` | Stesso codice, senza aggiornamento dall'app e senza il permesso di installare app. Non è pubblicata su F-Droid, che accetta solo software libero. |
| iPhone | Il codice condiviso e un progetto Xcode si compilano solo per il simulatore, senza firma. Non esiste un'app per iPhone firmata o distribuita: serve l'Apple Developer Program. È prevista per la versione v1.4 ([RELEASES.md](../RELEASES.md), in inglese). |

## Cosa si fa con l'app

1. **Pianificare.** Cerca un paese, un passo o un indirizzo, oppure tocca la mappa per aggiungere tappe, trascinale, oppure importa un
   file GPX o KML, un link di Google Maps o un link di RidePlan. Il percorso viene calcolato sul telefono
   con Valhalla e il profilo per moto.
2. **Regolare.** Una modalità di guida (Veloce, Equilibrato, Curve, Touring) imposta tutte le opzioni in un tocco;
   poi si possono cambiare a mano: livello di curve, autostrade, pedaggi, traghetti e strade sterrate
   (evita, consenti o preferisci). La moto scelta nel garage aggiunge le sue regole: sotto i 150 cc le
   autostrade sono vietate dove lo vieta il paese.
3. **Preparare.** Il giro mostra distanza e tempo, distributori e autonomia (da serbatoio e consumo della
   moto), tratti sterrati e strade vietate alle moto, avvisi per i paesi attraversati (vignette, pedaggi,
   limiti), meteo e freddo lungo il percorso, arrivo dopo il tramonto, possibili zone a traffico limitato (ZTL), tappe con durata e orari di ritrovo e una scheda
   del giro per il gruppo. Per i giri lunghi l'app suggerisce dove finisce ogni
   giorno e dove fare rifornimento, e dice perché. Può anche proporre giri ad anello da dove sei.
4. **Senza campo.** Non c'è niente da scaricare a mano: quando parte la navigazione, i dati stradali e la
   mappa davanti a te arrivano da soli, prima i più vicini, e alla fine vengono rimossi.
5. **Guidare.** Navigazione svolta per svolta con la voce, limite di velocità, ricalcolo quando esci dal
   percorso, orario di arrivo alla prossima tappa, avviso di autonomia bassa, panoramica del percorso,
   promemoria pausa, avvisi prima dei tornanti stretti e, se attivati, comandi vocali e allarme caduta.
   Con una traccia GPX l'app dice di seguirla e, se la lasci, come rientrarci. Il risparmio batteria
   spegne lo schermo sui tratti lunghi e lo riaccende circa 1 km prima di ogni svolta; all'arrivo l'app
   dice quanta batteria ha usato il giro.
6. **Condividere.** Codice QR, link o file GPX, con le zone private che nascondono dove abiti e
   un'anteprima di cosa esce dal telefono. Un giro ricevuto aspetta in "Ricevuti" finché non lo tieni o
   lo scarti. Una nuova versione di un giro ("v3: frana sulla SP12") può sostituire la precedente.
   Facoltativo: pubblicare un giro su Nostr.
7. **Ripensare al giro.** Giri fatti, diario delle uscite registrate e, se i sensori sono attivi, curve e
   piega dopo il giro. Garage con promemoria di manutenzione: la scheda di ogni moto mostra i prossimi tre interventi con quanto manca, e “Fatto oggi” scrive la voce nel libretto con un tocco, con Annulla. La pagina di una moto salvata mostra il contachilometri, i prossimi due interventi e una riga per ogni parte (carburante e autonomia, gomme, dati, targa, libretto). Il tagliando è un solo intervallo con i lavori scelti dal motociclista, ognuno da fare ogni uno fino a sei tagliandi; ogni limite si cambia con meno e più o con tre valori rapidi. Gli intervalli sono valori suggeriti da controllare sul manuale; valvole, candele e filtro aria si aggiungono solo da “Aggiungi voce”. Niente gira mentre guidi. Le uscite si possono registrare anche senza navigare, se lo attivi. Copia di sicurezza e
   ripristino del profilo, con password se vuoi.

Al primo avvio l'app propone un breve tour guidato, che si riapre da Impostazioni, Info e aggiornamenti.

## Funzioni disponibili oggi

Le pagine di dettaglio sono in inglese.

| Area | Disponibile oggi | Dettagli |
|---|---|---|
| Percorso | Valhalla sul telefono, livello di curve, modalità di guida, autostrade, pedaggi, traghetti e sterrato evitabili, divieti di accesso sempre rispettati | [ROUTING.md](../ROUTING.md) |
| Dati stradali | 110 aree in tutti i continenti tranne l'Antartide, ricostruite secondo un calendario mensile, scaricate a celle | [WORLDWIDE-COVERAGE.md](../WORLDWIDE-COVERAGE.md) |
| Ricerca dei luoghi | Luoghi nei dati stradali e un indice mondiale sul telefono, anche senza campo; indirizzi e attività con il servizio di ricerca del telefono (online, si può spegnere) | [PRIVACY.md](../PRIVACY.md) |
| Gruppi e posizione | Gruppi di amici sulla mappa, posizione condivisa per il tempo che scegli, cifrata sui relay Nostr (e via Bluetooth a breve distanza), link per chi segue da casa | [Live group navigation](../handbook/live-group-navigation.md) |
| Offline | Celle di dati stradali, distributori, note sulle strade e mappe MapLibre offline temporanee lungo il giro durante la navigazione; rimozione automatica facoltativa dei dati stradali non usati | [OFFLINE-MAP.md](../OFFLINE-MAP.md), [ready-without-signal.md](../ready-without-signal.md) |
| Navigazione | Guida offline, voce (sintesi vocale del telefono), limite di velocità, ricalcolo, guida su traccia GPX, servizio in primo piano che continua a schermo spento | [Architecture](../handbook/architecture.md) |
| Comandi vocali | "Ripeti", "prossima tappa", "quanto manca", "salta la tappa", "silenzio", "riattiva la voce", "termina navigazione", "distributore più vicino", "condividi la posizione" / "smetti di condividere" (giri di gruppo); riconoscimento solo sul telefono, il microfono (quello dell'interfono se collegato) si apre solo dopo un tocco o una pressione del tasto dell'auricolare | [PRIVACY.md](../PRIVACY.md) |
| Sterrato e divieti | Tratti sterrati e strade vietate alle moto segnalati sul giro; livello della mappa con strade sterrate e chiuse | [surface-and-bans.md](../surface-and-bans.md) |
| Zone ZTL | Zone e strade a traffico limitato segnate su OpenStreetMap: riempimento leggero e bordo (pieno, tratteggiato o puntinato) sulla mappa, scheda al tocco con la regola verificata per le moto, la fonte e la data, avviso sul giro in base all'ora di partenza, interruttore Zone a traffico limitato nelle opzioni del percorso (disattivo di default) che aggira le zone che contano, avviso nel Ride Display (distanza nelle Impostazioni, anche fuori percorso; Evita la zona solo sotto i 20 km/h; silenzio dove la classe del mezzo è esente), zone a basse emissioni (ZBE) come livello solo informativo, la scelta ciclomotore 50 cc nel Garage e la scheda onesta Quanto ti puoi fidare? | [ztl.md](../ztl.md) |
| Regole per paese | Avvisi (vignette, pedaggi, divieti) per i paesi che il giro attraversa | [COUNTRY-RULES.md](../COUNTRY-RULES.md) |
| Segnalazioni sullo stato della strada | Manuali e offline, senza account né server: un pulsante Segnala nel Ride Display salva buca, olio, ghiaia o lavori con un tocco; i dettagli si aggiungono dopo. Le segnalazioni restano sul telefono, mostrano fonte, affidabilità e scadenza, compaiono sulla mappa e nella scheda del giro, e avvisano (a schermo, voce facoltativa) quando ripassi sulla stessa strada. Interruttori in Impostazioni, In sella | [Data model](../handbook/data-model.md#road-conditions) |
| File del report | Impostazioni, Report del giro, con **Sempre**: accanto al PDF l'app può salvare il GPX del giro (attivo quando si attiva Sempre) e uno ZIP con entrambi (disattivato). Una sola cartella, con il nome del PDF e estensione .gpx o .zip. Il GPX ha sempre le zone private tagliate e mantiene il primo e l'ultimo km; l'esportazione manuale è quella che li taglia. Le scritture sono verificate e ripetute una volta; se la cartella è rifiutata o fallisce compare un messaggio chiaro e si apre la finestra Report pronto per quel giro. La notifica elenca i file (Apri il PDF, Condividi tutti). Google Drive e Dropbox non si possono scegliere come cartella: usa Condividi; Syncthing o FolderSync possono sincronizzare la cartella scelta. Nessun account, nessun caricamento da parte dell'app | [Privacy](../PRIVACY.md) |
| Chiusure stagionali, autovelox | Chiusure dei passi dalle note sulle strade; autovelox fissi solo dove la legge lo consente (Italia) | [pass-closures-and-speed-cameras.md](../pass-closures-and-speed-cameras.md) |
| Tappe e versioni | Tipi di tappa, piano (scopo, orario, sosta, nota), scheda del giro, aggiornamenti numerati | [stops-ride-sheet.md](../stops-ride-sheet.md), [ride-versions.md](../ride-versions.md) |
| Più giorni | Giorni bilanciati con tappe di pernottamento, limite giornaliero | [multi-day-trips.md](../multi-day-trips.md) |
| Importare ed esportare | GPX in entrata e in uscita, KML e link di Google Maps in entrata, QR e link in uscita. Il GPX non contiene orari | [Data flows](../handbook/data-flows.md#sharing-and-importing-a-ride) |
| Nostr | Pubblicazione facoltativa e pubblica di giri e punti fotografici, nuove versioni dei giri seguiti, voti e commenti; la chiave resta in un'app di firma esterna | [social.md](../social.md) |
| Aggiornamenti | La versione GitHub controlla l'ultima Release, verifica SHA-256 e certificato di firma dell'APK, poi lo passa all'installatore di Android | [Data flows](../handbook/data-flows.md#update-download-and-install) |
| Lingue e unità | Italiano, inglese, tedesco, francese, spagnolo; km o miglia | [CONTRIBUTING.md](https://github.com/NanuNic9379/RidePlan/blob/main/CONTRIBUTING.md#translations) |

## Impostazioni

Sono salvate nel file del profilo ([Data model](../handbook/data-model.md), in inglese); i valori
predefiniti sono quelli del codice.

| Impostazione | Predefinito | Significato |
|---|---|---|
| Unità | Auto | Km o miglia; in automatico segue il paese del telefono (miglia negli USA e nel Regno Unito) |
| Tema | Sistema | Sistema, chiaro o scuro |
| Scarica solo con il Wi-Fi | Acceso | I dati stradali possono pesare decine di MB |
| Controlla gli aggiornamenti in automatico | Acceso | Solo versione GitHub |
| Controlla aggiornamenti in background | Spento | Circa ogni 12 ore; da Android 13 serve il permesso per le notifiche |
| Rimuovi i dati mappa inutilizzati | Mai | Dopo 30, 60 o 90 giorni senza uso; si rimuove solo ciò che si può riscaricare |
| Autovelox | Acceso | Solo dove consentito (Italia) |
| Distributori sulla mappa | Acceso | Aggiungerne uno al giro resta un'azione separata |
| Soste carburante più economiche | Acceso | Italia, Francia, Spagna e Portogallo, con i prezzi dei singoli distributori |
| Promemoria pausa | 2 h | No, 1,5 h, 2 h o 3 h di guida |
| Avvisi tornanti stretti | Suono | Disattivati, suono o voce; curve con raggio sotto i 25 m |
| Risparmio batteria in navigazione | Automatico | No, automatico (batteria al 20% o meno, non in carica) o sempre. Vedi [Risparmio batteria](#risparmio-batteria) |
| Avvisi ZTL | 500 m | Disattivati, 300 m, 500 m o 1 km prima di una possibile ZTL, sul percorso e dopo una deviazione |
| Mostra le ZTL sulla mappa | Attivo | Riempimento leggero e bordo, dallo zoom 11 (anche un interruttore dei livelli della mappa) |
| Avvisa per le ZTL nella pianificazione | Attivo | Una riga in Da sapere |
| Evita le ZTL nei nuovi percorsi | Disattivo | Il valore predefinito dell'interruttore Zone a traffico limitato nelle opzioni del percorso; proposto una volta al primo avviso |
| Mostra le zone a basse emissioni (ZBE) | Attivo | Solo informazione, mai un avviso né un motivo per deviare |
| Punti fotografici sulla mappa | Spento | Luoghi per le foto salvati sul telefono |
| In riproduzione durante la navigazione | Spento | Mostra il brano e i controlli; il testo dei media non viene mai salvato |
| Comandi vocali | Spento | Servono Android 12 o successivo e il pacchetto vocale offline della lingua |
| Curve e piega | Spento | Registra giroscopio e accelerometro durante la navigazione |
| Allarme caduta e contatti | Spento | Si configura a parte; vedi [Sicurezza e privacy](sicurezza-privacy.md) |
| Pubblica su Nostr | Spento | Condivisione pubblica con app di firma esterna; vedi [social.md](../social.md) |

## Risparmio batteria

In navigazione la batteria va soprattutto allo schermo, poi al disegno della mappa, poi al GPS. Con il
risparmio batteria attivo (sempre, oppure da solo al 20% o meno quando il telefono non è in carica; si
spegne di nuovo sopra il 25%):

- **Schermo.** Non resta più sempre acceso: Android lo spegne dopo il solito tempo. Circa 1 km prima di
  ogni svolta (40 secondi prima sulle strade veloci), prima di una tappa, di un tornante stretto o di un
  autovelox l'app lo riaccende, sopra la schermata di blocco, e lo tiene acceso finché la svolta è
  passata. Fuori percorso, durante il ricalcolo e all'arrivo resta acceso.
- **Mappa.** La freccia si sposta a ogni posizione GPS invece di scorrere in modo fluido, e la mappa si
  disegna al massimo 20 volte al secondo.
- **GPS.** Su un tratto lungo sopra i 30 km/h, con almeno 30 secondi liberi prima del primo annuncio, una
  posizione ogni 3 secondi invece che ogni secondo. Torna a una al secondo molto prima della svolta.
- **Condivisione con il gruppo.** Una posizione al minuto.

Cosa non cambia mai: ogni svolta viene annunciata a voce, anche a schermo spento. Con l'allarme caduta o
le statistiche di piega attivi il GPS resta a una posizione al secondo, perché servono a entrambi. Un
avviso sulla schermata di navigazione dice quando il risparmio è attivo; **Disattiva** tiene lo schermo
acceso per il resto del giro. All'arrivo la finestra di arrivo mostra la batteria usata e, dopo almeno 15
minuti, il consumo all'ora.

## Senza campo

- Senza segnale l'app ha bisogno di due cose sul telefono: i **dati stradali** dell'area del giro
  (percorso, ricalcolo, distributori, note sulle strade) e la **mappa** del giro. Mentre navighi
  arrivano entrambi da soli, un tratto alla volta, e vengono rimossi alla fine.
- Per esplorare la mappa normale serve la rete (OpenFreeMap). La mappa scaricata per una navigazione si usa
  senza rete finché la navigazione non finisce.
- La navigazione usa la posizione solo sul telefono; una volta scaricati i dati non serve la rete.
- L'importazione di un link breve di Google Maps e le funzioni Nostr richiedono la rete; tutto il resto
  funziona in locale.

## Limiti noti

- È software in beta. La versione v1.0 è prevista per il 15 marzo 2027; i criteri sono in [RELEASES.md](../RELEASES.md).
- Solo Android. Nessuna app per iPhone firmata.
- Un giro si calcola solo dove i dati stradali sono pubblicati (110 aree, vedi
  [copertura mondiale](../WORLDWIDE-COVERAGE.md)). Il percorso è buono quanto OpenStreetMap in quel posto.
- La mappa è fatta di tile vettoriali di OpenFreeMap, salvate durante la navigazione; non vengono distribuite
  mappe di intere regioni.
- I dati degli autovelox fissi si usano solo dove la legge lo consente.
- Le ZTL vengono da OpenStreetMap, che è incompleto: orari, permessi ed esenzioni cambiano. L'app dice
  sempre "può essere limitata, controlla i cartelli", mai che l'accesso è consentito.
- La scelta delle strade con curve si basa su un punteggio approssimativo per strada in Valhalla; il
  confronto sul campo con Kurviger è ancora aperto (#75).

## Dati delle segnalazioni: esporta e importa (#739)

Impostazioni, In sella, sotto "Segnalazioni sullo stato della strada" (solo se attive): la pagina "Dati delle
segnalazioni" con i conteggi (attive, concluse, importate) e due pulsanti, come in Backup. Non fa parte del backup del profilo.

- **Esporta**: di default le segnalazioni attive fatte dal pilota. Concluse, importate da altri e note sono opzionali.
  Id del pilota e conferme non finiscono mai nel file, né la traccia del giro. Le posizioni restano esatte (la
  schermata avvisa per le segnalazioni fatte vicino a casa o al garage). Nome e dimensione del file (`road-reports-AAAA-MM-GG.json`)
  si vedono prima di "Condividi..." o "Salva su file".
- **Importa**: anteprima (da aggiungere, già presenti, scadute, illeggibili), nulla viene scritto finché non tocchi
  Importa; poi uno snackbar con Annulla. Le importate hanno fonte Importata e affidabilità 40%, non contano mai come conferma.
- **Saltate**: stesso id; stessa categoria entro 30 m con direzione compatibile; scadute o concluse; voci illeggibili (contate).
  Il limite di 2.000 resta: le concluse sul telefono fanno posto per prime.

## In programma, non disponibile

Nessuna di queste funzioni va considerata disponibile:

- Un backup automatico (#1069) e una scheda per il posto toccato (#1073).
- Esplorare i giri pubblicati dalla comunità (#98).
- App per iPhone (versione v1.4).
