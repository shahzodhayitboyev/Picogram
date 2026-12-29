package org.telegram.messenger;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.SystemClock;
import android.widget.Toast;

import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

import java.io.File;

/** Picogram qo'shimcha funksiyalari. */
public class PicogramTools {

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("picogram_tools", Context.MODE_PRIVATE);
    }

    private static boolean on(String key) {
        return prefs().getBoolean(key, false);
    }

    private static void put(String key, boolean value) {
        prefs().edit().putBoolean(key, value).apply();
    }

    public static boolean fingerprintEnabled() {
        return on("finger");
    }

    public static boolean dataSaver() {
        return on("saver");
    }

    private static void toast(String text) {
        Toast.makeText(ApplicationLoader.applicationContext, text, Toast.LENGTH_LONG).show();
    }

    private static String state(String key) {
        return on(key) ? "yoqilgan" : "o'chiq";
    }

    public static void open(BaseFragment fragment) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) return;
        CharSequence[] items = {
                "Barmoq izi bilan ochish: " + state("finger"),
                "Yuztuban qo'yganda qulflash: " + state("flip"),
                "Keshni tozalash",
                "Trafik tejash: " + state("saver"),
                "Shrift: " + PicogramFonts.NAMES[PicogramFonts.selected()],
                "Profil rangi: " + PicogramColors.NAMES[PicogramColors.selected()],
                "Yashirin chat qo'ng'iroq bildirishnomasi: " + (HiddenChats.callsMuted() ? "o'chiq" : "yoqilgan"),
                "Yashirin chat istoriya bildirishnomasi: " + (HiddenChats.storiesMuted() ? "o'chiq" : "yoqilgan"),
                "Ovozni matnga o'girish tili: " + org.picogram.messenger.GoogleVoiceTranscriber.language(),
                "Ovoz modeli: " + org.picogram.messenger.WhisperModels.currentName()
        };
        AlertDialog.Builder b = new AlertDialog.Builder(activity);
        b.setTitle("Picogram funksiyalari");
        b.setItems(items, (dialog, picked) -> AndroidUtilities.runOnUIThread(() -> {
            int which = picked + 1;
            if (which == 1) {
                if (on("finger")) {
                    put("finger", false);
                    toast("Barmoq izi o'chirildi");
                } else if (!HiddenChats.canUseFingerprint()) {
                    toast("Avval telefon sozlamalarida barmoq izini qo'shing");
                } else {
                    HiddenChats.withPin(fragment, () -> {
                        put("finger", true);
                        toast("Barmoq izi yoqildi");
                    });
                }
            } else if (which == 2) {
                put("flip", !on("flip"));
                if (!on("flip")) {
                    stopFlip();
                    toast("O'chirildi");
                } else {
                    startFlip(lockAction);
                    toast(SharedConfig.passcodeHash.length() > 0
                            ? "Yoqildi: yuztuban qo'ysangiz ilova qulflanadi"
                            : "Yoqildi: ilova yig'iladi. Qulflanishi uchun Maxfiylik bo'limida parol o'rnating");
                }
            } else if (which == 3) {
                askClearCache(fragment);
            } else if (which == 5) {
                chooseFont(fragment);
            } else if (which == 6) {
                chooseColor(fragment);
            } else if (which == 7) {
                toggleHidden(fragment, HiddenChats.callsMuted(), HiddenChats::setCallsMuted);
            } else if (which == 9) {
                if (org.picogram.messenger.PicogramGate.premium()) {
                    org.picogram.messenger.GoogleVoiceTranscriber.pickLanguage(fragment, null);
                } else {
                    org.picogram.messenger.PicogramGate.openPremium();
                }
            } else if (which == 10) {
                if (org.picogram.messenger.PicogramGate.premium()) {
                    org.picogram.messenger.WhisperModels.change();
                } else {
                    org.picogram.messenger.PicogramGate.openPremium();
                }
            } else if (which == 8) {
                toggleHidden(fragment, HiddenChats.storiesMuted(), HiddenChats::setStoriesMuted);
            } else {
                put("saver", !on("saver"));
                toast(on("saver") ? "Yoqildi: media avtomatik yuklanmaydi" : "O'chirildi");
            }
        }, 200));
        fragment.showDialog(b.create());
    }

    /** Telegram ID bo'yicha foydalanuvchini qurilma xotirasidan qidiradi. */
    public static void searchById(BaseFragment fragment) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) return;
        android.widget.EditText input = new android.widget.EditText(activity);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setHint("Masalan: 123456789");
        input.setTextColor(org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_dialogTextBlack));
        input.setHintTextColor(org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_dialogTextHint));
        android.widget.FrameLayout box = new android.widget.FrameLayout(activity);
        box.setPadding(AndroidUtilities.dp(24), 0, AndroidUtilities.dp(24), 0);
        box.addView(input);
        AlertDialog.Builder b = new AlertDialog.Builder(activity);
        b.setTitle("ID bo'yicha qidirish");
        b.setView(box);
        b.setPositiveButton("Qidirish", (dialog, which) -> {
            long id;
            try {
                id = Long.parseLong(input.getText().toString().trim());
            } catch (NumberFormatException e) {
                toast("ID faqat raqamlardan iborat bo'ladi");
                return;
            }
            findUser(fragment, id);
        });
        b.setNegativeButton("Bekor qilish", null);
        fragment.showDialog(b.create());
    }

    private static void findUser(BaseFragment fragment, long id) {
        int account = fragment.getCurrentAccount();
        if (MessagesController.getInstance(account).getUser(id) != null) {
            openProfile(fragment, id);
            return;
        }
        MessagesStorage storage = MessagesStorage.getInstance(account);
        storage.getStorageQueue().postRunnable(() -> {
            org.telegram.tgnet.TLRPC.User user = storage.getUser(id);
            AndroidUtilities.runOnUIThread(() -> {
                if (user == null) {
                    toast("Topilmadi. Faqat kontaktlar, chatlar va guruhlarda uchragan odamlar topiladi");
                    return;
                }
                MessagesController.getInstance(account).putUser(user, true);
                openProfile(fragment, id);
            });
        });
    }

    private static void openProfile(BaseFragment fragment, long id) {
        android.os.Bundle args = new android.os.Bundle();
        args.putLong("user_id", id);
        fragment.presentFragment(new org.telegram.ui.ProfileActivity(args));
    }

    private interface Setter {
        void set(boolean muted);
    }

    /** Bildirishnomani qayta yoqish uchun PIN so'raladi. */
    private static void toggleHidden(BaseFragment fragment, boolean muted, Setter setter) {
        Runnable apply = () -> {
            setter.set(!muted);
            toast(muted ? "Bildirishnoma yoqildi" : "Bildirishnoma o'chirildi");
        };
        if (muted && HiddenChats.hasPin()) HiddenChats.withPin(fragment, apply);
        else apply.run();
    }

    private static void chooseColor(BaseFragment fragment) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) return;
        AlertDialog.Builder b = new AlertDialog.Builder(activity);
        b.setTitle("Profil rangi (Picogram foydalanuvchilariga ko'rinadi)");
        b.setItems(PicogramColors.NAMES, (dialog, which) -> {
            if (which >= PicogramColors.FIRST_PREMIUM
                    && !PicogramPremium.isActive(UserConfig.getInstance(fragment.getCurrentAccount()).getClientUserId())) {
                fragment.presentFragment(new org.telegram.ui.PicogramPremiumActivity());
                return;
            }
            PicogramColors.save(which);
            NotificationCenter.getInstance(UserConfig.selectedAccount).postNotificationName(NotificationCenter.updateInterfaces, 0);
        });
        fragment.showDialog(b.create());
    }

    private static void chooseFont(BaseFragment fragment) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) return;
        AlertDialog.Builder b = new AlertDialog.Builder(activity);
        b.setTitle("Shrift (ilova qayta ochiladi)");
        b.setItems(PicogramFonts.NAMES, (dialog, which) -> {
            PicogramFonts.save(which);
            Context context = ApplicationLoader.applicationContext;
            Intent intent = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                context.startActivity(intent);
            }
            System.exit(0);
        });
        fragment.showDialog(b.create());
    }

    private static void askClearCache(BaseFragment fragment) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) return;
        Utilities.globalQueue.postRunnable(() -> {
            File dir = FileLoader.checkDirectory(FileLoader.MEDIA_DIR_CACHE);
            if (dir == null) return;
            long size = Utilities.getDirSize(dir.getAbsolutePath(), 0, false);
            AndroidUtilities.runOnUIThread(() -> {
                if (fragment.getParentActivity() == null) return;
                AlertDialog.Builder b = new AlertDialog.Builder(fragment.getParentActivity());
                b.setTitle("Keshni tozalash");
                b.setMessage("Kesh hajmi: " + AndroidUtilities.formatFileSize(size) + ". Xabarlar o'chmaydi.");
                b.setPositiveButton("Tozalash", (dialog, which) -> Utilities.globalQueue.postRunnable(() -> {
                    Utilities.clearDir(dir.getAbsolutePath(), 0, Long.MAX_VALUE, false);
                    long left = Utilities.getDirSize(dir.getAbsolutePath(), 0, false);
                    AndroidUtilities.runOnUIThread(() -> {
                        ImageLoader.getInstance().clearMemory();
                        toast("Bo'shatildi: " + AndroidUtilities.formatFileSize(Math.max(0, size - left)));
                    });
                }));
                b.setNegativeButton("Bekor qilish", null);
                fragment.showDialog(b.create());
            });
        });
    }

    // --- Yuztuban qo'yganda qulflash ---

    private static Runnable lockAction;
    private static boolean listening;
    private static long downSince;
    private static boolean fired;

    private static final SensorEventListener listener = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent event) {
            float x = event.values[0], y = event.values[1], z = event.values[2];
            if (z < -8.5f && Math.abs(x) < 3 && Math.abs(y) < 3) {
                long now = SystemClock.elapsedRealtime();
                if (downSince == 0) downSince = now;
                if (!fired && now - downSince > 700 && lockAction != null) {
                    fired = true;
                    lockAction.run();
                }
            } else if (z > -5) {
                downSince = 0;
                fired = false;
            }
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }
    };

    private static SensorManager sensors() {
        return (SensorManager) ApplicationLoader.applicationContext.getSystemService(Context.SENSOR_SERVICE);
    }

    public static void startFlip(Runnable action) {
        lockAction = action;
        if (listening || !on("flip")) return;
        Sensor sensor = sensors().getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (sensor == null) return;
        downSince = 0;
        fired = false;
        listening = sensors().registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL);
    }

    public static void stopFlip() {
        if (!listening) return;
        sensors().unregisterListener(listener);
        listening = false;
    }
}
