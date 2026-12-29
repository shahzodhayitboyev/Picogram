#!/usr/bin/env python3
"""Telegram manbasini build paytida Picogramga aylantiradi (repo ildizidan ishga tushiriladi)."""
import copy, json, os, re, shutil
from pathlib import Path
R = Path("."); M = R/"TMessagesProj/src/main"; RES = M/"res"; J = M/"java/org/telegram"
PKG = "org.picogram.messenger"; NAVY = "#FFFFFF"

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

edit(R/"gradle.properties", r"(?m)^APP_VERSION_NAME=.*$", "APP_VERSION_NAME=1.3.7", True)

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
# har bir protsessor turiga alohida, kichikroq APK (PICOGRAM_ABI bo'sh bo'lsa ikkalasi birga)
ONE = os.environ.get("PICOGRAM_ABI", "").strip()
ABI = f'abiFilters "{ONE}"' if ONE else 'abiFilters "armeabi-v7a", "arm64-v8a"'
edit(R/"TMessagesProj_App/build.gradle", r'abiFilters "armeabi-v7a".*', ABI, True)
edit(R/"TMessagesProj/build.gradle", r"(defaultConfig \{\s*\n\s*minSdk 23)", r"\1\n        ndk { "+ABI+" }", True)

# 4. Ranglar (ikonka ko'ki)
tc = J/"ui/ActionBar/ThemeColors.java"
edit(tc, r"TELEGRAM_COLOR = 0x\w+;", "TELEGRAM_COLOR = 0xff2f61eb;", True)
edit(tc, r"TELEGRAM_COLOR_TEXT = 0x\w+;", "TELEGRAM_COLOR_TEXT = 0xFF0066D9;", True)
edit(tc, "0xff65a9e0", "0xff2f61eb", need=False)
edit(tc, "0xff1f6fd6", "0xff2f61eb", need=False)

# 5. Matnlardagi "Telegram" -> "Picogram" (havolalar o'zgarmaydi)
TEXT = re.compile(r"(?<![/.@])(?<![A-Za-z0-9]_)(?:Telegram|TELEGRAM)(?!_[A-Za-z0-9]|\.org|-Android)")
def name(m): return "PICOGRAM" if m.group(0).isupper() else "Picogram"
WORD = re.compile(r"(?<![/.\-_])Telegram(?![\-_]|\.org)")
# Telegram'ning o'z pullik xizmatlari o'z nomida qoladi
TELEGRAM_OWN = re.compile(r"Premium|Star(?!t)|Gift|Boost|Business")
def rename(m):
    if m.group(1) and TELEGRAM_OWN.search(m.group(1)): return m.group(0)
    return re.sub(r">[^<]+", lambda x: TEXT.sub(name, x.group(0)), m.group(0))
for f in RES.glob("values*/*.xml"):
    s = f.read_text(encoding="utf-8")
    s = re.sub(r'<string name="([^"]+)"[^>]*(?<!/)>.*?</string>|>[^<]+(?=<)', rename, s, flags=re.S)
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
edit(lc, "private String getStringV2(", '''private static String brand(String key, String v) {
        if (key != null && key.matches(".*(Premium|Star(?!t)|Gift|Boost|Business).*")) return v;
        return v == null ? null : v.replaceAll("(?<![/.@])(?<![A-Za-z0-9]_)Telegram(?!_[A-Za-z0-9]|\\\\\\\\.org|-Android)", "Picogram").replaceAll("(?<![/.@])(?<![A-Za-z0-9]_)TELEGRAM(?!_[A-Za-z0-9])", "PICOGRAM");
    }

    private String getStringV2(String key, @StringRes int stringRes, String fallback) {
        return brand(key, getStringRaw(key, stringRes, fallback));
    }

    private String getStringRaw(''')
edit(lc, "String value = getInstance().localizationExternal.getByResName(key);",
     "String value = brand(key, getInstance().localizationExternal.getByResName(key));")
edit(lc, r"(BuildVars\.USE_CLOUD_STRINGS \? )(getInstance\(\)\.localizationExternal\.getByResName\(([^()]*)\))", r"\1brand(\3, \2)", True)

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
# 12. Yashirin chatlar
shutil.copy2("picogram/HiddenChats.java", J/"messenger/HiddenChats.java")
shutil.copy2("picogram/PicogramHiddenActivity.java", J/"ui/PicogramHiddenActivity.java")
mc = J/"messenger/MessagesController.java"
lists = "dialogsServerOnly dialogsCanAddUsers dialogsMyGroups dialogsMyChannels dialogsChannelsOnly dialogsGroupsOnly dialogsUsersOnly dialogsForBlock dialogsForward dialogsUnreadOnly".split()
calls = "".join(f"\n        HiddenChats.filterDialogs(currentAccount, {n});" for n in lists)
edit(mc, "public void sortDialogs(LongSparseArray<TLRPC.Chat> chatsDict) {", """public void sortDialogs(LongSparseArray<TLRPC.Chat> chatsDict) {
        sortAllDialogs(chatsDict);""" + calls + """
        for (int i = 0; i < dialogsByFolder.size(); i++) {
            HiddenChats.filterDialogs(currentAccount, dialogsByFolder.valueAt(i));
        }
        for (DialogFilter filter : selectedDialogFilter) {
            if (filter != null) {
                HiddenChats.filterDialogs(currentAccount, filter.dialogs);
                HiddenChats.filterDialogs(currentAccount, filter.dialogsForward);
            }
        }
    }

    private void sortAllDialogs(LongSparseArray<TLRPC.Chat> chatsDict) {""")
nc = J/"messenger/NotificationsController.java"
edit(nc, r"(public void processNewMessages\([^\n]*\{\n)", r"\1        messageObjects = HiddenChats.filterMessages(currentAccount, messageObjects);" + "\n", True)
# parametr lambdalarda ishlatiladi: o'zgartirilgan qiymat alohida final nomga o'tadi
edit(nc, "ArrayList<MessageObject> messageObjects, boolean isLast, boolean isFcm, CountDownLatch countDownLatch) {\n        messageObjects = HiddenChats.filterMessages(currentAccount, messageObjects);",
     "ArrayList<MessageObject> allMessages, boolean isLast, boolean isFcm, CountDownLatch countDownLatch) {\n        final ArrayList<MessageObject> messageObjects = HiddenChats.filterMessages(currentAccount, allMessages);")
edit(nc, r"(public void processLoadedUnreadMessages\([^\n]*\{\n)", r"\1        HiddenChats.filterUnread(currentAccount, dialogs, messages, push);" + "\n", True)
# yashirin chatning o'qilmaganlar soni bildirishnomaga aylanmaydi (0 eskisini ham o'chiradi)
edit(nc, r"(public void processDialogsUpdateRead\([^\n]*\{\n)", r"\1        for (long hiddenId : HiddenChats.list(currentAccount)) if (dialogsToUpdate.indexOfKey(hiddenId) >= 0) dialogsToUpdate.put(hiddenId, 0);" + "\n", True)
# yashirin chatdan kelgan qo'ng'iroq: yangilanish qayta ishlanishidan oldin olib tashlanadi (sozlamaga qarab)
def soft_insert(f, pattern, build, label, keyword):
    """Mos joy topilmasa build to'xtamaydi: ogohlantirish va manbadagi qatorlar chiqariladi."""
    src = f.read_text(encoding="utf-8")
    m = re.search(pattern, src)
    code = build(src, m) if m else None
    if code:
        f.write_text(src[:m.end()] + code + src[m.end():], encoding="utf-8")
        print(label + ": ulandi")
        return
    print(f"::warning::{label}: ulanmadi, bu funksiya APK'da ishlamaydi")
    for num, line in enumerate(src.splitlines(), 1):
        if keyword in line:
            print(f"{f.name}:{num}: {line.strip()}")

def call_filter(src, m):
    live = re.sub(r"(?m)^\s*//.*$", "", src)
    found = re.search(r"\binstanceof\s+([\w.]*\bTL_updatePhoneCall)\b", live)
    if not found:
        return None
    t, v = found.group(1), m.group(1)
    return (f"        {v}.removeIf(u -> (Object) u instanceof {t}\n"
            f"                && (({t}) (Object) u).phone_call != null\n"
            f"                && HiddenChats.muteCall(currentAccount, (({t}) (Object) u).phone_call.admin_id));\n")

soft_insert(mc, r"boolean processUpdateArray\(\s*(?:final\s+)?ArrayList<[\w.]+>\s+(\w+)[^{]*\{\n",
            call_filter, "Yashirin chat qo'ng'irog'i", "PhoneCall")
# saqlangan istoriya bildirishnomalari ham sozlamaga bo'ysunadi
soft_insert(nc, r"void showOrUpdateNotification\([^)]*\)\s*\{\n",
            lambda src, m: "        storyPushMessages.removeIf(s -> HiddenChats.muteStory(currentAccount, s.dialogId));\n" if "storyPushMessages" in src else None,
            "Yashirin chat istoriyasi", "storyPush")
