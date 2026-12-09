package com.middleware.platform.citizenid.notify;

import java.util.Locale;
import java.util.Set;

/**
 * What the phone shows. The server sends localization keys, never text: the app holds
 * the Arabic and English strings ({@code yid_push_<type>_title} / {@code _body}), so a
 * notification on a locked screen never shows a provider, an amount or a name.
 */
final class PushContent {

    /** Security notices: shown even when the app is closed, and kept longer by the push service. */
    static final Set<String> NOTICES = Set.of("DEVICE_CHANGE_STARTED", "DEVICE_REPLACED");

    static String titleKey(String type) {
        return "yid_push_" + type.toLowerCase(Locale.ROOT) + "_title";
    }

    static String bodyKey(String type) {
        return "yid_push_" + type.toLowerCase(Locale.ROOT) + "_body";
    }

    private PushContent() {}
}
