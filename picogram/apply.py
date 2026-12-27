#!/usr/bin/env python3
"""Telegram manbasini build paytida Picogramga aylantiradi (repo ildizidan ishga tushiriladi)."""
import copy, json, os, re, shutil
from pathlib import Path
R = Path("."); M = R/"TMessagesProj/src/main"; RES = M/"res"; J = M/"java/org/telegram"
PKG = "uz.picogram.messenger"; NAVY = "#05122F"

def edit(f, old, new, regex=False, need=True):
    s = f.read_text(encoding="utf-8")
    s2, n = re.subn(old if regex else re.escape(old), new if regex else (lambda m: new), s)
    assert n or not need, f"{f}: topilmadi: {old}"
    f.write_text(s2, encoding="utf-8")

# 1. Paket nomi
edit(R/"gradle.properties", r"(?m)^APP_PACKAGE=.*$", "APP_PACKAGE="+PKG, True)
# eski mijozlar qoladi (kutubxona moduliga kerak), Picogram paketi qo'shiladi
for f in R.glob("TMessagesProj*/google-services.json"):
    g = json.loads(f.read_text())
    for c in list(g["client"]):
        n = copy.deepcopy(c); info = n["client_info"]["android_client_info"]
        if info["package_name"].startswith("org.telegram.messenger"):
            info["package_name"] = info["package_name"].replace("org.telegram.messenger", PKG)
            g["client"].append(n)
    f.write_text(json.dumps(g, indent=2))
for n in ("auth", "sync_contacts", "auth_menu"):
    edit(RES/f"xml/{n}.xml", '"org.telegram.messenger"', f'"{PKG}"')
edit(J/"messenger/ContactsController.java", '"org.telegram.messenger"', f'"{PKG}"')

edit(R/"gradle.properties", r"(?m)^APP_VERSION_NAME=.*$", "APP_VERSION_NAME=1.3.6", True)

# 2. API kalitlari va fork sozlamalari
bv = J/"messenger/BuildVars.java"
api_id = os.environ.get("TELEGRAM_API_ID", "").strip()
api_hash = os.environ.get("TELEGRAM_API_HASH", "").strip()
if api_id and api_hash:
    edit(bv, r"APP_ID = \d+;", f"APP_ID = {int(api_id)};", True)
    edit(bv, r'APP_HASH = "[^"]*";', f'APP_HASH = "{api_hash}";', True)
else:
    print("::warning::API kalitlari berilmadi: manbadagi ochiq test kalitlari ishlatiladi. Faqat sinov uchun!")
for flag in ("CHECK_UPDATES", "SUPPORTS_PASSKEYS", "SUPPORTS_FPNV"):
    edit(bv, flag+" = true", flag+" = false")

# 3. Faqat v7a + v8a
ABI = 'abiFilters "armeabi-v7a", "arm64-v8a"'
edit(R/"TMessagesProj_App/build.gradle", r'abiFilters "armeabi-v7a".*', ABI, True)
edit(R/"TMessagesProj/build.gradle", r"(defaultConfig \{\s*\n\s*minSdk 23)", r"\1\n        ndk { "+ABI+" }", True)

# 4. Ranglar (ikonka ko'ki)
tc = J/"ui/ActionBar/ThemeColors.java"
edit(tc, r"TELEGRAM_COLOR = 0x\w+;", "TELEGRAM_COLOR = 0xFF1F6FD6;", True)
edit(tc, r"TELEGRAM_COLOR_TEXT = 0x\w+;", "TELEGRAM_COLOR_TEXT = 0xFF1A5BB5;", True)
edit(tc, "0xff65a9e0", "0xff1f6fd6", need=False)

# 5. Matnlardagi "Telegram" -> "Picogram" (havolalar o'zgarmaydi)
WORD = re.compile(r"(?<![/.\-_])Telegram(?![\-_]|\.org)")
for f in RES.glob("values*/*.xml"):
    s = f.read_text(encoding="utf-8")
    s = re.sub(r">[^<]+<", lambda m: WORD.sub("Picogram", m.group(0)), s)
    if f.name == "strings.xml" and f.parent.name == "values":
        s = re.sub(r'(<string name="TelegramVersion">)[^<]*', r"\1Picogram %1$s", s)
    f.write_text(s, encoding="utf-8")
LIT = re.compile(r'"(?:\\.|[^"\\\n])*"')
def lit(m):
    t = m.group(0)
    if "://" in t or "window." in t: return t
    return WORD.sub("Picogram", t).replace("Picogram-Android/", "Picogram/")
for f in (M/"java").rglob("*.java"):
    s = f.read_text(encoding="utf-8", errors="surrogateescape")
    s2 = LIT.sub(lit, s)
    if s2 != s: f.write_text(s2, encoding="utf-8", errors="surrogateescape")

