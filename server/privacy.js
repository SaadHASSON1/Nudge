// صفحة سياسة الخصوصية (/privacy). لازم تضل مطابقة لشو بيعمل التطبيق والسيرفر فعلاً.
export const PRIVACY_HTML = `<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Nudge Privacy Policy</title>
<style>body{font:17px/1.65 system-ui,sans-serif;max-width:720px;margin:0 auto;padding:32px 20px 64px;color:#1c1c1e;background:#fff}h1{font-size:30px;line-height:1.25}h2{font-size:21px;margin-top:32px}li{margin:8px 0}a{color:#c9264f}hr{margin:56px 0;border:0;border-top:1px solid #ddd}@media(prefers-color-scheme:dark){body{background:#121216;color:#eee}a{color:#ff7a9c}hr{border-color:#333}}</style></head><body>
<nav><a href="#ar">العربية</a></nav>
<h1>Nudge Privacy Policy</h1>
<p>Last updated: 23 December 2026. This policy covers the Nudge Android app (com.x13labs.remindercall), published by X13LABS, and the Nudge server it connects to.</p>
<p>Nudge has no accounts, no ads and no tracking for advertising. We do not sell your data.</p>
<h2>What stays on your phone</h2>
<ul>
<li><b>Reminders you add in the app</b> and your settings, including the name you want to be called by.</li>
<li><b>WhatsApp and Telegram messages.</b> If you turn on auto-reply and grant notification access, Nudge reads incoming message notifications to decide whether to reply, detect the language, and look for the word "Nudge". Message text is processed in memory, is never saved, and is never sent to us. When someone asks for a Nudge, their message is shown and read aloud on your phone.</li>
<li><b>Auto-reply records.</b> The sender's name, the app, the time, the language and the decision are kept in a log for 7 days. The names and message counts of people who wrote during study mode are kept until you dismiss them or start study mode again. Sender names used to space out replies stay until the app's data is cleared.</li>
<li><b>Contacts.</b> If you allow it, contact names are compared with the sender's name on the phone. They are never uploaded.</li>
</ul>
<h2>What is sent to the Nudge server</h2>
<ul>
<li><b>Device registration.</b> When you open the app it registers a Firebase messaging token and your phone's time zone, and receives a random private link. No name, email or phone number is sent.</li>
<li><b>Reminders sent through your private link</b> (for example by Claude, if you add the link there). The text and time pass through the server and Firebase Cloud Messaging to your phone. The server keeps up to 200 characters of the text and the time until about one hour after the reminder is due, so it can be listed or cancelled.</li>
<li><b>IP address.</b> Used only to limit repeated registrations, and deleted after one hour.</li>
</ul>
<p>Data is encrypted in transit (HTTPS).</p>
<h2>Services we use</h2>
<ul>
<li><b>Cloudflare</b> hosts the server.</li>
<li><b>Google Firebase Cloud Messaging</b> delivers reminders and uses an installation identifier.</li>
<li><b>Google ML Kit</b> detects message language on the phone. Message text is not sent to Google by ML Kit, but it sends Google technical data such as device model, app version, performance metrics and the detected language.</li>
<li><b>Your phone's speech services.</b> If you use the microphone to add a reminder or give a command during a call, audio goes to the speech recognition service set on your phone, which may process it online. Reminder text is read aloud by your phone's text-to-speech service, which may also work online. Nudge does not record or keep audio.</li>
</ul>
<p>If Android backup is on, app data on your phone may be included in the backup to your own Google account.</p>
<h2 id="delete">Deleting your data</h2>
<ul>
<li>Choose "New link" in Nudge settings to delete the old registration and its pending reminders from the server. The app then registers again with a new link.</li>
<li>Uninstalling the app removes its data from your phone. The server deletes your registration the next time it tries to reach the removed app.</li>
<li>To have it deleted sooner, contact us.</li>
</ul>
<h2>Children</h2>
<p>Nudge is not directed at children under 13.</p>
<h2>Contact and changes</h2>
<p>For questions or deletion requests, use the developer contact email on Nudge's Google Play page. Changes to this policy are published on this page.</p>
<hr>
<section id="ar" lang="ar" dir="rtl">
<h1>سياسة خصوصية Nudge</h1>
<p>آخر تحديث: 23 ديسمبر 2026. تشمل هذه السياسة تطبيق Nudge لنظام أندرويد (com.x13labs.remindercall) من X13LABS، والخادم الذي يتصل به.</p>
<p>لا يحتاج Nudge إلى حساب، ولا يعرض إعلانات، ولا يتتبعك لأغراض إعلانية. ولا نبيع بياناتك.</p>
<h2>ما يبقى في هاتفك</h2>
<ul>
<li><b>التذكيرات التي تضيفها في التطبيق</b> وإعداداتك، ومنها الاسم الذي تريد أن نناديك به.</li>
<li><b>رسائل واتساب وتلغرام.</b> إذا شغّلت الرد التلقائي ومنحت إذن الوصول إلى الإشعارات، يقرأ Nudge إشعارات الرسائل ليقرر هل يرد، ويتعرف على اللغة، ويبحث عن كلمة Nudge. يُعالَج نص الرسالة في الذاكرة فقط، ولا يُحفظ ولا يُرسل إلينا. وإذا طلب أحدهم Nudge تظهر رسالته وتُقرأ بصوت عالٍ على هاتفك.</li>
<li><b>سجلات الرد التلقائي.</b> يُحفظ اسم المرسل والتطبيق والوقت واللغة والقرار في سجل لمدة 7 أيام. وتبقى أسماء من راسلوك أثناء وضع الدراسة وعدد رسائلهم حتى تغلق القائمة أو تشغّل الوضع مجدداً. أما الأسماء المستخدمة للمباعدة بين الردود فتبقى حتى تُمسح بيانات التطبيق.</li>
<li><b>جهات الاتصال.</b> إذا سمحت بذلك، تُقارن الأسماء باسم المرسل داخل الهاتف، ولا تُرفع أبداً.</li>
</ul>
<h2>ما يُرسل إلى خادم Nudge</h2>
<ul>
<li><b>تسجيل الجهاز.</b> عند فتح التطبيق يُسجَّل رمز رسائل Firebase والمنطقة الزمنية، ويحصل الهاتف على رابط خاص عشوائي. لا يُرسل اسم ولا بريد ولا رقم هاتف.</li>
<li><b>التذكيرات المرسلة عبر رابطك الخاص</b> (من Claude مثلاً إذا أضفت الرابط إليه). يمر النص والوقت عبر الخادم وFirebase إلى هاتفك. ويحتفظ الخادم بما لا يزيد على 200 حرف من النص وبالوقت حتى نحو ساعة بعد موعد التذكير، ليمكن عرضه أو إلغاؤه.</li>
<li><b>عنوان IP.</b> يُستخدم فقط للحد من التسجيل المتكرر، ويُحذف بعد ساعة.</li>
</ul>
<p>البيانات مشفّرة أثناء النقل (HTTPS).</p>
<h2>الخدمات التي نستخدمها</h2>
<ul>
<li><b>Cloudflare</b> لاستضافة الخادم.</li>
<li><b>Google Firebase Cloud Messaging</b> لتوصيل التذكيرات، ويستخدم معرّفاً لتثبيت التطبيق.</li>
<li><b>Google ML Kit</b> للتعرف على لغة الرسالة داخل الهاتف. لا يرسل ML Kit نص الرسالة إلى Google، لكنه يرسل بيانات تقنية مثل طراز الجهاز وإصدار التطبيق ومقاييس الأداء واللغة المكتشفة.</li>
<li><b>خدمات الصوت في هاتفك.</b> إذا استخدمت الميكروفون لإضافة تذكير أو لإعطاء أمر أثناء المكالمة، يذهب الصوت إلى خدمة التعرف على الكلام المحددة في هاتفك، وقد تعالجه عبر الإنترنت. وتقرأ خدمة تحويل النص إلى كلام في هاتفك نص التذكير، وقد تعمل هي أيضاً عبر الإنترنت. لا يسجل Nudge الصوت ولا يحتفظ به.</li>
</ul>
<p>إذا كان النسخ الاحتياطي في أندرويد مفعّلاً، فقد تدخل بيانات التطبيق في النسخة المحفوظة في حساب Google الخاص بك.</p>
<h2>حذف بياناتك</h2>
<ul>
<li>اختر «رابط جديد» من إعدادات Nudge لحذف التسجيل القديم وتذكيراته المعلّقة من الخادم. بعدها يسجّل التطبيق نفسه برابط جديد.</li>
<li>إزالة التطبيق تحذف بياناته من هاتفك، ويحذف الخادم تسجيلك عند أول محاولة لاحقة للوصول إلى التطبيق المُزال.</li>
<li>إذا أردت الحذف قبل ذلك، فتواصل معنا.</li>
</ul>
<h2>الأطفال</h2>
<p>تطبيق Nudge غير موجّه للأطفال دون 13 عاماً.</p>
<h2>التواصل والتغييرات</h2>
<p>للأسئلة أو طلبات الحذف، استخدم بريد المطوّر الظاهر في صفحة Nudge على Google Play. تُنشر أي تغييرات على هذه السياسة في هذه الصفحة.</p>
</section></body></html>`;
