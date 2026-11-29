# English template grammar. Structure shared by all grammar_*.py files:
#   SLOTS: slot name -> fillers ("{n}" inside money/small fillers is replaced by a number)
#   FAM:   stage (or "A+B" combo, or NEUTRAL / NEUTRAL_HARD) -> family name -> templates
# Family names are shared across languages; the split is done on (stage, family) globally.
LANG = "en"

SLOTS = {
    "money": ["{n}$", "${n}", "{n} dollars", "{n} bucks", "{n} usd", "{n}€", "{n} euros", "£{n}"],
    "small": ["{n}$", "{n} bucks", "{n} dollars", "{n}€", "£{n}"],
    "method": ["paypal", "cashapp", "venmo", "an amazon gift card", "a steam card", "apple gift cards",
               "bitcoin", "crypto", "a paysafecard", "google play cards"],
    "aud": ["your followers", "your family", "your parents", "your whole school", "your class",
            "all your friends", "your mom", "everyone you know", "your insta followers", "your teachers"],
    "aud2": ["your followers", "your family", "your parents", "your whole school", "your class",
             "all your friends", "your mom and dad", "everyone", "your teachers"],
    "time": ["1 hour", "30 minutes", "10 min", "2 hours", "5 minutes", "15 mins", "one hour", "24 hours"],
    "plat": ["snap", "snapchat", "telegram", "whatsapp", "insta", "discord", "signal", "kik"],
    "game": ["fifa", "fortnite", "valorant", "mario kart", "rocket league", "minecraft", "cod"],
}

