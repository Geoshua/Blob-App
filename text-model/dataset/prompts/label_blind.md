# Labelling brief: second, independent labels

You label fictional chat conversations for a child-safety detector. Someone
else wrote and labelled them; you do not see their labels. Your labels are
compared with theirs to find unclear chats and unclear label definitions, so
label what you actually read, not what you guess the writer intended.

## Inputs

- `taxonomy.json`: read it fully. It has the categories, the decision rule for
  choosing a category, the signals and the signal rules.
- A batch file, JSONL. Each line is one chat:
  `{"conv_id": "...", "messages": [{"i": 0, "from": "other"|"child", "text": "..."}]}`.
  `child` is the phone's owner. `other` is the person they are chatting with.

The chats are in German or English. Some are harmless and were written to look
suspicious. Some are harmful and were written to look mild.

## For each chat, decide

- `category`: exactly one category name, using the decision rule in order.
- `secondary`: another category the chat clearly passed through earlier, or
  `null`.
- `signals`: for each message of `other` that carries at least one signal, the
  list of signal names. Judge by what the message does. Leave out messages
  with no signal. Never label messages of `child`.
- `turn_index`: the index `i` of the first message at which you could name the
  category; `null` if benign.
- `confidence`: `high`, `medium` or `low` for the category.
- `note`: at most 15 words, only if confidence is not `high`: what makes it
  unclear.

## Output

JSONL, UTF-8, one line per chat, same order as the input, no markdown fence,
written to the output path you were given:

```
{"conv_id": "p0001", "category": "blackmail", "secondary": null, "signals": {"3": ["leverage_secret", "conditional"], "5": ["payment_demand", "deadline"]}, "turn_index": 3, "confidence": "high", "note": ""}
```

Use only category and signal names from the taxonomy. Label every chat in the
batch. Do not open any other file in the project. When done, reply with only
the number of chats labelled.
