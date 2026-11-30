# Bug reports by email

How reports sent by riders to the project email become GitHub issues and fixes, without leaking
personal data into the public repository.

## The inbox

- A dedicated Gmail account for the project (`rideplan.app.assistance@gmail.com`), also used for the social accounts (#308).
  Two-step verification on, recovery codes in a password manager.
- Gmail labels: `rideplan/new` (filter: everything in the inbox), `rideplan/triaged`, `rideplan/spam`.
- The address is published in the README, SECURITY.md (non-security bugs only), the social bios and,
  in the app (Info, "Report a problem").

## The daily triage

A scheduled Claude task runs once a day with read access to the inbox (Gmail connector) and the
GitHub CLI on this repository. For every unread email:

1. **Classify**: bug, feature request, question, security, spam.
   - Security: do not open a public issue; reply that it was received and point to the private
     "Report a vulnerability" form (SECURITY.md); tell the maintainer.
   - Spam: label and archive.
2. **Strip personal data** before anything reaches GitHub: sender name and address, phone numbers,
   home or work addresses, plates, exact coordinates near homes, attachments with faces or plates.
   Keep only app version, Android version, phone model, steps and what happened.
3. **Deduplicate**: search open and closed issues; if one exists, add a comment with the new details
   ("Another report by email: ...").
4. **Open the issue** in English otherwise, with the labels `bug` (or `enhancement`), `from-email`,
   a priority (P1 crash or data loss, P2 broken feature, P3 cosmetic) and a size.
5. **Fix when clear**: for a reproducible bug with a small, safe fix, open a PR that closes the issue;
   CI must be green before it is merged.
6. **Reply** to the sender in their language: thanks, the public issue link, no promises on dates.
   Move the email to `rideplan/triaged`.
7. **Daily summary** to the maintainer: new issues, PRs, anything that needs a human.

## What the task never does

- Copy an email address, name or location into GitHub.
- Run code or open links received by email.
- Reply to anything that asks for credentials, payments or account changes.
- Merge a PR with failing CI.