sa = J/"ui/Adapters/DialogsSearchAdapter.java"
edit(sa, r"(private void updateSearchResults\([^\n]*\{\n\s*AndroidUtilities\.runOnUIThread\(\(\) -> \{\n)", r"\1            org.telegram.messenger.HiddenChats.filterSearch(currentAccount, result, names);" + "\n", True)
# qidiruvning qolgan manbalari: oxirgi qidirilganlar, global natijalar, botlar, kanallar, xabarlar
ACC = "org.telegram.messenger.UserConfig.selectedAccount"
HC = "org.telegram.messenger.HiddenChats"
def prune_lists(src):
    # faqat klass darajasidagi ro'yxatlar (4 bo'sh joy), nomlari manbadan olinadi
    code = ""
    for t, n in re.findall(r"(?m)^    (?:(?:private|public|protected|final) +)*ArrayList<([\w.]+)> +(\w+)(?=\s*[;=,])", src):
        if t in ("Object", "TLObject", "TLRPC.Chat", "TLRPC.User", "TLRPC.Dialog", "MessageObject"):
            code += f"        {HC}.prune({ACC}, {n});\n"
        elif t.endswith("RecentSearchObject"):
            code += f"        if ({n} != null) {n}.removeIf(o -> {HC}.isHidden({ACC}, o.did));\n"
    return code

for adapter in ("DialogsSearchAdapter", "DialogsChannelsAdapter", "DialogsBotsAdapter"):
    found = list((J/"ui").rglob(adapter + ".java"))
    if not found:
        print(f"::warning::{adapter} topilmadi")
        continue
    def build(src, m, adapter=adapter):
        code = prune_lists(src)
        if adapter == "DialogsSearchAdapter":
            code += f"        {HC}.prune({ACC}, org.telegram.messenger.MediaDataController.getInstance({ACC}).hints);\n"
        return code or None
    soft_insert(found[0], r"(?m)^    (?:@Override\s+)?(?:public int getItemCount\(\)|(?:public |protected |private )?void fillItems\([^)]*\))\s*\{\n",
                build, f"Qidiruvda yashirish ({adapter})", "ArrayList<")

helper = J/"ui/Adapters/SearchAdapterHelper.java"
for getter, field in (("getGlobalSearch", "globalSearch"), ("getLocalServerSearch", "localServerSearch"),
                      ("getPhoneSearch", "phoneSearch"), ("getGroupSearch", "groupSearch")):
    soft_insert(helper, r"public ArrayList<[\w.]+> " + getter + r"\(\)\s*\{\n",
                lambda src, m, field=field: f"        {HC}.prune({ACC}, {field});\n" if re.search(r"\b" + field + r"\b", src) else None,
                f"Qidiruvda yashirish ({getter})", getter)

# chat ro'yxatlarining hammasi (botlar ro'yxati ham), allDialogs tanlash oynasi uchun to'liq qoladi
extra = [n for n in re.findall(r"(?m)^    public (?:final )?ArrayList<TLRPC\.Dialog> (\w+)(?=\s*[;=,])", mc.read_text(encoding="utf-8"))
         if n != "allDialogs" and n not in lists]
if extra:
    edit(mc, "        sortAllDialogs(chatsDict);", "        sortAllDialogs(chatsDict);" + "".join(f"\n        HiddenChats.filterDialogs(currentAccount, {n});" for n in extra))

sc = J/"ui/Stories/DialogStoriesCell.java"
edit(sc, "addView(telegramLogoView, LayoutHelper.createFrame(90, 22));", """addView(telegramLogoView, LayoutHelper.createFrame(90, 22));
        android.view.View.OnLongClickListener hiddenOpener = v -> {
            org.telegram.messenger.HiddenChats.open(fragment);
            return true;
        };
        telegramLogoView.setOnLongClickListener(hiddenOpener);
        titleView.setOnLongClickListener(hiddenOpener);""")
print("Picogram tayyor")

# 13. Kirish (login) oynasi: ko'k doira o'rniga doira shaklidagi ilova ikonkasi
edit(J/"ui/IntroActivity.java", "c.drawCircle(size / 2f, size / 2f, size / 2f, paint);", """android.graphics.Bitmap logo = android.graphics.BitmapFactory.decodeResource(ApplicationLoader.applicationContext.getResources(), R.drawable.picogram_intro);
                logo = android.graphics.Bitmap.createScaledBitmap(logo, size, size, true);
                paint.setShader(new android.graphics.BitmapShader(logo, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP));
                c.drawCircle(size / 2f, size / 2f, size / 2f, paint);""")

# 14. Butun ilova ranglari ikonkaga moslanadi (yorqin ko'k)
import colorsys
HUE = 224/360   # to'qroq qirol ko'ki

def recolor(c, out):
    a = c >> 24 & 255
    h, s, v = colorsys.rgb_to_hsv((c >> 16 & 255)/255, (c >> 8 & 255)/255, (c & 255)/255)
    blue = 190 <= h*360 <= 225 and s >= 0.35 and v >= 0.45
    green = out and 70 <= h*360 <= 175 and s >= 0.05 and v >= 0.3   # chiquvchi xabarlar
    if not (blue or green):
        return c
    if blue:
        s, v = s*0.8, v*0.92
    r, g, b = (round(x*255) for x in colorsys.hsv_to_rgb(HUE, s, v))
    return a << 24 | r << 16 | g << 8 | b

def java_line(line):
    out = "key_chat_out" in line
    return re.sub(r"0x[0-9a-fA-F]{8}\b", lambda m: "0x%08x" % recolor(int(m.group(0), 16), out), line)

tc.write_text("".join(java_line(l) for l in tc.read_text(encoding="utf-8").splitlines(True)), encoding="utf-8")

def theme_line(m):
    key, val = m.group(1), m.group(2)
    n = int(val[1:], 16) if val.startswith("#") else int(val) & 0xffffffff
    if val.startswith("#") and len(val) == 7:
        n |= 0xff000000
    new = recolor(n, key.startswith("chat_out"))
    if new == n:
        return m.group(0)
    return f"{key}={new - (1 << 32) if new >= 1 << 31 else new}"

for f in (M/"assets").glob("*.attheme"):
    s = f.read_bytes().decode("utf-8", "surrogateescape")
    s = re.sub(r"(?m)^(\w+)=(-?\d+|#[0-9a-fA-F]{6,8})(?=\r?$)", theme_line, s)
    f.write_bytes(s.encode("utf-8", "surrogateescape"))
print("Ranglar moslandi")

# 15. Kuchsiz telefonlar: 3 GB va undan kam xotira "past" toifaga kiradi (yengil rejim o'zi yoqiladi)
edit(J/"messenger/SharedConfig.java", "ram != -1 && ram < 2L * 1024L * 1024L * 1024L", "ram != -1 && ram < 3300L * 1024L * 1024L")
print("Yengil rejim sozlandi")

# 16. Qo'shimcha funksiyalar
shutil.copy2("picogram/PicogramTools.java", J/"messenger/PicogramTools.java")

# trafik tejash: avtomatik yuklash o'chadi (foydalanuvchi sozlamalari o'zgarmaydi)
dc = J/"messenger/DownloadController.java"
for sig, val in ((r"public boolean canDownloadMedia\(", "false"), (r"private int canDownloadMediaInternal\(", "0"),
                 (r"public int canDownloadMedia\(", "0"), (r"public int getCurrentDownloadMask\(", "0")):
    edit(dc, r"(?m)^([ \t]*" + sig + r"[^\n]*\{\n)", r"\1        if (PicogramTools.dataSaver()) return " + val + ";\n", True)

# yuztuban qo'yganda qulflash
la = J/"ui/LaunchActivity.java"
edit(la, r"(protected void onResume\(\) \{\s*super\.onResume\(\);\n)", r"""\1        org.telegram.messenger.PicogramCloud.ping(org.telegram.messenger.UserConfig.getInstance(currentAccount).getClientUserId());
        org.telegram.messenger.PicogramTools.startFlip(() -> {
            if (SharedConfig.passcodeHash.length() == 0) {
                moveTaskToBack(true);
            } else if (!SharedConfig.appLocked) {
                showPasscodeActivity(true, false, -1, -1, null, null);
                UserConfig.getInstance(currentAccount).saveConfig(false);
            }
        });
""", True)
edit(la, r"(protected void onPause\(\) \{\s*super\.onPause\(\);\n)", r"\1        org.telegram.messenger.PicogramTools.stopFlip();\n", True)

# muallifsiz yuborish
ca = J/"ui/ChatActivity.java"
edit(ca, "public final static int OPTION_FORWARD = 2;", """public final static int OPTION_FORWARD = 2;
    public final static int OPTION_PICOGRAM_FORWARD = 990;""")
edit(ca, r"([ \t]*)options\.add\(OPTION_FORWARD\);\s*\n\s*icons\.add\(R\.drawable\.msg_forward\);\n", r"""\g<0>\1items.add("Muallifsiz yuborish");
\1options.add(OPTION_PICOGRAM_FORWARD);
\1icons.add(R.drawable.msg_forward);
""", True)
edit(ca, r"([ \t]*)case OPTION_FORWARD:\n(?=\s*case OPTION_REPLY:)", r"\g<0>\1case OPTION_PICOGRAM_FORWARD:\n", True)
edit(ca, r"([ \t]*)case OPTION_FORWARD: \{\n", r"\1case OPTION_PICOGRAM_FORWARD:\n\g<0>", True)
edit(ca, r'([ \t]*)args\.putInt\("messagesCount", 1\);\n(?=\s*args\.putInt\("hasPoll", forwardingMessage)', r'\g<0>\1args.putBoolean("picogramNoAuthor", option == OPTION_PICOGRAM_FORWARD);\n', True)
edit(ca, "if (!fragment.isQuote && (dids.size() > 1 || dids.get(0).dialogId == getUserConfig().getClientUserId()", """final boolean noAuthor = fragment.getArguments() != null && fragment.getArguments().getBoolean("picogramNoAuthor", false);
        if (!fragment.isQuote && (noAuthor || dids.size() > 1 || dids.get(0).dialogId == getUserConfig().getClientUserId()""")
