package io.github.ricardodacp.kronabyunofficial;

import static org.junit.Assert.*;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.Test;

public class DiagnosticReportTest {
    @Test public void bluetoothAddressesAreHidden() {
        assertEquals("Connecting to XX:XX:XX:XX:XX:XX now",
                DiagnosticReport.redact("Connecting to EE:DB:C4:8B:9E:A4 now"));
        assertEquals("cell_at_XX:XX:XX:XX:XX:XX=22", DiagnosticReport.redact("cell_at_ee:db:c4:8b:9e:a4=22"));
    }

    @Test public void timesAndFirmwareVersionsAreKept() {
        String line = "12-08 14:06:26.862 D/ChronabyLink( 1435): Reply status_buildinfo: {87=20180515.01, 83=15 May 16:03:18}";
        assertEquals(line, DiagnosticReport.redact(line));
    }

    @Test public void tailKeepsTheMostRecentLines() {
        List<String> lines = IntStream.range(0, 10).mapToObj(String::valueOf).collect(Collectors.toList());
        assertEquals(List.of("7", "8", "9"), DiagnosticReport.tail(lines, 3));
        assertEquals(List.of("0", "1"), DiagnosticReport.tail(List.of("0", "1"), 3));
    }

    @Test public void reportListsDetailsAndRedactedLog() {
        var details = new DiagnosticReport.Details("0.12.5", "16 (API 36)", "Google Pixel 9 Pro", "A1000-1610",
                "Kronaby Nord", null, true, 42, "pt-PT");
        String report = DiagnosticReport.format(details, List.of("State: connected to AA:BB:CC:DD:EE:FF"));
        assertTrue(report.contains("App version: 0.12.5\n"));
        assertTrue(report.contains("Watch family: Kronaby Nord\n"));
        assertTrue(report.contains("Firmware: unknown\n"));
        assertTrue(report.contains("Connected: yes, 42 commands listed\n"));
        assertTrue(report.contains("Recent log (1 lines, Bluetooth addresses hidden):\nState: connected to XX:XX:XX:XX:XX:XX\n"));
        assertFalse(report.contains("AA:BB"));
    }
}