# 6. Serverdan keladigan tarjimalar ham almashsin
lc = J/"messenger/LocaleController.java"
edit(lc, "private String getStringV2(", '''private static String brand(String v) {
        return v == null ? null : v.replaceAll("(?<![/.@_-])Telegram(?![_-]|\\\\.org)", "Picogram");
    }

    private String getStringV2(String key, @StringRes int stringRes, String fallback) {
        return brand(getStringRaw(key, stringRes, fallback));
    }

    private String getStringRaw(''')
edit(lc, "String value = getInstance().localizationExternal.getByResName(key);",
     "String value = brand(getInstance().localizationExternal.getByResName(key));")
edit(lc, r"(BuildVars\.USE_CLOUD_STRINGS \? )(getInstance\(\)\.localizationExternal\.getByResName\([^()]*\))", r"\1brand(\2)", True)

# 7. Ikonka
for d in RES.glob("mipmap*"):
    for f in d.glob("*.png"):
        if f.name.startswith("ic_launcher") or re.match(r"icon_\d_launcher", f.name):
            shutil.copy2("picogram/icon.png", f)
(RES/"drawable-nodpi").mkdir(exist_ok=True)
shutil.copy2("picogram/fg.png", RES/"drawable-nodpi/picogram_fg.png")
shutil.copy2("picogram/icon.png", RES/"drawable-nodpi/picogram_logo.png")
NS = 'xmlns:android="http://schemas.android.com/apk/res/android"'
(RES/"values/picogram.xml").write_text(f'<resources><color name="picogram_navy">{NAVY}</color></resources>\n')
for f in (RES/"mipmap-anydpi-v26").glob("*.xml"):
    f.write_text(f'<adaptive-icon {NS}><background android:drawable="@color/picogram_navy"/><foreground android:drawable="@drawable/picogram_fg"/></adaptive-icon>\n')

# 8. Splash screen
(RES/"drawable/picogram_splash.xml").write_text(f'<layer-list {NS}><item><color android:color="{NAVY}"/></item><item android:gravity="center" android:width="128dp" android:height="128dp"><bitmap android:gravity="fill" android:src="@drawable/picogram_logo"/></item></layer-list>\n')
found = 0
for f in RES.glob("values*/styles.xml"):
    s = f.read_text(encoding="utf-8")
    def style(m):
        global found; found += 1
        body = re.sub(r'\s*<item name="android:(windowBackground|windowSplashScreenBackground|windowSplashScreenAnimatedIcon)">[^<]*</item>', "", m.group(2))
        add = '\n        <item name="android:windowBackground">@drawable/picogram_splash</item>'
        if f.parent.name == "values-v31":
            add += f'\n        <item name="android:windowSplashScreenBackground">{NAVY}</item>\n        <item name="android:windowSplashScreenAnimatedIcon">@drawable/picogram_fg</item>'
        return m.group(1)+add+body+m.group(3)
    f.write_text(re.sub(r'(<style name="Theme\.TMessages\.Start"[^>]*>)(.*?)(</style>)', style, s, flags=re.S), encoding="utf-8")
assert found, "splash style topilmadi"
# 9. Logotip, kirish animatsiyasi, bildirishnoma belgisi
for src in Path("picogram/res").rglob("*.*"):
    rel = src.relative_to("picogram/res")
    if rel.parts[0] != "raw":
        # bir xil nomli eski resurslar o'chiriladi (takror resurs xatosi bo'lmasin)
        for d in RES.glob("drawable*"):
            for old in d.glob(src.stem + ".*"):
                if d.name == rel.parts[0] or d.name == "drawable":
                    old.unlink()
    (RES/rel).parent.mkdir(exist_ok=True)
    shutil.copy2(src, RES/rel)

# 10. Yordam va FAQ havolalari
SUPPORT_URL = "https://github.com/hayitboye"
for f in RES.glob("values*/strings.xml"):
    s = f.read_text(encoding="utf-8")
    s = re.sub(r'https://telegram\.org/faq[^<"\\]*', SUPPORT_URL, s)
    s = s.replace("https://t.me/TelegramTips", SUPPORT_URL)
    f.write_text(s, encoding="utf-8")
# 11. Sozlamalar pastidagi nom va versiya (server tarjimasiga bog'liq bo'lmaydi)
n_total = 0
for f in (M/"java").rglob("*.java"):
    s = f.read_text(encoding="utf-8", errors="surrogateescape")
    s2, n = re.subn(r'(?:LocaleController\.)?formatString\((?:"\w+",\s*)?R\.string\.TelegramVersion,\s*', '("Picogram " + ', s)
    if n:
        f.write_text(s2, encoding="utf-8", errors="surrogateescape"); n_total += n
assert n_total, "versiya satri topilmadi"
print("Picogram tayyor")