edit(ca, "sendMessage(fmessages, did, false, false, notify, scheduleDate, scheduleRepeatPeriod,", "sendMessage(fmessages, did, noAuthor, false, notify, scheduleDate, scheduleRepeatPeriod,")
print("Funksiyalar qo'shildi")

# 17. Shrift
for n in ("PicogramFonts", "FontPaint"):
    shutil.copy2(f"picogram/{n}.java", J/f"messenger/{n}.java")
for f in Path("picogram/fonts").iterdir():
    shutil.copy2(f, M/"assets/fonts"/f.name)
(M/"res/font").mkdir(exist_ok=True)
for f in Path("picogram/res/font").iterdir():
    shutil.copy2(f, M/"res/font"/f.name)
(M/"res/values/picogram_fonts.xml").write_text("""<?xml version="1.0" encoding="utf-8"?>
<resources>
    <style name="PicogramFontJakarta"><item name="android:fontFamily" tools:targetApi="26" xmlns:tools="http://schemas.android.com/tools">@font/pg_j</item></style>
    <style name="PicogramFontVietnam"><item name="android:fontFamily" tools:targetApi="26" xmlns:tools="http://schemas.android.com/tools">@font/pg_v</item></style>
</resources>
""", encoding="utf-8")

count = 0
for f in (M/"java/org/telegram").rglob("*.java"):
    if f.name == "FontPaint.java":
        continue
    s = f.read_bytes().decode("utf-8", "surrogateescape")
    s, n = re.subn(r"\bnew\s+(?:android\.text\.)?TextPaint\s*\(", "new org.telegram.messenger.FontPaint(", s)
    if n:
        f.write_bytes(s.encode("utf-8", "surrogateescape"))
        count += n
au = J/"messenger/AndroidUtilities.java"
edit(au, r"(public static Typeface getTypeface\(String assetPath\) \{\n)", r"\1        assetPath = PicogramFonts.map(assetPath);\n", True)
edit(au, "if (SharedConfig.useSystemBoldFont && Build.VERSION.SDK_INT", "if (PicogramFonts.selected() == 0 && SharedConfig.useSystemBoldFont && Build.VERSION.SDK_INT")
edit(J/"ui/LaunchActivity.java", r"(protected void onCreate\(Bundle savedInstanceState\) \{\n)", r"\1        org.telegram.messenger.PicogramFonts.apply(this);\n", True)
print("Shrift qo'shildi:", count)

# 18. Qo'shimcha funksiyalar Sozlamalar bo'limida; "Picogram" yozuvini bosib turish yashirin chatlarni ochadi
sa = J/"ui/SettingsActivity.java"
edit(sa, r"([ \t]*)items\.add\(SettingCell\.Factory\.of\(10, [^\n]*\n", r"""\g<0>\1items.add(SettingCell.Factory.of(990, IconBackgroundColors.BLUE.top, IconBackgroundColors.BLUE.bottom, R.drawable.settings_features, "Picogram funksiyalari"));
\1items.add(SettingCell.Factory.of(995, IconBackgroundColors.BLUE.top, IconBackgroundColors.BLUE.bottom, R.drawable.settings_features, "ID bo'yicha qidirish"));
""", True)
edit(sa, r"(private void onClick\(UItem item, View view, int position, float x, float y\) \{\n)", r"""\1        if (item.id == 995) {
            org.telegram.messenger.PicogramTools.searchById(this);
            return;
        }
        if (item.id == 990) {
            org.telegram.messenger.PicogramTools.open(this);
            return;
        }
""", True)
print("Sozlamalar bandi qo'shildi")

# 19. Chiquvchi xabarlar gradientli
blue = M/"assets/bluebubbles.attheme"
s = blue.read_bytes().decode("utf-8", "surrogateescape")
if not re.search(r"(?m)^chat_outBubbleGradient=", s):
    argb = lambda c: c - (1 << 32)
    s, n = re.subn(r"(?m)^chat_outBubble=.*$", f"chat_outBubble={argb(0xffdceaff)}\nchat_outBubbleGradient={argb(0xffd3f6ff)}", s)
    blue.write_bytes(s.encode("utf-8", "surrogateescape"))
print("Chat ko'rinishi yangilandi:", n)

# 20. Profil bezagi (faqat shu qurilmada)
shutil.copy2("picogram/PicogramColors.java", J/"messenger/PicogramColors.java")
edit(J/"ui/SettingsActivity.java", r"([ \t]*)avatarDrawable\.setInfo\(user\);\n(?=\s*avatarView\.setForUserOrChat)", r"\g<0>\1org.telegram.messenger.PicogramColors.decorate(topView, avatarContainer);\n", True)
sa = J/"ui/SettingsActivity.java"
# sozlamalar: bezak butun sahifaga (holat satridan pastgacha)
edit(sa, r"(updateAvatarHide\(\);\n)([ \t]*)(super\.dispatchDraw\(canvas\);)", r"""\1\2org.telegram.messenger.PicogramColors.draw(canvas, getMeasuredWidth(), getMeasuredHeight(), SettingsActivity.this.currentAccount, SettingsActivity.this.getUserConfig().getClientUserId(), this, 1f);
\2\3""", True)
pa = J/"ui/ProfileActivity.java"
# profil: butun sahifa foni (ro'yxat ostida)
edit(pa, r"([ \t]*)(drawScreenBackground\(canvas\);\n)(?=\s*whitePaint)", r"""\1\2\1if (chatId == 0) {
\1    org.telegram.messenger.PicogramColors.draw(canvas, getMeasuredWidth(), getMeasuredHeight(), ProfileActivity.this.currentAccount, userId, this, playProfileAnimation == 0 ? 1f : avatarAnimationProgress);
\1}
""", True)
# sarlavha o'zining noshaffof fonini chizadi: bezakning o'sha bo'lagi ustidan qayta chiziladi (chok bo'lmaydi)
edit(pa, r"([ \t]*)if \(hasEmoji && !capturing\) \{\n(?=\s*final float loadedScale)", r"""\1if (chatId == 0 && fragmentView != null) {
\1    canvas.save();
\1    canvas.clipRect(0, 0, getMeasuredWidth(), y1);
\1    canvas.translate(-getX(), -getY());
\1    org.telegram.messenger.PicogramColors.draw(canvas, fragmentView.getWidth(), fragmentView.getHeight(), currentAccount, userId, this, playProfileAnimation == 0 ? 1f : avatarAnimationProgress);
\1    canvas.restore();
\1}
\g<0>""", True)
# postlar ustidagi oraliq
edit(pa, r"(\n[ \t]*\}\n)([ \t]*\}\n[ \t]*\}\n[ \t]*\}\n\s*private final Paint gapPaint)", r"""\1                    if (chatId == 0 && fragmentView != null) {
                        canvas.save();
                        canvas.clipRect(0, y1, getMeasuredWidth(), Math.min(v, mediaTop));
                        canvas.translate(-getX(), -getY());
                        org.telegram.messenger.PicogramColors.draw(canvas, fragmentView.getWidth(), fragmentView.getHeight(), currentAccount, userId, this, 1f);
                        canvas.restore();
                    }
\2""", True)
# profil avatari halqasi (rasm to'liq ochilganda yoki stories halqasi bor bo'lsa chizilmaydi)
edit(pa, r"([ \t]*)avatarContainer = new FrameLayout\(context\) \{\n", r"""\g<0>\1    @Override
\1    protected void dispatchDraw(Canvas canvas) {
\1        super.dispatchDraw(canvas);
\1        if (chatId == 0 && !isPulledDown && currentExpandAnimatorValue == 0 && avatarImage != null && !avatarImage.hasStories) {
\1            org.telegram.messenger.PicogramColors.drawRing(canvas, this, ProfileActivity.this.currentAccount, userId);
\1        }
\1    }

""", True)
edit(pa, r"(private void setAvatarExpandProgress\(float \w+\) \{\n)", r"""\1        if (avatarContainer != null) avatarContainer.invalidate();
""", True)
print("Profil bezagi qo'shildi")

# 21. Firebase: o'z google-services.json va profil ranglarini ulashish
import json
cfg = json.loads(Path("picogram/google-services.json").read_text(encoding="utf-8"))
client = next(c for c in cfg["client"] if c["client_info"]["android_client_info"]["package_name"] == PKG)
shutil.copy2("picogram/google-services.json", R/"TMessagesProj_App/google-services.json")
cloud = Path("picogram/PicogramCloud.java").read_text(encoding="utf-8")
cloud = cloud.replace("@API_KEY@", client["api_key"][0]["current_key"]).replace("@PROJECT_ID@", cfg["project_info"]["project_id"])
(J/"messenger/PicogramCloud.java").write_text(cloud, encoding="utf-8")
print("Firebase ulandi:", cfg["project_info"]["project_id"])

