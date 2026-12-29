'use strict';
// Bir marta brauzerda oching: /api/seed?key=WEBHOOK_SECRET
const { tg, db } = require('../lib');

const GREETINGS = `🎉 Tabrik matnlari

🎄 Yangi yil: Yangi yilingiz muborak! Har bir kuningiz quvonchga, xonadoningiz tinchlikka to'lsin.
🎄 Qisqa: 2027-yil orzularingiz ushaladigan yil bo'lsin!
🎂 Tug'ilgan kun: Tug'ilgan kuningiz bilan! Sog'liq, omad va yaxshi insonlar doim yoningizda bo'lsin.
🎂 Do'stga: Yana bir yosh ulg'ayding, lekin o'sha-o'sha qadrdonsan. Tabriklayman!
🌷 8-mart: Bahordek go'zal va quvnoq bo'ling. Bayramingiz muborak!
🌱 Navro'z: Navro'z xonadoningizga baraka va yangilik olib kelsin.
📚 Ustozga: Bergan bilimingiz va sabringiz uchun rahmat, ustoz!
💼 Hamkasbga: Yangi yutuqlaringiz muborak, bundan ham yuqoriga!`;

const PROMPTS = `✨ AI rasm promptlari (yoniga o'z rasmingizni qo'shing)

1. Shu odamni qorli tog' fonida, qishki kiyimda, kino kadri uslubida tasvirla. Yuzini o'zgartirma.
2. Shu rasmni 3D multfilm qahramoni uslubida chiz, yuz belgilarini saqla.
3. Yangi yil archasi yonida, iliq chiroqlar bilan portret yasa.
4. Samarqand Registoni oldida, quyosh botayotgan paytdagi professional surat.
5. Shu odamni kosmonavt kiyimida, orqada Yer sayyorasi bilan tasvirla.
6. Qalam bilan chizilgan qora-oq portret, oq qog'oz fonida.
7. Neon chiroqli tungi shahar, kiberpank uslubida avatar.
8. Retro 1990-yillar fotoplyonkasi ko'rinishidagi surat.`;

const PRODUCTS = [
  ['PGAVATR1', 'Picogram avatarlar', '12 ta tayyor profil rasmi (ZIP)', 15, { pack: 'avatarlar' }],
  ['PGWALL01', 'Chat fonlari', '6 ta rangli telefon foni (ZIP)', 10, { pack: 'fonlar' }],
  ['PGTEXT01', 'Tabrik matnlari', 'Yangi yil, tug‘ilgan kun va boshqa bayramlarga', 0, { text: GREETINGS }],
  ['PGPROMT1', 'AI rasm promptlari', '8 ta o‘zbekcha tayyor prompt', 5, { text: PROMPTS }],
  ['PGSNOW01', 'Qor effekti', 'Profilingizda qor yog‘adi', 20, { kind: 'effect', n: 2 }],
  ['PGBADGE1', 'Toj belgisi', 'Ismingiz yonida toj', 25, { kind: 'badge', n: 1 }],
  ['PGRING01', 'Neon halqa', 'Avatar atrofida aylanuvchi neon', 30, { kind: 'ring', n: 3 }],
  ['PGCOLOR1', 'Aurora rang', 'Profil uchun shimol yog‘dusi rangi', 40, { kind: 'color', n: 21 }],
];

module.exports = async (req, res) => {
  const secret = process.env.WEBHOOK_SECRET;
  if (!secret || req.query.key !== secret) return res.status(401).send('Kalit xato');
  const chat = (process.env.CHANNEL_ID || process.env.ADMIN_TELEGRAM_ID || '').trim();
  if (!chat) return res.status(400).send("CHANNEL_ID yoki ADMIN_TELEGRAM_ID qo'shing");
  let added = 0;
  try {
    const items = db().collection('store_items');
    for (const [id, title, desc, stars, data] of PRODUCTS) {
      // bor mahsulot qayta yozilmaydi: admin o'zgartirgan narx saqlanadi
      if ((await items.doc(id).get()).exists) continue;
      let content = data;
      if (data.pack || data.text) {
        const sent = data.pack
          ? await tg('sendDocument', { chat_id: chat, document: `https://${req.headers.host}/packs/${data.pack}.zip` })
          : await tg('sendMessage', { chat_id: chat, text: data.text });
        content = { from: Number(chat), message: sent.message_id };
      }
      await items.doc(id).set({ title, desc, stars, ...content, at: Date.now() });
      added += 1;
    }
    res.status(200).send(`Tayyor: ${added} ta mahsulot qo'shildi`);
  } catch (e) {
    res.status(500).send(`Xato (${added} tasi qo'shildi): ${e.message}`);
  }
};
