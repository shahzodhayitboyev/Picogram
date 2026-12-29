package org.picogram.messenger;

/** whisper.cpp JNI (picogram/whisper/jni.cpp). */
public class Whisper {
    private static boolean loaded;

    static synchronized void load() {
        if (!loaded) {
            System.loadLibrary("picowhisper");
            loaded = true;
        }
    }

    static native byte[] run(String model, float[] samples, String language, int threads);
}
