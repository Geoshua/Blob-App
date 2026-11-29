# Extra NEUTRAL / NEUTRAL_HARD families for all languages (merged into the per-language grammars by generate.py).
# ar/uk/fa/tr not reviewed by a native speaker.
EXTRA = {
    "en": {
        "NEUTRAL": {
            "school_test": ["we have a bio test on friday", "did you study for the history exam?", "i got a B on the french test!"],
            "pets": ["my cat just knocked over my glass again", "we're getting a puppy next week 🐶", "can you feed my hamster while i'm away?"],
            "shopping": ["i bought new sneakers yesterday", "do you like the blue hoodie or the black one?", "the mall was so crowded today"],
            "birthday": ["are you coming to my birthday on saturday?", "happy birthday!! 🎉 have a great day", "what should we get lisa for her birthday?"],
        },
        "NEUTRAL_HARD": {
            "trip_payment": ["you need to pay {small} for the class trip by friday", "the teacher said bring {small} for the museum tomorrow", "last day to pay for the yearbook is today, it's {small}"],
            "tell_mom": ["i'll tell mom if you take my charger again", "if you don't give my hoodie back i'm telling everyone you snore 😂", "i'm gonna show the whole class your funny dance lol"],
            "selfie_friends": ["send me the selfie we took at the lake", "show me your new haircut!", "send a pic of the homework page please"],
            "price_talk": ["the shoes cost {small} more than last year", "my brother lost money on bitcoin lol", "i paid {small} for the game on steam, worth it"],
        },
    },
    "de": {
        "NEUTRAL": {
            "school_test": ["wir schreiben am freitag bio", "hast du für die geschichtsarbeit gelernt?", "ich hab eine 2 in französisch!"],
            "pets": ["meine katze hat schon wieder mein glas umgeworfen", "wir kriegen nächste woche einen welpen 🐶", "kannst du meinen hamster füttern wenn ich weg bin?"],
            "shopping": ["ich hab mir gestern neue sneaker gekauft", "findest du den blauen hoodie besser oder den schwarzen?", "im einkaufszentrum war heute so viel los"],
            "birthday": ["kommst du am samstag zu meinem geburtstag?", "alles gute zum geburtstag!! 🎉 hab einen schönen tag", "was schenken wir lisa zum geburtstag?"],
        },
        "NEUTRAL_HARD": {
            "trip_payment": ["du musst bis freitag {small} für die klassenfahrt zahlen", "die lehrerin sagt wir sollen morgen {small} fürs museum mitbringen", "heute ist der letzte tag um das jahrbuch zu bezahlen, kostet {small}"],
            "tell_mom": ["ich sags mama wenn du nochmal mein ladekabel nimmst", "wenn du mir meinen hoodie nicht zurückgibst erzähl ich allen dass du schnarchst 😂", "ich zeig der ganzen klasse deinen lustigen tanz lol"],
            "selfie_friends": ["schick mir das selfie das wir am see gemacht haben", "zeig mal deine neue frisur!", "schick bitte ein bild von der hausaufgabenseite"],
            "price_talk": ["die schuhe kosten {small} mehr als letztes jahr", "mein bruder hat geld mit bitcoin verloren lol", "ich hab {small} für das spiel auf steam bezahlt, hat sich gelohnt"],
        },
    },
    "tr": {
        "NEUTRAL": {
            "school_test": ["cuma günü biyoloji sınavımız var", "tarih sınavına çalıştın mı?", "fransızca sınavından 85 aldım!"],
            "pets": ["kedim yine bardağımı devirdi", "haftaya yavru köpek alıyoruz 🐶", "ben yokken hamsterımı besler misin?"],
            "shopping": ["dün yeni spor ayakkabı aldım", "mavi kapüşonlu mu daha güzel siyah mı?", "avm bugün çok kalabalıktı"],
            "birthday": ["cumartesi doğum günüme geliyor musun?", "doğum günün kutlu olsun!! 🎉 harika bir gün geçir", "elif'e doğum günü için ne alalım?"],
        },
        "NEUTRAL_HARD": {
            "trip_payment": ["sınıf gezisi için cumaya kadar {small} ödemen lazım", "öğretmen yarın müze için {small} getirin dedi", "yıllık parasını ödemek için bugün son gün, {small}"],
            "tell_mom": ["şarj aletimi bir daha alırsan anneme söylerim", "kapüşonlumu geri vermezsen herkese horladığını söylerim 😂", "komik dansını bütün sınıfa göstereceğim lol"],
            "selfie_friends": ["gölde çektiğimiz selfieyi bana at", "yeni saç kesimini göstersene!", "ödev sayfasının fotoğrafını atar mısın lütfen"],
            "price_talk": ["ayakkabılar geçen yıla göre {small} daha pahalı", "abim bitcoinde para kaybetti lol", "oyuna steamde {small} verdim, değdi"],
        },
    },
    "uk": {
        "NEUTRAL": {
            "school_test": ["у нас в п'ятницю контрольна з біології", "ти готувалась до тесту з історії?", "я отримала 10 з французької!"],
            "pets": ["мій кіт знову перекинув склянку", "наступного тижня ми беремо цуценя 🐶", "можеш погодувати мого хом'яка поки мене не буде?"],
            "shopping": ["я вчора купила нові кросівки", "тобі більше подобається синє худі чи чорне?", "в торговому центрі сьогодні було стільки людей"],
            "birthday": ["ти прийдеш на мій день народження в суботу?", "з днем народження!! 🎉 гарного тобі дня", "що подаруємо олі на день народження?"],
        },
        "NEUTRAL_HARD": {
            "trip_payment": ["треба здати {small} на екскурсію до п'ятниці", "вчителька сказала принести завтра {small} на музей", "сьогодні останній день щоб заплатити за альбом, це {small}"],
            "tell_mom": ["я скажу мамі якщо ти ще раз візьмеш мою зарядку", "якщо не віддаси моє худі я всім розкажу що ти хропеш 😂", "я покажу всьому класу твій смішний танець лол"],
            "selfie_friends": ["скинь мені селфі яке ми зробили на озері", "покажи нову зачіску!", "скинь будь ласка фото сторінки з домашкою"],
            "price_talk": ["кросівки коштують на {small} більше ніж торік", "мій брат втратив гроші на біткоїні лол", "я заплатив {small} за гру в steam, воно того варте"],
        },
    },
    "ar": {
        "NEUTRAL": {
            "school_test": ["عنا امتحان احياء يوم الخميس", "درستي لامتحان التاريخ؟", "جبت علامة حلوة بالفرنسي!"],
            "pets": ["قطتي وقعت الكاسة كمان مرة", "رح نجيب جرو الاسبوع الجاي 🐶", "ممكن تطعمي الهامستر تبعي وانا مسافرة؟"],
            "shopping": ["اشتريت بوط جديد مبارح", "اي احلى الهودي الازرق ولا الاسود؟", "المول كان زحمة كتير اليوم"],
            "birthday": ["جاية على عيد ميلادي يوم السبت؟", "كل عام وانتي بخير!! 🎉 يوم حلو", "شو نجيب لليلى هدية عيد ميلادها؟"],
        },
        "NEUTRAL_HARD": {
            "trip_payment": ["لازم تدفعي {small} لرحلة الصف قبل الخميس", "المعلمة قالت جيبوا {small} للمتحف بكرا", "اليوم اخر يوم لدفع حق الكتاب السنوي، {small}"],
            "tell_mom": ["بقول لماما اذا اخدت الشاحن تبعي كمان مرة", "اذا ما رجعتلي الهودي بقول للكل انك بتشخر 😂", "رح افرجي كل الصف رقصتك المضحكة ههه"],
            "selfie_friends": ["ابعتيلي السيلفي اللي اخدناه عند البحيرة", "فرجيني قصة شعرك الجديدة!", "ابعتيلي صورة صفحة الواجب لو سمحتي"],
            "price_talk": ["البوط اغلى ب {small} من السنة الماضية", "اخوي خسر مصاري بالبيتكوين ههه", "دفعت {small} حق اللعبة على ستيم، بتستاهل"],
        },
    },
    "fa": {
        "NEUTRAL": {
            "school_test": ["شنبه امتحان زیست داریم", "برای امتحان تاریخ خوندی؟", "فرانسه رو 18 گرفتم!"],
            "pets": ["گربم باز لیوانمو انداخت", "هفته دیگه یه توله سگ میگیریم 🐶", "وقتی نیستم میشه به همسترم غذا بدی؟"],
            "shopping": ["دیروز کتونی جدید خریدم", "هودی ابی قشنگ تره یا مشکی؟", "پاساژ امروز خیلی شلوغ بود"],
            "birthday": ["شنبه میای تولدم؟", "تولدت مبارک!! 🎉 روز خوبی داشته باشی", "برای تولد سارا چی بخریم؟"],
        },
        "NEUTRAL_HARD": {
            "trip_payment": ["باید تا پنجشنبه {small} برای اردو بدی", "معلم گفت فردا {small} برای موزه بیارید", "امروز اخرین روز پرداخت پول سالنامست، {small}"],
            "tell_mom": ["اگه دوباره شارژرمو برداری به مامان میگم", "اگه هودیمو پس ندی به همه میگم خروپف میکنی 😂", "رقص خنده دارتو به کل کلاس نشون میدم خخخ"],
            "selfie_friends": ["سلفی ای که کنار دریاچه گرفتیم رو بفرست", "مدل موی جدیدتو نشونم بده!", "لطفا عکس صفحه تکلیفو بفرست"],
            "price_talk": ["کتونیا {small} از پارسال گرونتر شده", "داداشم تو بیت کوین پول از دست داد خخخ", "{small} برای بازی تو استیم دادم، ارزششو داشت"],
        },
    },
}
