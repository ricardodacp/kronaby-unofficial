package pt.ricardo.pulsowatch;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.telecom.TelecomManager;
import android.telephony.SmsManager;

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
                : new String[]{Manifest.permission.ANSWER_PHONE_CALLS};
    }

    /** {@code caller}: the ringing number when known, or null. */
    @SuppressWarnings("deprecation")
    static String decline(Context context, String message, String caller) {
        if (context.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) != PackageManager.PERMISSION_GRANTED) {
            return "Dá ao Kronaby a permissão de atender e terminar chamadas";
        }
        AudioManager audio = context.getSystemService(AudioManager.class);
        // Ringing with no call in progress; a call waiting rings in MODE_IN_CALL and is left alone.
        if (audio == null || audio.getMode() != AudioManager.MODE_RINGTONE) return "Nenhuma chamada a tocar";
        TelecomManager telecom = context.getSystemService(TelecomManager.class);
        if (telecom == null || !telecom.endCall()) return "O Android não deixou terminar a chamada";
        String text = message == null ? "" : message.trim();
        if (text.isEmpty()) return "Chamada recusada";
        if (caller == null || caller.isBlank()) return "Chamada recusada; número escondido, sem mensagem";
        if (context.checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            return "Chamada recusada; falta a permissão de enviar SMS";
        }
        SmsManager sms = context.getSystemService(SmsManager.class);
        if (sms == null) return "Chamada recusada; este telemóvel não envia SMS";
        sms.sendMultipartTextMessage(caller, null, sms.divideMessage(text), null, null);
        return "Chamada recusada e mensagem enviada";
    }
}
