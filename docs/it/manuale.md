---
title: Manuale di RidePlan
lang: it
---

# Manuale di RidePlan

RidePlan pianifica giri in moto sul telefono e li fa passare da motociclista a motociclista: niente
account, nessun server nostro, percorso calcolato sul telefono. Queste pagine spiegano come funziona
oggi l'app per chi la usa. Descrivono il repository com'è su `main`; ciò che è solo in programma è
sempre segnato come tale.

> Stato: beta, Android. I dati stradali offline sono pubblicati per le 110 aree elencate in
> [`data/routing-areas.json`](https://github.com/NanuNic9379/RidePlan/blob/main/data/routing-areas.json),
> in tutti i continenti tranne l'Antartide. Il codice per iPhone si compila solo per il simulatore.

## Da dove iniziare

| Voglio... | Leggi |
|---|---|
| Sapere cosa fa l'app, le impostazioni e i limiti | [Prodotto](prodotto.md) |
| Capire quali dati restano sul telefono, i permessi e le licenze | [Sicurezza e privacy](sicurezza-privacy.md) |
| Capire una parola del manuale o dell'app | [Glossario](glossario.md) |
| Trovare una parola in queste pagine | [Cerca](cerca.md) |

## Pagine solo in inglese

La parte tecnica del manuale, per chi contribuisce o mantiene il progetto, è in inglese:

- [Architettura](../handbook/architecture.md): livelli, moduli, archiviazione e permessi.
- [Flussi di dati](../handbook/data-flows.md): calcolo del percorso, download offline, aggiornamenti,
  condivisione, pipeline dei dati e delle versioni, con diagrammi.
- [Modello dati](../handbook/data-model.md): cosa viene salvato sul telefono.
- [Manutentori e contributori](../handbook/maintainers.md): compilare, testare, pubblicare, aggiornare
  questo manuale.
- [Riferimenti](../handbook/reference.md): decisioni di architettura e lacune note.

Anche le note di progetto, ognuna su un tema e autorevoli per quel tema, sono in inglese: si trovano
nell'[indice in inglese](../handbook/index.md#existing-design-notes).

## Segnalare un problema

Bug e suggerimenti: [rideplan.app.assistance@gmail.com](mailto:rideplan.app.assistance@gmail.com)
o una [issue su GitHub](https://github.com/NanuNic9379/RidePlan/issues). Nell'app, in Impostazioni, Info e
aggiornamenti, "Segnala un problema" apre una bozza nella tua app di posta: non parte nulla finché non
premi invia. Le falle di sicurezza non vanno mai per email: usa il report privato descritto in
[SECURITY.md](https://github.com/NanuNic9379/RidePlan/blob/main/SECURITY.md).

## Seguire RidePlan

Novità e nuove versioni su [Instagram](https://www.instagram.com/rideplan.app/) e
[Facebook](https://www.facebook.com/profile.php?id=61597039382819).

## Questo sito

È Markdown semplice nella cartella `docs/`, pubblicato da GitHub Pages con Jekyll, senza temi, font,
script o statistiche caricati da altri server. Le pagine in italiano sono in `docs/it/`; come
aggiornarle è spiegato in [Updating the handbook](../handbook/maintainers.md#updating-the-handbook).