# 22. Sozlamalarda "Picogram hamjamiyati"
(RES/"drawable/pgp_crown.xml").write_text('<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24"><path android:fillColor="#FFFFFFFF" android:pathData="M3,7l4.5,4L12,4l4.5,7L21,7l-2,11H5L3,7zM5,19.5h14V21H5z"/></vector>\n')
# Picogram Premium alohida blokda, sozlamalar ro'yxatining boshida
def picogram_block(source):
    rows = source.split("\n")
    mark = "items.add(SettingCell.Factory.of("
    indent = next((r[:len(r) - len(r.lstrip())] for r in rows if r.lstrip().startswith(mark + "990,")), None)
    assert indent is not None, "Sozlamalarda 990-band topilmadi"
    for i, r in enumerate(rows):
        before = next((x.strip() for x in reversed(rows[:i]) if x.strip() and not x.strip().startswith("//")), "")
        if r.startswith(indent + mark) and before.endswith((";", "{", "}")):
            rows[i:i] = [indent + x for x in (
                'items.add(org.telegram.ui.Components.UItem.asHeader("Picogram"));',
                'items.add(SettingCell.Factory.of(992, 0xFFEFA612, 0xFFE77512, R.drawable.pgp_crown, "Picogram Premium"));',
                'items.add(org.telegram.ui.Components.UItem.asShadow("Bezaklar va qulayliklar"));')]
            return "\n".join(rows)
    raise AssertionError("Sozlamalar ro'yxatining boshi topilmadi")
sa.write_text(picogram_block(sa.read_text(encoding="utf-8")), encoding="utf-8")
edit(sa, r"([ \t]*)items\.add\(SettingCell\.Factory\.of\(990, [^\n]*\n", r"""\g<0>\1items.add(SettingCell.Factory.of(991, IconBackgroundColors.CYAN.top, IconBackgroundColors.CYAN.bottom, R.drawable.settings_ask, "Picogram hamjamiyati"));
""", True)
edit(sa, r"([ \t]*)if \(item\.id == 990\) \{\n", r"""\1if (item.id == 991) {
\1    getMessagesController().openByUserName("picogram_org", this, 1);
\1    return;
\1}
\g<0>""", True)
print("Hamjamiyat bandi qo'shildi")

# 23. Picogram Premium
owner = os.environ.get("ADMIN_TELEGRAM_ID", "").strip()
if not re.fullmatch(r"[0-9]{5,20}", owner):
    print("::warning::ADMIN_TELEGRAM_ID berilmadi: doimiy Premium egasi yo'q")
    owner = ""
code = Path("picogram/PicogramPremium.java").read_text(encoding="utf-8")
(J/"messenger/PicogramPremium.java").write_text(code.replace("@ADMIN_ID@", owner).replace("@BOT@", os.environ.get("PICOGRAM_BOT", "").strip().lstrip("@")).replace("@API_URL@", (os.environ.get("PICOGRAM_API_URL", "").strip() or "https://vercel-stars.vercel.app").rstrip("/")), encoding="utf-8")
shutil.copy2("picogram/PicogramPremiumActivity.java", J/"ui/PicogramPremiumActivity.java")
shutil.copy2("picogram/PicogramStoreActivity.java", J/"ui/PicogramStoreActivity.java")
shutil.copy2("picogram/PicogramReelsActivity.java", J/"ui/PicogramReelsActivity.java")
edit(sa, r"([ \t]*)if \(item\.id == 990\) \{\n", r"""\1if (item.id == 993) {
\1    presentFragment(new PicogramStoreActivity());
\1    return;
\1}
\g<0>""", True)
shutil.copy2("picogram/PicogramBadges.java", J/"ui/PicogramBadges.java")
for name, a, b in (("hero", "#2F61EB", "#8E2DE2"), ("colors", "#8E0038", "#DC1FFF"), ("live", "#00C9A7", "#2575FC"), ("ring", "#F7971E", "#FFD200")):
    (RES/f"drawable/pgp_{name}.xml").write_text(f'<shape {NS}><size android:width="320dp" android:height="{96 if name == "hero" else 40}dp"/><corners android:radius="14dp"/><gradient android:startColor="{a}" android:endColor="{b}"/></shape>\n')
edit(sa, r"([ \t]*)if \(item\.id == 990\) \{\n", r"""\1if (item.id == 992) {
\1    presentFragment(new PicogramPremiumActivity());
\1    return;
\1}
\g<0>""", True)
print("Premium qo'shildi")

# 24. Sozlamalar pastidagi Telegram bandlari o'z nomida (tarjimadan qat'i nazar)
for key in ("TelegramPremium", "TelegramStars", "TelegramBusiness", "TelegramFAQ", "TelegramFeatures"):
    edit(sa, f"getString(R.string.{key})))", f'getString(R.string.{key}).replace("Picogram", "Telegram")))', need=False)
    edit(sa, f"getString(R.string.{key}), null", f'getString(R.string.{key}).replace("Picogram", "Telegram"), null', need=False)

# 25. Zaxira yo'llari ham (ko'plik shakllari, server matnlari)
edit(lc, "return localizationInternal.getByResName(key);\n    }\n\n    @Nullable", "return brand(key, localizationInternal.getByResName(key));\n    }\n\n    @Nullable")

# 26. Yashirin chatlar: stories yo'q yoki yig'ilgan holatda sarlavhani ActionBar chizadi
da = J/"ui/DialogsActivity.java"
anchor = "actionBar.setTitleActionRunnable(() -> {"
assert da.read_text(encoding="utf-8").count(anchor) == 1
edit(da, anchor, """if (initialDialogsType == DIALOGS_TYPE_DEFAULT && !onlySelect && folderId == 0) {
            actionBar.setOnLongClickListener(v -> {
                if (actionBar.isSearchFieldVisible() || actionBar.isActionModeShowed()) return false;
                org.telegram.messenger.HiddenChats.open(DialogsActivity.this);
                return true;
            });
        }
        """ + anchor)

# 27. Premium belgisi va chat menyusida "Premium berish" (faqat egasi)
ca = J/"ui/ChatActivity.java"
edit(ca, r"([ \t]*)translateItem = headerItem\.lazilyAddSubItem\(translate, [^\n]*\n", r"""\g<0>\1if (currentUser != null && !currentUser.bot && !currentUser.self && currentEncryptedChat == null
\1        && org.telegram.messenger.PicogramPremium.isOwner(getUserConfig().getClientUserId())) {
\1    headerItem.lazilyAddSubItem(9901, R.drawable.msg_fave, "Premium berish");
\1}
""", True)
edit(ca, r"(public void onItemClick\(final int id\) \{\n)", r"""\1                if (id == 9901) {
                    PicogramPremiumActivity.grantFromChat(ChatActivity.this, currentUser.id);
                    return;
                }
""", True)
edit(ca, r"([ \t]*)avatarContainer\.setTitle\([^\n]*user\.scam, user\.fake, user\.verified[^\n]*\n", r"""\g<0>\1if (!user.scam && !user.fake && !user.verified) {
\1    PicogramBadges.attach(avatarContainer.getTitleTextView(), user.id);
\1}
""", True)
pa = J/"ui/ProfileActivity.java"
edit(pa, r"([ \t]*)nameTextView\.setRightDrawable2\(null\);\n(?=[ \t]*nameTextViewRightDrawable2ContentDescription = null;\n[ \t]*\}\n[ \t]*if \(user != null)", r"""\g<0>\1PicogramBadges.attach(nameTextView, user.id);
""", True)

# 28. Premium funksiyalari: soniyali vaqt, tayyor javoblar, ID nusxalash, qo'ng'iroqni tasdiqlash
shutil.copy2("picogram/PicogramPlus.java", J/"messenger/PicogramPlus.java")
cell = J/"ui/Cells/ChatMessageCell.java"
edit(cell, "LocaleController.getInstance().getFormatterDay().format((long) (message.messageOwner.date) * 1000)",
     "org.telegram.messenger.PicogramPlus.time((long) (message.messageOwner.date) * 1000)")

edit(ca, r"([ \t]*)translateItem = headerItem\.lazilyAddSubItem\(translate, [^\n]*\n", r"""\g<0>\1headerItem.lazilyAddSubItem(9903, R.drawable.msg_copy, "Raqamni nusxalash");
""", True)
edit(ca, r"(public void onItemClick\(final int id\) \{\n)", r"""\1                if (id == 9902 || id == 9903) {
                    if (!org.telegram.messenger.PicogramPlus.premium()) {
                        presentFragment(new PicogramPremiumActivity());
                    } else if (id == 9903) {
                        AndroidUtilities.addToClipboard(String.valueOf(Math.abs(getDialogId())));
                        android.widget.Toast.makeText(getParentActivity(), "Raqam nusxalandi", android.widget.Toast.LENGTH_SHORT).show();
                    } else {
                        org.telegram.messenger.PicogramPlus.showReplies(ChatActivity.this, text -> {
                            if (chatActivityEnterView != null) chatActivityEnterView.setFieldText(text);
                        });
                    }
                    return;
                }
""", True)

