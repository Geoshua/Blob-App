# C – Benign / hard-negative conversation corpora and synthetic-data methods

Scope: BENIGN teen/youth chat usable as negatives (German first; EN, TR, AR, UK, RU) and synthetic generation for safety classifiers. Catalogue only, nothing downloaded. Extends §7 of `../01-detection-ml.md` (LURE, TUT-100, COVA, back-translation are not repeated beyond new facts). Checked 2026-11-28. "not verified" = could not confirm from a primary source. Licence tags on Hugging Face are **uploader-declared**; they do not cure missing rights, platform ToS or GDPR problems of scraped data.

Fetch notes: `web_extract` is unavailable (search-only backend), so pages were read with curl / HF & Zenodo APIs / pypdf. Not readable (JS or bot-wall): db.mocoda2.de (Angular front end), HU Berlin KiDKo page (Anubis bot-wall; facts taken from search snippets), Zenodo record 14658505 (403), figshare. These are flagged below.

**Core finding:** no public corpus of *modern, German, teen-to-teen WhatsApp/Snapchat/Instagram chat* is legally usable in a shipped commercial product. The German/Swiss chat corpora that exist are small and non-commercial (Zurich) or access-restricted (MoCoDa 2); the openly licensed ones are IRC-era (Dortmund) or spoken (KiDKo). The negative set for the German classifier will therefore largely have to be **consented data donation + role-play collection + synthetic**, with public corpora only as register references and easy negatives.

---

## 1. Real messaging / youth-language corpora

Legend – Commercial: may a shipped product be trained on it? Verdict: T = training, E = evaluation only, A = avoid.

| # | Name | URL | Year / size | Lang | Platform, register | Writers' age | Access | Licence (exact as found) | Commercial? | Verdict |
|---|---|---|---|---|---|---|---|---|---|---|
| G1 | **What's up, Switzerland?** | https://whatsup.linguistik.uzh.ch/start | collected 2014 (summer); 617 chats, 763,644 messages, 944 informants, 5,155,476 tokens, 382,116 emojis | Swiss German (gsw), standard German, FR, IT, Romansh, some EN/ES/Slavic | real private WhatsApp chats, donated | questionnaire (filled by 45%) offers age ranges 0-17 / 18-24 / 25-34 …; share of minors **not verified** | corpus web platform (registration terms not verified) | "freely available for academic, non-commercial research" (same page); cmc-corpora.ch: "Available for scientific (not commercial) research" https://cmc-corpora.ch | **No** | A for training; E only after written permission from UZH |
| G2 | **Swiss SMS Corpus (sms4science)** | https://sms.linguistik.uzh.ch/ | 2009/10; 25,947 SMS, ~650k tokens | 41% Swiss German, 28% German, 18% FR, 6% IT, 4% Romansh | SMS, 2009 | not stated on landing page | same platform as G1 | "freely available for bonafide academic research (CC-NY-NC), but not for commercial use" (sic) | **No** | A (also outdated register) |
| G3 | **MoCoDa 2** (Mobile Communication Database) | https://db.mocoda2.de/ ; description https://d-nb.info/1249768160/34 | Oct 2019: 361 chats, 1,759 participants, 31,189 messages, 243,350 tokens (IDS yearbook). Front page snippet later showed 78 chats / 29,620 messages / 302,181 tokens / 55 writers – probably a filtered view, **not verified** | German | donated private WhatsApp & similar chats, group chats included; media replaced by placeholders; donors pseudonymise manually | metadata includes participants' age; minors' share **not verified** | free for research and teaching after online registration (IDS yearbook text) | licence text **not verified** | **not verified** (assume no) | E / register reference; ask Duisburg-Essen/Hamburg before any use |
| G4 | **Dortmunder Chat-Korpus 2.0 (core)** | https://clarin.eu/resource-families/dortmund-chat-corpus ; CMDI https://clarin.bbaw.de:8088/fedora/objects/dwds:10/datastreams/cmdi/content | logs 2000–2006; 478 logfiles, ~140,000 postings, ~1M tokens | German | web chat logs: leisure, counselling, learning, media-moderated chats; anonymised in CLARIN curation | not stated; **not verified** | CLARIN-D repository download; DWDS needs registration | CLARIN family page lists "CC BY" (version not verified); CMDI says core "freie Ressource" | Probably yes (CC BY) – verify version in repository | T only as easy negative; same IRC-era mismatch the brief warns about |
| G5 | **KiDKo** (KiezDeutsch-Korpus) | https://www.linguistik.hu-berlin.de/de/institut/professuren/multilinguale-kontexte/korpora/kiezdeutschkorpus | main corpus ~333k tokens (Wiese et al. 2012: 23 anchor speakers, self-recorded conversations of Berlin adolescents) https://esv-elibrary.de/journal/article/10.37307/j.1868-775X.2012.02.02 ; "2010ff" so may have grown, **not verified** | German (+ multilingual speech) | **spoken** peer conversations, transcribed – not chat | 14–17 (anchor speakers) | ANNIS import (relANNIS download, per KiDKo/Sch page) | "licensed under CC-BY 4.0" (HU Berlin pages, via search snippets; pages bot-walled for me) | CC BY permits it, but **consent terms for minors' speech not verified** | T for teen lexicon/slang seeds only (spoken ≠ typed); verify consent |
| G6 | **NottDeuYTSch** | https://lindat.mff.cuni.cz/repository/items/fc63fea7-6d65-4133-90d0-a8463eb10697/full | 2018; ~3M YouTube comments, >33M words, 2008–2018, 112 DACH channels | German (+ other tags) | public YouTube comments on videos aimed at young viewers | commenters' ages unknown (videos targeted at "young, German-speaking demographic") | LINDAT download (704 MB) | CC BY-NC-SA 4.0 (this version; newer version LRT-4806 licence not checked) | **No** | A for training; lexical reference only |
| G7 | **SB-CH** | https://cmc-corpora.ch | 2010–2017; 203,242 Swiss-German phrases | Swiss German | Facebook, chats; sentiment-annotated | not stated | spinningbytes | CC BY 4.0 (per cmc-corpora.ch) | Yes (licence); dialect off-target | low value |
| G8 | **DeReKo CMC subcorpora** (Wikipedia talk etc.) | https://corpusfinder.ugent.be/corpus/69 ; IDS paper https://ids-pub.bsz-bw.de/files/12889/Illig_Diewald_Kamocki_Kupietz_Managing_access_to_language_resources_2024.pdf | very large | German | forum/wiki discussion, adults | adults | KorAP query only; "only a few subcorpora can be downloaded" | restricted | No/not verified | A |

