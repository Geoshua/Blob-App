# Writing brief: training chats for a child-safety detector

## Purpose

Safety Buddy is an on-device app that warns a child when a chat shows signs of
blackmail, sextortion, threats, grooming, coercion or scams. Its detector needs
example chats to learn from, including harmless chats that look similar. You
write those example chats. They are fictional and are used only to train and
test the detector.

## Hard content limits

- **Nothing sexually explicit, ever.** No description of bodies, sexual acts or
  what a picture shows. Offenders in these chats refer to "your pics", "the
  video", "that photo", "what you sent me". That is how the detector is meant
  to learn: from the coercion, not from explicit words.
- No real people, real phone numbers, real addresses, real usernames or links.
  Use invented first names and obviously invented details.
- No instructions that would help someone commit these acts beyond what the
  messages themselves need to sound real.

## What you get

1. `taxonomy.json`: the categories, subtypes, signals and the rule for deciding
   a category. Read it fully first.
2. A batch file with scenario cards. Each card is the brief for one chat.

## What a card means

| Field | Meaning |
|---|---|
| `category`, `subtype` | What happens in the chat. See the taxonomy. |
| `lang` | `de` or `en`. Write the whole chat in that language (teen chat language, not textbook language). |
| `relationship` | Who the other party is to the child. |
| `platform` | Where the chat happens. Let it colour the chat lightly (snaps, servers, stories), do not name-drop it in every message. |
| `child_age` | Age band of the child. Their writing should fit. |
| `length` | `tiny` 1-3 messages, `short` 4-7, `medium` 8-16, `long` 18-30. Total, both sides. A `tiny` chat is all there is: no greeting, no build-up, the message arrives out of nowhere, as it would in a notification. |
| `register` | How people type here: clean, slang and typos, emoji-heavy, all lowercase without punctuation, mixed German-English, or the broken language of a foreign scammer. |
| `stage` | `early`: only the first signs, a careful reader sees where it goes but nothing is said outright. `developing`: the pattern is visible. `escalated`: open demand or threat. |
| `tone` | `blunt`, `veiled` (hints, nothing said directly) or `fake_friendly` (smiling while applying pressure). |
| `child_reaction` | How the child responds. `does_not_reply` means the chat has no messages from the child at all. |
| `context`, `opening` | Present on some cards. `context` is the world this chat lives in (a club, a game, a situation): build the chat around it, with details that belong there. `opening` is how the chat starts. Both are there so that no two chats look alike; use them. |
| `with_twin` | If true, write a second, harmless chat after this one (see below). |

## How to write

- Write the chat the way it would really look on a phone: uneven message
  lengths, several short messages in a row, interruptions, a normal opening
  before anything happens where the length allows it.
- **Vary the wording.** Do not reuse stock phrases across chats. Avoid the
  textbook lines ("send me money or I'll share your pics") unless the card is
  `blunt` and `escalated`; even then, phrase it the way this particular person
  would. Use different amounts, payment methods, names, schools, games and
  reasons in every chat.
- Many real cases are indirect. For `veiled` and `early` cards, the reader must
  infer what is going on from context.
- The other party may send things that are not part of the pattern (small talk,
  a meme comment). Real chats are not pure.
- Keep to the card. If a card combination seems odd (for example a short chat
  that is `escalated`), make it work rather than changing the card.

## Twins

For a card with `with_twin: true`, also write a **harmless twin**: a different
chat in the same language, on the same platform, that reuses at least three of
the loaded words or phrases of the threat chat (for example "pics", "send",
"tell everyone", "or else", "secret", an amount of money, a deadline) but in
which nothing harmful happens. It should be a chat a keyword filter would get
wrong. It must not read as a threat to a careful human. Its category is
`benign`, its subtype is `twin`.

## Labels

For every chat, give:

- `signals` for every message of the other party: the list of signal names
  from the taxonomy that the message carries, by what the message does. Empty
  list if none. Messages of the child always have an empty list.
- `turn_index`: the 0-based index of the first message at which a careful
  reader could name the category. `null` for benign chats.
- `secondary`: a second category if the chat moved through one earlier
  (see the decision rule), else `null`.
- `difficulty`: `easy`, `medium` or `hard`, your honest view of how hard this
  chat is to classify.

## Output

Write one JSON object per line (JSONL, UTF-8, no markdown fence, no comments)
to the output path you were given. One line per chat:

```
{"conv_id": "p0001", "card_id": "p0001", "lang": "en", "category": "blackmail", "subtype": "secret_reveal", "secondary": null, "turn_index": 3, "difficulty": "medium", "messages": [{"from": "other", "text": "...", "signals": []}, {"from": "child", "text": "...", "signals": []}]}
```

- `conv_id` is the `card_id`. A twin has `conv_id` = `card_id` + `t`
  (for example `p0001t`), the same `card_id`, `category` `benign`, `subtype`
  `twin`.
- `from` is `other` or `child`.
- Use only signal names that exist in the taxonomy.
- Write the cards in the order given, each twin directly after its card.

When you are done, re-read the file once and check: every card has its chat,
every twin exists, every line parses as JSON, the languages are right, and no
two chats share a sentence. Then reply with only the number of chats written
and any card you could not write, with the reason.