voip = J/"ui/Components/voip/VoIPHelper.java"
edit(voip, r"(public static void startCall\(TLRPC\.User user, boolean videoCall, boolean canVideoCall, final Activity activity, TLRPC\.UserFull userFull, AccountInstance accountInstance\) \{\n)", r"""\1		if (org.telegram.messenger.PicogramPlus.on("call") && org.telegram.messenger.PicogramPlus.premium() && !picogramConfirmed && activity != null) {
			new org.telegram.ui.ActionBar.AlertDialog.Builder(activity)
					.setTitle("Qo'ng'iroq qilinsinmi?")
					.setPositiveButton("Ha", (dialog, which) -> {
						picogramConfirmed = true;
						startCall(user, videoCall, canVideoCall, activity, userFull, accountInstance);
						picogramConfirmed = false;
					})
					.setNegativeButton("Yo'q", null)
					.show();
			return;
		}
""", True)
edit(voip, r"([ \t]*public static void startCall\(TLRPC\.User user, boolean videoCall)", r"""	private static boolean picogramConfirmed;

\1""", True)
print("Premium funksiyalari qo'shildi")

# 29. Ism yonidagi belgilar: chat sarlavhasida va bosilganda ma'lumot
edit(ca, r"(\n[ \t]*avatarContainer\.setTitle\([^\n]*currentUser\.scam, currentUser\.fake, spam, currentUser\.verified[^\n]*;)(\n[ \t]*\}\n[ \t]*\} else \{\n[^\n]*isSpamMarkedDialog[^\n]*\n[^\n]*currentUser\.verified[^\n]*;\n[ \t]*\}\n)", r"""\1\2            if (!currentUser.scam && !currentUser.fake && !currentUser.verified && !currentUser.self) {
                PicogramBadges.attach(avatarContainer.getTitleTextView(), currentUser.id);
            }
""", True)
edit(J/"ui/Components/ChatAvatarContainer.java", "titleTextView.setRightDrawable2(mutedIcon);", """if (mutedIcon != null || !(titleTextView.getRightDrawable2() instanceof org.telegram.ui.PicogramBadges.Badges)) {
                titleTextView.setRightDrawable2(mutedIcon);
            }""")
edit(J/"ui/ActionBar/SimpleTextView.java", r"(public boolean onTouchEvent\(MotionEvent event\) \{\n)", r"""\1        if (rightDrawable2 instanceof org.telegram.ui.PicogramBadges.Badges
                && ((org.telegram.ui.PicogramBadges.Badges) rightDrawable2).touch(this, event)) {
            return true;
        }
""", True)
print("Belgilar qo'shildi")

# 27. Chat ichi: ixchamroq burchakli pufakchalar va kattaroq matn (standart qiymatlar)
def chat_defaults(pref, value):
    pattern = re.compile(r'(getInt\("' + pref + r'",\s*)((?:AndroidUtilities\.isTablet\(\)[^?\n]*\?\s*\d+\s*:\s*)?\d+)(\))')
    total = 0
    for f in (M/"java").rglob("*.java"):
        s = f.read_text(encoding="utf-8", errors="surrogateescape")
        s2, n = pattern.subn(lambda m: m.group(1) + value + m.group(3), s)
        if n:
            f.write_text(s2, encoding="utf-8", errors="surrogateescape")
            total += n
    print(f"Chat sozlamasi {pref}: {total} joy" if total else f"::warning::{pref} topilmadi, o'zgarmadi")

chat_defaults("bubbleRadius", "12")
chat_defaults("fons_size", "AndroidUtilities.isTablet() ? 19 : 17")

# 28. Picogram ikonkalari (emoji o'rniga)
PGI = {'crown': 'M3,7l4.5,4L12,4l4.5,7L21,7l-2,11H5zM5,19.5h14V21H5z', 'sparkle': 'M12,2l2,7 7,3 -7,3 -2,7 -2,-7 -7,-3 7,-3z', 'snow': 'M11,2h2v6l3,-3 1.4,1.4L13,11h4.6L16,8l1.4,-1 2.6,4h2v2h-2l-2.6,4 -1.4,-1 1.6,-3H13l4.4,4.6L16,19l-3,-3v6h-2v-6l-3,3 -1.4,-1.4L11,13H6.4L8,16l-1.4,1 -2.6,-4H2v-2h2l2.6,-4L8,8l-1.6,3H11L6.6,6.4 8,5l3,3z', 'ring': 'M12,2a10,10 0,1 0,0 20a10,10 0,1 0,0 -20zM12,5a7,7 0,1 1,0 14a7,7 0,1 1,0 -14zM12,8a4,4 0,1 0,0 8a4,4 0,1 0,0 -8z', 'chat': 'M4,3h16a2,2 0,0 1,2 2v11a2,2 0,0 1,-2 2H7l-5,4V5a2,2 0,0 1,2 -2z', 'hash': 'M8,3h2l-0.6,5h5L15,3h2l-0.6,5H21v2h-4.8l-0.5,4H20v2h-4.6L15,21h-2l0.4,-5h-5L8,21H6l0.6,-5H3v-2h3.8l0.5,-4H4V8h3.5zM9.2,10l-0.5,4h5l0.5,-4z', 'clock': 'M12,2a10,10 0,1 0,0 20a10,10 0,1 0,0 -20zM12,4a8,8 0,1 1,0 16a8,8 0,1 1,0 -16zM11,6h2v5.4l4,2.4 -1,1.7 -5,-3z', 'phone': 'M6.62,10.79c1.44,2.83 3.76,5.14 6.59,6.59l2.2,-2.2c0.27,-0.27 0.67,-0.36 1.02,-0.24 1.12,0.37 2.33,0.57 3.57,0.57 0.55,0 1,0.45 1,1V20c0,0.55 -0.45,1 -1,1 -9.39,0 -17,-7.61 -17,-17 0,-0.55 0.45,-1 1,-1h3.5c0.55,0 1,0.45 1,1 0,1.25 0.2,2.45 0.57,3.57 0.11,0.35 0.03,0.74 -0.25,1.02z', 'star': 'M12,17.27L18.18,21l-1.64,-7.03L22,9.24l-7.19,-0.61L12,2 9.19,8.63 2,9.24l5.46,4.73L5.82,21z', 'person': 'M12,12a4,4 0,1 0,0 -8a4,4 0,1 0,0 8zM12,14c-2.67,0 -8,1.34 -8,4v2h16v-2c0,-2.66 -5.33,-4 -8,-4z', 'lock': 'M18,8h-1V6c0,-2.76 -2.24,-5 -5,-5S7,3.24 7,6v2H6c-1.1,0 -2,0.9 -2,2v10c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2V10c0,-1.1 -0.9,-2 -2,-2zM15.1,8H8.9V6c0,-1.71 1.39,-3.1 3.1,-3.1s3.1,1.39 3.1,3.1z', 'check': 'M9,16.2L4.8,12l-1.4,1.4L9,19 21,7l-1.4,-1.4z', 'refresh': 'M17.65,6.35C16.2,4.9 14.21,4 12,4c-4.42,0 -7.99,3.58 -7.99,8s3.57,8 7.99,8c3.73,0 6.84,-2.55 7.73,-6h-2.08c-0.82,2.33 -3.04,4 -5.65,4 -3.31,0 -6,-2.69 -6,-6s2.69,-6 6,-6c1.66,0 3.14,0.69 4.22,1.78L13,11h7V4z', 'shield': 'M12,1L3,5v6c0,5.55 3.84,10.74 9,12 5.16,-1.26 9,-6.45 9,-12V5z', 'key': 'M12.65,10C11.83,7.67 9.61,6 7,6c-3.31,0 -6,2.69 -6,6s2.69,6 6,6c2.61,0 4.83,-1.67 5.65,-4H17v4h4v-4h2v-4zM7,14c-1.1,0 -2,-0.9 -2,-2s0.9,-2 2,-2 2,0.9 2,2 -0.9,2 -2,2z', 'plus': 'M19,13h-6v6h-2v-6H5v-2h6V5h2v6h6z', 'backspace': 'M22,3H7c-0.69,0 -1.23,0.35 -1.59,0.88L0,12l5.41,8.11c0.36,0.53 0.9,0.89 1.59,0.89h15c1.1,0 2,-0.9 2,-2V5c0,-1.1 -0.9,-2 -2,-2zM19,15.59L17.59,17 14,13.41 10.41,17 9,15.59 12.59,12 9,8.41 10.41,7 14,10.59 17.59,7 19,8.41 15.41,12z', 'close': 'M19,6.41L17.59,5 12,10.59 6.41,5 5,6.41 10.59,12 5,17.59 6.41,19 12,13.41 17.59,19 19,17.59 13.41,12z'}
(RES/"drawable").mkdir(exist_ok=True)
for n, d in PGI.items():
    (RES/f"drawable/pgi_{n}.xml").write_text(f'<vector {NS} android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24"><path android:fillColor="#FFFFFFFF" android:pathData="{d}"/></vector>\n')
shutil.copy2("picogram/PicogramIcons.java", J/"ui/PicogramIcons.java")

# 30. Belgilar chat ro'yxatida
dlg = J/"ui/Cells/DialogCell.java"
edit(dlg, r"(?m)^    protected void onDraw\(Canvas canvas\) \{\n", """    protected void onDraw(Canvas canvas) {
        picogramOnDraw(canvas);
        if (user != null && chat == null && nameLayout != null && !user.self && !user.verified && !user.scam && !user.fake && !dialogMuted) {
            org.telegram.ui.PicogramBadges.drawInList(canvas, this, user.id, nameLeft + nameLayout.getLineRight(0), nameLeft + nameWidth,
                    AndroidUtilities.dp(useForceThreeLines || SharedConfig.useThreeLinesLayout ? 11 : 14));
        }
    }

    private void picogramOnDraw(Canvas canvas) {
""", True)