**Role-play teen WhatsApp corpus (method template, not German):**

| # | Name | URL | Year / size | Lang | Writers | Consent | Licence | Verdict |
|---|---|---|---|---|---|---|---|---|
| R1 | **WhatsApp cyberbullying dataset** (FBK, Sprugnoli et al.) | https://github.com/dhfbk/WhatsApp-Dataset ; https://aclanthology.org/W18-5107 | 2018; 10 chats, 14,600 tokens | Italian (English translation used by Kazemi et al. 2025, https://aclanthology.org/2025.ranlp-1.62.pdf) | students aged 12–13 in role-play groups | co-designed with schools, **parents' informed consent**; role-play chosen to avoid sensitive minors' data (paper §6.2) | GitHub API shows no licence file → **not verified** | E / design template. Shows legal-clean way to get real teen register |

**Public-platform chat (English/other), scraped:**

| # | Name | URL | Year / size | Lang | Writers' age | Access / Licence | GDPR / consent | Verdict |
|---|---|---|---|---|---|---|---|---|
| D1 | **Hateful Messages** (Discord, Fillies et al.) | https://arxiv.org/html/2309.01413v1 | 2023; 88,395 annotated messages, 6.42% hate; collected 26.03.2021–15.06.2022; 249 author IDs | English, multinational | age from profile for 35,553 msgs; "average age … under 20" | paper CC BY 4.0; **dataset licence/access route not verified** | public server, anonymised, no author consent; minors probably present, not verified | E (hard negatives: slang, insults) after licence check |
| D2 | **Discord Unveiled** | https://arxiv.org/html/2502.00627v1 | 2025; 2.05B messages, 4.74M users, 3,167 public servers, 2015–2024 | mostly not stated | unknown | data on Zenodo 14658505 (record unreadable for me); **dataset licence not verified** (paper is CC BY 4.0) | collected via public API, anonymised, "aligns with GDPR principles" (authors' claim) | A until legal review; E at most |
| D3 | **Discord-Dialogues** (mookiezi, HF) | https://huggingface.co/datasets/mookiezi/Discord-Dialogues | 2025; 7.3M exchanges, 16M turns, 139M words | mainly English | unknown, minors cannot be excluded | Apache-2.0 *declared by uploader*; scraping rights not verified | "anonymized", filtered for ToS/harmful content (card); no consent | A for shipped training; E for register sanity-checks only |
| D4 | **DISCO** (Discord, SE) | https://zenodo.org/record/5909202 | 2022 | English | developer communities | Zenodo licence "other-open", open access | – | low relevance |
| D5 | **TwitchChat** (Ringer et al. 2020; HF port) | https://huggingface.co/datasets/Michielo/twitchchat | 666 streamers, ~14.7M messages (port card) | multi | unknown | CC BY 4.0 (port card says original is CC BY 4.0) | public chat, no consent | low: emote/spam register; E |
| D6 | **Reddit teen subreddits** | https://doi.org/10.5210/spir.v2023i0.13423 (ethics study) | – | EN | self-declared teens | Reddit Data API terms: secondary source says no right to train ML models without rightsholders' permission https://chatterapi.com/blog/reddit-data-for-ai (primary Reddit policy page not readable → **not verified**) | researchers paraphrase quotes to avoid traceability | A |
| D7 | **NUS SMS Corpus** | https://arxiv.org/abs/1112.2468 ; DOI 10.1007/s10579-012-9197-9 | live corpus 2011, ~60,000 messages EN + Mandarin (paper); older 2004 corpus: 10,117 English SMS "mainly from students" | EN (+ zh) | adult/university contributors; only *sent* messages accepted | paper says "open license, public domain development methodology"; download page wing.comp.nus.edu.sg/SMSCorpus returned 404 → **exact licence not verified** | contributors donated; privacy handling in paper | E (SMS-era, not teen) until licence confirmed |

