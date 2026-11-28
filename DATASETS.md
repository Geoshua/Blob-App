# Child-safety app: dataset shortlist

Date: 2026-11-28. Summary of four catalogues in `research/datasets/`. Each claim there carries its source URL and a verified / not verified mark. Nothing was downloaded. Not legal advice.

- `A-grooming-text.md`: grooming and predator chat corpora
- `B-sextortion-scam-text.md`: sextortion, threat and scam text
- `C-benign-and-synthetic.md`: ordinary chat as negatives, synthetic generation
- `D-image-nudity.md`: nudity classifiers, image data, fairness sets

## 1. Verdict

There is not enough licensed public data to train this product well. Public data is enough for a first prototype and for rules. A shippable model needs data you collect yourself or obtain through a partner.

## 2. What can be used

| Purpose | Use | Licence position | Limit |
|---|---|---|---|
| Grooming, English | PAN12 and its relatives | Zenodo record states no licence; source site (Perverted-Justice) grants no reuse licence found | All public grooming sets are one family: adult decoys, 2003 to 2012 |
| Grooming, German | Mittweida machine-translated sets | CC BY 4.0 | Translated from the same family; authors say translated tests overestimate real performance |
| Grooming baseline | Sony grooming-risk classifier (model only) | Apache 2.0 | English only, no data released |
| Scam and smishing | UCI SMS Spam, Mendeley smishing sets, LoveFraud02 | CC BY 4.0 | Adult-targeted scams |
| Threat language | ThreatCore, Jigsaw `threat` label | Apache 2.0, CC0 | Generic threats, not sextortion |
| Multilingual abuse signal | textdetox (de, ru, uk, ar) | OpenRAIL++ | Generic toxicity |
| German spam augmentation | tanaos German synthetic spam | MIT | Synthetic |
| Sextortion rules | Bristol Scam Survivors reports (23,705 reports) | Conflicting: CC BY 4.0 vs non-commercial | Adult-skewed victim reports; use for rule mining only until Bristol confirms |
| Nudity images | Platform classifier if accessible; else Bumble Private Detector as fine-tune base | Apache 2.0 | Third-party access to Android's classifier not verified |
| Image fine-tuning | Own consented shoot, Met Open Access, Wikimedia Commons art, filtered Open Images | CC0 / CC BY | Benign hard negatives only |
| Fairness testing | FACET, FHIBE, Casual Conversations, Monk Skin Tone Examples | Consent-based; commercial-evaluation wording not verified for three | Evaluation only |

## 3. Evaluation only

- TUT-100 (German, Turkish, Ukrainian items; training forbidden; gated)
- PreScam (real conversational scams; on request)
- SITO (Ukrainian; authors ask for evaluation-only use)
- COVA-X, Fraud-R1, SCAMBENCH (non-commercial)
- BoTox, GerMS-AT (closest German threat and sexism sets; restricted or non-commercial)

## 4. Avoid

- **LAION-derived and scraped NSFW image sets.** Stanford found 3,226 suspected abuse-image entries in LAION-5B in 2023. The Canadian Centre for Child Protection found about 680 abusive images of minors in the NudeNet dataset in October 2025. UnsafeBench is drawn from LAION-5B.
- **NudeNet model.** AGPL-3.0 and undisclosed training data.
- **Scraped Discord, Twitch, Reddit and Telegram chat sets.** Licences are declared by uploaders, not by the people who wrote the messages.
- **Re-uploads of Perverted-Justice data stamped CC BY** without evident authority.

## 5. Gaps no dataset fills

1. Real grooming chats with real children, in any language.
2. Any labelled sextortion chat with minors.
3. Native German, Turkish, Arabic, Ukrainian or Russian grooming, threat or coercion data.
4. Modern German teen chat licensed for a commercial product. The good corpora (What's up, Switzerland?; MoCoDa 2) are non-commercial or research-only.
5. Family, coach and teacher messages as hard negatives.
6. Lawful explicit-image test data. Sensitivity on minors can never be measured directly.

## 6. Synthetic data: limited help

- LURE synthetic grooming chats are distinguishable from real ones at 91% accuracy; labels transfer to real offender lines at 0.35 to 0.49 accuracy.
- No study trains on synthetic grooming data and tests on real teen chat.
- Anthropic's usage policy bars generating grooming content; other providers bar sexual content involving minors. Whether defensive synthetic text is allowed under Llama and Gemma terms is unclear.
- §184b StGB also penalises fictional content. Synthetic harmful data must stay non-explicit and needs legal sign-off.

## 7. How to fill the gaps

1. **Collect benign German teen chat yourself.** Role-play collection with parental consent, following the FBK Italian WhatsApp study (ages 12 to 13). This is the highest-value step: false alarms on normal chat decide usability.
2. **Approach the Mittweida group.** They hold 156 real German conversations from five police cases, not public. A joint evaluation is the realistic ask.
3. **Ask Bristol** to confirm the licence of the sextortion reports in writing.
4. **Sextortion rules first.** Build from the published script descriptions (Thorn, C3P), then add reviewed, non-explicit synthetic variants with native-speaker checks per language.
5. **Image true positives.** Only through an authorised hotline or vendor running a blind evaluation and returning aggregate numbers. No German programme was found; it is an enquiry to make.

## 8. Test design

- Split by offender and source file; deduplicate across PAN12, PANC, ChatCoder2 and the translations, since they overlap.
- Hold one set out entirely as a cross-dataset test.
- Measure false-positive rate on 10,000 to 30,000 real benign windows. For 75 to 90% precision at one harmful chat per 1,000, the false-positive rate must be about 0.01 to 0.03%.
- Report per language and, for images, per skin-tone group in both directions.

## 9. Questions for a lawyer

- May a model trained on Perverted-Justice text be shipped commercially?
- Do model weights count as derivatives under non-commercial, no-derivatives or share-alike licences?
- Limits on generating synthetic harmful text under §184b.