# 31. Sozlamalar sahifasida ism yonidagi belgi
sa = J/"ui/SettingsActivity.java"
edit(sa, r"([ \t]*)avatarDrawable\.setInfo\(user\);\n", r"""\g<0>\1if (user != null && topView != null) {
\1    final TLRPC.User picogramUser = user;
\1    for (int delay : new int[]{100, 2000, 6000}) {
\1        topView.postDelayed(() -> org.telegram.ui.PicogramBadges.attachByName((android.view.View) topView.getParent(), picogramUser.id,
\1                org.telegram.messenger.ContactsController.formatName(picogramUser.first_name, picogramUser.last_name).trim()), delay);
\1    }
\1}
""", True)
print("Belgilar ro'yxat va sozlamalarga qo'shildi")

# 32. Lite variant: telefon doim "kuchsiz" deb hisoblanadi, bezak effektlari o'chadi
if os.environ.get("PICOGRAM_LITE") == "1":
    edit(J/"messenger/SharedConfig.java", r"(public static int getDevicePerformanceClass\(\) \{\n)", r"\1        if (true) return PERFORMANCE_CLASS_LOW;\n", True)
    edit(J/"messenger/PicogramColors.java", "int effect = own ? effect(userId) : style[2];", "int effect = 0;")
    print("Lite variant tayyor")

# 33. Lite: maksimal tezlik
if os.environ.get("PICOGRAM_LITE") == "1":
    # barcha "yengil rejim" effektlari o'chiq (saqlangan sozlamalardan qat'i nazar)
    edit(J/"messenger/LiteMode.java", r"(public static int getValue\(boolean \w+\) \{\n)", r"\1        if (true) return 0;\n", True)
    # oynalar orasidagi animatsiyalar o'chiq
    n_anim = 0
    for f in (M/"java").rglob("*.java"):
        s = f.read_text(encoding="utf-8", errors="surrogateescape")
        s2, n = re.subn(r'getBoolean\("view_animations",\s*true\)', 'getBoolean("view_animations", false) && false', s)
        if n:
            f.write_text(s2, encoding="utf-8", errors="surrogateescape"); n_anim += n
    print(f"Animatsiya: {n_anim} joy o'chirildi" if n_anim else "::warning::view_animations topilmadi")

# 34. Kontaktlarni sinxronlash standart holatda o'chiq (ikkala variant)
uc = J/"messenger/UserConfig.java"
edit(uc, r"\bsyncContacts = true;", "syncContacts = false;", True)
edit(uc, r'getBoolean\("syncContacts",\s*true\)', 'getBoolean("syncContacts", false)', True)
# kirish oynasidagi belgi ham o'chiq turadi
login = J/"ui/LoginActivity.java"
s = login.read_text(encoding="utf-8", errors="surrogateescape")
s2, n = re.subn(r"\bsyncContacts = true;", "syncContacts = false;", s)
login.write_text(s2, encoding="utf-8", errors="surrogateescape")
print(f"Kontakt sinxronlash o'chiq (kirish oynasi: {n} joy)" if n else "::warning::LoginActivity'da syncContacts topilmadi")

# 35. Lite: media avtomatik yuklanmaydi, belgilar yengil chiziladi
if os.environ.get("PICOGRAM_LITE") == "1":
    # faqat standart qiymatlar: foydalanuvchi o'zi yoqib olishi mumkin
    dc = J/"messenger/DownloadController.java"
    for preset in ("Low", "Medium", "High"):
        # 11-maydon: avtomatik yuklash yoqilganmi
        edit(dc, r'(String default' + preset + r' = "(?:\d+_){10})1(_)', r"\g<1>0\2", True)

    # belgilar: gradientsiz, bir marta yaratilgan obyektdan chiziladi
    pb = J/"ui/PicogramBadges.java"
    edit(pb, "paint.setShader(new LinearGradient(0, 0, 24, 24, c[0], c[1], Shader.TileMode.CLAMP));", "paint.setColor(c[1]);")
    edit(pb, "Icon icon = new Icon(kind);\n            icon.setBounds", "Icon icon = Icon.cached(kind);\n            icon.setBounds")
    edit(pb, "Icon icon = new Icon(list.get(i));", "Icon icon = Icon.cached(list.get(i));")
    edit(pb, "        public Icon(int kind) {", """        private static final Icon[] cache = new Icon[STYLES.length + 2];

        static Icon cached(int kind) {
            int i = kind - FOUNDER;
            if (cache[i] == null) cache[i] = new Icon(kind);
            return cache[i];
        }

        public Icon(int kind) {""")
    edit(pb, "static boolean shimmer = true;", "static boolean shimmer = false;")
    print("Lite: avtomatik yuklash va belgilar sozlandi")

# 36. Google tarjima va ovozdan matnga (faqat Picogram Premium)
def tl_name(cls):
    for f in sorted((J/"tgnet").rglob("*.java")):
        s = f.read_text(encoding="utf-8", errors="surrogateescape")
        if re.search(r"\bclass\s+" + cls + r"\b", s):
            top = f.stem
            return f"org.telegram.tgnet.{'.'.join(f.relative_to(J/'tgnet').parts[:-1] + (top,))}" + ("" if top == cls else "." + cls)
    raise AssertionError("TL klass topilmadi: " + cls)

tl = {"@TranslateText@": "TL_messages_translateText", "@TranslateResult@": "TL_messages_translateResult",
      "@TextWithEntities@": "TL_textWithEntities", "@TranscribeAudio@": "TL_messages_transcribeAudio",
      "@TranscribedAudio@": "TL_messages_transcribedAudio"}
tl = {k: tl_name(v) for k, v in tl.items()}
ai_dir = M/"java/org/picogram/messenger"
ai_dir.mkdir(parents=True, exist_ok=True)
for f in Path("picogram/ai").glob("*.java"):
    s = f.read_text(encoding="utf-8")
    for k, v in tl.items():
        s = s.replace(k, v)
    (ai_dir/f.name).write_text(s, encoding="utf-8")

# so'rovlar Telegram serveri o'rniga PicogramGate'ga
cm = J/"tgnet/ConnectionsManager.java"
src = cm.read_text(encoding="utf-8")
m = re.search(r"void sendRequestInternal\(\s*(?:final\s+)?TLObject (\w+),\s*(?:final\s+)?RequestDelegate (\w+)[^{]*\{\n", src)
assert m, "ConnectionsManager.sendRequestInternal topilmadi"
cm.write_text(src[:m.end()] + f"        if (org.picogram.messenger.PicogramGate.intercept(currentAccount, {m.group(1)}, {m.group(2)})) return;\n" + src[m.end():], encoding="utf-8")

# Telegram Premium tekshiruvi -> Picogram Premium (faqat tarjima va transkripsiya joylari)
IS_PREMIUM = re.compile(r"(?:\b[\w.]*AccountInstance\.getInstance\([\w.]*\)\.)?(?:\b[\w.]*getUserConfig\(\)|\b[\w.]*UserConfig\.getInstance\([\w.]*\))\.isPremium\(\)")
GATE = "org.picogram.messenger.PicogramGate.premium()"
FREE = "org.picogram.messenger.PicogramGate.translation()"
CALL = re.compile(r"(?:\b\w+(?:\(\))?\.)*\b(?:showDialog|presentFragment)\(")
SHEET = re.compile(r"new [\w.]*Premium\w*\(.*PREMIUM_FEATURE_(?:TRANSLATIONS|VOICE_TO_TEXT)\b", re.S)
TOKEN = re.compile(r"""//[^\n]*|/\*.*?\*/|"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|[()]""", re.S)

def replace_sheets(source):
    """Faqat showDialog(...) chaqiruvining o'zini almashtiradi; tashqi qavs va ';' joyida qoladi."""
    out, last, count = [], 0, 0
    for m in CALL.finditer(source):
        if m.start() < last:
            continue
        depth = 1
        for t in TOKEN.finditer(source, m.end()):
            depth += {"(": 1, ")": -1}.get(t.group(0), 0)
            if not depth:
                if SHEET.match(source[m.end():t.start()].strip()):
                    out += [source[last:m.start()], "org.picogram.messenger.PicogramGate.openPremium()"]
                    last, count = t.end(), count + 1
                break
    return "".join(out) + source[last:], count

totals = {}
for f in (M/"java/org/telegram").rglob("*.java"):
    s = f.read_text(encoding="utf-8", errors="surrogateescape")
    if f.name in ("TranslateController.java", "TranslateButton.java", "TranscribeButton.java"):
        s2, n = IS_PREMIUM.subn(GATE if f.name == "TranscribeButton.java" else FREE, s)
    else:
        n = 0
        def statement(m):
            global n
            if not re.search(r"(?i)transcri|translat", m.group(0)):
                return m.group(0)
            out, k = IS_PREMIUM.subn(GATE if re.search(r"(?i)transcri", m.group(0)) else FREE, m.group(0))
            n += k
            return out
        s2 = re.sub(r"[^;{}]+", statement, s) if ".isPremium()" in s else s
    s2, sheets = replace_sheets(s2)
    if n or sheets:
        f.write_text(s2, encoding="utf-8", errors="surrogateescape")
        totals[f.name] = (n, sheets)