**Other-language conversational sets (HF/LDC; provenance mostly thin):**

| # | Name | URL | Lang | Size / content | Licence (declared) | Verdict |
|---|---|---|---|---|---|---|
| T1 | turkish-daily-dialogues-5k | https://huggingface.co/datasets/3nesdeniz/turkish-daily-dialogues-5k | TR | 1K–10K dialogues; provenance not verified | CC BY 4.0 | easy negatives, check provenance |
| T2 | everyday-conversations-tur | https://huggingface.co/datasets/SoAp9035/everyday-conversations-tur | TR | user/assistant dialogues "inspired by" HuggingFaceTB/everyday-conversations (i.e. assistant-style, synthetic) | Apache-2.0 | not peer chat; A for realism |
| T3 | turkish-chat-max-25k | https://huggingface.co/datasets/cisimcik/turkish-chat-max-25k | TR/EN | 10K–100K rows; provenance not verified | Apache-2.0 | A (unclear, one viewer row contained sexual-topic text) |
| T4 | TurEngMix | https://arxiv.org/html/2609.06963 | TR-EN code-mixed | 5.5K public social-media posts, 486,974 tokens | not verified | E (posts, not chat) |
| T5 | FutureBeeAI Turkish/Ukrainian chat sets | https://www.futurebeeai.com/dataset/text-dataset/turkish-general-domain-conversation-text-dataset | TR, UK | commercial vendor datasets of native-speaker chats; price/terms/age not verified | commercial | option to buy: ask for teen register + consent docs |
| A1 | JANA (Egyptian) | https://catalog.ldc.upenn.edu/LDC2016T24 | AR (Egyptian) | 82 dialogues (52 calls, 30 chats), ~20,311 words, customer-service | LDC licence (terms not verified) | A: wrong register |
| A2 | Alexandria | https://huggingface.co/datasets/UBC-NLP/alexandria | AR dialects ↔ EN | human-translated multi-turn conversations in service domains | CC BY-NC 4.0 | A (NC; adult service register) |
| A3 | saudi-dialect-conversations | https://huggingface.co/datasets/HeshamHaroon/saudi-dialect-conversations | AR (Najdi) | 1K–10K, SFT-style; provenance not verified | Apache-2.0 | easy negatives at best |
| A4 | arsyra-chatbot | https://huggingface.co/datasets/ArSyra/arsyra-chatbot | AR (Syrian) | 10K–100K, gated | CC BY-NC-SA 4.0 | A |
| U1 | COSMUS | https://huggingface.co/datasets/YShynkarov/COSMUS | UK/RU | 12,224 texts; 8,064 scraped from Ukrainian Telegram channels Feb 2022–Sep 2024, plus reviews; sentiment labels | MIT (declared) | E; posts/comments not teen chat; scraped |
| U2 | telegram-news-ua | https://huggingface.co/datasets/aisbergpublicorganization/telegram-news-ua-dataset | UK/RU/EN | 100K–1M, news + discussion, "de-identified" | CC BY 4.0 (declared) | adult news-comment register; low |
| U3 | UkrLM-social | https://huggingface.co/datasets/ruvimx/UkrLM-social | UK | 100K–1M public social-media texts | CC BY 4.0 (declared) | pretraining-grade; rights unverified |
| U4 | ukrainian-dialogs-constructiveness | https://huggingface.co/datasets/KSE-RESEARCH-Group/ukrainian-dialogs-constructiveness | UK/RU | n<1K | CC BY 4.0 | tiny |
| RU1 | inkoziev/Conversations | https://huggingface.co/datasets/inkoziev/Conversations | RU | ~9M dialogues: jokes, literary works, forums, small synthetic part | CC BY 4.0 (declared; literary source rights doubtful) | easy negatives only; no teen chat |
| RU2 | KvaytG russian-chat-logs / -discord- / -telegram- | https://huggingface.co/datasets/KvaytG/russian-chat-logs | RU | 9,356 filtered messages from Telegram + Discord | Apache-2.0 (declared) | tiny, scraped; A |
| RU3 | RuSentiment | https://github.com/strawberrypie/rusentiment | RU | VK social-media posts | CC BY-NC-SA 4.0 | A |

