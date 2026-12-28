# Lens AI backend (Cloudflare Worker)

الـWorker ده بيحتفظ بمفتاح OpenAI على السيرفر، فالمفتاح مش موجود في الـAPK ولا في الكود ولا في المستودع.

## النشر

```bash
cd backend
npm install
npx wrangler login
npx wrangler secret put OPENAI_API_KEY     # الصق المفتاح هنا، مش في أي ملف
npx wrangler deploy
```

بعد النشر، wrangler هيطبع رابط زي `https://lens-ai-backend.<account>.workers.dev`.

## الربط بالتطبيق

في التطبيق: الإعدادات ← الذكاء الاصطناعي ← «Cloudflare Worker»، وحط نفس الرابط.
لو ضفت `APP_TOKEN` كـsecret، حط نفس القيمة في خانة Worker token في التطبيق.

## نقاط النهاية

- `GET /health` — بيرجع `{"ok":true,"model":"gpt-image-1","key":true}`.
- `POST /v1/edit` — multipart: `image` (JPEG/PNG/WebP، أقصى 15 ميجا) و`prompt`.

الـWorker بيتحقق من نوع الصورة وحجمها، بيحدد الطلبات (20 في الساعة لكل IP)، بيبعت الصورة لـOpenAI ويرجع نفس الرد.
مفيش أي صورة بتتخزن على السيرفر ولا في سجلات.
