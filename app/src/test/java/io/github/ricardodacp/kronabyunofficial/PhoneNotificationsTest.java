package io.github.ricardodacp.kronabyunofficial;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PhoneNotificationsTest {
    @Test
    public void textFilterMatchesLiterallyInTheTitleOrBodyForItsOwnApp() {
        PhoneNotifications.Rule rule = new PhoneNotifications.Rule("com.example.chat", "  [hëllo]  ", 3);
        assertTrue(rule.matches(new PhoneNotifications.Packet("com.example.chat", "Hello [HËLLO]", "Hëllo")));
        assertTrue(rule.matches(new PhoneNotifications.Packet("com.example.chat", "Hëllo", "[Hëllo] arrived")));
        assertFalse(rule.matches(new PhoneNotifications.Packet("com.example.chat", "Hëllo", "Hëllo")));
        assertFalse(rule.matches(new PhoneNotifications.Packet("com.example.other", "[Hëllo]", "[Hëllo]")));
    }

    @Test
    public void blankFilterAcceptsAnAppNotificationWithoutText() {
        PhoneNotifications.Rule rule = new PhoneNotifications.Rule("com.example.chat", "", 1);
        assertTrue(rule.matches(new PhoneNotifications.Packet("com.example.chat", null, null)));
        assertFalse(rule.matches(new PhoneNotifications.Packet("com.example.other", null, null)));
    }

    @Test
    public void ruleRequiresAPackageAndASupportedPulseCount() {
        assertThrows(IllegalArgumentException.class, () -> new PhoneNotifications.Rule(" ", "", 1));
        assertThrows(IllegalArgumentException.class, () -> new PhoneNotifications.Rule("com.example.chat", "", 0));
        assertThrows(IllegalArgumentException.class, () -> new PhoneNotifications.Rule("com.example.chat", "", 10));
    }

    @Test
    public void diagnosticStringsExcludeNotificationContentAndTheRulePattern() {
        var packet = new PhoneNotifications.Packet("com.example.chat", "private title", "private body");
        var rule = new PhoneNotifications.Rule("com.example.chat", "private keyword", 1);
        assertFalse(packet.toString().contains("private"));
        assertFalse(rule.toString().contains("private"));
    }
}
