# Nudge 📞

تطبيق أندرويد بيخلّي Claude يتصل فيك: بالوقت اللي بدك ياه بيرن تلفونك متل مكالمة حقيقية، ولما ترد بيقرالك التذكير بصوت.

## كيف بيشتغل

```
 Claude ──send_reminder──► سيرفر Nudge (Cloudflare Worker)
                                 │  رابط شخصي لكل تلفون: /mcp/<سر>
                                 ▼
                          Firebase Cloud Messaging
                                 │  للتلفون صاحب الرابط بس
                                 ▼
          PushService ──► ReminderStore ──► AlarmScheduler (منبّه أندرويد)
                                                   │ بالوقت بالزبط
                                                   ▼
                     CallNotification (رنة) ──► CallActivity (صوت + أوامر بالصوت)
```

- أول ما يشتغل التطبيق، بيسجّل حالو عند السيرفر وبياخد **رابط شخصي**.
- من الإعدادات ← Claude ← «انسخ رابط Claude»، وبتلصقه بـ Claude كـ custom connector.
- Claude بيصير عنده `send_reminder` و `list_reminders` و `cancel_reminder`، وكلها بتشتغل على تلفونك بس.
- فيك كمان تضيف تذكيرات من التطبيق نفسه، بإيدك أو بصوتك.

## الخصوصية

- التطبيق ما فيه ولا سر ولا معلومة شخصية. السر الشخصي بينعمل على التلفون وقت التسجيل.
- السيرفر بيحفظ بس: رمز Firebase تبع الجهاز، ومنطقته الزمنية، ونص التذكير لحد ما يرن (بينمحى لحالو بعدها بساعة).
- «رابط جديد» بالإعدادات بيوقّف الرابط القديم فوراً.

## البناء

```bash
./gradlew assembleDebug        # نسخة تجربة
./gradlew assembleRelease      # نسخة موقّعة (بدها keystore.properties، مو موجود بالـ repo)
./gradlew testDebugUnitTest    # اختبارات فهم الصوت
```

لتستعمل سيرفرك الخاص: `./gradlew assembleRelease -PnudgeServer=https://your-worker.workers.dev`

السيرفر: شوف [server/README-ar.md](server/README-ar.md).
