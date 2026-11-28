# 01 – How well can ML (esp. small on-device models) detect grooming, sextortion, scams and nudity?

Scope: defensive child-safety research. No abusive content or example scripts are reproduced; only datasets, methods, metrics.
Research date: 28 Nov 2026. Method: web search + direct fetch of PDFs/pages. Every number below was read in the cited source unless marked **[not verified]**. "My calc" = my own arithmetic, not a published figure.

---

## 1. Datasets

### 1.1 Grooming / sexual-predator text

| Dataset | Origin / size | Key limitations | Access |
|---|---|---|---|
| **PAN-2012 SPI** (CLEF 2012) | Grooming chats from Perverted-Justice (PJ) archive; negatives from IRC logs and Omegle. Organisers released 30% as "training" ([overview](https://pan.webis.de/downloads/publications/papers/inches_2012.pdf)). Segmented (>25 min gap) and filtered to ≤150 messages → **~222k segments, 2.58% grooming** ([Vogt et al. ACL 2021](https://aclanthology.org/2021.acl-long.386.pdf)). Test set: 254 predators (training: 142) per Table 1 of the [overview](https://pan.webis.de/downloads/publications/papers/inches_2012.pdf). | PJ chats are volunteer **decoys posing as children** talking to adults later convicted; PJ stopped decoy operations in 2019; nearly all prior work derives from PJ ([Vogt 2021](https://aclanthology.org/2021.acl-long.386.pdf)). Negatives come from different sources (IRC/Omegle) than positives → domain confound; negatives include consenting-adult cybersex, which makes the task hard ([Vogt 2021](https://aclanthology.org/2021.acl-long.386.pdf)). Chats are old, English only, no emojis ([Prosser & Edwards 2024](https://aclanthology.org/anthology-files/pdf/nlpaics/2024.nlpaics-1.24.pdf)). Segment-level task, not early detection. | Via PAN/Webis; Vogt et al. note the only other real-chat corpus (MovieStarPlanet, Cheong 2015) is not public ([Vogt 2021](https://aclanthology.org/2021.acl-long.386.pdf)). Exact PAN12 licence terms: **[not verified]**. |
| **ChatCoder2 (CC2)** | McGhee et al. 2011; **497 complete predator chats** from PJ, built for semantic segmentation of grooming chats; 155 chats have per-message labels ([Vogt 2021](https://aclanthology.org/2021.acl-long.386.pdf)). | Predator-only (no negatives); same PJ decoy bias. | Provided to Vogt et al. by its authors ([Vogt 2021](https://aclanthology.org/2021.acl-long.386.pdf)); LURE authors call the PJ/ChatCoder source "small, outdated, and frozen" ([LURE](https://arxiv.org/pdf/2610.15908)). |
| **PANC** | Vogt et al.: CC2 predator chats + PAN12 non-predator segments, built as best-effort for *early* detection. **32,510 chats, 3,179 grooming (9.78%)**; 497 grooming chats come from CC2 ([Vogt 2021](https://aclanthology.org/2021.acl-long.386.pdf)). | Inherits PJ/IRC/Omegle bias; prevalence still ~10% vs. real-world ≪1%. | Recreation scripts public at [early-sexual-predator-detection.gitlab.io](https://early-sexual-predator-detection.gitlab.io/); source corpora must be obtained separately. |
| **Youth Instagram DMs** (Razi et al., CSCW 2023) | 150 adolescents (13–21) donated **15,547 private conversations, 326 flagged "sexually risky" by participants** (≈2.1%, my calc) ([paper](https://stirlab.org/wp-content/uploads/sliding_into.pdf)). | "Risk" ≠ grooming (includes uncomfortable peer contact); small. | Research access only, **[not verified]**. Models reached conversation-level AUC 0.88 (CNN / Random Forest), message-level AUC 0.85 ([same](https://stirlab.org/wp-content/uploads/sliding_into.pdf)). |
| **German (machine-translated)** | Mittweida group (Jaeckel, Stickler, Labudde): "Machine-Translated Cybergrooming Datasets (German Version)", figshare, posted 2026-08-06 ([figshare](https://doi.org/10.6084/m9.figshare.33173510)); accompanying paper in *Information* 17(9):831 ([MDPI](https://doi.org/10.3390/info17090831)). | Translation of English PJ-derived data; inherits all PJ bias plus translation artefacts. **No native German real-world grooming corpus found.** | figshare (licence **[not verified]**; page would not render). |
| **Multilingual by back-translation** | COLING 2025: backtranslation augmentation across 8 languages (incl. German examples) improved models and convergence, but gains depend on language/translator/model ([Osprey paper](https://aclanthology.org/2025.coling-main.160.pdf)). | Augmentation of PAN12, in which only 2.3% of conversations are predatory ([same](https://aclanthology.org/2025.coling-main.160.pdf)). | Code on GitHub (fani-lab/osprey). |
| **TUT-100** (Tuteliq) | Synthetic held-out benchmark, 16 languages (English + 15 EU), v1.0 2026-05-29 ([HF card](https://huggingface.co/datasets/tuteliq/tut-100)). | Vendor-authored, synthetic, <1k items. | **Gated**: request-only, no training allowed, confidentiality agreement, evaluation only ([HF card](https://huggingface.co/datasets/tuteliq/tut-100)). |
| **LURE** | Synthetic phase-labelled grooming corpus, 2,121 exchanges ([arXiv 2610.15908](https://arxiv.org/pdf/2610.15908)). | See §7. | "Vetted access" ([same](https://arxiv.org/pdf/2610.15908)). |

Prevalence context for German use case: a representative 2026 survey for LfM NRW found **19%** of children/teens report at least one form of cybergrooming (24% the year before) ([LfM NRW press release](https://medienanstalt-nrw.de/presse/pressemitteilungen/pressemitteilungen-2026/2026/september/cybergrooming-studie-2026.html)). Vogt et al. cite 2,632 recorded cases in Germany in 2020 ([Vogt 2021](https://aclanthology.org/2021.acl-long.386.pdf)).

### 1.2 Sextortion datasets
- **No public labelled real sextortion chat dataset found.** NCMEC CyberTipline data (which includes chat logs) is not public; Thorn analysed it under partnership, coding reports manually after using ML to augment the candidate pool ([Thorn 2024](https://info.thorn.org/hubfs/Research/Thorn_TrendsInFinancialSextortion_June2024.pdf)). Thorn's study excluded attached files such as screenshots (same source).
- Only synthetic sets appear on Hugging Face (e.g. [electricsheepafrica/africa-sextortion](https://huggingface.co/datasets/electricsheepafrica/africa-sextortion), 10,000 rows, self-labelled "SYNTHETIC"); quality **[not verified]**.
- Related: Colombian CSEA hotline complaints classification ([arXiv 2308.03880](https://doi.org/10.48550/arxiv.2308.03880)); metrics **[not verified]**.

### 1.3 Scam / fraud / smishing
- **Scam LLM benchmark**: 2,742 real-world samples from three sources, released with evaluation framework ([arXiv 2607.17353](https://arxiv.org/pdf/2607.17353)).
- **COVA**: synthetic multi-turn conversational smishing dataset, 3,201 labelled conversations, expanded in a follow-up ([arXiv 2606.06879](https://arxiv.org/html/2606.06879v1); [arXiv 2604.11752](https://arxiv.org/pdf/2604.11752)).
- **Multilingual SMS** (ham/spam/smishing) for telecom: dataset is **proprietary** ([ACL NLP-AICS 2026](https://aclanthology.org/2026.nlpaics-1.7.pdf)). 16-language smishing benchmark with back-translation ([MDPI Future Internet 18(12):645](https://mdpi.com/1999-5903/18/12/645)).
- Single-message datasets are common; conversational ones are scarce ([arXiv 2604.11752](https://arxiv.org/pdf/2604.11752)).

---

## 2. Reported performance (grooming text)

### 2.1 Table of results (in-distribution unless stated)

| Method | Data | Result | Source |
|---|---|---|---|
| PAN-2012 winners (classic ML, 2012) | PAN12 test, predator-level | Best run: **P 0.980, R 0.787, F1 0.873, F0.5 0.935** | [PAN12 overview](https://pan.webis.de/downloads/publications/papers/inches_2012.pdf) |
| Meta-analysis of 33 studies, classic + NN | various | SVM: ACC 88%, P 86%, R 74%, **F1 0.79**; MLP ACC 92%, P 81% | [Sci. Rep. 2025](https://www.nature.com/articles/s41598-024-83003-4) |
| BERT-class two-tier (SBERT) | PANC, chat-level, early | SBERT-base **F1 0.89, P 0.82, R 0.96**, speed 0.91, F_latency 0.81; SBERT-large F1 0.88; SMobileBERT F1 0.80 (P 0.69, R 0.95) | [Vogt 2021](https://aclanthology.org/2021.acl-long.386.pdf) |
| Fine-tuned **Llama 2 7B** | PAN12 preprocessed (~8% positive) | F1 0.98, F0.5 0.98 (prior best 0.97/0.98) | [Nguyen et al.](https://arxiv.org/pdf/2308.14683) |
| Fine-tuned **Llama 3.2 1B** | PAN12 (author-level, tone subsets) | F1 0.99 (master's thesis; not peer reviewed) | [Hamm, Uppsala](https://uu.diva-portal.org/smash/get/diva2:1937589/FULLTEXT01.pdf) |
| Open "high-recall" encoder (EmbeddingGemma-300M + head, 303M params, 2048 ctx), Sony Interactive | Held-out English set from NCMEC-reported cases (in-house) | AUPRC 0.851; reviewing top 10%: precision 0.93, recall 0.44; top 20%: precision 0.80, recall 0.75 | [Sony GitHub](https://github.com/sonyinteractive/grooming-risk-classifier) |
| Vendor 24B "Tuteliq Detect" | Vendor-authored synthetic "expert trajectories" | macro-F1 0.987, but card itself labels this *in-distribution*, single annotator, no inter-annotator agreement | [HF model card](https://huggingface.co/tuteliq/tuteliq-detect-24b-v6) |

**Read these with caution:** most ≥0.9 F1 numbers are on PAN12 segments where positives are PJ decoy chats and negatives are IRC/Omegle chats (domain-confounded, §1.1). PAN12-style F1 does not transfer to a deployment where positives are ≪1%.

### 2.2 Zero-/few-shot LLMs (GPT-4-class, open models) on grooming
- I found **no peer-reviewed paper with verified precision/recall of zero-shot GPT-4-class, Gemma, Phi or Mistral models on real grooming chats** — **[not verified / apparent gap]**. Available LLM evidence is of three kinds:
  1. **Fine-tuned** open LLMs (Llama 2 7B, Llama 3.2 1B) → ~0.98–0.99 F1 on PAN12 (table above).
  2. **Over-flagging**: Prosser & Edwards evaluated 6 popular LLMs on 3,840 generated answers for non-grooming conversations and found models often are "led by the prompt to find non-existent risks" and give controlling advice ([NLP-AICS 2024](https://aclanthology.org/anthology-files/pdf/nlpaics/2024.nlpaics-1.24.pdf)). Per-model false-positive rates not extracted → **[not verified]**.
  3. **Sentence-level fuzzy-risk analysis**: SBERT assigns grooming scores with high variance on higher-risk text; errors cluster on indirect speech without explicit sexual content ([Bihani et al., arXiv 2502.12563](https://arxiv.org/html/2502.12563)).
- Related scam-detection evidence (closest published zero-shot LLM numbers, **not** grooming): best models (ChatGPT o1, Llama 3.1 70B) reach only 64–65% micro-F1; Llama 3.1 8B rises 50%→57% with tailored prompts; **fine-tuned BERT trails the top LLMs and struggles on unseen samples**, while LLMs generalise better ([arXiv 2607.17353](https://arxiv.org/pdf/2607.17353)).

### 2.3 Early detection (eSPD)
- Vogt et al. define F_latency = F1 × speed, where speed = 1 − median penalty of warning latency; the table above is at their chosen "skepticism" setting (windows of messages classified by BERT, then a tier-2 count over last 10 windows). Raising skepticism increases precision and lowers recall and speed ([Vogt 2021](https://aclanthology.org/2021.acl-long.386.pdf)). The **absolute number of messages before the median alert is not stated in text I could extract → [not verified]** (only plotted).
- **Turn-level re-evaluation lowers the picture sharply.** Under a turn-level metric on PANC, SBERT-base has recall 1.0 but precision only **0.047** (over-flags); the best turn-level system (SCoRL with LCT turn labels) reaches precision 0.475, F1 0.641 (recall 0.983) ([SCoRL, NAACL 2025](https://arxiv.org/pdf/2503.06627)). So chat-level F1 ≈ 0.89 overstates real-time usefulness.
- Mobile feasibility in the same paper: MobileBERT (25M params, 95MB, 25MB quantized) 1,907 ms and BERT-base (106MB quantized) 5,410 ms per inference on a Sony Xperia XZ1 (2017 phone, TFLite) — modern phones are much faster, but no re-measurement verified ([Vogt 2021](https://aclanthology.org/2021.acl-long.386.pdf)).
- Vogt et al. explicitly "do not consider our models to be ready for use in real scenarios" and discuss harm from both false positives (parents falsely warned) and false negatives ([same, Ethics Statement](https://aclanthology.org/2021.acl-long.386.pdf)).

### 2.4 Cross-dataset / real-world generalisation
- Direct published cross-corpus tests exist only for *transfer from luring/manipulation corpora to PJ-grooming*, finding thematic similarity weakly predictive and toxicity/style features more predictive; authors note their grooming corpus is "outdated and monolingual" ([ACL 2026 short](https://aclanthology.org/2026.acl-short.31.pdf)).
- I found **no independent test of a PAN12-trained model on real, modern child-chat data** — **[not verified / gap]**. The only ML-on-real-youth-chat numbers are Razi et al. (AUC 0.85–0.88, flagged-risk labels, §1.1).
- Structural reasons to expect failure (decoy data, domain confound, old IRC style, English only): [Vogt 2021](https://aclanthology.org/2021.acl-long.386.pdf), [Prosser & Edwards 2024](https://aclanthology.org/anthology-files/pdf/nlpaics/2024.nlpaics-1.24.pdf).

---

## 3. Sextortion specifics

- **Formulaic**: Thorn/NCMEC found that when pressure tactics appear in conversations "they are often very formulaic; perpetrators use extremely similar or even identical threats against different victims, as if operating off of a script" ([Thorn 2024](https://info.thorn.org/hubfs/Research/Thorn_TrendsInFinancialSextortion_June2024.pdf)). Threats are designed to make children pay "before they have time to either process these threats or seek support" (same).
- **Scale**: Thorn estimated 812 sextortion reports/week in the last 12 months analysed, 556/week financial or likely financial → at least ~28,000 financial cases/yr (conservative) ([Thorn 2024](https://info.thorn.org/hubfs/Research/Thorn_TrendsInFinancialSextortion_June2024.pdf)). NCMEC: nearly 100 financial-sextortion reports per day in 2024; at least 36 teen boys died by suicide after sextortion since 2021 ([NCMEC 2024 in numbers](https://ncmec.org/blog/2025/ncmec-releases-new-data-2024-in-numbers)).
- **Acquisition of imagery**: among reports with acquisition info, 82.3% involved reciprocating images (catfishing/sexting); fake/inauthentic images, offers of money, hacking much smaller ([Thorn 2024](https://info.thorn.org/hubfs/Research/Thorn_TrendsInFinancialSextortion_June2024.pdf)). Deepfake/AI-manipulated imagery noted as growing in same report.
- **Platforms**: Instagram reports are a clear majority of sextortion reports to NCMEC; Instagram and Snapchat most common; victims moved to secondary E2EE apps; payment by Cash App and gift cards (same).
- **Timelines** (Thorn survey, 1,200 people aged 13–20): among those who knowingly shared an image, demands began within a week for 37% and within 24 h for 17%; for extortion by someone known only online, 29% within 24 h and three-quarters within a month ([Thorn 2025](https://info.thorn.org/hubfs/Research/Thorn_SexualExtortionandYoungPeople_June2025.pdf)). 20% of teen respondents reported lived experience (same).
- **Detection work**: (a) Thorn used ML to find candidate reports, then manual coding (no metrics in the text I read) ([Thorn 2024](https://info.thorn.org/hubfs/Research/Thorn_TrendsInFinancialSextortion_June2024.pdf)); (b) Meta says it used new signals to remove ~63,000 Nigerian Instagram accounts ([Meta](https://about.fb.com/news/2024/07/combating-financial-sextortion-scams-from-nigeria)); (c) vendor models claim sextortion coverage but report only in-distribution synthetic scores ([Tuteliq card](https://huggingface.co/tuteliq/tuteliq-detect-24b-v6)). **No independent, public F1 for sextortion-chat detection found.**
- **Implication (my inference)**: the script-like, repeated threat phrasing and the sharp pivot (friendly → image exchange → threat + payment demand) make this *the most tractable* threat for a small classifier/rules hybrid, because the late stage is distinctive; the early catfishing stage is much less so.

---

## 4. Base rates and false positives

### 4.1 Published figures
- **EU Commission "88%"**: the CSA Regulation proposal states Microsoft reports 88% accuracy for its grooming tool, "meaning that out of 100 conversations flagged ... 12 can be excluded upon review" ([COM(2022) 209](https://europarl.europa.eu/RegData/docs_autres_institutions/commission_europeenne/com/2022/0209/COM_COM(2022)0209_EN.pdf)). A Commission non-paper says some grooming tools reach 88% "before human review"; for new CSAM it claims accuracy >90%, settable to 99.9% (0.1% false positives) ([Commission comments](https://home-affairs.ec.europa.eu/document/download/df3805f0-60fe-4c9b-96fc-00a0d37a198a_sv?filename=Comments%20from%20the%20Commission%20to%20the%20European%20Parliamentary%20Research%20Service's%20impact%20assessment_en_0.pdf)).
- **Criticism**: EDRi: the figure comes with "no additional verification or transparency," conflates precision/accuracy and gives no false-negative rate; ML-NLP error rates "at several percent, even in state-of-the-art models" cannot be deployed at CSAR scale and would "overwhelm genuine cases with false alarms" ([EDRi position paper](https://edri.org/wp-content/uploads/2022/10/EDRi-Position-Paper-CSAR.pdf)). EDPS: even seemingly high accuracy "(for instance, the accuracy of certain grooming detection tools is 88%)" must be considered in light of intended use at scale ([EDPS Opinion 8/2024](https://edps.europa.eu/system/files/2024-01/2023-1261_d0219_opinion_en.pdf), snippet; full paragraph not re-read). EDPB/EDPS joint opinion: concerned by "error rates" for grooming detection ([joint opinion](https://edpb.europa.eu/system/files/2022-07/edpb_edps_jointopinion_202204_csam_en_0.pdf)).
- **Bark**: its support page offers no quantitative false-positive rate, only a statement that no system is perfect and sensitivity can be tuned ([Bark](https://support.bark.us/en/articles/13461074-alert-accuracy)). Third-party claims (e.g. "97% of concerning content identified" in one test, [3Eyes summary](https://3eyes.app/blog/bark-review)) are secondary and cover recall, not precision. Published Bark FP rate: **[not verified]**.
- **Apple Communication Safety / Google Sensitive Content Warnings**: both run on-device; **no public precision/recall** → **[not verified]** ([Apple](https://support.apple.com/kb/HT212850), [Google](https://support.google.com/families/answer/15758841?hl=en)). Meta reports 99% of people kept nudity protection on and >40% of blurred images stayed blurred (usage, not accuracy) ([Meta 2025](https://about.fb.com/news/2025/07/expanding-teen-account-protections-child-safety-features)).

### 4.2 Why precision collapses (my calc, standard Bayes)
Prevalence per *conversation* is unknown; proxies are Razi 2.1% "risky" ([paper](https://stirlab.org/wp-content/uploads/sliding_into.pdf)) and PAN12 2.58% ([Vogt](https://aclanthology.org/2021.acl-long.386.pdf)) — both are enriched. Self-reported lifetime exposure (19–20%, [LfM](https://medienanstalt-nrw.de/presse/pressemitteilungen/pressemitteilungen-2026/2026/september/cybergrooming-studie-2026.html), [Thorn](https://info.thorn.org/hubfs/Research/Thorn_SexualExtortionandYoungPeople_June2025.pdf)) is per-child, not per-conversation. Illustrative PPV at 90% recall:

| Prevalence of true threat conversations | Specificity 99% | Specificity 99.9% |
|---|---|---|
| 1% | ~48% | ~90% |
| 0.1% | ~8% | ~47% |

Takeaway: a single child's phone sees thousands of benign messages; at realistic prevalence, even 99% specificity yields mostly false alarms → alerts to parents must be conservative; the child-facing questionnaire is the right place to absorb uncertainty. Note also message-level precision is far below chat-level (SBERT turn-level precision 0.047, [SCoRL](https://arxiv.org/pdf/2503.06627)).

---

## 5. On-device feasibility (as of Nov 2026)

### 5.1 Small LLMs on phones (vendor/third-party measurements; vary by chip, quant, context)

| Model / runtime | Device | Prefill tok/s | Decode tok/s | Memory | Source |
|---|---|---|---|---|---|
| **Gemma 4 E2B** (2.58 GB file), LiteRT-LM, GPU | Galaxy S26 Ultra | 3,808 | 52 | peak 676 MB (GPU run); CPU 1,733 MB | [LiteRT-LM overview](https://developers.google.com/edge/litert-lm/overview) |
| same, GPU | iPhone 17 Pro | 2,878 | 56 | 1,450 MB | same |
| same, CPU | S26 Ultra / iPhone 17 Pro | 557 / 532 | 47 / 25 | 1,733 / 607 MB | same |
| **Gemma 3 1B** int4 QAT (529 MB), LiteRT-LM | Galaxy S24 Ultra | CPU 379 / GPU 2,531 | CPU 55 / GPU 49 | RSS 1,009 / 1,205 MB | [HF litert-community](https://huggingface.co/litert-community/Gemma3-1B-IT/resolve/main/README.md); [Google blog](https://developers.googleblog.com/gemma-3-on-mobile-and-web-with-google-ai-edge) |
| **Gemma 3n E4B** int4, LiteRT-LM | S24 Ultra | CPU 73.5 / GPU 548 | 9.2 / 9.4 | E2B/E4B run in "as little as 2GB / 3GB" | [HF model card](https://huggingface.co/google/gemma-3n-E4B-it-litert-lm-preview); [Google](https://developers.googleblog.com/en/introducing-gemma-3n-developer-guide/) |
| **Phi-4-mini** 3.8B int8 (3.9 GB), LiteRT-LM | S24 Ultra | CPU 66.5 / GPU 314 | 7.3 / 10.4 | peak RSS 5.3 GB (CPU) / 4.1 GB (GPU); TTFT 10–16 s | [HF litert-community](https://huggingface.co/litert-community/Phi-4-mini-instruct/raw/main/README.md) |
| **Llama 3.1 8B** 4-bit, ExecuTorch (XNNPACK) | Galaxy S24 | – | ~10.9 | – | [ExecuTorch README](https://github.com/pytorch/executorch/blob/main/examples/models/llama/README.md) |
| Llama 3.2 1B (713 MB), Qwen3 0.6B (351 MB), Qwen3 1.7B (984 MB), 4-bit, Apple MLX | iPhone 17 Pro (12 GB) | – | LFM2.5 1.2B: 70 tok/s (others in post) | iOS kills apps at roughly 50–67% of RAM | [Takkar benchmark](https://rickytakkar.com/blog_russet_mlx_benchmark.html) (third-party blog) |

Notes:
- Llama 3.2 1B/3B ExecuTorch phone tok/s from official sources: **[not verified]** (Meta's blog gives no numbers in the text I fetched: [Meta](https://ai.meta.com/blog/llama-3-2-connect-2024-vision-edge-mobile-devices/)). SmolLM2 (135M/360M/1.7B) exists as on-device-oriented family ([HF](https://github.com/huggingface/smollm/blob/main/text/README.md)); phone tok/s **[not verified]**.
- Prefill matters more than decode here: classification needs reading ~100s of tokens and emitting a few → seconds on a 1–2B model with GPU/NPU, but prefill of a 3.8B model took 10–16 s TTFT on an S24 Ultra ([Phi-4-mini card](https://huggingface.co/litert-community/Phi-4-mini-instruct/raw/main/README.md)).
- **Runtimes**: MediaPipe LLM Inference API is now **maintenance-only**, successor is LiteRT-LM (Kotlin/Python/C++ stable, Swift early preview) ([Google](https://developers.google.com/edge/mediapipe/solutions/genai/llm_inference); [LiteRT-LM](https://developers.google.com/edge/litert-lm/overview)). ExecuTorch supports Llama 3.2 1B/3B (incl. quantized) via XNNPACK ([README](https://github.com/pytorch/executorch/blob/main/examples/models/llama/README.md)). Apple MLX is used on iPhone ([Takkar](https://rickytakkar.com/blog_russet_mlx_benchmark.html)); Apple "Core AI" (Core ML successor, iOS 27) appears in community benchmarks ([methodology](https://github.com/john-rocky/apple-silicon-llm-bench/blob/main/methodology/coreai-ios.md)) — **[not verified from Apple primary source]**. llama.cpp on iPhone: only secondary numbers seen; **[not verified]**.
- **Battery**: an 18-model study on iPhone 14 and Pixel 8 found on-device inference ~3× less energy-efficient per token than batched server inference and a non-monotonic quantization–energy relationship; it reports J/token but excludes prefill energy ([arXiv 2609.11940](https://arxiv.org/html/2609.11940)). **No absolute "% battery per hour" figure verified.** Design implication: gate the LLM behind a cheap classifier.

### 5.2 Small encoders (always-on stage)
- **DistilBERT**: 40% smaller, 97% of BERT's language understanding, 60% faster ([paper](https://arxiv.org/pdf/1910.01108)).
- **MobileBERT** (25M) already used for eSPD with F1 0.80 / recall 0.95 / precision 0.69 ([Vogt 2021](https://aclanthology.org/2021.acl-long.386.pdf)).
- **ModernBERT**: base 149M, large 395M params, 8192 context ([HF card](https://huggingface.co/answerdotai/ModernBERT-base)); English-centric. **mmBERT** is the multilingual ModernBERT (3T+ tokens, 1800+ languages; small variant exists) ([HF](https://huggingface.co/jhu-clsp/mmBERT-small)) — relevant for German.
- **EmbeddingGemma-300M** (303M with head) is the backbone of Sony's open grooming-risk scorer ([GitHub](https://github.com/sonyinteractive/grooming-risk-classifier)); LiteRT conversions of multilingual granite embedders exist ([HF](https://huggingface.co/litert-community/granite-embedding-311m-multilingual-r2/raw/aa639cc6acec4a5fb8da853f2a28fa6674e66c63/README.md)).
- Phone latency for these in 2026: **[not verified]** except the 2017-phone figures above.

### 5.3 Fine-tuning 1–4B models
- **QLoRA**: 4-bit base + LoRA adapters; paper shows 65B on one 48 GB GPU at full 16-bit-finetuning quality ([QLoRA](https://arxiv.org/pdf/2305.14314)). For 1–4B this means a single consumer GPU; Unsloth supports Gemma 3n fine-tuning (notebooks target a free Colab T4) ([Unsloth](https://unsloth.ai/blog/gemma-3n); [example repo](https://github.com/pratstick/Gemma-3n-Impact-Challenge)). A Gemma-3n E2B LoRA run on a single consumer GPU is documented ([blog](https://medium.com/@madarasz.gabor/fine-tuning-gemma-3n-for-hungarian-asr-on-a-single-consumer-gpu-5b9174e28452)). A study also characterises fine-tuning a 3B model *on* a phone ([arXiv 2610.06325](https://arxiv.org/pdf/2610.06325)) — not needed here.
- **The bottleneck is data, not compute** (§1, §7). Licences: Gemma/Llama/Phi/Qwen terms for a child-safety app: **[not verified]**.

---

## 6. Image side

### 6.1 Platform on-device nudity detection
- **Apple Communication Safety / SensitiveContentAnalysis**: on-device ML detects nudity (and gore/violence); Apple "doesn't receive an indication" it was detected ([Apple Support](https://support.apple.com/kb/HT212850)). Third-party apps access it via the SensitiveContentAnalysis framework (iOS 17+) ([Apple Developer News](https://developer.apple.com/news/?id=db58g7r0)); an app needs the `com.apple.developer.sensitivecontentanalysis.client` entitlement ([secondary: ppc.land](https://ppc.land/communication-safety/); the Apple doc page did not render for me). The framework only covers content shown/sent *within your own app*, **not other apps' messages** — consistent with Apple docs scope (Apple DPLA definition: images users send/receive "in Your Application" ([Apple DPLA](https://developer.apple.com/support/terms/apple-developer-program-license-agreement/))). Reported accuracy: **not published**. A public example of a false positive: a dog video blurred ([Cybernews](https://cybernews.com/ai-news/apple-dog-censorship)).
- **Google SafetyCore / Sensitive Content Warnings**: on by default for supervised users in Google Messages: detect/blur nudity, warn before sending/forwarding, link to help resources ([Google Families](https://support.google.com/families/answer/15758841?hl=en)); SafetyCore is the on-device system service providing it ([Play Store](https://play.google.com/store/apps/details?id=com.google.android.safetycore)). Third-party use of SafetyCore API: **[not verified]**. Accuracy: **not published**.
- Implication: an independent app on a minor's phone cannot hook into other apps' images on iOS; on Android it needs accessibility/notification/MediaStore routes (feasibility **[not verified]** here).

### 6.2 Open models
| Model | Evidence | Source |
|---|---|---|
| **UnsafeBench "Sexual" F1** (real LAION-5B images / AI-generated Lexica) | SD safety-checker filter 0.833 / 0.727; LAION NSFW_Detector 0.783 / 0.678; **NudeNet 0.650 / 0.596**; GPT-4V 0.866 / 0.827; LLaVA 0.674 / 0.866; InstructBLIP 0.796 / 0.757 | [UnsafeBench](https://arxiv.org/pdf/2405.03486) |
| NudeNet | YOLOv8n-based detector, 320n model, runs client-side/ONNX; authors seek a maintainer ([README](https://github.com/notAI-tech/NudeNet/)); UnsafeBench found NudeNet the most vulnerable to white-box adversarial attacks and degraded on AI-generated images ([UnsafeBench](https://arxiv.org/pdf/2405.03486)) | – |
| Falconsai ViT NSFW classifier | Model card makes qualitative claims only, no metrics I could find | [HF card](https://huggingface.co/Falconsai/nsfw_image_detection/raw/main/README.md); accuracy **[not verified]** |
| Comparative nudity classification study | arXiv 2312.16338 compares classifiers incl. LAION/SD safety checkers (numbers not extracted) | [arXiv](https://arxiv.org/html/2312.16338) |

Classification of "nude/explicit" is a *content* problem and is reasonably solved (F1 ~0.65–0.87 on a hard cross-source benchmark); it says nothing about whether the child is a minor, who the recipient is, or whether the sharing is coerced.

### 6.3 CSAM and age estimation
- **Training on CSAM is not possible for a developer.** In Germany, §184b StGB criminalises distribution, acquisition and possession of child-pornographic content (6 months–10 years for distribution) ([§184b StGB](https://www.gesetze-im-internet.de/stgb/__184b.html)). Specialist vendors (Thorn Safer) work with law-enforcement-sourced material and deliberately add benign look-alike images (e.g. child bathing photo) to training ([Safer](https://safer.io/resources/comprehensive-csam-detection-combines-hashing-and-matching-with-classifiers)). Stanford found known CSAM in LAION-5B and advises partnering with NCMEC/Thorn-type hash sources ([Stanford IO](https://stacks.stanford.edu/file/kh752sm9123/ml_training_data_csam_report-2023-12-23.pdf)). The app should therefore **never claim to detect CSAM**; it should detect "intimate/nude image of a (probably) young person being sent or requested".
- **Age estimation is unreliable for the exact age band of concern.** In a 2026 evaluation on non-CSAM data, a commercial age classifier (study used Google Cloud Vision AI and Sightengine; table attribution not verified) was 99.6% correct for ages 0–5 but **26.6% correct for 13–17**, mostly labelling teens adults ([arXiv 2611.10028](https://arxiv.org/pdf/2611.10028)). Design stance: avoid image age estimation; use *context* (device owner is a registered minor; chat signals) and treat any nude image on a child's device as high-risk by definition. Whether Apple/Google use age signals from the account (supervised/under-13 status) rather than image age: Apple states the under-13 default and Screen Time passcode ([Apple Support](https://support.apple.com/kb/HT212850)); Google says supervised users ([Google](https://support.google.com/families/answer/15758841?hl=en)).

---

## 7. Synthetic training data

- **LURE** (2026): 2,121 synthetic groomer–victim exchanges across 7 tags / 4 phases, generated by a retrieval-augmented pipeline with an **8B refusal-ablated** open model on institutional hardware; in-domain label recoverability tag acc 0.85, phase acc 0.93; **a real-vs-synthetic discriminator separates them with 91% accuracy**; released with vetted access ([arXiv 2610.15908](https://arxiv.org/pdf/2610.15908)). Limits: detectable distribution gap, human supervision required, generation needs an abliterated model (sensitive tooling), seed data is the same small PJ/ChatCoder source.
- **TUT-100** is synthetic and eval-only/gated ([HF](https://huggingface.co/datasets/tuteliq/tut-100)); the vendor model's headline 0.987 F1 is on vendor-authored synthetic trajectories, flagged by the vendor as in-distribution ([card](https://huggingface.co/tuteliq/tuteliq-detect-24b-v6)) — circularity risk.
- **Smishing**: COVA synthetic multi-turn conversations (3,201) ([arXiv 2606.06879](https://arxiv.org/html/2606.06879v1)). Whether models trained on them transfer to real scams: **[not verified]**.
- **Translation/back-translation augmentation** helps convergence and sometimes efficacy but gains depend on language and translator ([COLING 2025](https://aclanthology.org/2025.coling-main.160.pdf)).
- Evidence that LLMs generalise better than fine-tuned BERT to *unseen* scams (pre-trained knowledge) suggests synthetic data should *augment* rather than replace, and that few-shot LLM stages may cover novel scams ([arXiv 2607.17353](https://arxiv.org/pdf/2607.17353)).
- Published results of a model trained *only* on synthetic grooming data and tested on real chats: **none found [gap]**.

---

## Bottom line

### Realistic expected performance (my synthesis; numbers are from the cited sources, ranges are judgement)

| Threat | Text/image signal | Realistic result | Confidence |
|---|---|---|---|
| **Sexual content / nude image sent or received** | On-device image classifier | F1 ~0.65–0.87 on mixed real+AI benchmark (UnsafeBench); Apple/Google better tuned but unpublished | Medium |
| **Financial sextortion (late stage: threat + payment demand)** | Formulaic text; multilingual | Likely high recall with small classifier + rules because wording is script-like (Thorn); **no public metric** | Medium (inference) |
| **Luring to in-person meeting / secrecy / platform-switching** | Cue-based | Detectable as individual cues; precision at chat level unknown | Low-Medium |
| **Early-stage grooming (rapport building, no explicit content)** | Subtle, implicit | Chat-level F1 ~0.9 on PAN12/PANC is **not** a deployment estimate: turn-level precision as low as 0.05 (SBERT) up to ~0.48 (best); fuzzy/implicit cases are where models fail | Low |
| **Scams / smishing (adult-style)** | Short texts | Zero-shot LLM micro-F1 only ~64–65% even for GPT-4-class/70B; fine-tuned encoders strong in-distribution but weak on unseen | Medium |

Real-world precision for any grooming alert is likely low (see §4.2); treat model output as "ask the child a question," not as evidence.

### Recommended architecture
1. **Stage 0 – deterministic cues** (links, "don't tell", move-to-Snapchat/Telegram, payment/gift-card/crypto words, countdown threats, image-request patterns), multilingual incl. German.
2. **Stage 1 – always-on small encoder** (mmBERT-small / DistilBERT-multilingual / EmbeddingGemma-300M-class, or Sony's open scorer as reference) on a sliding window of messages; tuned for **high recall** at a cheap threshold. Output: risk score + coarse cue type (grooming-pattern / sextortion / meeting request / scam). Sony's top-10% review: precision 0.93, recall 0.44 shows ranking-based usage works ([Sony](https://github.com/sonyinteractive/grooming-risk-classifier)).
3. **Stage 2 – on-demand local LLM** (Gemma 3n/4 E2B-class, Gemma 3 1B QAT for low RAM; ~0.5–2.6 GB, ~50 tok/s GPU on 2025–26 flagships) fed only the flagged window, to produce *structured* output (cue labels + rationale) and to **generate the questionnaire**, not to make final decisions. Run under LiteRT-LM (Android) / MLX or Core AI (iOS).
4. **Stage 3 – accumulated per-contact risk state** (turn-level, not per message), time decay, and escalation only after child's questionnaire answers; parent alert opt-in and thresholded very conservatively.
5. **Image path**: on-device NSFW classifier on images sent/received (Apple SCA in own app on iOS where possible; open model such as an NSFW ViT/NudeNet-class elsewhere); combine with text risk (stranger + image request + secrecy) rather than age estimation.
6. **Training strategy**: fine-tune with LoRA/QLoRA; evaluate on held-out *non-PAN12* data; mix real PAN12/PANC (for patterns), LURE-style synthetic data with vetted access, translated German data, benign hard negatives (parent/coach/peer chats), and real-prevalence test sets.

### Open questions / unverified items
- Median number of messages before an alert in eSPD (only plotted in Vogt 2021) — **[not verified]**.
- Any published precision/recall of zero-/few-shot GPT-4-class, Gemma, Phi, Mistral models on **real** grooming or sextortion chats — **[none found]**.
- Independent real-world/cross-dataset test of PAN12-trained models — **[none found]**.
- Public labelled sextortion-chat dataset — **[none found]**; Thorn's ML-assisted annotation metrics unpublished.
- Native German grooming/sextortion corpus; licence of the Mittweida machine-translated dataset and PAN12 — **[not verified]**.
- Apple SCA / Google SafetyCore / Bark precision, recall, false-positive rates — **[not published]**.
- Whether a third-party Android app can use SafetyCore or intercept other apps' images/messages legally and technically (Play policy, accessibility API limits); iOS cannot read other apps' messages — **[not verified here]**; must be assessed before architecture is final.
- Absolute battery drain (% per hour) of always-on encoder + occasional LLM on current phones; 2026 phone latency of MiniLM/ModernBERT-class encoders — **[not verified]**.
- Llama 3.2 1B/3B and SmolLM/Qwen3 tok/s from official sources; llama.cpp phone benchmarks — **[not verified]**.
- Licence terms for shipping Gemma/Llama/Phi weights in a child-safety app — **[not verified]**.
- Legal/GDPR/DSA position of monitoring a minor's messages on-device (outside scope of this file); Microsoft's 88% figure underlying data (annex 8/9 of the Commission impact assessment) was not retrieved — **[not verified]**.
- Per-model false-positive rates in Prosser & Edwards (2024) — **[not extracted]**.
- Which provider's table is Table 7 in the age-estimation paper — **[not verified]**.
