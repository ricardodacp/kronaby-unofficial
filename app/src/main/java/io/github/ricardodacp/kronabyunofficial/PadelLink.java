package io.github.ricardodacp.kronabyunofficial;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;

/**
 * Talks to the padel scorer app (pt.padel.marcador) the way it already listens to watches: a broadcast
 * "pt.padel.marcador.RELOGIO<n>" with a button number. The scorer learns which number means which action in
 * its "add device" wizard. The score comes back through the scorer's "score on the watch" notification.
 */
final class PadelLink {
    static final String PACKAGE = "pt.padel.marcador";
    static final String ACTION_PREFIX = "pt.padel.marcador.RELOGIO";

    private PadelLink() { }

    /** Button numbers as a Gadgetbridge watch sends them: 1 press, 2 presses, long press. */
    static int buttonId(String command) {
        return switch (command) {
            case "ponto" -> 1;
            case "adversario" -> 2;
            case "desfazer" -> 0;
            default -> -1;
        };
    }

    static boolean installed(Context context) {
        try {
            context.getPackageManager().getApplicationInfo(PACKAGE, 0);
            return true;
        } catch (PackageManager.NameNotFoundException missing) {
            return false;
        }
    }

    /** Sends one press to the scorer; slot 1–4 tells this watch apart from other devices there. */
    static boolean send(Context context, String command, int slot) {
        int id = buttonId(command);
        if (id < 0 || slot < 1 || slot > 4 || !installed(context)) return false;
        context.sendBroadcast(new Intent(ACTION_PREFIX + slot).setPackage(PACKAGE).putExtra("button_id", id));
        return true;
    }

    /** The scorer's notification: title "Nós 15 - 30 Eles", text "Jogos 2-1 | Sets 6-4". */
    static PadelScore score(PhoneNotifications.Packet packet) {
        if (packet == null || !PACKAGE.equals(packet.packageName())) return null;
        return PadelScore.parse(packet.title() + "\n" + packet.text());
    }
}