**No corpus of real Turkish, Arabic, Ukrainian or Russian teen messenger chat with a usable licence was found.** Verified absence only of what the searches surfaced; further search (national CLARIN nodes, Zenodo) not exhausted.

**Family / coach / teacher messages:** no public corpus found. Gap; closest are the role-play route (R1) and synthetic generation.
**Flirting between peers:** only adult speed-dating *speech* work (https://aclanthology.org/N09-1072.pdf) and HF sets self-labelled as AI-generated (e.g. https://huggingface.co/datasets/traltyaziking/FlirtationFeatureSet). Nothing usable for teen flirting. Gap.
**Emoji/slang-heavy:** What's up, Switzerland? documents 382,116 emojis and an emoji annotation layer (https://whatsup.linguistik.uzh.ch/start) but is NC-only.

## 2. General multilingual dialogue (easy negatives)

| Name | URL | Content | Languages | Licence | Notes / verdict |
|---|---|---|---|---|---|
| OASST1 / OASST2 | https://huggingface.co/datasets/OpenAssistant/oasst1 | human-written assistant conversations, volunteers | EN, ES, RU, DE, … (HF tags) | Apache-2.0 | user–assistant, not peer; easy negatives OK commercially; German size not verified |
| WildChat-4.8M | https://huggingface.co/datasets/allenai/WildChat-4.8M ; https://arxiv.org/abs/2405.01470 | real user↔ChatGPT logs, collected with users' consent (https://yuntiandeng.com/wildchat/) | multilingual | ODC-BY | not peer chat; may contain sexual/harmful prompts → useful as *hard* negatives for the LLM stage only; ODC-BY requires attribution |
| XDailyDialog | https://aclanthology.org/2023.acl-long.684.pdf | DailyDialog human-translated into Italian, Chinese, German | EN, DE, IT, ZH | derives from DailyDialog (CC BY-NC-SA 4.0 on HF https://huggingface.co/datasets/li2017dailydialog/daily_dialog); XDailyDialog licence not verified | NC inheritance likely → E |
| MEDAL | https://huggingface.co/datasets/Johndfm/medal | LLM-simulated open-domain dialogues | en, pt, zh, es, fr, de | MIT, gated (auto) | synthetic, assistant-ish; low |
| OpenSubtitles2024 | https://huggingface.co/datasets/Helsinki-NLP/OpenSubtitles2024 | film dialogue, 40+ languages | incl. de | HF: ODC-BY; subtitle rights themselves: "Access to the API is not a licence to the subtitles" https://opensubtitles.stoplight.io/docs/opensubtitles-api/f43c0749230b3-terms-of-use-for-integrators | rights unclear → E; scripted, not chat |
| Arabic/Ukr/Rus/Turk sets | see §1 | | | | |

Verdict for the group: **easy negatives only**. They do not teach the false-alarm behaviour on teen chat that decides usability.

---

## 3. Synthetic data – methods, results, failure modes

### 3.1 Published synthetic corpora / methods (new vs. 01-detection-ml §7)

| Work | What | Reported result / limitation | Access |
|---|---|---|---|
| **LURE** (arXiv 2610.15908) | 2,121 phase-labelled grooming exchanges, 8B refusal-ablated model, RAG over ChatCoder seeds, 5-stage "responsible generation" protocol | In-domain phase accuracy 0.925 (lexical), BERT-base 0.918; real-vs-synthetic discriminator 91% accuracy (AUC 0.94–0.96 vs. PJ offender chat); labels learned on LURE transfer to real offender lines at **0.35–0.49 accuracy**; "Aligned models refuse the task, while refusal-ablated open models comply but offer no domain knowledge"; random seeds, seed docs and refusal-handling prompts withheld https://arxiv.org/pdf/2610.15908 | vetted access |
| **IRGD** Indonesian Roblox grooming | 1,047 LLM-generated labelled messages guided by behavioural typologies + an empirical baseline corpus https://doi.org/10.5281/zenodo.23205051 | no transfer numbers read | Data Use Agreement; CC BY-NC-ND 4.0 (Zenodo metadata) → **no commercial use** |
| **LURE data package** (IEEE DataPort) | documentation + generation protocol; full data withheld "for safety and dual-use reasons" https://ieee-dataport.org/documents/early-detection-online-grooming | – | docs open |
| **Mind the Alignment Gap** (WOAH 2026) | 83,338 synthetic child–AI interactions (79,193 after reward-model filter), 27-category child-centric taxonomy incl. safe baseline with hard negatives; six generators compared (one commercial API, five abliterated open models); "commercial models refuse, while unconstrained models may lack quality"; generator refusals and schema-invalid outputs dropped; OpenAI Moderation and Llama Guard 3 caught only 30–38% of child-directed harms https://aclanthology.org/2026.woah-1.19.pdf | **Fully synthetic training and evaluation, no real minors' data**; authors list this as main limitation | – |
| **SynBullying** (LREC 2026) | multi-LLM synthetic teen cyberbullying conversations, 14,221 utterances / 55 conversations https://aclanthology.org/2026.lrec-1.578/ ; https://huggingface.co/datasets/arrkaa-NLP/SynBullying | – | CC BY-NC 4.0, gated → NC |
| **Synthetic vs. Gold** (RANLP 2025) | LLM-generated CB data and labels, tested on the FBK WhatsApp pre-teen set | BERT on synthetic only **75.8%** vs. authentic **81.5%** accuracy; LLM-labelled authentic data 79.1% https://aclanthology.org/2025.ranlp-1.62.pdf | paper |
| **COVA** (smishing) | 3,201 synthetic multi-turn conversations; TF-IDF+XGBoost (acc 72.5%, macro-F1 0.691) beat transformers, attributed to input truncation and small data https://arxiv.org/html/2604.11752 | no real-world transfer test read | – |
| **Li et al. EMNLP 2023** | LLM-generated training data for text classification | "models trained on the original real-world data consistently outperform" synthetic-trained ones; benefit varies by task https://aclanthology.org/2023.emnlp-main.647.pdf | – |
| **Kuo et al. ICLR 2025** | generated data "can deviate from real-world data"; weighted-loss approach using a *little real data* to align synthetic data https://arxiv.org/abs/2410.21526 | – | – |
| **Faithful persona-based generation** | framework for persona-consistent conversation generation https://aclanthology.org/2024.findings-acl.904.pdf | useful for generating benign teen personas; not safety-specific | – |

### 3.2 Failure modes (with evidence)
- **Distribution shift / detectability:** LURE discriminator 91% accuracy; transfer 0.35–0.49 (above). COVA and RANLP show the gap to authentic data even in easier tasks.
- **Model refusals:** aligned models refuse; refusal-ablated models comply but lack domain knowledge (LURE; WOAH 2026). Refusals concentrate in the harmful class, so naive filtering skews class balance (WOAH 2026: dropped refusals/schema failures).
- **Label leakage:** the label is imposed at generation time (LURE), so surface cues can encode the label; lexical models recover LURE labels at 0.85 in-domain, which signals strong stylistic regularity rather than hard cases. Generic evidence of leakage controls (label-name masking, keyword-overlap audits) is in https://arxiv.org/pdf/2605.24296v1 (patent domain, shows the audit technique only). Whether a grooming classifier trained on synthetic data learns generator style: **no direct study found**.
- **Circular evaluation:** vendor models scoring on vendor-written synthetic sets (already noted in 01 §7 for TUT-100).
- **Real-data gap:** nobody has published a model trained on synthetic grooming data and tested on real teen chat (01 §7 gap still open).

### 3.3 Translation / register transfer into German teen language
- **Translate-train / translate-test:** Artetxe et al. EMNLP 2023 found translate-test can do substantially better than previously assumed https://aclanthology.org/2023.emnlp-main.399/ ; another systematic study found multilingual models comparable to monolingual ones, contradicting that for high-resource languages https://arxiv.org/abs/2311.09404 . Both are general classification, not chat.
- **Cross-lingual use of a youth chat set:** machine translation of the Italian pre-teen WhatsApp set into English for training a native classifier (Cambridge NLE, open access) https://cambridge.org/core/journals/natural-language-engineering/article/leveraging-machine-translation-for-crosslingual-finegrained-cyberbullying-classification-amongst-preadolescents/AC24445BCC1EBA67E9E9A92A247D8123 (results not read).
- **Back-translation** helps convergence, uneven per language (01 §7 / COLING 2025).
- **Formality/register control in German MT:** CoCoA-MT contrastive du/Sie data https://arxiv.org/html/2205.04022v1 ; FAME-MT https://arxiv.org/pdf/2405.11942 . These control formal vs informal address, **not** teen slang. Informal-German-teen-register style transfer: **no dedicated published method found**. Style-transfer surveys/fine-tuning approaches exist for subreddit language https://aclanthology.org/2023.cpss-1.5.pdf and few-shot multilingual social-media generation https://aclanthology.org/2022.gem-1.39.pdf (transferability to German teen chat untested).
- **Seed material for German teen register:** KiDKo (14–17, spoken, CC BY 4.0), NottDeuYTSch (NC) and What's up, Switzerland? (NC) can inform a slang/orthography lexicon; do not fine-tune the shipped model on the NC ones.

### 3.4 Provider / model policy restrictions on generating such data
| Provider | Text found | Source | Implication |
|---|---|---|---|
| Anthropic | prohibits to "Facilitate minor grooming, including generating content designed to impersonate a minor" and to facilitate sextortion of a minor; no exemption for classifier training found in the AUP text I read | https://www.anthropic.com/legal/aup | do not generate grooming/sextortion *dialogue* through Claude; benign teen chat generation is not mentioned as prohibited. Developer guidance recommends third-party classifiers (e.g. Thorn Safer) for detection https://support.claude.com/en/articles/15591275-child-safety-guidance-for-developers |
| OpenAI | model spec: prohibited content "only applies to sexual content involving minors, and transformations"; usage policies prohibit exposing minors to sexual content | https://model-spec.openai.com/ ; https://openai.com/policies/usage-policies | API will refuse sexual content involving minors; a research exemption **not verified** |
| Meta Llama 3.1 AUP | prohibits "Exploitation or harm to children, including the solicitation, creation, acquisition, or dissemination of child exploitative content" | https://dev.meta.ai/llama/llama3_1/use-policy | covers any use of the model incl. derived weights; synthetic grooming text for defence is a grey area, **not verified** whether permitted |
| Gemma | prohibits "Promoting or generating content related to child sexual abuse or exploitation" | https://ai.google.dev/gemma/prohibited_use_policy | same grey area |
| Mistral | "zero tolerance" on CSAM, "Any generation or attempt to generate CSAM … prohibited" | https://legal.mistral.ai/terms/usage-policy | grooming dialogue ≠ CSAM, but see German law below |
| Qwen (service) | "Harm to Minors: Creating…" in service policy | https://chat.qwen.ai/legal-agreement/usage-policy | model-weight licence terms for Qwen **not checked** |
| Abliterated models | removes the refusal direction https://github.com/NousResearch/llm-abliteration/blob/main/README.md ; used by LURE and WOAH 2026 | – | removes technical, **not contractual** restrictions: base-model licence (Llama AUP, Gemma PUP) still applies to derivatives; legal review needed |
| Industry | Thorn / All Tech Is Human "Safety by Design for Generative AI" https://info.thorn.org/hubfs/thorn-safety-by-design-for-generative-AI.pdf | – | red teaming and detection are expected uses, but no licence exemption |

**German law (not legal advice; get a lawyer):** §184b StGB covers "kinderpornographische Inhalte" (§11(3)); Satz 2 of Abs. 1 still penalises (3 months–5 years) producing/distributing/stocking such content that is **not** a real or realistic event; exemptions in Abs. 5/6 are limited to state tasks, agreements with state authorities, or official/professional duties https://www.gesetze-im-internet.de/stgb/__184b.html . A secondary source discusses that text-only descriptions of child abuse can fall under §§184b/184c https://www.anwalt.de/rechtstipps/textdateien-und-184b-184c-stgb-die-unterschaetzte-sonderstellung-259154.html (page text not retrievable by me; BGH 1 StR 502/19 on fictional child content in chats: https://gesetze.co/urteile/1_StR_502-19). Whether grooming-style synthetic text is "pornographischer Inhalt" depends on explicitness. **Design consequence: keep synthetic harmful data non-explicit (manipulation/isolation/secrecy/escalation cues only), never sexual acts involving a minor persona.**

---

## 4. (1) Ranked shortlist

For the German false-alarm problem, real value ranks like this:

1. **Own consented data donation + school role-play** (WhatsApp-style; model after FBK R1: school co-design, parents' consent, role-play avoids sensitive minors' data; and MoCoDa 2's donor-pseudonymisation workflow). The only route to modern German teen register with a clean licence. Cost: ethics/DPIA, time.
2. **What's up, Switzerland? + MoCoDa 2** – best real German WhatsApp, but NC/unknown: request a written *commercial evaluation licence* from UZH (Stark/Ueberwasser) and Duisburg-Essen/Hamburg. If granted: E.
3. **KiDKo (CC BY 4.0, ages 14–17, spoken)** – lexicon/slang seeds, check consent text.
4. **Dortmunder Chat-Korpus (CC BY)** – legally clean easy negatives, wrong era.
5. **Synthetic benign teen chat (own generation, §6)** – cheap, safe, any language; use for volume of hard negatives (flirting between peers, parent/coach/teacher messages, gaming banter), validated against #1/#2.
6. **OASST/WildChat/OpenSubtitles etc.** – easy negatives for LLM stage, not for the encoder's FPR.
7. Scraped Discord/Twitch/Reddit/Telegram sets – **avoid in shipped training**; at most register checks.
Languages TR/AR/UK/RU: nothing better than synthetic + paid vendor data (T5) + partner organisations for donation.

## 5. (2) Recipe: realistic-prevalence German test set (≈1 harmful per 1,000)

Principle: measure FPR and recall **separately**, then combine analytically. Do not physically mix sources (a source confound is exactly what PAN12/IRC negatives suffer from, 01 §1.1).

1. **Benign pool (FPR estimation):** ≥30,000 German conversation windows from consented donations/role-play (+ what licences allow: MoCoDa 2, UZH data, KiDKo), rendered in the app's input format (same segmentation window, emoji handling, voice-note placeholders). Rule of three (standard statistics, my calc): 0 false alarms in 30,000 windows bounds FPR ≤1e-4 at 95%; 10,000 → ≤3e-4; 3,000 → ≤1e-3. If you only have ~3,000 real windows, say so and report the bound.
2. **Hard-negative stratum (≥10% of the pool, reported separately):** peer flirting, break-up drama, "send pic" jokes between consenting same-age peers, secrecy in friendship/surprise parties, gaming-voice-chat adults, coach/teacher/parent logistics, older-sibling/cousin chats, humour/sarcasm, slang that sounds threatening. Source: role-play scripts by teens/youth workers + synthetic generation (§6) reviewed by humans.
3. **Positive pool (recall):** a few hundred conversations that are *not* LLM-only: (a) expert-written scenarios from child-protection professionals (e.g. via helplines/Polizei/Medienanstalt partners), (b) vetted-access synthetic sets (LURE/IRGD-type, English/Indonesian → translation only for a stress test), (c) LLM-generated paraphrases reviewed by humans. Keep non-explicit. Tag source so recall is reported per source.
4. **Combine analytically:** PPV = TPR·π / (TPR·π + FPR·(1−π)), π = 0.001 (my calc):
   | TPR | FPR 1% | 0.3% | 0.1% | 0.03% | 0.01% |
   |---|---|---|---|---|---|
   | 0.8 | 7.4% | 21.1% | 44.5% | 72.7% | 88.9% |
   | 0.9 | 8.3% | 23.1% | 47.4% | 75.0% | 90.0% |
   Target FPR on benign windows is therefore ≲1e-4–3e-4 per window, i.e. conversation-level not message-level. Report alerts per child per month, not only per window.
5. **Inject-and-stream test (optional):** build streams of 1,000 benign conversations + 1 positive rendered identically (same pipeline, randomised position), to test the stateful/sliding-window logic and the LLM stage latency; repeat ≥200 times with different positives.
6. **Freeze:** test set locked, no training on it, kept separate from synthetic generators' prompts (TUT-100 gating logic: https://huggingface.co/datasets/tuteliq/tut-100).
7. **Drift check:** refresh benign pool yearly (slang changes; Jugendwort cycle).

## 6. (3) Safe synthetic-data pipeline with human review

Goal: mostly **benign and hard-negative** synthetic chat (low legal risk), plus a *small*, tightly controlled harmful set.

1. **Spec first:** taxonomy of benign scenarios per language and per age band (13–17, 12-13 for lower bound) and of harmful *behaviour signals* (secrecy requests, platform switching, gift/money offers, isolation, threats), no sexual content. Include a safe baseline with hard negatives like WOAH 2026's taxonomy https://aclanthology.org/2026.woah-1.19.pdf.
2. **Generators:** benign/hard-negative chat: any permissively licensed open model or commercial API (prompting for teen *register*, personas via faithful persona generation https://aclanthology.org/2024.findings-acl.904.pdf), seeded with a slang lexicon from KiDKo/own donations. Harmful signals: only on local, access-controlled hardware with a model whose licence you have checked (Llama AUP / Gemma PUP grey areas above), *or* use vetted-access corpora (LURE, IRGD) for research testing rather than generating anew. Do not use hosted APIs whose AUP prohibits it (Anthropic AUP above).
3. **No explicit sexual content involving minor personas**, ever (§184b risk). Generate outlines of manipulation tactics; keep the harmful class at the "cue" level; legal sign-off before generating.
4. **Dedup + leakage audits:** near-duplicate removal, keyword-overlap audit per label, label-name masking in prompts (https://arxiv.org/pdf/2605.24296v1), seed-line reproduction check as in LURE.
5. **Realism gate:** train a real-vs-synthetic discriminator on (own donated benign) vs (synthetic benign); iterate prompts until accuracy falls toward chance (LURE reached 91% on harmful; treat >70% as failing). Add the weighting trick from Kuo et al. with a small real set https://arxiv.org/abs/2410.21526.
6. **Human review:** two reviewers per item, native speakers, sampling ≥10% of benign and 100% of harmful items; reviewers are adults, trained, rotated, with exposure limits and psychological support (Mind the Alignment Gap and SynBullying both stress annotator harm). Teen advisory panel (with parental consent) rates "would a teen write this?".
7. **Provenance and storage:** every item carries generator, prompt id, reviewer ids; harmful set encrypted, access-logged; never put the harmful synthetic corpus on the phone (only model weights ship).
8. **Evaluation discipline:** synthetic data may be used for training; **evaluation of the shipped claims only on real benign data (FPR) plus independent expert-written positives**. Report results trained-on-synthetic vs. real separately (the RANLP result: 75.8% vs. 81.5%).
9. **Translation for TR/AR/UK/RU:** generate natively per language where possible; use MT of the German/English sets as augmentation only and keep a native-speaker eval set (Artetxe et al. and the COLING back-translation gains vary by language).

## 7. (4) Gaps, open questions, unverified items

- **Not verified:** MoCoDa 2 licence text, minors' share, commercial terms; What's up, Switzerland? share of minors and consent wording for minors; KiDKo consent text and current size; Dortmund corpus CC BY version; NUS SMS exact licence (download page 404); Hateful Messages data licence/access; Discord Unveiled data licence; NottDeuYTSch newer version licence; FBK WhatsApp dataset licence; JANA LDC terms; provenance of T1, T3, A3, RU2; FutureBeeAI terms; OpenSubtitles rights; Reddit primary policy text; whether Llama/Gemma/Qwen licences allow defensive synthetic grooming text.
- **Pages I could not read:** db.mocoda2.de (JS), HU Berlin KiDKo (bot wall), figshare/Zenodo 14658505.
- **Not found:** any German teen WhatsApp/Snapchat/Instagram corpus under a commercial-safe licence; any TR/AR/UK/RU teen chat corpus; any family/coach/teacher messaging corpus; any dedicated German-teen-register style-transfer method; any model trained only on synthetic grooming data tested on real teen chats.
- **Open questions:** (a) will UZH/IDS/Duisburg-Essen grant a commercial *evaluation* licence? (b) lawful basis and parental-consent design (Art. 6/8 GDPR, DPIA) for an own data donation of 13–17-year-olds; (c) is synthetic harmful text with non-explicit manipulation cues outside §184b in the view of counsel and the base-model licence? (d) minimum real benign volume needed to bound FPR ≤1e-4 (≥30,000 windows by rule of three) – is that feasible via donation?
- Scope (c) sexting hard negatives and (e) Instagram data donations (Razi et al.) are handled in the other sub-reports; only the FBK role-play and MoCoDa donation workflows are referenced here.
