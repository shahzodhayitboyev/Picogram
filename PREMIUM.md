# Picogram Premium (faqat Firebase, Spark bepul tarif)

Server, bot va kartaga bog'lash kerak emas.

## O'rnatish
1. Firebase Console (picogram-e9df0) → Authentication → **Anonymous** yoqilgan bo'lsin, Firestore yaratilgan bo'lsin.
2. Firestore → Rules: `picogram/firestore.rules` matnini to'liq qo'ying → **Publish**.
3. Fayllarni repoga ko'chirib push qiling, APK yig'ing. Eski `premium-backend/` va `.github/workflows/premium-backend.yml` ni o'chiring.
4. O'z telefoningizda Sozlamalar → Picogram Premium → pastdagi **Qurilma ID** ni nusxalang.
5. Firestore → Data → `admins` kolleksiyasi → Document ID = shu ID (istalgan bitta maydon) → Save.
6. Sahifani yangilang → **Admin paneli** → karta va narxlarni kiriting.

GitHub Secret `ADMIN_TELEGRAM_ID` = admin Telegram ID'si (APK yig'ishdan oldin qo'shing): shu akkauntda Premium doimiy.

## Ishlashi
Foydalanuvchi tarifni tanlaydi, kartaga to'laydi, chekni yuklaydi. Admin panelda chekni ko'radi, **bankda pulni tekshirib** tasdiqlaydi.

## Cheklovlar
- Yangi chek haqida xabarnoma kelmaydi: panelni o'zingiz oching.
- Telegram Stars serversiz ishlamaydi.
- Ilova o'chirib qayta o'rnatilsa Qurilma ID o'zgaradi: admin hujjatini yangidan yarating (obunalar saqlanadi).
- O'zgartirilgan APK bezaklarni o'z telefonida bepul yoqishi mumkin.