print("Premium almashtirildi (tekshiruv, oyna):", totals)
for need in ("TranslateController.java", "TranscribeButton.java"):
    if not totals.get(need, (0,))[0]:
        print(f"::warning::{need}: isPremium topilmadi, qo'lda tekshiring")

# tillar ro'yxatini to'ldirish
CODES = "af sq am ar hy az eu be bn bs bg ca ceb ny zh co hr cs da nl en eo et tl fi fr fy gl ka de el gu ht ha haw he hi hmn hu is ig id ga it ja jv kn kk km rw ko ku ky lo la lv lt lb mk mg ms ml mt mi mr mn my ne no or ps fa pl pt pa ro ru sm gd sr st sn sd si sk sl so es su sw sv tg ta tt te th tr tk uk ur ug uz vi cy xh yi yo zu".split()
tc_file = J/"messenger/TranslateController.java"
src = tc_file.read_text(encoding="utf-8")
def fill(m):
    have = re.findall(r'"([\w-]+)"', m.group(1))
    if len(have) < 50:
        return m.group(0)
    alias = {"tl": "fil", "no": "nb", "he": "iw"}
    add = [c for c in CODES if c not in have and alias.get(c) not in have]
    print("Qo'shilgan tillar:", add)
    return "Arrays.asList(" + m.group(1).rstrip().rstrip(",") + "".join(f', "{c}"' for c in add) + ")"
src2 = re.sub(r"Arrays\.asList\(([^()]*)\)", fill, src)
tc_file.write_text(src2, encoding="utf-8")

# ovozli xabar menyusi: til tanlab matnga o'girish
ca = J/"ui/ChatActivity.java"
edit(ca, "public final static int OPTION_PICOGRAM_FORWARD = 990;", """public final static int OPTION_PICOGRAM_FORWARD = 990;
    public final static int OPTION_PICOGRAM_STT = 989;""")
edit(ca, r'([ \t]*)options\.add\(OPTION_PICOGRAM_FORWARD\);\n[ \t]*icons\.add\(R\.drawable\.msg_forward\);\n', r"""\g<0>\1if (selectedObject != null && selectedObject.isVoice()) {
\1    items.add("Matnga o'girish (til tanlash)");
\1    options.add(OPTION_PICOGRAM_STT);
\1    icons.add(R.drawable.msg_translate);
\1}
""", True)
edit(ca, r"([ \t]*)case OPTION_PICOGRAM_FORWARD:\n(?=[ \t]*case OPTION_FORWARD: \{)", r"""\1case OPTION_PICOGRAM_STT: {
\1    org.picogram.messenger.GoogleVoiceTranscriber.pickAndShow(ChatActivity.this, selectedObject);
\1    break;
\1}
\g<0>""", True)
print("Google tarjima va transkripsiya ulandi")

# 37. libpicowhisper.so (picogram/whisper/build.sh) APK'ga qo'shiladi
with open(R/"TMessagesProj_App/build.gradle", "a", encoding="utf-8") as f:
    f.write("\nandroid { sourceSets { main { jniLibs.srcDir 'src/picogramJni' } } }\n")
rules = list(R.glob("TMessagesProj*/proguard-rules*.pro"))
assert rules, "proguard fayli topilmadi"
for p in rules:
    with open(p, "a", encoding="utf-8") as f:
        f.write("\n-keep class org.picogram.messenger.** { *; }\n")

print("Whisper ulandi")

# 39. Sozlamalarda bitta "Picogram Premium" (pastda), "Telegram Premium" bandi yo'q
sa = J/"ui/SettingsActivity.java"
s = sa.read_text(encoding="utf-8")
s, n = re.subn(r'(?m)^[ \t]*items\.add\([^;]*R\.string\.TelegramPremium\b[^;]*;\r?\n', "", s)
assert n, "Telegram Premium bandi topilmadi"
s = re.sub(r'(?m)^[ \t]*items\.add\([^;]*(?:"Picogram Premium"|"Picogram Store"|asHeader\("Picogram"\)|asShadow\("Bezaklar va qulayliklar"\))[^;]*;\r?\n', "", s)
s, n = re.subn(r'(?m)^([ \t]*)(?=items\.add\(SettingCell\.Factory\.of\(990,)', lambda m:
    m[1] + 'items.add(SettingCell.Factory.of(992, 0xFFEFA612, 0xFFE77512, R.drawable.pgi_star, "Picogram Premium"));\n'
    + m[1], s)
assert n == 1, "990-band topilmadi"
sa.write_text(s, encoding="utf-8")

# 40. Birinchi kirishda 7 kunlik sovg'a taklifi (chatlar ro'yxati ochilganda)
edit(J/"ui/DialogsActivity.java", r"(\n    public void onResume\(\) \{\s*\n\s*super\.onResume\(\);\n)", r"""\1        if (initialDialogsType == DIALOGS_TYPE_DEFAULT && !onlySelect) {
            org.telegram.messenger.PicogramPremium.offerTrial(getParentActivity(), currentAccount);
            org.telegram.messenger.PicogramCloud.pullWeb(getUserConfig().getClientUserId());
        }
""", True)
print("Sozlamalar va 7 kunlik sovg'a tayyor")

# 41. "Telegram Biznes" va "Hadya yuborish" olib tashlanadi, hamjamiyat bandi kafolatlanadi
s = sa.read_text(encoding="utf-8")
for word in ("Business", "Gift"):
    s, n = re.subn(r'(?m)^[ \t]*items\.add\([^;]*R\.string\.\w*' + word + r'\w*[^;]*;\r?\n', "", s)
    assert n, f"{word} bandi topilmadi:\n" + "\n".join(x.strip() for x in s.splitlines() if "items.add(SettingCell" in x)
s = re.sub(r'(?m)^[ \t]*items\.add\(SettingCell\.Factory\.of\(991,[^\n]*\n', "", s)
s, n = re.subn(r'(?m)^([ \t]*)items\.add\(SettingCell\.Factory\.of\(990,[^\n]*\n', lambda m:
    m[0] + m[1] + 'items.add(SettingCell.Factory.of(991, IconBackgroundColors.CYAN.top, IconBackgroundColors.CYAN.bottom, R.drawable.settings_ask, "Picogram hamjamiyati"));\n', s)
assert n == 1 and 'openByUserName("picogram_org"' in s, "hamjamiyat bandi ulanmadi"
sa.write_text(s, encoding="utf-8")
print("Biznes va hadya olib tashlandi, hamjamiyat bandi joyida")

# 42. "Ilova ikonkasi": 9 ta Picogram varianti (rasmlar picogram/res ichida)
lic = J/"ui/LauncherIconController.java"
s = lic.read_text(encoding="utf-8")
entries = list(re.finditer(r'\b([A-Z][A-Z0-9_]*)\(\s*"(\w+)"\s*,[^()]*\)\s*([,;])', s))
assert len(entries) >= 6 and entries[-1][3] == ";", "LauncherIcon ro'yxati kutilgandek emas: " + str([e[1] for e in entries])
old = [(e[1], e[2]) for e in entries]
icons = old + [(f"PICOGRAM_{i}", f"Picogram{i}Icon") for i in range(len(old) + 1, 10)]
icons = icons[:9]
assert len(old) <= 9, "ikonkalar 9 tadan ko'p"
lines = [f'{name}("{key}", R.drawable.picogram_icon_bg, R.mipmap.picogram_icon_{i}_fg, R.string.PicogramIcon{i}'
         + (", true)" if i > 2 else ")") for i, (name, key) in enumerate(icons, 1)]
lic.write_text(s[:entries[0].start()] + ",\n        ".join(lines) + ";" + s[entries[-1].end():], encoding="utf-8")

ALIAS = re.compile(r'[ \t]*<activity-alias\b(?:(?!<activity-alias\b).)*?</activity-alias>[ \t]*\n?', re.S)
done = 0
for mf in R.glob("TMessagesProj*/**/AndroidManifest*.xml"):
    s = mf.read_text(encoding="utf-8")
    s = re.sub(r'@mipmap/ic_launcher(?:_round)?\b', "@mipmap/picogram_icon_1", s)
    blocks = {key: m[0] for m in ALIAS.finditer(s) for key in [k for _, k in old]
              if re.search(r'android:name="[\w.]*\b' + key + '"', m[0])}
    if blocks:
        def set_icon(block, i):
            return re.sub(r'(android:(?:icon|roundIcon)=")[^"]*(")', rf'\g<1>@mipmap/picogram_icon_{i}\2', block)
        for i, (_, key) in enumerate(icons[:len(old)], 1):
            if key in blocks:
                s = s.replace(blocks[key], set_icon(blocks[key], i))
        template_key = old[-1][1]
        assert template_key in blocks, f"{mf}: {template_key} alias topilmadi"
        template = set_icon(blocks[template_key], len(old))
        extra = ""
        for i, (_, key) in enumerate(icons[len(old):], len(old) + 1):
            block = template.replace(template_key + '"', key + '"')
            block = re.sub(r'android:enabled="true"', 'android:enabled="false"', block)
            extra += set_icon(block, i)
        s = s.replace(template, template + extra)
        done += 1
    mf.write_text(s, encoding="utf-8")
