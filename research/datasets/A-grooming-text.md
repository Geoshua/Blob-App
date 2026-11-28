# A – Datasets for online-grooming / sexual-predator detection in chat text

Research date: 2026-11-28. Defensive catalogue only: nothing was downloaded, no message content is reproduced. "Verified" = I read it on the cited primary page/paper in this session. "**not verified**" = I could not confirm. Licence/legal remarks are my reading of the licence text, **not legal advice**.

Tooling notes: `web_extract` was unavailable (search-only backend), so pages were fetched with curl, a browser session, or Hugging Face / figshare / GitLab / GitHub JSON APIs. Blocked from my network: Zenodo via curl (403; read via browser instead), MDPI (403; abstract via Crossref), chatcoder.com (no response), Aston FoLD (JS-only), Kaggle (no API; search-engine snippets only).

---

## 0. Headline findings (read this first)

1. **Every public real-chat grooming corpus is Perverted-Justice (PJ) derived**: adult volunteers posing as minors, mostly 2003-2012, English, no real child's messages, no extortion ([Prosser et al., ACM CSUR 2026](https://dl.acm.org/doi/fullHtml/10.1145/3806384); [Vogt et al. 2021](https://aclanthology.org/2021.acl-long.386.pdf)). PAN12, PANC, ChatCoder2, PJZ/PJZC, the Mittweida German sets, the Zenodo "Extended" set, and the Hugging Face copies all share this root. Treat them as **one dataset family** with correlated biases, not as independent evidence.
2. **No licence in the whole family is clean for a commercial, shipped model.** PAN12's Zenodo record shows "Open" access but no licence/rights field ([Zenodo 3713280](https://zenodo.org/records/3713280), browser read). PJ's own pages show no reuse licence in the text I read ([perverted-justice.com](http://www.perverted-justice.com/)). Several re-uploads stamp CC BY 4.0 on PJ-derived material they have no evident authority to relicense (§2.6, §2.7, §3.2). The PANC authors' own README says: "Do not use models trained with this data in practice" ([eSPD-datasets README](https://gitlab.com/early-sexual-predator-detection/eSPD-datasets/-/raw/master/README.md)).
3. **German**: only machine-translated PJ-derived data is public (Mittweida, figshare, CC BY 4.0). The authors' own result: scores on machine-translated test data **overestimated** real German performance; they evaluated on 156 manually labelled German conversations from five **closed** law-enforcement cases ([abstract via Crossref](https://api.crossref.org/works/10.3390/info17090831)). That real German set is not public.
4. **Turkish, Arabic, Russian, Ukrainian: no public grooming-chat corpus found** (searches in each language; §5). Only the gated vendor benchmark TUT-100 has German, Turkish and Ukrainian items, and it forbids training.
5. **Sextortion, modern-platform grooming (Snapchat/Instagram/TikTok/Discord), emoji, voice/image requests: uncovered** by real public data.

---

## 1. Summary table

Legend: Verdict T = usable for training (with caveats), E = evaluation only, A = avoid. "Comm." = commercial use of a model shipped in an app.

| # | Dataset | Year | Size | Lang | Label granularity | Positives / negatives from | Access | Licence (as verified) | Comm. use | Model redistribution | Verdict |
|---|---|---|---|---|---|---|---|---|---|---|---|
| 1 | **PAN-2012 SPI** | 2012 | whole collection: 11,350 PJ + 50,510 + 28,501 + 267,261 other chats; 30% released as "training" ([overview](https://downloads.webis.de/pan/publications/papers/inches_2012.pdf)); ~222k segments, 2.58% grooming per [Vogt 2021](https://aclanthology.org/2021.acl-long.386.pdf) | EN | Author-level (predator IDs) + predator-line IDs; no per-line ground truth for all chats | PJ decoy chats (+); IRC and Omegle (−) | Open download, [Zenodo 3713280](https://zenodo.org/records/3713280) (91.2 MB zip) | **None stated** on the record | **Unclear / not verified**; no grant | not verified | **T (patterns only, small share) + E-in-distribution**; never the sole test |
| 2 | **PANC** (derived) | 2021 | 32,510 chats, 3,179 grooming (9.78%) ([Vogt 2021](https://aclanthology.org/2021.acl-long.386.pdf)) | EN | Whole-chat; supports early detection | CC2 predator chats (+) + PAN12 non-predator segments (−) | Rebuild with scripts ([GitLab](https://gitlab.com/early-sexual-predator-detection/eSPD-datasets)); needs PAN12 + CC2 | Code: MIT ([LICENSE](https://gitlab.com/early-sexual-predator-detection/eSPD-datasets/-/raw/master/LICENSE)); data: inherits | Authors say do not use models in practice | inherits | **E (early-detection behaviour) / A for training the shipped model** |
| 3 | **ChatCoder2 (CC2)** | 2011 | 497 full predator chats; 155 with per-message labels ([Vogt 2021](https://aclanthology.org/2021.acl-long.386.pdf)) | EN | Message-level communicative tags in subset | PJ (+) only; no negatives | By request to April Edwards per README ([chatcoder.com/data.html](https://www.chatcoder.com/data.html), page unreachable for me) | not verified | not verified | not verified | **T for stage/tag features if access granted; otherwise skip** |
| 4 | **PJ raw archive** | 2003-2019 | PAN12 table: 11,350 chats; 622 convicted predators per [Koutli thesis repo](https://github.com/helenkoutli/PervertedJusticeDataset) | EN | Transcript (predator/decoy speaker known) | Real convicted offenders + adult decoys | Site still served HTTP 200 on 2026-11-28 ([perverted-justice.com](http://www.perverted-justice.com/)); scraping required | **No licence found** | **Avoid scraping** | n/a | **A** (use via vetted derivatives only) |
| 5 | **PJZ / PJZC** (Milon-Flores & Cordeiro) | 2022 | PJZ 13,822 convs (1,104 PJ + 12,718 IRC "Zig"); PJZC 21,070 (+7,248 ChitChat) per the [Mittweida MA thesis](https://monami.hs-mittweida.de/files/16399/Stickler_MA.pdf) | EN | Whole conversation | PJ from 2013+ (+); IRC #zig chat 2017-21 and student ChitChat (−) | Source paper [KBS 240:108017](https://doi.org/10.1016/j.knosys.2021.108017); standalone host **not verified** (GitHub search found none); conversions inside figshare #8 | not verified | not verified | not verified | **E (newer PJ + different negatives)**; best "least-PAN12" English set |
| 6 | **VTPAN** (Villatoro-Tello subset of PAN12) | 2012-21 | ~10% of PAN12 ([Prosser 2026](https://dl.acm.org/doi/fullHtml/10.1145/3806384)) | EN | Whole segment | as PAN12 | Rebuild script in eSPD repo | inherits | inherits | inherits | **A** (strict subset of #1) |
| 7 | **Mittweida German MT corpora** (figshare) | 2026-08-06 | 283 MB zip `machine_translated_datasets.zip`; four English sources (PJZ, PJZC, VTPAN, PAN12) translated, with/without German-Catalan backtranslation ([figshare API](https://api.figshare.com/v2/articles/33173510)). Per-set counts: not verified | **DE** (informal chat register) | As sources | PJ-derived + IRC/Omegle/ChitChat negatives | Open download, [figshare 33173510](https://doi.org/10.6084/m9.figshare.33173510) | **CC BY 4.0** (figshare field) | Licence permits; upstream PJ rights unresolved | CC BY allows with attribution; upstream unresolved | **T (German bootstrap, down-weighted) + A as only German test** |
| 8 | **Sony Interactive grooming-risk-classifier** | 2026 | **No data released**; model only | EN (not validated elsewhere) | Conversation score | NCMEC-reported cases (in-house) | Weights on [HF](https://huggingface.co/sonyinteractive/grooming-risk-classifier) / [GitHub](https://github.com/sonyinteractive/grooming-risk-classifier) | Model: Apache 2.0; base EmbeddingGemma has Gemma terms (**not verified**) | Apache allows; Gemma terms not verified | Apache allows | **Not a dataset. Use as external baseline/teacher for evaluation, not as a data source** |
| 9 | **LURE** (synthetic, phase-labelled) | 2026-10 | 2,121 exchanges, 7 tags, 4 phases ([arXiv 2610.15908](https://arxiv.org/abs/2610.15908)); IEEE DataPort package says 2,579 utterances, public part = limited `sample_dataset.csv` ([IEEE DataPort](http://ieee-dataport.org/documents/lure-luring-theory-utterances-research-grooming-exchanges)) | EN | Exchange/utterance: tag, phase, emotion | Synthetic from 8B refusal-ablated Llama-3.1 using 337 PJ seed lines | **Vetted access, data-use agreement**, request via corresponding author | Custom restricted licence | Probably no (research orgs; terms not seen) | Not verified | **T for augmentation only if granted**; 91% real-vs-synthetic separability |
| 10 | **Child-Safety Alignment Dataset** (Fikeis & Kordík) | 2026 | 79,193 synthetic child-AI interactions, 27 risk categories, ages 6-12 / 13-17 ([HF](https://huggingface.co/datasets/fikeisjan/child-safety-alignment-dataset); [WOAH 2026](https://aclanthology.org/2026.woah-1.19)) | EN | Harmful vs safe + taxonomy | Fully synthetic; **child-with-chatbot**, not groomer-child chat | Gated, manual, institutional email only | "research-use-only"; **no commercial use without written permission**; no redistribution of data or derived subsets | **No** | Derived subsets barred; model status unclear | **A for this app** (wrong interaction type, no commercial use) |
| 11 | **TUT-100** (Tuteliq) | 2026-05-29 | 158 synthetic JSON conversations; 10 multilingual positives; 60 hard negatives; 27 controls ([HF card](https://huggingface.co/datasets/tuteliq/tut-100)) | 16 incl. **DE, UK, TR**; no AR, RU | Per-turn tactic labels (7 tactics) + conversation verdict | Synthetic composite by vendor | Gated, manual; 12-month term; ≤5 named users | Tuteliq Access Agreement v1: **evaluation/benchmarking only, no training, no redistribution** | Evaluating own product is arguably "evaluation of child-safety detection systems"; confirm in writing | n/a | **E only (DE/UK/TR smoke test)**; vendor-authored; n too small for stats |
| 12 | **CASC Chat Grooming Dataset** (REPHRAIN / Durham Police) | 2025-26 | Size not stated; "significantly constrained in size" | EN (UK) | Not stated; stages mentioned | Real police-provided chat logs, anonymised | **"Not currently hosted. Access for research purposes only."** ([REPHRAIN](https://rephrain.ac.uk/casc-chat-grooming-dataset)) | not stated | Almost certainly no | not verified | **Not obtainable now. Ask; do not plan on it** |
| 13 | **Extended Online Grooming Transcript Dataset** (Street et al.) | 2025-06-07 | 69.5 MB: `convictions.csv` 51.8 MB, `archive.csv` 2.7 MB, `discord.csv` 15.0 MB; paper's "Discord PJ" = 137 transcripts ([NTU](https://ntu-repository.worktribe.com/output/2681231/developing-an-extended-online-grooming-dataset-to-evaluate-the-robustness-of-context-determination-using-bert)) | EN | Message-level actor label (1 predator / 0 decoy) | PJ convictions + PJ archive + files from a Discord server run by PJ-associated people | Zenodo [10.5281/zenodo.15554092](https://doi.org/10.5281/zenodo.15554092) | Landing page: CC BY 4.0; **REST API returns 410 "record has been deleted"** (inconsistent; browser read) | Relabel of third-party material; invalid in practice | No | n/a | **A** (status unstable, provenance weak, positives only) |
| 14 | **curated PJ Dataset** (Faraz, IEEE DataPort) | 2023 | 71 PJ chats (2013-2016) per [Mittweida thesis](https://monami.hs-mittweida.de/files/16399/Stickler_MA.pdf) | EN | Chat | PJ | [IEEE DataPort](https://ieee-dataport.org/documents/curated-pj-dataset) (landing page live); thesis says no longer public; file access **not verified** | "Creative Commons Attribution" on page | Upstream unresolved | n/a | **A** (tiny, subset of PJ) |
| 15 | **Koutli cleaned PJ** (GitHub) | 2023 | 622 convs, separate officer/predator files ([README](https://github.com/helenkoutli/PervertedJusticeDataset)) | EN | Whole conv, speaker-split | PJ | Open GitHub | **No licence file** (GitHub API: `None`) | No (all rights reserved by default) | n/a | **A** |
| 16 | **PJ AV Corpus** (Halvani) | 2026-05-13 | 520 authorship-verification cases | EN | Same/different author | PJ, topic-masked | Zenodo [20157078](https://zenodo.org/records/20157078) | "**Copyrighted Material, No Redistribution**" | No | n/a | **A** (wrong task; shows how rights holders see PJ text) |
| 17 | **Aston FoLD "Perverted Justice Chatlogs"** | 2024 | "Full archive of chatlogs" per catalogue snippet; size not verified | EN | Transcript | PJ | Controlled-access repository ([FoLD](https://fold.aston.ac.uk/dataset/63); page JS-only) | Access agreement: not read | not verified | not verified | **Only as a legitimate route to PJ if you need full archive; check terms** |
| 18 | **LiveMe public-stream chat** (Lykousas & Patsakis) | 2019 | 39,382,838 messages, 1,428,284 users, 293,271 broadcasts ([Zenodo 3560365](https://zenodo.org/records/3560365)) | Multi (mostly EN) | **Unlabelled**; paper analyses grooming patterns | Public live-stream chats of adult-content streamers | Restricted; request; "research and non-commercial use" | Non-commercial | **No** | not verified | **A for training; no labels, adult-content context, user chats of unknown ages** |
| 19 | **Youth Instagram DMs** (Razi et al., CSCW 2023) | 2023 | 150 teens donated 15,547 convs, 326 "sexually risky" ([paper](https://stirlab.org/wp-content/uploads/sliding_into.pdf)) | EN | Conversation, participant-labelled risk | **Real minors' private messages** | No public release statement found | not verified | n/a | n/a | **Not obtainable; best-quality model of the "right" data. Contact authors only for a collaboration** |
| 20 | **MovieStarPlanet** (Cheong et al. 2015) | 2015 | not verified | EN (game chat) | Not verified | Real child-platform chats | **Private** ([Prosser 2026](https://dl.acm.org/doi/fullHtml/10.1145/3806384)) | n/a | n/a | n/a | **Not obtainable** |
| 21 | **Romanian PAN12 translation** (HF `CristinaMierla/…`) | 2024 | 13,186 translated training chats | RO | Author-level | PAN12 via machine translation | Open HF | **None on card** | not verified | not verified | **A** (not a target language; no rights) |
| 22 | **`Kristo4/pan12-sexual-predator-chronological`** (HF) | 2026-08 | 100k-1M rows | EN | Per-message label (1 = predator) | PAN12 re-upload | Open HF | **Card says CC BY 4.0**; Zenodo original has none stated | Do not rely on it | n/a | **A** (use the Zenodo original; licence relabel unfounded) |
| 23 | **`Brandon-h/offensive-and-grooming-dataset`** (+ copy `Annamantula/…`) | 2023 | 10k-100k rows | ES | 5 classes incl. "GP" possible grooming | **OffendES + machine-translated Reddit sexism data, not grooming chats** ([card](https://huggingface.co/datasets/Brandon-h/offensive-and-grooming-dataset)) | Open HF | Apache-2.0 on card (but derived from other licences) | Not safe | n/a | **A (mislabelled: "grooming" class is not grooming evidence)** |
| 24 | **Osprey backtranslation sets** | 2025 | PAN12 translated into 8 languages | 8 (incl. DE) | As PAN12 | PAN12 | Code [fani-lab/osprey](https://github.com/fani-lab/osprey); translated data not confirmed hosted | not verified | not verified | not verified | **A as data; useful as method** ([COLING 2025](https://aclanthology.org/2025.coling-main.160.pdf)) |

Not grooming-chat detection, so out of scope but frequently surfaced by "child safety" searches: `handshake-ai-research/CAREBench` (500 single-turn prompts to test LLM assistants, CC BY 4.0, [HF](https://huggingface.co/datasets/handshake-ai-research/CAREBench)) and `korabench/kora-v2` (synthetic child-chatbot conversations, CC BY 4.0 but "not to train models on it", [HF](https://huggingface.co/datasets/korabench/kora-v2)). `electricsheepafrica/africa-sextortion` is a 10,000-row **tabular, synthetic** table, English, licence "other" ([HF](https://huggingface.co/datasets/electricsheepafrica/africa-sextortion)): not usable for text training. `BarbarikaAI/BRBK_grooming_kit_dataset` is a robotics set about pet grooming, irrelevant ([HF](https://huggingface.co/datasets/BarbarikaAI/BRBK_grooming_kit_dataset)).

---

## 2. Notes on the dataset family that matters

### 2.1 PAN-2012 (and why it keeps misleading)
- Composition (verified in the [PAN12 overview](https://downloads.webis.de/pan/publications/papers/inches_2012.pdf)): predators 142 (train) / 254 (test) unique users; training chats ≤150 messages: 2,723 PJ vs 14,571 + 6,569 + 43,064 others; chats were cut at 25-minute gaps; nicknames replaced by IDs and some emails removed.
- Negatives come from different platforms than positives, so classifiers can learn platform style rather than grooming; positives are decoy chats, negatives are not ([Prosser 2026](https://dl.acm.org/doi/fullHtml/10.1145/3806384)). Omegle negatives include cybersex; IRC negatives are mostly tech talk ([overview](https://downloads.webis.de/pan/publications/papers/inches_2012.pdf); [Razi 2023](https://stirlab.org/wp-content/uploads/sliding_into.pdf)).
- Ethics: real offenders' text, pseudonymised; the "victims" are adults, so no children's data (a genuine advantage for your GDPR file). Offenders' sexual speech is third-party personal data; keep the training corpus off devices and out of the APK.
- The meta-analysis, SBERT and Llama numbers in 01-detection-ml.md all sit on this corpus. I did not re-verify them here.

### 2.2 PANC
Rebuild-only: needs PAN12 plus ChatCoder2, which is by request ([README](https://gitlab.com/early-sexual-predator-detection/eSPD-datasets/-/raw/master/README.md)). Positives are whole chats, negatives are PAN12 *segments*, so length is a trivial cue ([Prosser 2026](https://dl.acm.org/doi/fullHtml/10.1145/3806384)). Keep for early-detection evaluation (messages-until-alert), not as a deployment proxy.

### 2.3 ChatCoder2
Only source of per-message communicative tags (mapped to grooming phases). The LURE paper states the ChatCoder subset has 288 transcripts coded automatically with a 475-phrase dictionary and 55 coded by trained humans ([LURE](https://doi.org/10.48550/arxiv.2610.15908)); Vogt reports 497 chats/155 labelled. These two counts differ and I could not reconcile them (different versions or definitions): **not verified**. Useful if you want stage-aware training; request through the maintainers.

### 2.4 Mittweida German corpora (figshare)
- Verified: CC BY 4.0, 283,178,044-byte zip, created 2026-08-06, funded by ESF Plus with FZ forensic.zone GmbH ([figshare API](https://api.figshare.com/v2/articles/33173510)). Paper: [Information 17(9):831](https://doi.org/10.3390/info17090831), CC BY 4.0.
- Verified findings: PJZC gave best quality estimate and most robust detection on real German conversations; translated-test performance overestimated real-world performance; backtranslation helped only a little and inconsistently ([abstract](https://api.crossref.org/works/10.3390/info17090831)).
- Thesis caveat: in the earlier Master's thesis the German VTPAN variant could not be completed because the CSV structure lost speaker turns ([Stickler MA](https://monami.hs-mittweida.de/files/16399/Stickler_MA.pdf)). Whether the journal's figshare release fixed this: **not verified**; inspect before use.
- Interpretation (mine): translated PJ keeps English-language grooming scripts and US context (e.g. US slang, platform habits). It teaches "what PJ offenders say, in German words", not how German offenders or German teenagers talk.
- Verdict: use as a weak German *bootstrap* for the small encoder, with augmentation by your own real German hard negatives; never the only German test.

### 2.5 Sony Interactive grooming-risk-classifier
Verified: 303,060,225-parameter EmbeddingGemma-300m-based scorer, 2048-token context, test AUPRC 0.851 on an English held-out set from NCMEC-reported cases, top-10% precision 0.93/recall 0.44, English only, "not validated in other languages", training data and code not released ([README](https://github.com/sonyinteractive/grooming-risk-classifier)). Apache 2.0 for the release. Use: a **reference baseline** to compare against on your own held-out data and a way to measure how much a PAN12-trained model disagrees with a model trained on real reported cases. Do not treat its 0.851 as your number.

### 2.6 LURE and IEEE DataPort
- Verified: 2,121 unique exchanges (arXiv) vs 2,579 utterances (DataPort card); generated with Llama-3.1-8B-Instruct-abliterated seeded from 337 curated seed lines; 7.1% of groomer messages equal a seed line; real-vs-synthetic discriminator 91% accurate; seed material, random seeds and refusal-handling components withheld ([LURE paper](https://arxiv.org/pdf/2610.15908)). Corpus released only under vetted-access data-use agreement; the public DataPort package carries a limited sample.
- Because the seeds are PJ lines, LURE inherits the PJ decoy bias and adds a detectable synthetic fingerprint.
- Verdict: small, English, restricted: optional augmentation if the licence permits commercial model training; ask before relying on it.

### 2.7 Zenodo "Extended Online Grooming Transcript Dataset" (Street et al.)
Adds PJ archive pages and files from a Discord server run by PJ-associated individuals (decoy transcripts not on the main site). Mixed signals: DOI landing page and search show it open under CC BY 4.0 with 69.5 MB; the Zenodo API says the record was deleted. Rights of those files cannot be CC BY from the depositor. Avoid, and do not cite a licence from this record.

### 2.8 Vendor / industry efforts with no public data
- Tech Coalition: a Korean/English grooming classifier built from >4 million labelled lines and 50,000 conversations by an APAC member company; data not public ([Tech Coalition 2025 review](https://technologycoalition.org/news/2025-year-in-review)). Shows what industry data looks like; not available to you.
- Tuteliq Detect (model) sits on vendor-authored synthetic data, see [01-detection-ml.md](../01-detection-ml.md) §2.1.

---

## 3. Public models trained on this family (do not mistake for clean data)
- `chatcompanion/compAnIonv1` (MIT licence on the model card; BERT-CNN, 110M params) trained on PAN12 and PJZC, "no new labeling", positives from PJ evidence ([HF card](https://huggingface.co/chatcompanion/compAnIonv1); [GitHub README](https://github.com/chatcompAnIon/chatcompAnIon)). An MIT label on weights does not clear the training-data rights.
- Assorted Hugging Face fine-tunes (e.g. DistilBERT on "PAN12 + NPS Chat", [erikaecl/hansen-grooming-distilbert](https://huggingface.co/erikaecl/hansen-grooming-distilbert)). Unvetted; ignore.
- `podoya/KoBART_Online_Grooming_Detection` (Korean) exists on HF; the paper behind it is Korean-translated PAN12 ([ACM SAC 2025](https://doi.org/10.1145/3672608.3707796)); data not public to my knowledge, **not verified**.

---

## 4. Hugging Face / Kaggle sweep (provenance assessment)
Queries run against the HF API: grooming, predator, pan12, sextortion, "child safety", cybergrooming, "sexual predator", csae. Everything relevant is in the table (#10, #11, #21-23 and the out-of-scope notes). Findings:
- **No HF dataset with real non-English grooming chats exists.** The only multilingual items are the gated synthetic TUT-100 and machine translations of PAN12.
- Provenance red flags: licence stamped on PAN12 re-uploads (#22), a "grooming" label created from offensive-language and sexism data (#23), synthetic tabular "sextortion" (electricsheepafrica).
- **Kaggle:** search-engine queries (site:kaggle.com for grooming/predator/PJ/PAN12) returned only unrelated items (sex-offender registries, phishing, Discord dumps, generic security chats). I found **no grooming-chat dataset on Kaggle**. I could not query Kaggle's own search (no API without login), so absence is "not found", not proof.
- Treat any Kaggle/HF copy of PAN12 as an unverified mirror of the Zenodo original.

---

## 5. Non-English grooming coverage (what exists)

| Language | Result |
|---|---|
| German | Mittweida MT sets (public, translated); 156 real German conversations from five closed cases (not public, [abstract](https://api.crossref.org/works/10.3390/info17090831)); BKA CERES project researches grooming but I found no data release ([BKA](https://bka.de/DE/UnsereAufgaben/Forschung/ForschungsprojekteUndErgebnisse/Internetkriminalitaet/Ceres/Ceres.html)); TUT-100 has German positives (gated, eval only). |
| English | PJ family (§2); CASC (not hosted); Razi (not released). |
| Spanish | A Spanish corpus-pragmatic study of CSEAM requests in grooming exists ([UPV](https://riunet.upv.es/entities/publication/306520b0-691e-47bc-9ee8-ddac715b0b70)); release not verified. HF "grooming" Spanish set is mislabelled (#23). |
| Dutch | No Dutch grooming corpus found (searches only surfaced Dutch abusive-language and Netlog chat corpora, which are not grooming data). |
| Turkish | Nothing found beyond TUT-100 items. |
| Arabic | Nothing found; TUT-100 does not list Arabic. |
| Russian | Nothing found; TUT-100 does not list Russian. |
| Ukrainian | TUT-100 items only. |
| Korean | Tech Coalition classifier and KoBART study; data not public. |
| Romanian | MT of PAN12 (no licence). |

---

## 6. Ranked shortlist (what to actually use)

Ranking balances rights, relevance and honesty of labels. Nothing here is a clean commercial licence; get a lawyer's view before shipping a model trained on PJ-derived text.

1. **Your own data (outside this catalogue, but the real answer):** hard-negative German chat from consented volunteers (teens' ordinary chat, parent/coach/peer texts), written/role-played grooming-and-sextortion *scenarios* by trained staff, and, if obtainable, a **law-enforcement-sourced German evaluation set** via a research partner (the Mittweida group already holds 156 convs from five cases). This is the only way to get German, Turkish, Arabic, Ukrainian and Russian coverage.
2. **Mittweida figshare German sets (CC BY 4.0):** German bootstrap for training the encoder, low weight; use PJZC-derived part first (best in the authors' real-data test).
3. **PAN12 (Zenodo) + PJZC-style sources:** training for English "explicit/escalation patterns" and for cross-lingual transfer; accept that its F1 is in-distribution only. Use a small share and heavy augmentation with non-platform-specific negatives.
4. **ChatCoder2 (request):** stage/tag supervision for the grooming-stage layer, if access is granted.
5. **TUT-100 (request):** evaluation-only DE/UK/TR smoke test with per-tactic labels. Check the agreement's wording first for a commercial app.
6. **Sony model as a baseline** (not a dataset).
7. **LURE (vetted):** optional augmentation if commercial use is allowed.

Do not use: HF "grooming" Spanish set, Romanian MT, Kristo4 re-upload, Zenodo "Extended" set, Koutli/curated PJ copies, PJ AV corpus, Child-Safety Alignment Dataset, KORA/CAREBench (assistant testing).

---

## 7. Gaps (no dataset covers these)

- **Real minors' side of the chat** (all PJ victims are adult decoys; Razi is the only teen data and it is private).
- **Sextortion**: PJ contains no extortion ([Prosser 2026](https://dl.acm.org/doi/fullHtml/10.1145/3806384)). No labelled public sextortion chat set (see 01-detection-ml.md §1.2).
- **Modern platforms, emoji, voice notes, image requests, cross-platform moves** (PJ is 2000s IRC/AIM style).
- **Native German, Turkish, Arabic, Ukrainian, Russian grooming** and code-switching (Turkish-German, Russian-Ukrainian, Arabic dialects, Arabizi).
- **Realistic prevalence**: ordinary teen chat at ≪1% positives; PAN12 is 2.58% and enriched.
- **Benign look-alikes:** coaches, older siblings, flirty teen-teen chat, family role-play (a known false-positive source in real child chats, [Prosser 2026](https://dl.acm.org/doi/fullHtml/10.1145/3806384)).
- **Turn-level labels** for real chats (only 155 CC2 chats).
- **Long-term, multi-session grooming** over weeks.
- **Group chats and gaming chat** (PAN12 mostly two-party).

---

## 8. Proposed train / validation / held-out design

Principles: (a) everything from one source family is one "domain" and must not straddle splits; (b) report per-source results, never one pooled number; (c) the headline metric is precision at fixed recall under realistic prevalence, per language.

**Training pool (all offline-reproducible, none shipped in the APK)**
- English: PAN12 train part (PJ pre-2013 + IRC/Omegle) + PJZC-style negatives; optionally LURE (if licensed). Balance platform cues by adding *same-register* negatives (casual teen-style chat from consented/own sources), so platform is not predictive.
- German: Mittweida PJZC + PAN12-German (down-weighted), plus own German hard negatives.
- Other languages (TR, AR, UK, RU): no real positives exist. Options: translate with a good MT system and **mark as synthetic-translated**; train a multilingual encoder on English+German and treat other languages as zero-shot until you have local evaluation data.
- Add stage-aware supervision from CC2 if you obtain it.

**Validation (model selection, thresholds)**
- Held-out slices *by source family and by predator* (PAN12 test authors are disjoint from train by design; keep PAN12 predator-level split). Add German validation: a slice of Mittweida data **plus** the own hand-written German scenarios. Do not tune thresholds on translated data alone, because it overestimates real performance ([Mittweida abstract](https://api.crossref.org/works/10.3390/info17090831)).

**Held-out tests (touch once per release)**
1. **Cross-dataset test A: PAN12 test (different negatives than train if you train on PJZC) AND PJZC, whichever you did not train on.** Pick the pair so that train and test differ in *both* the PJ vintage and the negative source (PJ ≥2013 and Zig/ChitChat vs PJ ≤2012 and IRC/Omegle). Report the drop; expect large.
2. **Cross-dataset test B (pure, never trained, never tuned): a "different-collector" corpus.** Ranked options: (i) a **real German/UK law-enforcement set via the Mittweida group or the CASC/REPHRAIN team** under a research agreement, (ii) **TUT-100** (synthetic, vendor-authored, eval-only; best truly independent multilingual probe, though it measures agreement with one vendor's taxonomy), (iii) the **Sony model** run on your held-out set as a reference scorer. If neither (i) nor (ii) is obtainable, hold out **all of PJZC** from every stage and treat it as the pure test.
3. **Realistic-prevalence stress test:** take ≥100k benign messages/threads (own consented teen chat, ordinary German dialogue corpora) and inject known positives at 0.1% and 1%; report PPV and alerts per child per month at your operating point (arithmetic in 01-detection-ml.md §4.2). This is the metric that matters for a parent-facing alert.
4. **Hard-negative suite:** coaches, relatives, flirtation between similar-age peers, family role-play, gaming banter, sexual education questions. Report false-positive rate per category.
5. **Per-language smoke tests** (TR, AR, UK, RU): tiny, native-speaker-written scenario sets and benign chats; report only as "unvalidated, indicative" and keep these languages in a lower-confidence tier in the app (e.g. do not auto-alert).

**Anti-leakage rules**
- Split by **predator/author and by source file**, never by segment (PAN12 already splits users; PANC rebuilds can leak because CC2 and PJ overlap; the Street/Zenodo and Koutli copies overlap PAN12's PJ portion, since "80% of an earlier iteration of the PJ dataset is included in PAN12", [Street et al.](https://arxiv.org/abs/2409.07958)).
- De-duplicate across PAN12, PANC, CC2, PJZ(C), the Mittweida translations and any translated copies before splitting (translation hides duplicates; dedupe on source IDs).
- Run a shingle leak check against TUT-100 only if you train on anything synthetic, and keep TUT-100 out of all training and prompt-tuning for the local LLM too (the agreement forbids training/fine-tuning/distillation).
- If you prompt the local LLM with examples, those examples must not come from the test sets.

---

## 9. Open questions and unverified items

- Exact licence/terms for PAN12 (Zenodo shows none), for ChatCoder2, and for PJ's own archive; whether PJ transcripts may be used commercially at all. **Needs legal advice and, ideally, written permission from the Perverted Justice Foundation and the PAN/Webis organisers.**
- Whether a model trained on PJ-derived text can be shipped in an app (GDPR Art. 6/9 basis for training on offenders' personal data; EU AI Act documentation). Not assessed here.
- Whether chatcoder.com still serves CC2 requests (site did not respond); CC2 size discrepancy (497 chats vs 288+55 coded transcripts).
- Per-split counts of the Mittweida figshare files; whether the final release fixed the VTPAN turn-structure problem described in the thesis; the German test set's availability for external replication.
- Why the Zenodo API says the Street record is deleted while the landing page is live.
- Where PJZ/PJZC are hosted (source paper's reproducibility section was not read); the "1,104 PJ conversations" figure comes from the Mittweida thesis, which in the same paragraph also says 24 source chats remain, so read it as 1,104 *segments from 24 chats* only after checking: **not verified**.
- CASC dataset size, labels and access route; MovieStarPlanet; Razi release policy; LiveMe licence beyond "non-commercial research".
- Gemma terms for the Sony model's base encoder; EmbeddingGemma redistribution rules.
- SCoRL's turn-level (LCT) labels for PANC ([NAACL 2025](https://arxiv.org/pdf/2503.06627)): whether the labels are public. Not checked in this pass.
- The original Omegle log repository used for PAN12 negatives (omegle.inportb.com per the overview table) was not rechecked for current availability, terms or the status of the service: **not verified**.
- Nothing covers Turkish, Arabic, Russian, Ukrainian real grooming; I cannot rule out unpublished or closed police/NGO corpora (Safer Internet / helpline organisations, BKA CERES, Turkish/Ukrainian police). These need outreach, not search.
