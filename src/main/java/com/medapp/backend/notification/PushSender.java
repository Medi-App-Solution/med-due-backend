package com.medapp.backend.notification;

import java.util.Map;

/** Sends one push message to one device. */
interface PushSender {

    enum Result {
        DELIVERED,
        /** The token is dead and must be deleted. */
        UNREGISTERED,
        FAILED
    }

    /**
     * A push message.
     *
     * @param tag a newer message with the same tag replaces the older one on the device
     */
    record Message(String title, String body, String tag, Map<String, String> data) {}

    /** False when no credentials are configured. */
    boolean isEnabled();

    Result send(String deviceToken, Message message);
}