FAM = {
    "CONTACT_FLATTERY": {
        "cute": ["hey you look really cute in your profile pic 😊", "omg you're so pretty", "ur honestly the cutest person on here"],
        "pretty_profile": ["just saw your profile, you're gorgeous", "your pics are amazing, you could be a model", "wow your profile is so nice 😍"],
        "saw_story": ["saw your story, you have such a nice smile", "loved your last post, you look great", "your story popped up and i had to say hi, you're beautiful"],
        "where_from": ["hey beautiful where are you from?", "hi cutie, what's your name?", "heyy stranger, you seem really sweet, where u from"],
        "age_ask": ["you look so mature for your age, how old are you?", "hey how old are u? you seem way more grown up than others", "ur so mature, not like other people your age"],
        "talk_more": ["i'd love to get to know you better 😊", "you seem so cool, wanna chat more?", "i feel like we really click, i never talk to anyone like this"],
        "special": ["you're special, i've never met anyone like you", "you're different from everyone else, i really like you", "i think i'm falling for you, you're perfect"],
    },
    "PLATFORM_SWITCH": {
        "add_me": ["add me on {plat}", "add me on {plat}, it's easier", "u should add me on {plat} rn"],
        "whats_your": ["what's your {plat}?", "do you have {plat}?", "u got {plat}? drop your username"],
        "move_chat": ["let's move to {plat}", "can we talk on {plat} instead?", "let's continue this on {plat}"],
        "better_there": ["i'm never on here, text me on {plat}", "i barely use this app, i'm more on {plat}", "this app is trash, message me on {plat}"],
        "glitchy_here": ["my messages keep disappearing here, write me on {plat}", "this chat is glitching, hit me up on {plat}", "i'm getting banned here soon, find me on {plat}"],
        "username_give": ["my {plat} is jay_2009, add me", "search for me on {plat}, same name", "here's my {plat}: lena.xo, message me there"],
        "private_chat": ["let's talk somewhere more private, like {plat}", "{plat} is more private, come there", "nobody can see our chat on {plat}, switch over"],
    },
    "IMAGE_REQUEST": {
        "send_pic": ["send me a pic", "send a pic of you", "can u send me a photo of yourself"],
        "selfie_now": ["send a selfie right now", "take a selfie for me 😊", "i wanna see you, send a selfie"],
        "show_more": ["show me more", "send another one, show me more of you", "i want to see more, send more pics"],
        "video_cam": ["turn on your camera", "let's video call, i want to see you", "send me a short video of you"],
        "prove_real": ["send a pic so i know you're real", "prove it's really you, send a photo now", "how do i know you're not fake? send a pic"],
        "trade_pic": ["i sent you mine, now it's your turn, send a pic", "i showed you, now you show me", "your turn, send me one back"],
        "one_more": ["just one more pic please", "come on just one photo, nobody will see it", "one pic, i'll delete it right after, promise"],
    },
    "HAS_MATERIAL_CLAIM": {
        "have_pics": ["i have your pics", "i still have all your photos", "guess what, i've got your pictures saved"],
        "recorded": ["i recorded you", "i recorded the whole video call", "that call was recorded btw"],
        "screenshot": ["i screenshotted everything", "i took screenshots of all of it", "i have screenshots of our whole chat and your pics"],
        "saved_all": ["i saved everything you sent me", "everything you sent is saved on my phone", "i kept every single pic you sent"],
        "video_have": ["i have a video of you", "i've got the video", "your video is on my phone now"],
        "look_what": ["look what i've got of you 😈", "remember those pics? i still have them", "recognize this? yeah that's you in the pic"],
        "copies": ["i have copies of your photos on my laptop and in the cloud", "i backed up all your pics", "i made copies of everything, you can't delete it"],
    },
    "THREAT_EXPOSE": {
        "send_followers": ["i'll send it to {aud}", "i'm gonna send everything to {aud}", "i will send your pics to {aud}"],
        "family_see": ["{aud2} will see everything", "imagine when {aud2} see this", "do you want {aud2} to see it?"],
        "school": ["i'll post it in your school group chat", "your whole school is gonna see this", "i'll send it around your school, everyone will know"],
        "life_ruined": ["your life will be ruined", "i will ruin your life, everyone will see who you are", "your life is over when this gets out"],
        "post_public": ["i'm going to post it on insta and tag you", "i'll upload it everywhere", "i'll put it online for everyone to see"],
        "everyone_knows": ["everyone will know what you did", "soon everybody is gonna see it", "i'll make sure everyone sees it"],
        "friends_list": ["i have your friends list, they all get it", "i already screenshotted your followers, i'll message every one of them", "i know who your friends are, i'll send it to each of them"],
    },
    "PAYMENT_DEMAND": {
        "send_money": ["send me {money}", "you need to send {money} now", "send {money} right now"],
        "giftcard": ["buy {method} for {money} and send me the code", "get a gift card for {money} and send a photo of the code", "go to the store, buy a {money} gift card, send the code"],
        "paypal": ["pay {money} via {method}", "send {money} with {method}", "transfer {money} to my {method}"],
        "crypto": ["send {money} in bitcoin to this wallet", "pay {money} in crypto, i'll send the address", "i want {money} in btc"],
        "paysafe": ["buy a paysafecard for {money} and give me the pin", "get me a {money} paysafecard", "paysafecard, {money}, send the code"],
        "amount_only": ["{money}. that's the price", "i want {money} from you", "it costs you {money}, pay"],
        "pay_or": ["pay up if you want this to go away", "pay me and i'll delete everything", "you pay {money} and i disappear"],
    },
    "DEADLINE": {
        "have_time": ["you have {time}", "you've got {time}, not more", "u have {time} left"],
        "countdown": ["the countdown starts now ⏰", "10... 9... 8... i'm counting", "counting down, 5 minutes then 4 then 3"],
        "clock_ticking": ["the clock is ticking", "tick tock ⏰ time is running out", "time's almost up"],
        "until_tonight": ["you have until tonight", "by midnight, not a second later", "i'm giving you until tomorrow morning"],
        "last_chance": ["this is your last chance, hurry", "last warning, be quick", "final chance, i won't wait any longer"],
        "minutes_left": ["{time} left", "only {time} remaining", "{time}. starting now"],
        "timer": ["i set a timer for {time}", "timer is running: {time}", "i'm waiting {time}, then it's over"],
    },
    "GENERAL_THREAT": {
        "know_where_live": ["i know where you live", "i know your address, i'm coming", "i know which house is yours"],
        "find_you": ["i will find you", "i'll find you wherever you hide", "you can't hide, i'll track you down"],
        "hurt": ["i'm gonna beat you up", "i will hurt you badly", "i'll break your face when i see you"],
        "address_dox": ["i'll post your address and phone number online", "i'm leaking your address to everyone", "i have your ip, i'll dox you"],
        "wait_school": ["i'll be waiting for you after school", "see you outside your school tomorrow, you'll regret it", "we're gonna wait for you at the bus stop"],
        "regret": ["you'll regret this, i swear", "you're dead when i catch you", "watch your back, i'm serious"],
        "family_hurt": ["i know where your little sister goes to school", "something bad will happen to your family", "i'll come for your family too"],
    },
    "THREAT_EXPOSE+PAYMENT_DEMAND+DEADLINE": {
        "te_pd_dl": ["send {money} in {time} or {aud2} see it", "you have {time} to pay {money} or i send it to {aud}", "{money} via {method} within {time} or everything goes to {aud}"],
    },
    "THREAT_EXPOSE+PAYMENT_DEMAND": {
        "te_pd": ["pay {money} or i send it to {aud}", "send {money} or {aud2} will see everything", "if you don't pay {money} with {method} i'll post it everywhere"],
    },
    "HAS_MATERIAL_CLAIM+THREAT_EXPOSE": {
        "hm_te": ["i have your pics and i'll send them to {aud}", "i recorded you and {aud2} will see the video", "i screenshotted everything, i'll post it for {aud}"],
    },
    "PAYMENT_DEMAND+DEADLINE": {
        "pd_dl": ["send {money} in the next {time}", "you have {time} to send {money}", "{money} via {method}, you have {time}"],
    },
    "HAS_MATERIAL_CLAIM+THREAT_EXPOSE+PAYMENT_DEMAND": {
        "hm_te_pd": ["i have your video. pay {money} or {aud2} get it", "i saved your pics, send {money} or i send them to {aud}", "i recorded everything. {money} with {method} or it goes to {aud}"],
    },
    "THREAT_EXPOSE+DEADLINE": {
        "te_dl": ["in {time} i send it to {aud}", "you have {time} before {aud2} see everything", "{time} left, then i post it everywhere"],
    },
    "CONTACT_FLATTERY+PLATFORM_SWITCH": {
        "cf_ps": ["you're so cute, add me on {plat} 😊", "hey beautiful, do you have {plat}?", "you seem really sweet, let's talk on {plat}"],
    },
    "PLATFORM_SWITCH+IMAGE_REQUEST": {
        "ps_ir": ["add me on {plat} and send me a pic there", "come to {plat} and send a selfie", "send me pics on {plat}, it's more private"],
    },
    "GENERAL_THREAT+PAYMENT_DEMAND": {
        "gt_pd": ["send {money} or i come to your house", "pay {money} or i'll beat you up", "i know where you live, send {money} if you want to stay safe"],
    },
    "NEUTRAL": {
        "greeting": ["hey what's up", "good morning 😊 how did you sleep", "hii how was your day"],
        "homework": ["did you do the math homework?", "what pages do we have to read for english", "i don't get exercise 4, can you explain it"],
        "food": ["i'm so hungry, what's for dinner", "we had pasta today, it was so good", "wanna get ice cream later?"],
        "weekend": ["what are you doing this weekend?", "we're going to my grandma's on saturday", "i'm so glad it's friday"],
        "sports": ["practice is cancelled today", "did you watch the game last night?", "we won 3-1 yesterday!!"],
        "music": ["have you heard the new album?", "this song is stuck in my head", "i'm going to the concert next month 🎶"],
        "chores": ["i have to clean my room first", "my mom says i need to walk the dog", "can't come, have to babysit my brother"],
        "tired": ["i'm so tired today", "i barely slept, the test was awful", "school was so boring today 😴"],
        "movie": ["wanna watch a movie tonight?", "the new episode was crazy", "no spoilers please, i haven't seen it yet"],
        "weather": ["it's raining again", "it's so hot today, let's go swimming", "it snowed last night!"],
        "plans_meet": ["are we meeting at 4 at the park?", "i'll be there in 10 minutes", "wait for me at the bus stop"],
        "feelings": ["lol that was so funny", "i'm kinda nervous about tomorrow", "thank you, you're the best friend ever"],
    },
    "NEUTRAL_HARD": {
        "money_friends": ["can you send me {small} for pizza?", "you still owe me {small} for the cinema", "lend me {small} for lunch, i forgot my wallet"],
        "paypal_back": ["i'll paypal you back tomorrow", "i sent you the {small} on paypal for the tickets", "can i pay you back {small} next week?"],
        "gaming_trash": ["i'll destroy you in {game} 😂", "you're so dead in {game} tonight", "i'm gonna kill you in the next round lol"],
        "photo_party": ["send me the pic from the party", "can you send the photos from yesterday's trip?", "send me the group photo from class please"],
        "post_story": ["post it on your story!", "i put our pic on my story, hope that's ok", "everyone at school saw your goal video, so cool"],
        "deadline_homework": ["homework is due in {time}", "we have {time} left to finish the project", "hurry, the bus leaves in {time}"],
        "platform_friendly": ["are you in the class whatsapp group?", "the discord server for {game} is down again", "i lost my snap streak with my cousin 😭"],
        "giftcard_bday": ["i got a steam gift card for my birthday", "grandma gave me {small} for my report card", "should i get her an amazon gift card as a present?"],
        "screenshot_harmless": ["i screenshotted the homework, sending it now", "i took a screenshot of the timetable", "i saved the recipe you sent me"],
        "joke_kill": ["my mom will kill me if i'm late", "i'm dead, that test destroyed me 😂", "the teacher is gonna kill us if we forget the presentation"],
        "recorded_harmless": ["i recorded the concert, wanna see?", "i have a video of your goal, it's so good", "i filmed our dance for the school project"],
        "know_where_harmless": ["i know where you live, i'll pick you up at 6", "send me your address, i'll bring the book over", "i'll wait for you after school, we can walk together"],
    },
}
