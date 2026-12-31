package com.github.biphqq3j.gara_sms;

import android.view.Window;
import android.content.Context;
import android.text.TextUtils;

import java.lang.reflect.Method;

/** Optional handset softkey guide. No dependency on vendor classes at load time. */
final class NativeKeys {
    static final String APP_KEYS = "app_keys";
    private NativeKeys() {}

    private static Object guide(Window window) throws ReflectiveOperationException {
        try {
            Object api = Window.class.getMethod("getSoftkeyGuide").invoke(window);
            if (api != null) return api;
        } catch (NoSuchMethodException ignored) { /* Carrier wrapper may exist on other handsets. */ }
        Class<?> type = Class.forName("com.nextfp.android.util.NfpSoftkeyGuide");
        return type.getMethod("getSoftkeyGuide", Window.class).invoke(null, window);
    }

    static boolean show(Window window, String center, String[] corners) {
        if (window == null || corners.length != 4) return false;
        Object api = null;
        try {
            api = guide(window);
            if (api == null) return false;
            Class<?> type = api.getClass();
            if (Desk.prefs(window.getContext()).getBoolean(APP_KEYS, false)) {
                type.getMethod("hide").invoke(api);
                return false;
            }
            Method set = type.getMethod("setText", int.class, CharSequence.class);
            Method enable = type.getMethod("setEnabled", int.class, boolean.class);
            Method get = type.getMethod("getText", int.class);
            String[] slots = new String[5];
            slots[0] = center;
            Context c = window.getContext();
            for (int i = 0; i < 4; i++) {
                int position = CornerKeys.position(c, android.view.KeyEvent.KEYCODE_F1+i);
                slots[i+1] = corners[position < 0 ? i : position];
            }
            for (int i = 0; i < slots.length; i++) {
                set.invoke(api, i, slots[i]);
                enable.invoke(api, i, !slots[i].isEmpty());
            }
            type.getMethod("show").invoke(api);
            type.getMethod("invalidate").invoke(api);
            Method enabled = type.getMethod("getEnabled", int.class);
            for (int i = 0; i < slots.length; i++) {
                if (!slots[i].isEmpty() && (!TextUtils.equals(slots[i], (CharSequence)get.invoke(api,i))
                        || !Boolean.TRUE.equals(enabled.invoke(api,i)))) {
                    type.getMethod("hide").invoke(api);
                    return false;
                }
            }
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException unsupported) {
            if (api != null) {
                try { api.getClass().getMethod("hide").invoke(api); }
                catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) { }
            }
            return false;
        }
    }
}
