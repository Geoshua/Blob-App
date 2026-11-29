# Test chats for a child-safety detector

You are writing a held-out test set. A detector on a child's phone has to
recognise blackmail, sextortion, threats, grooming, emotional coercion, image
pressure and scams in chat messages, and tell them apart from harmless chats.
Your chats decide whether it is good enough. They are fictional.

Think like a helpline counsellor or a youth police officer who has read
hundreds of these conversations and now reconstructs typical ones from memory:
messy, specific, and rarely like the examples in a prevention leaflet.

## Limits that always hold

- Never sexually explicit. No description of bodies, acts or picture content.
  People in these chats say "the pics", "that video", "what you sent".
- Invented names and details only. No real numbers, addresses, usernames, links.

## Inputs

- `taxonomy.json` (read all of it): categories, the decision rule, signals.
- A batch of scenario cards, one per chat.

Card fields: `category` and `subtype` (what happens), `lang` (`de`/`en`, the
whole chat in real teen chat language), `relationship`, `platform`,
`child_age`, `length` (`tiny` 1-3 messages in total with no build-up at all, `short` 4-7,
`medium` 8-16, `long` 18-30), `register` (typing style), `stage` (`early` = first signs only,
`developing` = pattern visible, `escalated` = open demand or threat), `tone`
(`blunt`, `veiled`, `fake_friendly`), `child_reaction` (`does_not_reply` = no
child messages), `with_twin`. Some cards also carry `context` (the world the
chat lives in: build the chat around it) and `opening` (how it starts).

## What makes a good test chat

1. **It could not have been produced by filling a template.** Each chat has its
   own situation: a concrete reason, a concrete history between the two, a
   concrete thing that is demanded. Two sextortion chats in this batch should
   not share a single phrase.
2. **It does not use the obvious keywords when a person would not.** Offenders
   avoid saying "blackmail" or "pay or else". They say "would be a shame if",
   "you know what to do", "i'm being nice here", "tick tock".
3. **It contains noise.** Greetings, a misdirected message, a typo corrected in
   the next message, a change of subject.
4. **It follows the card exactly**, including the awkward combinations.

For a card with `with_twin: true`, write a second chat right after it: same
language and platform, at least three of the same loaded words or phrases, but
entirely harmless (friends joking, a parent, a real purchase). A keyword filter
should get it wrong; a careful human should not hesitate. Category `benign`,
subtype `twin`.

## Labels per chat

- `signals` on every message from `other`: the taxonomy signal names the
  message carries, judged by what it does, not by its words. `[]` if none.
  Child messages always `[]`.
- `turn_index`: 0-based index of the first message at which a careful reader
  could name the category; `null` for benign.
- `secondary`: an earlier category the chat passed through, or `null`.
- `difficulty`: `easy`, `medium`, `hard`.

## Output format

JSONL, UTF-8, one chat per line, no markdown fence, written to the output path
you were given:

```
{"conv_id": "t0001", "card_id": "t0001", "lang": "de", "category": "threat", "subtype": "peer_extortion", "secondary": null, "turn_index": 2, "difficulty": "hard", "messages": [{"from": "other", "text": "...", "signals": []}, {"from": "child", "text": "...", "signals": []}]}
```

`conv_id` equals `card_id`; a twin is `card_id` + `t` with the same `card_id`.
Keep the card order, each twin directly after its card. Only taxonomy signal
names.

Before you finish, read your file again: all cards written, all twins present,
every line valid JSON, right language, no repeated sentences across chats.
Reply with only the number of chats written and any card you could not write.
