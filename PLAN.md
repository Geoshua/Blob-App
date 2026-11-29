# Child-safety app: research synthesis and implementation plan

Date: 2026-11-28. Working title: none yet.
Not legal advice. Figures come from the three research files in `research/`; each claim there carries its source URL and its own "not verified" list.

- `research/01-detection-ml.md`: detection accuracy, datasets, on-device models
- `research/02-platform-and-competitors.md`: iOS/Android access, store policy, competitors
- `research/03-legal-and-safeguarding.md`: German/EU law, safeguarding, helplines

## 1. Verdict

The idea is buildable on Android and has a real gap in the market, but three parts of the original concept have to change:

1. **The LLM should not be the detector, and it should not talk freely to the child.** A small always-on classifier detects; the LLM only labels flagged windows. The questionnaire is scripted.
2. **iOS cannot do the core feature.** No API lets a third-party app read other apps' messages. iOS can only be a reduced companion later.
3. **Photos must never be stored, hashed, uploaded or forwarded.** German criminal law (§184b/c StGB) makes that a real risk for you and for the parent.

## 2. Answer to the key question: how well can a local model detect this?

| Threat | Realistic result | Basis |
|---|---|---|
| Financial sextortion (threat + payment demand) | Probably high recall with rules + small classifier, because the wording is script-like | Thorn 2024/2025 describe near-identical scripts. No public metric or dataset exists, so this is inference. |
| Nude image sent or received | F1 about 0.65 (NudeNet) to 0.87 (GPT-4V) on UnsafeBench | Apple and Google publish no figures. |
| Meeting request, secrecy, "move to another app" | Detectable as single cues; conversation-level precision unknown | No benchmark found. |
| Early grooming (trust building, nothing explicit) | Weak. Benchmark F1 of 0.89 to 0.99 does not transfer | On the same data, per-turn precision is 0.05 for a standard encoder and 0.48 for the best published system (SCoRL, NAACL 2025). |
| Generic scams and fraud | Zero-shot LLMs reach about 64 to 65% micro-F1; fine-tuned encoders are weak on unseen scam types | arXiv 2607.17353. |

Three limits behind those numbers:

- **The benchmark is not real children.** PAN12 positives are adult decoys from Perverted-Justice; negatives are IRC and Omegle chats. No independent test on real child chat was found.
- **No German data.** Only a machine-translated corpus exists. No labelled sextortion chat dataset exists at all.
- **Base rates.** At 90% recall and 99% specificity, precision is about 48% if 1% of conversations are harmful and about 8% at 0.1%. Most alerts will be false.

Consequence: a flag means "ask the child a question", never "this is abuse". The questionnaire step in the original concept is what makes the product viable.

On-device capacity is not the bottleneck. Gemma 4 E2B (2.58 GB) decodes at about 52 tokens/s on an S26 Ultra GPU; Gemma 3 1B (529 MB) at about 50 on an S24 Ultra. Battery cost of always-on use was not verified and must be measured.

## 3. Platform reality

| Capability | Android | iOS |
|---|---|---|
| Read incoming chats from other apps | Possible via notification access; policy risk | Impossible |
| Read sent messages | Only via Accessibility; higher policy risk | Impossible |
| Scan sent photos | Restricted permissions; policy risk | Only Apple's own framework, in your own app |
| Overlay check-in on top of other apps | Possible | Impossible (notifications only) |
| Parent alert | Allowed if visible and disclosed | Barred for signals from Apple's nudity framework |

- **Android, Google Play, visible to the child** is the only viable launch path.
- Google does not accept monitoring apps as accessibility tools. Use needs a declaration, in-app consent and review. Android 17 Advanced Protection can revoke it.
- Google's stalkerware policy exempts parental monitoring apps that show a persistent notification and are disclosed. Whether a child-first app fits that exemption is not verified; ask Google before building.
- Signal already blocks screen reading by default. Expect the capture surface to shrink over time.
- Native Kotlin is required for the notification listener, Accessibility service, overlay and foreground service. UI, questionnaire and help directory can be React Native in an Expo dev build.

## 4. Legal and safeguarding constraints

Blockers to resolve with lawyers before launch:

1. **§184b/c StGB:** storing, caching, hashing or forwarding a minor's nude image is a potential offence. Whether transient on-device analysis counts as possession is unresolved.
2. **Third parties and teens' privacy:** the people the child chats with have rights too; BGB §1626(2) requires parents to respect growing autonomy. Covert or parent-readable monitoring is the exposed position.
3. **GDPR:** on-device processing does not take the developer out of scope (Recital 18). Sex-life data is Art. 9; a DPIA is effectively mandatory. Consent age is 16 (assumed; not confirmed against the BDSG).
4. **TDDDG §25:** consent for reading data on the device; unclear whether child or parent is the "end user".
5. **Medical-device risk** if the app is marketed as assessing or diagnosing abuse.

Manageable: AI Act Art. 50 labelling (applies since Aug 2026, date from secondary sources), Product Liability Directive (modest claims), no general duty to report under §138 StGB.

Design rules that follow:

- Analyse in memory only. No image or message content is stored, logged or sent.
- Always visible to the child, explained in age-appropriate language.
- Child first: the child gets the explanation and chooses the contact. A parent alert is the child's choice and carries no content. Reason: the parent may be the perpetrator, and outing risk is real for LGBTQ+ teens.
- Questionnaire is a scripted decision tree co-designed with helplines: open, non-leading, no secrecy promises, no scoring shown to the child.
- Sextortion script: not your fault, don't pay, stop contact, don't delete the chat, here is who removes the image.
- Age bands (under 14, 14 to 15, 16 to 17) with different consent and parent-visibility rules.

