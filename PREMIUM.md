# Picogram Premium

Ikki yo'l: **Stars bilan sotib olish** yoki **admindan olish**. Ikkalasi ham `vercel-stars/` va bot orqali ishlaydi.

## O'rnatish
1. Firebase Console (picogram-e9df0) → Authentication → **Anonymous** yoqilgan bo'lsin, Firestore yaratilgan bo'lsin.
2. Firestore → Rules: `picogram/firestore.rules` matnini to'liq qo'ying → **Publish**.
3. Quyidagi Vercel bo'limini bajaring, so'ng APK yig'ing.

GitHub Secret `ADMIN_TELEGRAM_ID` = admin Telegram ID'si: shu akkauntda Premium doimiy.

## Admin bot
Admin botga `/admin` yozadi:
- **Statistika**: jami va yangi foydalanuvchilar, kunlik/haftalik/oylik faollar, Premium soni, Stars to'lovlari
- **Premium berish / olib qo'yish**: Telegram ID, @username yoki kontaktdan tanlab
- **Tasdiqlangan belgi**: berish yoki olib qo'yish
- **Narxlar**: Stars narxini o'zgartirish (ilova va saytda darhol)
- **So'rovlar**, **Premium ro'yxati**, **Tekshirish**

Statistika faqat shu versiyadan boshlab o'rnatilgan APK'larni sanaydi. Ilova kuniga bir marta Telegram ID va vaqtni yozadi: buni maxfiylik shartlaringizda ko'rsating.

## Admindan olish
Foydalanuvchi muddatni tanlaydi → ilova botga uning nomidan `/start prem_...` yuboradi → admin botda **Ruxsat berish**, boshqa muddat yoki **Rad etish** tugmasini bosadi → foydalanuvchiga javob keladi.

Admin botga bir marta `/start` bosgan bo'lishi shart, aks holda bot unga yoza olmaydi.

Kodni yangilagandan keyin Vercel'ni qayta deploy qiling va `/api/setup?key=WEBHOOK_SECRET` ni **qayta oching** (tugmalar ishlashi uchun).

## Cheklovlar
- Ilova o'chirib qayta o'rnatilsa admin paneli o'zi qayta yoqiladi (obunalar saqlanadi).
- O'zgartirilgan APK bezaklarni o'z telefonida bepul yoqishi mumkin.

## Stars (Vercel)
1. @BotFather'da bot yarating (tokenni saqlang). Botda boshqa dastur webhook ishlatmasin.
2. Vercel → Add New Project → shu repo → **Root Directory** = `vercel-stars`.
3. Environment Variables: `BOT_TOKEN`, `WEBHOOK_SECRET` (o'zingiz o'ylagan harf-raqamlar), `FIREBASE_SERVICE_ACCOUNT` (JSON to'liq matni) → Deploy.
4. Brauzerda `https://LOYIHA.vercel.app/api/setup?key=WEBHOOK_SECRET` ni oching.
5. GitHub Variables: `PICOGRAM_API_URL` = `https://LOYIHA.vercel.app` → APK yig'ing.

Narxlar: admin botdan o'zgartiriladi.
Eslatma: Vercel Hobby (bepul) tarifi faqat notijorat foydalanish uchun; sotuv uchun Pro kerak.

## Store: bezaklar, stikerlar, veb panel
Admin botda `/admin` → Store → Mahsulot qoʻshish. `🌐 Veb panel` 1 soatlik admin havola beradi.
Kodni yangilagach: Vercel qayta deploy, `/api/setup` ni oching, `firestore.rules` ni Publish qiling, APK ni qayta yigʻing.

## Kanal (fayllar ombori)
Yopiq kanal oching, botni admin qiling, Vercel'ga `CHANNEL_ID` (-100...) qo'shing. CHANNEL_ID bo'sh bo'lsa, kanalga fayl qo'yilganda bot ID'ni adminga yozadi.
Kanalga qo'yilgan fayl izohi: `Nom | narx` yoki `Nom | narx | tavsif`. Izohsiz bo'lsa bot narx so'raydi (bir vaqtda bittadan qo'ying).

## Admin (avtomatik)
Bir marta sozlanadi: GitHub Secret va Vercel'da `ADMIN_TELEGRAM_ID`, GitHub Variable `PICOGRAM_API_URL`. Bot nomi serverdan o'zi olinadi.
Shu akkaunt Premium sahifasini ochsa, admin paneli o'zi yoqiladi.
