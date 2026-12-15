# سيرفر Nudge (Cloudflare Worker)

سيرفر MCP صغير: بيعطي كل تلفون رابط شخصي، وبيبعت التذكيرات بـ Firebase لهالتلفون بس.

## التشغيل لأول مرة

1. **مفتاح Firebase:** console.firebase.google.com ← مشروعك ← Project settings ← Service accounts ← Generate new private key.
   هاد الملف متل كلمة السر: لا تحطه بالمشروع ولا تبعته لحدا.
2. **مخزن KV:**
   ```bash
   npx wrangler kv namespace create REMINDERS
   ```
   وحط الـ id اللي بيطلع بـ `wrangler.toml`.
3. **السر الوحيد:**
   ```bash
   npx wrangler secret put FCM_SERVICE_ACCOUNT < path/to/service-account.json
   ```
4. **الرفع:**
   ```bash
   npx wrangler deploy
   ```

ما في سر تاني. كل تلفون بيسجّل حالو بـ `POST /device/register` وبياخد رابطه.

## الطرق

| الطريق | مين بيستعمله | شو بيعمل |
|---|---|---|
| `POST /device/register` | التطبيق | `{token, tz}` ← `{secret, url}` (حد 10 بالساعة لكل IP) |
| `POST /device/update` | التطبيق | تحديث رمز Firebase أو المنطقة الزمنية |
| `POST /device/delete` | التطبيق | «رابط جديد»: بيحذف الجهاز وتذكيراته |
| `POST /mcp/<secret>` | Claude | MCP: `send_reminder`، `list_reminders`، `cancel_reminder` |
