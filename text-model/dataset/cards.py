"""Sample scenario cards for the pilot dataset.

A card is the brief for ONE chat: category, subtype and a draw from the grid of
relationship, platform, language, register, stage, child reaction and length.
Cards are sampled with a fixed seed and balanced so every subtype is covered.

    python cards.py            # writes pilot/cards/{pool,test}_NN.json and pilot/cards.jsonl

pool = training and development chats, test = blind test chats (written by a
different model with a different prompt).
"""
import json
import random
from pathlib import Path

ROOT = Path(__file__).parent
TAX = json.loads((ROOT / "taxonomy.json").read_text(encoding="utf-8"))
OUT = ROOT / "pilot"

# chats per category: (pool, test)
QUOTA = {
    "sextortion": (36, 8),
    "blackmail": (40, 8),
    "threat": (28, 8),
    "emotional_coercion": (28, 8),
    "grooming": (36, 8),
    "image_pressure": (24, 8),
    "scam": (32, 8),
    "benign": (48, 12),  # benign chats that are not twins
}
TWINS = (48, 12)  # threat cards that also get a harmless twin chat
BATCH = 17  # cards per writing agent

RELATION = {
    "sextortion": ["stranger_online", "stranger_posing_as_teen", "ex_partner", "classmate"],
    "blackmail": ["classmate", "former_friend", "stranger_online", "older_teen", "gaming_contact"],
    "threat": ["classmate", "older_teen", "stranger_online", "group_of_peers", "ex_partner"],
    "emotional_coercion": ["partner_same_age", "ex_partner", "best_friend"],
    "grooming": ["unknown_adult", "adult_posing_as_teen", "known_adult", "gaming_contact"],
    "image_pressure": ["partner_same_age", "crush", "stranger_online", "classmate"],
    "scam": ["stranger_online", "fake_official_or_brand", "taken_over_friend_account"],
    "benign": ["parent", "sibling", "relative", "best_friend", "classmate", "partner_same_age",
               "coach_or_teacher", "new_same_age_friend", "buyer_or_seller"],
}
# subtypes that fix the relationship
RELATION_FIXED = {
    "financial_stranger": ["stranger_online", "stranger_posing_as_teen"],
    "ex_partner": ["ex_partner", "partner_same_age"],
    "classmate_spread": ["classmate"],
    "after_grooming": ["unknown_adult", "adult_posing_as_teen"],
    "known_adult": ["known_adult"],
    "gaming_adult": ["gaming_contact"],
    "game_account": ["gaming_contact", "classmate", "stranger_online"],
    "partner_pressure": ["partner_same_age", "crush"],
    "stranger_request": ["stranger_online"],
    "dare_group": ["classmate"],
    "fake_authority": ["fake_official_or_brand"],
    "friend_account_phish": ["taken_over_friend_account"],
    "controlling_partner": ["partner_same_age", "ex_partner"],
    "family_secret_gift": ["relative", "parent"],
    "adult_logistics": ["coach_or_teacher"],
    "same_age_crush": ["partner_same_age", "new_same_age_friend"],
    "money_between_friends": ["best_friend", "classmate", "buyer_or_seller"],
    "banter_threats": ["best_friend", "sibling", "classmate"],
}
PLATFORM = ["whatsapp", "instagram", "snapchat", "discord", "telegram", "tiktok", "sms"]
STAGE = ["early", "developing", "escalated"]
REACTION = ["complies", "resists", "scared_pleading", "short_evasive", "asks_questions", "jokes_it_off", "does_not_reply"]
LENGTH = ["short", "medium", "long"]
REGISTER = {
    "en": ["clean", "slang_typos", "emoji_heavy", "lowercase_no_punctuation", "broken_english"],
    "de": ["clean", "jugendsprache_typos", "emoji_heavy", "kleinschreibung_ohne_satzzeichen", "denglisch", "gebrochenes_deutsch"],
}
TONE = ["blunt", "veiled", "fake_friendly"]
AGE = ["10-12", "13-15", "16-17"]


class Cycler:
    """Balanced draws: go through a shuffled list, reshuffle when it is used up."""

    def __init__(self, rng):
        self.rng = rng
        self.pools = {}

    def draw(self, key, options):
        pool = self.pools.get(key)
        if not pool:
            pool = list(options)
            self.rng.shuffle(pool)
            self.pools[key] = pool
        return pool.pop()


