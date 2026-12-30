# Social media launch kit

Kit for the project accounts on Instagram and Facebook (#308). The audience is mostly Italian riders,
so posts are written in Italian first with a short English line. Everything here follows the
project principles: no tracking, no personal data, the app stays free of social SDKs.

## Accounts

| Platform | Handle (first choice → fallbacks) | Type |
|---|---|---|
| Instagram | [`@rideplan.app`](https://www.instagram.com/rideplan.app/) | Professional (Creator) |
| Facebook | [Page "RidePlan"](https://www.facebook.com/profile.php?id=61597039382819) (no username yet: setting `rideplan.app` gives a shorter link) | Page, linked to Instagram in Meta Business Suite |
| Reserved, not used yet | Threads (comes with Instagram), Mastodon, Nostr | - |

- One project email for all accounts, `rideplan.app.assistance@gmail.com` (see [bug-reports.md](bug-reports.md)), never a personal one.
- Two-step verification with an authenticator app on every account; recovery codes in a password manager.
- Same handle everywhere if possible.

## Visual identity

- Profile picture: [`profile-1080.png`](profile-1080.png) (1080×1080, survives the round crop; source [`profile.svg`](profile.svg)).
- Facebook cover: [`cover-1640x856.png`](cover-1640x856.png). Key content stays in the central band, so desktop and mobile crops both work.
  Source [`cover.html`](cover.html), render with headless Chrome at 1640×856.
- Colours: orange `#FF8A1F` → `#FFC94A`, dark `#1C1B26`, light blue `#7FD3F0`. Dark backgrounds for post templates.

## Bio

Short bio, the same on Instagram and on the Facebook intro:

> 🏍️ Motorcycle routes, rider to rider
> 🗺️ Free for riders · Offline · Source available 🇮🇹

Facebook "About" (long description):

> 🏍️ RidePlan — motorcycle routes, rider to rider
>
> Plan your rides, navigate them offline 🗺️ and share them with a QR code or a link 🔗
> ✅ Source available, free for personal and non-commercial use
> 📵 No account, no ads, no tracking
> 📲 Your rides stay on your phone — no company in the middle
>
> Made in Italy 🇮🇹 by riders, for riders. Ride safe and enjoy the curves! 🤘
>
> ⬇️ Download for Android: https://github.com/NanuNic9379/RidePlan/releases
> 🇮🇹 Pianifica, naviga offline e condividi i tuoi giri in moto. Gratis, senza account.

Link: the GitHub Releases page, never a URL shortener. On Instagram give it the title
"⬇️ Download RidePlan"; on Facebook use the Page button "Download app" with the same link.

## First six posts

Use demo rides or famous public roads only (e.g. Stelvio, Passo Giau, Amalfi coast). Never a real
start or finish near someone's home.

1. **Ciao, sono RidePlan** — cover + 3 screenshots carousel.
   "Un'app per motociclisti fatta da un motociclista: pianifica il giro, navigalo offline, condividilo con un QR al bar. Gratis, senza account, senza pubblicità. / Free, offline, no account."
2. **Dal link di Google Maps al giro in moto** — screen recording (Reel, 20–30 s): share a Google Maps route to RidePlan, pick the curves level, done.
3. **Offline davvero** — carousel: download the area, airplane mode, navigation still works with voice and speed limit.
4. **Zone private** — carousel on privacy: hide where you live when you share a ride; no account, no tracking, data stays on the phone.
5. **Il QR al bar** — short Reel: one phone shows the QR, the other scans it and gets the ride with stops and meeting times.
6. **Allarme caduta** — explainer card: if you crash while navigating, RidePlan warns your chosen contacts by SMS and call. Make clear it is not an emergency service and can fail.

Rhythm: 1–2 posts a week, one story for every release (from the "What's new" text).

## Community rules (pin on both accounts)

- Respect everyone, whatever the bike.
- No road racing, no dangerous riding, no speed or lean-angle challenges: lean numbers in the app are for learning, not a goal.
- No personal data: do not post other people's plates, faces or home locations.
- Bugs and feature requests: write to rideplan.app.assistance@gmail.com or open an issue on GitHub. Thanks!
- Spam and insults are removed.

## Privacy rules for whoever posts

- Screenshots from the review build with demo data only; check for names, plates, faces, home areas before posting.
- Content from users only with their explicit consent, credited.
- No Meta pixel, no SDK, no tracking links: links to the app are plain links.
- Bug reports that arrive in comments or DMs are moved to the project email or GitHub without personal data.

## Ready answers

- **iPhone?** "Per ora solo Android: la versione iPhone è in lavorazione, segui il progetto per sapere quando esce."
- **Where do I download it?** "Dalla pagina Releases su GitHub (link in bio): scegli il file arm64-v8a. L'app si aggiorna da sola."
- **Is it free? Do you sell data?** "Sì: il codice è pubblico (source available) e l’app è gratis per uso personale e non commerciale (per le aziende c'è una licenza commerciale). Non raccogliamo dati: niente account, niente server nostri, i giri restano sul tuo telefono."
- **I found a bug.** "Grazie! Scrivici a rideplan.app.assistance@gmail.com (in bio) con modello del telefono e cosa è successo, oppure apri una issue su GitHub."