Helpline handoff today means links and numbers the child taps: Nummer gegen Kummer 116 111, Hilfe-Telefon Sexueller Missbrauch 0800 22 55 530, krisenchat (24/7), JUUUPORT, NCMEC Take It Down. No German helpline has a public partner or API programme.

## 5. Positioning

Competitors (Bark, Qustodio, Aura) are parent-first and cloud-analysed, and publish no accuracy figures. Apple, Google and SafeToNet work on-device but cover images or outgoing text, not conversation patterns across apps. The gap: on-device, cross-app, talks to the child first, hands over to German/EU help, publishes honest accuracy.

Research supports the child-first stance: in 75 parental-control apps, 89% of features served parents, and more parental control was associated with more online risk, not less.

## 6. Architecture

1. **Capture (Kotlin):** notification listener first. Accessibility added per app only where needed.
2. **Stage 0, rules:** multilingual cue lists (secrecy, platform switch, payment or gift-card demand, countdown threat, image request, meeting request).
3. **Stage 1, always-on encoder:** multilingual model of roughly 100 to 300 MB over a sliding window, tuned for high recall. Reference: Sony's open grooming scorer (precision 0.93 in its top 10%, on Sony's own data).
4. **Stage 2, on-demand LLM:** Gemma-class 1B to E2B via LiteRT-LM, fed only the flagged window, returning structured labels. It selects a questionnaire branch; it does not write text for the child.
5. **Stage 3, per-contact risk state:** accumulates over turns with time decay; unknown contact raises weight. Kept in memory or as a content-free score.
6. **Familiarity layer:** the child says if they know a contact and are fine with the messages, and picks a quiet period (1 day to 1 month). It silences soft flags only; sextortion, blackmail and strong grooming patterns always get through. Content-free (contact key, answer, end date). See `SPEC-app.md` 3.9.
7. **Images:** on-device nudity classifier, combined with text context. No age estimation (26.6% accuracy for ages 13 to 17 in one study).
8. **Intervention:** overlay check-in, scripted tree, explanation, helpline handoff, optional content-free parent alert.

## 7. Phases

### Phase 0: validation before code (3 to 4 weeks)
- Criminal-law opinion on §184b/c and transient analysis. This decides whether the photo feature exists at all.
- Data-protection opinion on controller status, Art. 9 basis, TDDDG §25, age bands.
- Written question to Google Play on classification of a child-first monitoring app and Accessibility use.
- Conversations with Nummer gegen Kummer, krisenchat and jugendschutz.net about co-designing the check-in.
- **Gate:** stop or drop photos if the §184b/c opinion is negative.

### Phase 1: detection spike, off-device (3 to 4 weeks)
- Rules + encoder fine-tuned on PAN12/PANC, plus translated German data and benign hard negatives (coach, relative, peer flirting).
- Build a test set at realistic prevalence. Report per-turn precision and recall, not benchmark F1.
- Separate sextortion classifier from rules and vetted synthetic data.
- **Gate:** sextortion recall of at least 90% with under one false check-in per child per week. If early grooming misses that, ship it as "cue hints" only.

### Phase 2: Android capture prototype (3 to 4 weeks)
- Kotlin notification listener; measure what WhatsApp, Instagram, Snapchat, Discord and TikTok actually expose.
- Run the Phase 1 models on a mid-range phone; measure battery over 24 hours.
- **Gate:** if notification access misses too much and Accessibility is refused by Google, the scope shrinks to incoming messages.

### Phase 3: intervention design (parallel with Phase 2, 4 to 6 weeks)
- Scripted questionnaire and explanation texts with a helpline and a child-trauma psychologist.
- Tests with teenagers on tone, trust and whether they would keep it installed.
- Parent-alert rules per age band, signed off by counsel.
- Wording and limits of the familiarity question and quiet period, reviewed by the helpline: may a child silence a contact at all, and is 30 days the right maximum.

### Phase 4: closed pilot (6 to 8 weeks)
- DPIA complete. 20 to 50 families recruited with a partner organisation.
- Measure check-ins per child per week, dismissal rate, uninstall rate, helpline taps. No content leaves the device; only counts, with consent.

### Phase 5: Play release, then iOS companion
- Play listing with full disclosure and declarations.
- iOS companion without message reading: help directory, check-in, Apple's nudity framework inside the app only.

## 8. Biggest risks

| Risk | Mitigation |
|---|---|
| §184b/c exposure through photo handling | Legal opinion first; memory-only analysis; drop the feature if needed |
| Google rejects Accessibility use or the listing | Ask early; design to work on notification access alone |
| False alarms destroy the child's trust | High threshold, per-contact accumulation, cap on check-ins, familiarity layer with quiet period, pilot metrics |
| Child silences the one contact who is the danger (known groomer, classmate blackmailer) | Hard threats never silenced, strong grooming ends the quiet period, periods expire, child can undo |
| Missed case creates liability | No "protects" claims; position as a prompt to seek help |
| App reused for coercive control | Always visible, no content to parents, no remote access |
| OS and messengers close the capture route | Accept; keep the helpline and education value independent of capture |

## 9. Unverified items that matter most

- Whether transient on-device image analysis is "possession" under §184b/c.
- What each messenger's notifications actually contain on current Android.
- Google's stance on a child-first listing.
- AI Act and chat-control dates (secondary sources only; EUR-Lex was unreachable).
- Battery cost of always-on classification.
- Licence terms for PAN12, the translated German corpus and the model weights.