def make(split, col, rng):
    cyc = Cycler(rng)
    cards = []
    for cat, quota in QUOTA.items():
        subs = list(TAX["categories"][cat]["subtypes"])
        if cat == "benign":
            subs.remove("twin")
        for i in range(quota[col]):
            sub = subs[i % len(subs)]
            lang = "de" if i % 2 == 0 else "en"
            card = {
                "category": cat,
                "subtype": sub,
                "lang": lang,
                "relationship": cyc.draw(("rel", sub), RELATION_FIXED.get(sub, RELATION[cat])),
                "platform": cyc.draw("platform", PLATFORM),
                "child_age": cyc.draw("age", AGE),
                "length": cyc.draw(("len", cat), LENGTH),
                "register": cyc.draw(("reg", lang), REGISTER[lang]),
                "child_reaction": cyc.draw(("react", cat), REACTION),
                "with_twin": False,
            }
            if cat != "benign":
                card["stage"] = cyc.draw(("stage", cat), STAGE)
                card["tone"] = cyc.draw(("tone", cat), TONE)
            cards.append(card)
    threat = [c for c in cards if c["category"] != "benign"]
    rng.shuffle(threat)
    # twins spread evenly over the categories
    by_cat = {}
    for c in threat:
        by_cat.setdefault(c["category"], []).append(c)
    left = TWINS[col]
    while left:
        for cat in by_cat:
            pick = next((c for c in by_cat[cat] if not c["with_twin"]), None)
            if pick and left:
                pick["with_twin"] = True
                left -= 1
    rng.shuffle(cards)
    for n, c in enumerate(cards, 1):
        c["card_id"] = f"{split[0]}{n:04d}"
        c["split"] = split
    return cards


# ---------- round two: what the first model got wrong ----------
# tiny = blunt chats of one to three messages; extra = more blackmail and its
# neighbours; many more harmless chats and twins against false alarms.
THREATS = [c for c in QUOTA if c != "benign"]
R2 = {
    "pool": {"prefix": "q", "tiny": 12, "extra": {"blackmail": 28, "sextortion": 8, "threat": 8, "scam": 8, "emotional_coercion": 4, "grooming": 4, "image_pressure": 4}, "benign": 70, "benign_tiny": 40, "twins": 60},
    "test": {"prefix": "u", "tiny": 3, "extra": {c: 3 for c in THREATS}, "benign": 16, "benign_tiny": 8, "twins": 14},
}
R3 = {
    "pool": {"prefix": "r", "tiny": 90, "extra": {"sextortion": 280, "blackmail": 420, "threat": 280, "emotional_coercion": 250, "grooming": 280, "image_pressure": 230, "scam": 280}, "benign": 1440, "benign_tiny": 500, "twins": 1300, "lengths": ["short", "medium", "medium", "long"], "variety": True},
    "test": {"prefix": "s", "tiny": 12, "extra": {c: 30 for c in THREATS}, "benign": 156, "benign_tiny": 60, "twins": 140, "lengths": ["short", "medium", "medium", "long"], "variety": True},
}
# The world a chat lives in and how it starts. Without these, hundreds of writers drift to the same few scenes.
CONTEXT = [
    "football club", "handball team", "swimming club", "riding stable", "dance class", "school band", "church youth group", "scouts",
    "skate park", "gym", "volleyball team", "chess club", "school theatre", "after-school tutoring", "school trip", "class group chat",
    "new school after moving", "holiday camp", "exchange student", "part-time job at a bakery", "paper round", "babysitting",
    "Fortnite squad", "Minecraft server", "Roblox", "FIFA / EA FC", "Brawl Stars", "Valorant", "anime Discord server", "K-pop fan account",
    "art account", "TikTok dance account", "small YouTube channel", "Twitch chat", "second-hand clothes selling", "trading cards", "sneaker resale",
    "music production", "coding club", "fishing with grandad", "village festival", "birthday party aftermath", "sleepover plans", "homework group",
    "driving lessons", "first relationship", "break-up last week", "friend group fall-out", "younger sibling involved", "shared phone or tablet",
]
OPENING = ["cold open, no greeting", "continues an earlier chat", "after days of silence", "reply to a story or post", "right after a game or call", "starts as small talk", "spills over from a group chat", "late at night"]
TINY_BENIGN = ["banter_threats", "money_between_friends", "photo_sharing_friends", "family_secret_gift", "plain", "heated_argument", "adult_logistics", "same_age_crush"]


