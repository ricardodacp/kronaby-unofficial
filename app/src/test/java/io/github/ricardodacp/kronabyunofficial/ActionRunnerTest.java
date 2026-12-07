package io.github.ricardodacp.kronabyunofficial;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.SocketTimeoutException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import org.junit.Test;

public final class ActionRunnerTest {
    @Test public void detectsExplicitRejectionInChunkedReply() throws Exception {
        try (ServerSocket listener = loopbackServer()) {
            FutureTask<String> seen = serve(listener, socket -> {
                var in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
                String request = in.readLine();
                while (!in.readLine().isEmpty()) { }
                byte[] body = "Ponto não marcado: jogo parado" /* the padel scorer replies in Portuguese */.getBytes(StandardCharsets.UTF_8);
                var out = socket.getOutputStream();
                out.write(("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n" + Integer.toHexString(body.length) + "\r\n").getBytes(StandardCharsets.US_ASCII));
                out.write(body);
                out.write("\r\n0\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                return request;
            });
            String result = ActionRunner.runNetwork("http", address(listener) + "/?button=1%20A");
            assertTrue(result, result.startsWith("Ponto não marcado"));
            assertEquals("GET /?button=1%20A HTTP/1.1", seen.get(5, TimeUnit.SECONDS));
        }
    }

    @Test public void transmitsJsonAndAuthorization() throws Exception {
        try (ServerSocket listener = loopbackServer()) {
            FutureTask<String> seen = serve(listener, socket -> {
                var in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                String request = in.readLine();
                String authorization = "";
                int length = 0;
                for (String line; !(line = in.readLine()).isEmpty();) {
                    if (line.startsWith("Authorization:")) authorization = line;
                    if (line.startsWith("Content-Length:")) length = Integer.parseInt(line.substring(15).strip());
                }
                char[] body = new char[length];
                int read = 0;
                while (read < length) {
                    int count = in.read(body, read, length - read);
                    assertTrue("Unexpected end of request body", count > 0);
                    read += count;
                }
                socket.getOutputStream().write("HTTP/1.1 204 No Content\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                return request + "\n" + authorization + "\n" + new String(body);
            });
            ActionRunner.runNetwork("home", address(listener) + "/api/services/light/toggle\nmy-test-token\n{\"entity_id\":\"light.example\"}");
            assertEquals("POST /api/services/light/toggle HTTP/1.1\nAuthorization: Bearer my-test-token\n{\"entity_id\":\"light.example\"}", seen.get(5, TimeUnit.SECONDS));
        }
    }

    @Test public void doesNotFollowRedirects() throws Exception {
        try (ServerSocket listener = loopbackServer()) {
            FutureTask<String> seen = serve(listener, socket -> {
                var in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
                in.readLine();
                while (!in.readLine().isEmpty()) { }
                socket.getOutputStream().write(("HTTP/1.1 302 Found\r\nLocation: " + address(listener) + "/again\r\nContent-Length: 0\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                return null;
            });
            assertTrue(ActionRunner.runNetwork("http", address(listener)).contains("302"));
            seen.get(5, TimeUnit.SECONDS);
            listener.setSoTimeout(200);
            assertNoSecondConnection(listener);
        }
    }

    @Test public void doesNotRetryAfterDisconnect() throws Exception {
        try (ServerSocket listener = loopbackServer()) {
            FutureTask<Void> first = serve(listener, socket -> {
                var in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
                while (!in.readLine().isEmpty()) { }
                return null;
            });
            try {
                ActionRunner.runNetwork("http", address(listener));
                fail("Unexpected successful HTTP response");
            } catch (java.io.IOException expected) { }
            first.get(5, TimeUnit.SECONDS);
            listener.setSoTimeout(200);
            assertNoSecondConnection(listener);
        }
    }

    @Test public void rejectsPublicCleartext() throws Exception {
        try {
            ActionRunner.runNetwork("http", "http://203.0.113.1/");
            fail("Public cleartext endpoint was accepted");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("HTTPS"));
        }
    }

    @Test public void mqttAcknowledgesOnePublish() throws Exception {
        try (ServerSocket listener = loopbackServer()) {
            FutureTask<String> seen = serve(listener, socket -> {
                var in = new DataInputStream(socket.getInputStream());
                var out = socket.getOutputStream();
                assertEquals(0x10, in.readUnsignedByte());
                int length = in.readUnsignedByte();
                assertTrue(length < 128);
                byte[] connect = in.readNBytes(length);
                assertEquals("MQTT", new String(connect, 2, 4, StandardCharsets.US_ASCII));
                assertEquals(4, connect[6]);
                assertEquals(2, connect[7]);
                out.write(new byte[]{0x20, 2, 0, 0});
                assertEquals(0x32, in.readUnsignedByte());
                int size = in.readUnsignedByte();
                String topic = new String(in.readNBytes(in.readUnsignedShort()), StandardCharsets.UTF_8);
                assertEquals(1, in.readUnsignedShort());
                String payload = new String(in.readNBytes(size - topic.getBytes(StandardCharsets.UTF_8).length - 4), StandardCharsets.UTF_8);
                out.write(new byte[]{0x40, 2, 0, 1});
                assertEquals(0xe000, in.readUnsignedShort());
                return topic + "\n" + payload;
            });
            ActionRunner.runNetwork("mqtt", "mqtt://127.0.0.1:" + listener.getLocalPort() + "/watch/button\npulse");
            assertEquals("watch/button\npulse", seen.get(5, TimeUnit.SECONDS));
        }
    }

    private static ServerSocket loopbackServer() throws Exception {
        return new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
    }

    private static void assertNoSecondConnection(ServerSocket listener) throws Exception {
        try (Socket duplicate = listener.accept()) {
            fail("HTTP request was repeated from " + duplicate.getRemoteSocketAddress());
        } catch (SocketTimeoutException expected) { }
    }

    private static String address(ServerSocket listener) {
        return "http://127.0.0.1:" + listener.getLocalPort();
    }

    private static <T> FutureTask<T> serve(ServerSocket listener, Responder<T> responder) {
        FutureTask<T> future = new FutureTask<>(() -> {
            try (Socket socket = listener.accept()) {
                socket.setSoTimeout(5000);
                return responder.respond(socket);
            }
        });
        Thread thread = new Thread(future);
        thread.setDaemon(true);
        thread.start();
        return future;
    }

    private interface Responder<T> {
        T respond(Socket socket) throws Exception;
    }
}
