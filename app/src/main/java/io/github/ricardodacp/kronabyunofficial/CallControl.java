package io.github.ricardodacp.kronabyunofficial;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.telecom.TelecomManager;
import android.telephony.SmsManager;
import android.telephony.TelephonyManager;

/**
 * «Recusar chamada»: ends the call that is ringing, never one in progress (with a call waiting, ending would hang up
 * the call in progress), and optionally sends the caller a short message. The caller's number is known only from
 * Android's phone-state broadcast while the phone rings; it is kept in memory and never stored.
 */
final class CallControl {
    private CallControl() { }

    static String[] permissions(boolean withMessage) {
        return withMessage
                ? new String[]{Manifest.permission.ANSWER_PHONE_CALLS, Manifest.permission.READ_PHONE_STATE,
                        Manifest.permission.READ_CALL_LOG, Manifest.permission.SEND_SMS}
                : new String[]{Manifest.permission.ANSWER_PHONE_CALLS, Manifest.permission.READ_PHONE_STATE};
    }

    /**
     * Whether a call rings and no other call is in progress. Android only switches the audio to ringtone mode when
     * the ringer is audible: with the phone on vibrate or silent (or while the Pixel screens the call) the mode stays
     * normal although the call rings, so the call state decides when it may be read. A call waiting also counts as
     * ringing there; the audio mode of the call in progress tells it apart.
     */
    @SuppressWarnings("deprecation")
    static boolean ringingAlone(Context context, AudioManager audio) {
        int mode = audio.getMode();
        if (inCall(mode)) return false;
        if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) {
            TelephonyManager telephony = context.getSystemService(TelephonyManager.class);
            try {
                if (telephony != null) return telephony.getCallState() == TelephonyManager.CALL_STATE_RINGING;
            } catch (SecurityException revoked) {
                // Falls back to the audio mode below.
            }
        }
        return mode == AudioManager.MODE_RINGTONE;
    }

    @android.annotation.SuppressLint("InlinedApi") // Older Android never reports the redirect modes.
    static boolean inCall(int mode) {
        return mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION
                || mode == AudioManager.MODE_CALL_REDIRECT || mode == AudioManager.MODE_COMMUNICATION_REDIRECT;
    }

    /** {@code caller}: the ringing number when known, or null. */
    @SuppressWarnings("deprecation")
    static String decline(Context context, String message, String caller) {
        if (context.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) != PackageManager.PERMISSION_GRANTED) {
            return Text.get(R.string.call_need_permission);
        }
        AudioManager audio = context.getSystemService(AudioManager.class);
        // Ringing with no call in progress; a call waiting rings in MODE_IN_CALL and is left alone.
        if (audio == null || !ringingAlone(context, audio)) return Text.get(R.string.call_none_ringing);
        TelecomManager telecom = context.getSystemService(TelecomManager.class);
        if (telecom == null || !telecom.endCall()) return Text.get(R.string.call_end_refused);
        String text = message == null ? "" : message.trim();
        if (text.isEmpty()) return Text.get(R.string.call_declined);
        if (caller == null || caller.isBlank()) return Text.get(R.string.call_declined_hidden);
        if (context.checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            return Text.get(R.string.call_declined_no_sms_permission);
        }
        SmsManager sms = context.getSystemService(SmsManager.class);
        if (sms == null) return Text.get(R.string.call_declined_no_sms);
        sms.sendMultipartTextMessage(caller, null, sms.divideMessage(text), null, null);
        return Text.get(R.string.call_declined_sent);
    }
}