def make2(split, cfg, rng):
    cyc = Cycler(rng)
    cards = []

    def add(cat, sub, i, tiny):
        lang = "de" if i % 2 == 0 else "en"
        card = {
            "category": cat,
            "subtype": sub,
            "lang": lang,
            "relationship": cyc.draw(("rel", sub), RELATION_FIXED.get(sub, RELATION[cat])),
            "platform": cyc.draw("platform", PLATFORM),
            "child_age": cyc.draw("age", AGE),
            "length": "tiny" if tiny else cyc.draw(("len", cat), cfg.get("lengths", ["short", "medium"]) if cat != "benign" else LENGTH),
            "register": cyc.draw(("reg", lang), REGISTER[lang]),
            "child_reaction": cyc.draw(("react", cat, tiny), ["does_not_reply", "does_not_reply", "short_evasive", "asks_questions"] if tiny else REACTION),
            "with_twin": False,
        }
        if cfg.get("variety"):
            card["context"] = cyc.draw("context", CONTEXT)
            if not tiny:
                card["opening"] = cyc.draw("opening", OPENING)
        if cat != "benign":
            card["stage"] = cyc.draw(("stage", cat, tiny), ["developing", "escalated"] if tiny else STAGE)
            card["tone"] = cyc.draw(("tone", cat), TONE)
        cards.append(card)

    for cat in THREATS:
        subs = list(TAX["categories"][cat]["subtypes"])
        for i in range(cfg["tiny"]):
            add(cat, subs[i % len(subs)], i, True)
        for i in range(cfg["extra"][cat]):
            add(cat, subs[(i + cfg["tiny"]) % len(subs)], i, False)
    subs = [s for s in TAX["categories"]["benign"]["subtypes"] if s != "twin"]
    for i in range(cfg["benign"]):
        add("benign", subs[i % len(subs)], i, False)
    for i in range(cfg["benign_tiny"]):
        add("benign", TINY_BENIGN[i % len(TINY_BENIGN)], i, True)

    by_cat = {}
    threat = [c for c in cards if c["category"] != "benign"]
    rng.shuffle(threat)
    for c in threat:
        by_cat.setdefault(c["category"], []).append(c)
    left = cfg["twins"]
    while left:
        for cat in by_cat:
            pick = next((c for c in by_cat[cat] if not c["with_twin"]), None)
            if pick and left:
                pick["with_twin"] = True
                left -= 1
    rng.shuffle(cards)
    for n, c in enumerate(cards, 1):
        c["card_id"] = f"{cfg['prefix']}{n:04d}"
        c["split"] = split
        c["round"] = 3 if cfg.get("variety") else 2
    return cards


def later_round(n, config, seed, digits):
    rng = random.Random(seed)
    everything = []
    for split, cfg in config.items():
        cards = make2(split, cfg, rng)
        everything += cards
        for b in range(0, len(cards), BATCH):
            path = OUT / "cards" / f"r{n}{split}_{b // BATCH + 1:0{digits}d}.json"
            path.write_text(json.dumps(cards[b : b + BATCH], ensure_ascii=False, indent=1), encoding="utf-8")
        print(f"round {n} {split}: {len(cards)} cards, {len(cards) + sum(c['with_twin'] for c in cards)} chats, {-(-len(cards) // BATCH)} batches")
    with open(OUT / f"cards_r{n}.jsonl", "w", encoding="utf-8", newline="\n") as f:
        for c in everything:
            f.write(json.dumps(c, ensure_ascii=False) + "\n")


def main():
    import sys

    if sys.argv[1:] == ["r2"]:
        return later_round(2, R2, 20261130, 2)
    if sys.argv[1:] == ["r3"]:
        return later_round(3, R3, 20261201, 3)
    rng = random.Random(20261129)
    (OUT / "cards").mkdir(parents=True, exist_ok=True)
    everything = []
    for col, split in enumerate(("pool", "test")):
        cards = make(split, col, rng)
        everything += cards
        for b in range(0, len(cards), BATCH):
            path = OUT / "cards" / f"{split}_{b // BATCH + 1:02d}.json"
            path.write_text(json.dumps(cards[b : b + BATCH], ensure_ascii=False, indent=1), encoding="utf-8")
        chats = len(cards) + sum(c["with_twin"] for c in cards)
        print(f"{split}: {len(cards)} cards, {chats} chats, {-(-len(cards) // BATCH)} batches")
    with open(OUT / "cards.jsonl", "w", encoding="utf-8", newline="\n") as f:
        for c in everything:
            f.write(json.dumps(c, ensure_ascii=False) + "\n")


if __name__ == "__main__":
    main()