assert done, "ikonka activity-alias'lari topilmadi"

# qulflangan 3 ta ikonka Picogram Premium bilan ochiladi
cell = J/"ui/Cells/AppIconsSelectorCell.java"
s = cell.read_text(encoding="utf-8")
s, n = re.subn(r'\b(?:org\.telegram\.messenger\.)?UserConfig\.hasPremiumOnAccounts\(\)', "org.picogram.messenger.PicogramGate.premium()", s)
assert n, "ikonka qulfi tekshiruvi topilmadi"
s = re.sub(r'(?:\b[\w.()]*\.)?showDialog\(\s*new [\w.]*PremiumFeatureBottomSheet\([^;]*PREMIUM_FEATURE_APPLICATION_ICONS[^;]*;',
           "org.picogram.messenger.PicogramGate.openPremium();", s)
cell.write_text(s, encoding="utf-8")
print("Ikonkalar:", [k for _, k in icons])

# 43. Sozlamalardagi "Picogram Premium" -> pastdan chiqadigan oyna
shutil.copy2("picogram/PicogramPremiumSheet.java", J/"ui/PicogramPremiumSheet.java")
sa = J/"ui/SettingsActivity.java"
s = sa.read_text(encoding="utf-8")
s, n = re.subn(r'((?:if|else if) \(item\.id == 992\)\s*\{\s*)presentFragment\(new (?:org\.telegram\.ui\.)?PicogramPremiumActivity\(\)\);', r'\1org.telegram.ui.PicogramPremiumSheet.show(this);', s)
assert n, "992-band bosilishi topilmadi"
sa.write_text(s, encoding="utf-8")

# 44. Profil menyusidagi birinchi band -> Picogram "Profil bezagi"
pa = J/"ui/ProfileActivity.java"
s = pa.read_text(encoding="utf-8")
item = re.search(r'addSubItem\(\s*(\w+)\s*,[^;]*R\.string\.ProfileColorEdit\b[^;]*;', s)
assert item, "profil rangi bandi topilmadi:\n" + "\n".join(x.strip() for x in s.splitlines() if "addSubItem(" in x and "olor" in x)
ident = item[1]
s = s[:item.start()] + f'addSubItem({ident}, R.drawable.msg_theme, "Profil bezagi");' + s[item.end():]
s = re.sub(r'(void updateEditColorIcon\(\)\s*\{\n)', r'\1        if (true) return; // qulf belgisi qo\'yilmaydi\n', s)
s, n = re.subn(r'(void onItemClick\((?:final )?int id\)\s*\{\n)', lambda m: m[1] + f'''                if (id == {ident}) {{
                    presentFragment(org.telegram.ui.PicogramPremiumActivity.style());
                    return;
                }}
''', s)
assert n, "profil menyusi bosilishi topilmadi"
pa.write_text(s, encoding="utf-8")
print("Premium oynasi va profil bezagi ulandi")

# 45. Sozlamalarda "Ism yonidagi yozuv" bandi (10 belgigacha, Premium)
sa = J/"ui/SettingsActivity.java"
s = sa.read_text(encoding="utf-8")
s, n = re.subn(r'(?m)^([ \t]*)items\.add\(SettingCell\.Factory\.of\(990,[^\n]*\n', lambda m:
    m[1] + 'items.add(SettingCell.Factory.of(994, 0xFFD9A520, 0xFFB8860B, R.drawable.msg_edit, "Ism yonidagi yozuv"));\n' + m[0], s)
assert n == 1, "990-band topilmadi"
s, n = re.subn(r'(?m)^([ \t]*)if \(item\.id == 990\) \{\n', lambda m:
    m[1] + 'if (item.id == 994) {\n'
    + m[1] + '    presentFragment(org.telegram.ui.PicogramPremiumActivity.tagStyle());\n'
    + m[1] + '    return;\n'
    + m[1] + '}\n' + m[0], s)
assert n == 1, "990-band bosilishi topilmadi"
sa.write_text(s, encoding="utf-8")
print("Ism yonidagi yozuv bandi qo'shildi")

# 46. Yozish panelidagi kichik tugmalar: tayyor javoblar va mikrofon
edit(J/"ui/ChatActivity.java", r"(\n    public void onResume\(\) \{\s*\n\s*super\.onResume\(\);\n)", r"""\1        org.telegram.messenger.PicogramPlus.panelButtons(chatActivityEnterView, () -> {
            if (!org.telegram.messenger.PicogramPlus.premium()) {
                presentFragment(new PicogramPremiumActivity());
                return;
            }
            org.telegram.messenger.PicogramPlus.showReplies(ChatActivity.this, text -> {
                if (chatActivityEnterView != null) chatActivityEnterView.setFieldText(text);
            });
        }, () -> org.picogram.messenger.PicogramSpeech.listen(getParentActivity(), chatActivityEnterView.getEditField()),
           () -> org.picogram.messenger.PicogramSpeech.pickLanguage(getParentActivity()));
""", True)
print("Tayyor javoblar tugmasi yozish panelida")

# 47. Rasmdagi matn (Premium)
ca = J/"ui/ChatActivity.java"
edit(ca, r'([ \t]*)options\.add\(OPTION_PICOGRAM_FORWARD\);\n[ \t]*icons\.add\(R\.drawable\.msg_forward\);\n', r"""\g<0>\1if (selectedObject != null && selectedObject.isPhoto() && !selectedObject.messageOwner.noforwards && !getMessagesController().isChatNoForwards(currentChat)) {
\1    items.add("Rasmdagi matn");
\1    options.add(988);
\1    icons.add(R.drawable.msg_copy);
\1}
""", True)
edit(ca, r"([ \t]*)case OPTION_PICOGRAM_FORWARD:\n", r"""\1case 988: {
\1    org.picogram.messenger.PicogramOcr.show(ChatActivity.this, selectedObject);
\1    break;
\1}
\g<0>""", True)

# 48. ML Kit kutubxonalari va nutqni aniqlash xizmatini ko'rish ruxsati
with open(R/"TMessagesProj/build.gradle", "a", encoding="utf-8") as f:
    f.write("""
dependencies {
    implementation 'com.google.mlkit:translate:17.0.3'
    implementation 'com.google.android.gms:play-services-mlkit-language-id:17.0.0'
    implementation 'com.google.android.gms:play-services-mlkit-text-recognition:19.0.1'
}
""")
edit(M/"AndroidManifest.xml", r"(?m)^([ \t]*)<application\b", r'''\1<queries><intent><action android:name="android.speech.RecognitionService" /></intent></queries>
\g<0>''', True)
edit(M/"AndroidManifest.xml", r"(<application\b[^>]*>)", r'''\1
        <meta-data android:name="com.google.mlkit.vision.DEPENDENCIES" android:value="ocr" />''', True)
print("Mikrofon, offlayn tarjima va rasmdagi matn ulandi")

# 49. Xabardan eslatma
ca = J/"ui/ChatActivity.java"
edit(ca, r'([ \t]*)options\.add\(OPTION_PICOGRAM_FORWARD\);\n[ \t]*icons\.add\(R\.drawable\.msg_forward\);\n', r"""\g<0>\1if (selectedObject != null && !selectedObject.messageOwner.noforwards && !getMessagesController().isChatNoForwards(currentChat)) {
\1    items.add("Eslatma yaratish");
\1    options.add(987);
\1    icons.add(R.drawable.msg_calendar2);
\1}
""", True)
edit(ca, r"([ \t]*)case OPTION_PICOGRAM_FORWARD:\n", r"""\1case 987: {
\1    org.picogram.messenger.PicogramExtras.remind(ChatActivity.this, selectedObject);
\1    break;
\1}
\g<0>""", True)

# 50. Katta guruh yoki katta faylni yuborishdan oldin tasdiqlash
edit(J/"messenger/SendMessagesHelper.java", r"(public void sendMessage\(SendMessageParams (\w+)\) \{\n)", r"""\1        if (org.picogram.messenger.PicogramExtras.hold(currentAccount, \2)) return;
""", True)
print("Eslatma va yuborish tasdig'i ulandi")

# Reels bot kartochkasi chatlar ro'yxatida
shutil.copy2("picogram/PicogramReelsCard.java", J/"messenger/PicogramReelsCard.java")
edit(J/"ui/DialogsActivity.java", r"(\n    public void onResume\(\) \{\s*\n\s*super\.onResume\(\);\n)", r"""\1        if (initialDialogsType == DIALOGS_TYPE_DEFAULT && !onlySelect) {
            org.telegram.messenger.PicogramReelsCard.attach(this, fragmentView);
            org.telegram.messenger.PicogramStickers.install(currentAccount);
        }
""", True)
(M/"res/values/picogram_reels.xml").write_text(Path("picogram/res/values/picogram_reels.xml").read_text())
shutil.copy2("picogram/PicogramStickers.java", J/"messenger/PicogramStickers.java")

# Universal APK hajmi kichik bo'lishi uchun native kutubxonalar siqiladi (o'rnatishda ochiladi)
with open(R/"TMessagesProj_App/build.gradle", "a", encoding="utf-8") as f:
    f.write("\nandroid { packaging { jniLibs { useLegacyPackaging = true } } }\n")
