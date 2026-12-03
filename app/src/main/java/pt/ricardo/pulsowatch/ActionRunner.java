package pt.ricardo.pulsowatch;

import android.Manifest;
import android.app.ActivityManager;
import android.app.AutomaticZenRule;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.service.notification.Condition;
import android.view.KeyEvent;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

final class ActionRunner {
    static final String SLIDE_ACTION = "pt.ricardo.pulsowatch.SLIDE";
    private static final String CAMERA_CHANNEL = "watch_camera";
    private static final int CAMERA_NOTIFICATION = 8121;
    private static final int TIMEOUT_MS = 5000;
    private static final int MAX_PAYLOAD_BYTES = 64 * 1024;
    private static final int MAX_HTTP_LINE = 8192;
    private static final int MAX_RESPONSE_PREFIX = 512;

    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ThreadPoolExecutor network = new ThreadPoolExecutor(
            1, 1, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(16));
    private final AtomicReference<Socket> activeSocket = new AtomicReference<>();
    private final CameraManager cameras;
    private final Map<String, Boolean> torchModes = new HashMap<>();
    private final Runnable stopRing = this::stopRing;
    private volatile boolean closed;
    private Ringtone ringtone;
    private boolean torchRegistered;

    private final CameraManager.TorchCallback torchCallback = new CameraManager.TorchCallback() {
        @Override public void onTorchModeChanged(String cameraId, boolean enabled) {
            torchModes.put(cameraId, enabled);
        }

        @Override public void onTorchModeUnavailable(String cameraId) {
            torchModes.remove(cameraId);
        }
    };

    ActionRunner(Context context) {
        this.context = context.getApplicationContext();
        cameras = this.context.getSystemService(CameraManager.class);
        startTorchObservation();
    }

    private void startTorchObservation() {
        if (cameras == null || torchRegistered) return;
        try {
            cameras.registerTorchCallback(torchCallback, main);
            torchRegistered = true;
        } catch (RuntimeException ignored) {
            // Permission may be granted later, before the torch action first runs.
        }
    }

    void run(String type, String value, int button, int gesture, Consumer<String> done) {
        if (closed) return;
        String config = value == null ? "" : value;
        String action = type == null ? "" : type;
        switch (action) {
            case "http", "home", "mqtt", "ifttt" -> {
                try {
                    network.execute(() -> {
                        if (closed) return;
                        String result;
                        try {
                            result = runNetwork(action, config, socket -> {
                                activeSocket.set(socket);
                                if (closed) closeSocket(socket);
                            });
                        } catch (IllegalArgumentException ex) {
                            result = ex.getMessage();
                        } catch (SocketTimeoutException ex) {
                            result = "O destino não respondeu a tempo";
                        } catch (IOException | RuntimeException ex) {
                            result = "Não foi possível concluir o pedido";
                        } finally {
                            activeSocket.set(null);
                        }
                        finish(done, result);
                    });
                } catch (RejectedExecutionException ex) {
                    finish(done, "Há demasiados pedidos em espera");
                }
            }
            default -> main.post(() -> {
                if (closed) return;
                String result;
                try {
                    result = switch (action) {
                        case "", "none" -> null;
                        case "intent" -> broadcast(config, button, gesture);
                        case "media" -> media(config);
                        case "ring" -> ring();
                        case "dnd" -> doNotDisturb();
                        case "torch" -> torch();
                        case "camera" -> camera();
                        case "slide" -> slide(config, button, gesture);
                        default -> "Ação desconhecida";
                    };
                } catch (IllegalArgumentException ex) {
                    result = ex.getMessage();
                } catch (CameraAccessException ex) {
                    result = "A lanterna está indisponível";
                } catch (SecurityException ex) {
                    result = "O Android não concedeu a permissão necessária";
                } catch (RuntimeException ex) {
                    result = "Não foi possível executar a ação";
                }
                finish(done, result);
            });
        }
    }

    private void finish(Consumer<String> done, String result) {
        if (done == null || closed) return;
        if (Looper.myLooper() == main.getLooper()) {
            done.accept(result);
        } else {
            main.post(() -> {
                if (!closed) done.accept(result);
            });
        }
    }

    void close() {
        closed = true;
        network.shutdownNow();
        closeSocket(activeSocket.getAndSet(null));
        main.post(() -> {
            stopRing();
            if (torchRegistered) {
                cameras.unregisterTorchCallback(torchCallback);
                torchRegistered = false;
            }
        });
    }

    private static void closeSocket(Socket socket) {
        if (socket == null) return;
        try {
            socket.close();
        } catch (IOException ignored) { }
    }

    private String broadcast(String value, int button, int gesture) {
        String[] parts = value.trim().split("\\s+", 2);
        if (!parts[0].matches("[A-Za-z0-9_][A-Za-z0-9_.-]*")) {
            throw new IllegalArgumentException("Indique uma ação de broadcast Android");
        }
        Intent intent = watchBroadcast(parts[0], button, gesture);
        if (parts.length == 2) intent.setPackage(receivingPackage(parts[1]));
        context.sendBroadcast(intent);
        return "Broadcast enviado";
    }

    private String slide(String value, int button, int gesture) {
        String[] parts = value.trim().split("\\s+", 2);
        String direction = parts[0].toLowerCase(Locale.ROOT);
        if (parts.length != 2 || !(direction.equals("next") || direction.equals("previous"))) {
            throw new IllegalArgumentException("Indique next ou previous e o pacote da app recetora");
        }
        Intent intent = watchBroadcast(SLIDE_ACTION, button, gesture);
        intent.setPackage(receivingPackage(parts[1]));
        intent.putExtra("direction", direction);
        context.sendBroadcast(intent);
        return "Comando de apresentação enviado";
    }

    private static String receivingPackage(String value) {
        if (!value.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")) {
            throw new IllegalArgumentException("Indique um pacote Android válido");
        }
        return value;
    }

    private static Intent watchBroadcast(String action, int button, int gesture) {
        return new Intent(action).putExtra("button", button).putExtra("gesture", gesture);
    }

    private String media(String value) {
        int keycode = switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "", "toggle", "play_pause" -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
            case "next" -> KeyEvent.KEYCODE_MEDIA_NEXT;
            case "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS;
            case "play" -> KeyEvent.KEYCODE_MEDIA_PLAY;
            case "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE;
            default -> throw new IllegalArgumentException("Indique toggle, next ou previous");
        };
        AudioManager audio = context.getSystemService(AudioManager.class);
        long now = SystemClock.uptimeMillis();
        audio.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keycode, 0));
        audio.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, keycode, 0));
        return "Comando multimédia enviado";
    }

    private String ring() {
        if (ringtone != null) {
            stopRing();
            return "Toque interrompido";
        }
        Uri alarm = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        ringtone = RingtoneManager.getRingtone(context, alarm);
        if (ringtone == null) return "O telemóvel não tem um som de alarme disponível";
        ringtone.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        ringtone.setLooping(true);
        main.postDelayed(stopRing, 8000);
        ringtone.play();
        return "A tocar no telemóvel";
    }

    private void stopRing() {
        main.removeCallbacks(stopRing);
        if (ringtone == null) return;
        Ringtone current = ringtone;
        ringtone = null;
        current.stop();
    }

    private String doNotDisturb() {
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        if (!notifications.isNotificationPolicyAccessGranted()) {
            return "Autorize o acesso a Não incomodar nas definições do Android";
        }
        if (Build.VERSION.SDK_INT >= 35) return toggleWatchMode(notifications);
        boolean on = notifications.getCurrentInterruptionFilter() == NotificationManager.INTERRUPTION_FILTER_ALL;
        notifications.setInterruptionFilter(on
                ? NotificationManager.INTERRUPTION_FILTER_PRIORITY : NotificationManager.INTERRUPTION_FILTER_ALL);
        return on ? "Pedido para ativar Não incomodar" : "Pedido para desativar Não incomodar";
    }

    @android.annotation.TargetApi(35)
    private String toggleWatchMode(NotificationManager notifications) {
        Uri trigger = Condition.newId(context).appendPath("watch").build();
        String id = null;
        for (Map.Entry<String, AutomaticZenRule> entry : notifications.getAutomaticZenRules().entrySet()) {
            AutomaticZenRule rule = entry.getValue();
            if (!trigger.equals(rule.getConditionId())) continue;
            if (!rule.isEnabled()) return "Ative o modo da app nas definições de Não incomodar";
            id = entry.getKey();
            break;
        }
        if (id == null) {
            AutomaticZenRule.Builder rule = new AutomaticZenRule.Builder(context.getString(R.string.app_name), trigger)
                    .setEnabled(true)
                    .setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY);
            Intent launch = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
            if (launch != null) rule.setConfigurationActivity(launch.getComponent());
            id = notifications.addAutomaticZenRule(rule.build());
            if (id == null) return "Não foi possível criar o modo da app";
        }
        boolean on = notifications.getAutomaticZenRuleState(id) != Condition.STATE_TRUE;
        notifications.setAutomaticZenRuleState(id, new Condition(trigger, context.getString(R.string.app_name),
                on ? Condition.STATE_TRUE : Condition.STATE_FALSE));
        return on ? "Pedido para ativar o modo da app" : "Pedido para desativar o modo da app";
    }

    private String torch() throws CameraAccessException {
        if (cameras == null) return "O telemóvel não tem lanterna";
        if (context.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            return "Autorize o acesso à câmara para usar a lanterna";
        }
        startTorchObservation();
        String selected = null;
        for (String id : cameras.getCameraIdList()) {
            CameraCharacteristics properties = cameras.getCameraCharacteristics(id);
            if (!Boolean.TRUE.equals(properties.get(CameraCharacteristics.FLASH_INFO_AVAILABLE))) continue;
            if (selected == null) selected = id;
            if (Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK)
                    .equals(properties.get(CameraCharacteristics.LENS_FACING))) {
                selected = id;
                break;
            }
        }
        if (selected == null) return "O telemóvel não tem lanterna";
        boolean turnOn = !Boolean.TRUE.equals(torchModes.get(selected));
        cameras.setTorchMode(selected, turnOn);
        torchModes.put(selected, turnOn);
        return turnOn ? "Lanterna ligada" : "Lanterna desligada";
    }

    private String camera() {
        CameraShutter shutter = CameraShutter.active();
        if (shutter != null && CameraShutter.hasPixelCamera(context.getPackageManager())) {
            return shutter.takePhoto();
        }
        Intent capture = new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (capture.resolveActivity(context.getPackageManager()) == null) {
            return "Não foi encontrada uma app de câmara";
        }
        ActivityManager.RunningAppProcessInfo process = new ActivityManager.RunningAppProcessInfo();
        ActivityManager.getMyMemoryState(process);
        if (process.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND) {
            context.startActivity(capture);
            return "Câmara aberta";
        }
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        if (!notifications.areNotificationsEnabled()) {
            return "Autorize as notificações para abrir a câmara em segundo plano";
        }
        notifications.createNotificationChannel(new NotificationChannel(
                CAMERA_CHANNEL, "Acesso à câmara", NotificationManager.IMPORTANCE_HIGH));
        if (notifications.getNotificationChannel(CAMERA_CHANNEL).getImportance() == NotificationManager.IMPORTANCE_NONE) {
            return "Autorize as notificações do canal Acesso à câmara";
        }
        PendingIntent open = PendingIntent.getActivity(context, CAMERA_NOTIFICATION, capture,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification notification = new Notification.Builder(context, CAMERA_CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentTitle("Abrir câmara")
                .setContentText("Toque para abrir a câmara do telemóvel")
                .setContentIntent(open)
                .setAutoCancel(true)
                .build();
        notifications.notify(CAMERA_NOTIFICATION, notification);
        return "Toque na notificação para abrir a câmara";
    }

    static String runNetwork(String action, String config) throws IOException {
        return runNetwork(action, config, socket -> { });
    }

    private static String runNetwork(String action, String config, Consumer<Socket> onSocket) throws IOException {
        String[] lines = config.replace("\r\n", "\n").split("\n", 2);
        String first = lines[0].trim();
        String rest = lines.length == 2 ? lines[1] : "";
        return switch (action) {
            case "http" -> {
                String[] request = first.split("\\s+", 2);
                String method = request.length == 1 ? "GET" : request[0].toUpperCase(Locale.ROOT);
                String address = request.length == 1 ? request[0] : request[1];
                String auth = "";
                if (rest.regionMatches(true, 0, "Authorization:", 0, 14)) {
                    String[] body = rest.split("\n", 2);
                    auth = body[0].substring(14).trim();
                    rest = body.length == 2 ? body[1] : "";
                }
                yield sendHttp(method, endpoint(address), auth, rest, false, onSocket);
            }
            case "home" -> {
                URI endpoint = endpoint(first);
                if (endpoint.getPath() == null || !endpoint.getPath().matches("/api/services/[^/]+/[^/]+/?")) {
                    throw new IllegalArgumentException("Indique o URL completo do serviço Home Assistant");
                }
                String[] tokenAndBody = rest.split("\n", 2);
                String token = tokenAndBody[0].trim();
                if (token.isEmpty()) throw new IllegalArgumentException("Indique o token de acesso do Home Assistant");
                String body = tokenAndBody.length == 2 && !tokenAndBody[1].trim().isEmpty() ? tokenAndBody[1] : "{}";
                yield sendHttp("POST", endpoint, "Bearer " + token, body, false, onSocket);
            }
            case "ifttt" -> sendHttp("POST", endpoint(first), "", rest, true, onSocket);
            case "mqtt" -> publishMqtt(endpoint(first), rest, onSocket);
            default -> throw new IllegalArgumentException("Ação de rede desconhecida");
        };
    }

    private static URI endpoint(String value) {
        try {
            URI uri = URI.create(value);
            if (uri.getHost() != null && uri.getScheme() != null && uri.getRawFragment() == null
                    && uri.getPort() != 0 && uri.getPort() <= 65535) {
                return URI.create(uri.toASCIIString());
            }
        } catch (IllegalArgumentException ignored) { }
        throw new IllegalArgumentException("Indique um endereço válido");
    }

    private static String sendHttp(String method, URI url, String authorization, String body,
                                   boolean requireTls, Consumer<Socket> onSocket) throws IOException {
        boolean tls = "https".equalsIgnoreCase(url.getScheme());
        if (!tls && (requireTls || !"http".equalsIgnoreCase(url.getScheme()) || !localAddress(url.getHost()))) {
            throw new IllegalArgumentException("Use HTTPS para este destino");
        }
        if (url.getRawUserInfo() != null) {
            throw new IllegalArgumentException("Indique a autorização numa linha própria");
        }
        if (!method.matches("GET|HEAD|POST|PUT|PATCH|DELETE|OPTIONS")) {
            throw new IllegalArgumentException("Método HTTP inválido");
        }
        if (!authorization.chars().allMatch(c -> c >= 32 && c < 127)) {
            throw new IllegalArgumentException("Cabeçalho de autorização inválido");
        }
        byte[] payload = bytes(body);
        if (payload.length > 0 && (method.equals("GET") || method.equals("HEAD"))) {
            throw new IllegalArgumentException("Use POST, PUT ou PATCH para enviar JSON");
        }
        String path = url.getRawPath();
        if (path == null || path.isEmpty()) path = "/";
        if (url.getRawQuery() != null) path += "?" + url.getRawQuery();
        int port = url.getPort();
        String host = url.getHost() + (port == -1 ? "" : ":" + port);
        StringBuilder headers = new StringBuilder(method).append(' ').append(path).append(" HTTP/1.1\r\n")
                .append("Host: ").append(host).append("\r\nConnection: close\r\nAccept-Encoding: identity\r\n");
        if (!authorization.isEmpty()) headers.append("Authorization: ").append(authorization).append("\r\n");
        if (payload.length > 0 || method.matches("POST|PUT|PATCH")) {
            headers.append("Content-Type: application/json\r\nContent-Length: ").append(payload.length).append("\r\n");
        }
        headers.append("\r\n");
        try (Socket socket = connect(url.getHost(), port == -1 ? (tls ? 443 : 80) : port, tls, onSocket)) {
            OutputStream output = socket.getOutputStream();
            output.write(bytes(headers.toString()));
            output.write(payload);
            output.flush();
            InputStream input = new BufferedInputStream(socket.getInputStream());
            HttpResponse response = readHttpResponse(input);
            if (response.status / 100 == 1) {
                response = readHttpResponse(input);
            }
            if (!method.equals("HEAD") && response.status != 204 && response.status != 304) {
                String reply = new String(readHttpPrefix(input, response), StandardCharsets.UTF_8).trim();
                if (response.status / 100 == 2 && "127.0.0.1".equals(url.getHost()) && port == 8080
                        && path.matches("/c/[1-4]/(ponto|adversario|desfazer|resultado)") && !reply.isBlank()) {
                    return reply;
                }
                if (reply.startsWith("Ponto não marcado")) {
                    int end = reply.indexOf('\n');
                    if (end < 0) end = reply.length();
                    return reply.substring(0, Math.min(end, 180)).trim();
                }
                if (response.status / 100 == 2 && "127.0.0.1".equals(url.getHost()) && port == 8080
                        && path.equals("/resultado") && !reply.isBlank()) return reply;
            }
            return response.status / 100 == 2 ? "Pedido concluído" : "O destino respondeu com HTTP " + response.status;
        }
    }

    private static HttpResponse readHttpResponse(InputStream input) throws IOException {
        String[] statusLine = readLine(input).split(" ", 3);
        if (statusLine.length < 2 || !statusLine[0].matches("HTTP/1\\.[01]")
                || !statusLine[1].matches("[1-5][0-9]{2}")) {
            throw new IOException("Resposta HTTP inválida");
        }
        int status = Integer.parseInt(statusLine[1]);
        boolean chunked = false;
        long length = -1;
        for (int count = 0; count < 64; count++) {
            String header = readLine(input);
            if (header.isEmpty()) return new HttpResponse(status, length, chunked);
            int separator = header.indexOf(':');
            if (separator <= 0) throw new IOException("Cabeçalho HTTP inválido");
            String name = header.substring(0, separator).toLowerCase(Locale.ROOT);
            String value = header.substring(separator + 1).trim();
            if (name.equals("transfer-encoding")) {
                chunked = value.equalsIgnoreCase("chunked");
            } else if (name.equals("content-length")) {
                try {
                    length = Long.parseLong(value);
                    if (length < 0) throw new NumberFormatException();
                } catch (NumberFormatException ex) {
                    throw new IOException("Comprimento HTTP inválido");
                }
            }
        }
        throw new IOException("Demasiados cabeçalhos HTTP");
    }

    private static final class HttpResponse {
        final int status;
        final long length;
        final boolean chunked;

        HttpResponse(int status, long length, boolean chunked) {
            this.status = status;
            this.length = length;
            this.chunked = chunked;
        }
    }

    private static byte[] readHttpPrefix(InputStream input, HttpResponse response) throws IOException {
        if (!response.chunked) {
            int length = response.length < 0 ? MAX_RESPONSE_PREFIX : (int) Math.min(response.length, MAX_RESPONSE_PREFIX);
            return readPrefix(input, length);
        }
        ByteArrayOutputStream prefix = new ByteArrayOutputStream();
        while (prefix.size() < MAX_RESPONSE_PREFIX) {
            String size = readLine(input).split(";", 2)[0].trim();
            long chunk;
            try {
                chunk = Long.parseLong(size, 16);
                if (chunk < 0) throw new NumberFormatException();
            } catch (NumberFormatException ex) {
                throw new IOException("Bloco HTTP inválido");
            }
            if (chunk == 0) break;
            int wanted = (int) Math.min(MAX_RESPONSE_PREFIX - prefix.size(), chunk);
            byte[] data = readPrefix(input, wanted);
            if (data.length != wanted) throw new EOFException();
            prefix.write(data);
            if (prefix.size() < MAX_RESPONSE_PREFIX && !readLine(input).isEmpty()) {
                throw new IOException("Fim de bloco HTTP inválido");
            }
        }
        return prefix.toByteArray();
    }

    private static byte[] readPrefix(InputStream input, int limit) throws IOException {
        byte[] buffer = new byte[limit];
        int offset = 0;
        while (offset < limit) {
            int read = input.read(buffer, offset, limit - offset);
            if (read < 0) break;
            offset += read;
        }
        return offset == limit ? buffer : java.util.Arrays.copyOf(buffer, offset);
    }

    private static String readLine(InputStream input) throws IOException {
        ByteArrayOutputStream line = new ByteArrayOutputStream();
        for (int index = 0; index < MAX_HTTP_LINE; index++) {
            int next = input.read();
            if (next == -1) throw new EOFException();
            if (next == '\n') return new String(line.toByteArray(), StandardCharsets.US_ASCII).replaceFirst("\\r$", "");
            line.write(next);
        }
        throw new IOException("Linha HTTP demasiado longa");
    }

    private static Socket connect(String host, int port, boolean tls, Consumer<Socket> onSocket) throws IOException {
        String verificationHost = host.startsWith("[") ? host.substring(1, host.length() - 1) : host;
        String socketHost = "localhost".equalsIgnoreCase(verificationHost) ? "127.0.0.1" : verificationHost;
        Socket socket = new Socket();
        onSocket.accept(socket);
        try {
            socket.connect(new InetSocketAddress(socketHost, port), TIMEOUT_MS);
            socket.setSoTimeout(TIMEOUT_MS);
            if (!tls) return socket;
            SSLSocketFactory factory = (SSLSocketFactory) SSLSocketFactory.getDefault();
            SSLSocket secure = (SSLSocket) factory.createSocket(socket, verificationHost, port, true);
            SSLParameters parameters = secure.getSSLParameters();
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            secure.setSSLParameters(parameters);
            secure.startHandshake();
            return secure;
        } catch (IOException | RuntimeException ex) {
            closeSocket(socket);
            throw ex;
        }
    }

    private static boolean localAddress(String host) {
        if ("localhost".equalsIgnoreCase(host) || "[::1]".equals(host) || "[0:0:0:0:0:0:0:1]".equals(host)) {
            return true;
        }
        String[] parts = host.split("\\.", -1);
        if (parts.length != 4) return false;
        int[] ip = new int[4];
        for (int i = 0; i < ip.length; i++) {
            if (!parts[i].matches("0|[1-9][0-9]{0,2}")) return false;
            ip[i] = Integer.parseInt(parts[i]);
            if (ip[i] > 255) return false;
        }
        return ip[0] == 127 || ip[0] == 10 || (ip[0] == 192 && ip[1] == 168)
                || (ip[0] == 172 && ip[1] >= 16 && ip[1] <= 31);
    }

    private static byte[] bytes(String value) {
        byte[] data = value.getBytes(StandardCharsets.UTF_8);
        if (data.length > MAX_PAYLOAD_BYTES) throw new IllegalArgumentException("Pedido demasiado longo");
        return data;
    }

    private static String publishMqtt(URI uri, String value, Consumer<Socket> onSocket) throws IOException {
        boolean tls = "mqtts".equalsIgnoreCase(uri.getScheme());
        if (!tls && (!"mqtt".equalsIgnoreCase(uri.getScheme()) || !localAddress(uri.getHost()))) {
            throw new IllegalArgumentException("Use mqtts:// para este destino");
        }
        if (uri.getRawQuery() != null) throw new IllegalArgumentException("Indique o tópico no caminho do endereço MQTT");
        String path = uri.getPath();
        if (path == null || path.length() < 2) throw new IllegalArgumentException("Indique um tópico MQTT");
        String topic = path.substring(1);
        if (topic.indexOf('#') >= 0 || topic.indexOf('+') >= 0 || topic.indexOf(0) >= 0) {
            throw new IllegalArgumentException("Tópico MQTT inválido");
        }
        String userInfo = uri.getUserInfo();
        if (!tls && userInfo != null) throw new IllegalArgumentException("Use mqtts:// com credenciais");
        String[] credentials = userInfo == null ? new String[0] : userInfo.split(":", 2);
        byte[] payload = bytes(value);
        int port = uri.getPort() == -1 ? (tls ? 8883 : 1883) : uri.getPort();

        try (Socket socket = connect(uri.getHost(), port, tls, onSocket)) {
            DataInputStream input = new DataInputStream(socket.getInputStream());
            OutputStream output = socket.getOutputStream();
            ByteArrayOutputStream packet = new ByteArrayOutputStream();
            DataOutputStream content = new DataOutputStream(packet);
            writeMqttString(content, "MQTT");
            content.writeByte(4);
            content.writeByte(2 | (credentials.length > 0 ? 0x80 : 0) | (credentials.length > 1 ? 0x40 : 0));
            content.writeShort(0);
            writeMqttString(content, "pulso" + UUID.randomUUID().toString().replace("-", "").substring(0, 18));
            for (String credential : credentials) writeMqttString(content, credential);
            writeMqttPacket(output, 0x10, packet);
            if (input.readUnsignedShort() != 0x2002 || input.readUnsignedByte() != 0) {
                throw new IOException("Resposta MQTT inválida");
            }
            int result = input.readUnsignedByte();
            if (result != 0) return "O broker recusou a ligação MQTT (" + result + ")";

            packet.reset();
            writeMqttString(content, topic);
            content.writeShort(1);
            content.write(payload);
            writeMqttPacket(output, 0x32, packet);
            if (input.readUnsignedShort() != 0x4002 || input.readUnsignedShort() != 1) {
                throw new IOException("O broker não confirmou a mensagem");
            }
            try {
                output.write(new byte[]{(byte) 0xe0, 0});
                output.flush();
            } catch (IOException ignored) {
                // Receipt was already acknowledged by the broker.
            }
        }
        return "Mensagem MQTT publicada";
    }

    private static void writeMqttString(DataOutputStream output, String value) throws IOException {
        byte[] data = bytes(value);
        if (data.length > 65535 || value.indexOf(0) >= 0) {
            throw new IllegalArgumentException("Campo MQTT inválido");
        }
        output.writeShort(data.length);
        output.write(data);
    }

    private static void writeMqttPacket(OutputStream output, int type, ByteArrayOutputStream packet) throws IOException {
        output.write(type);
        int length = packet.size();
        do {
            int digit = length % 128;
            length /= 128;
            output.write(length > 0 ? digit | 0x80 : digit);
        } while (length > 0);
        packet.writeTo(output);
        output.flush();
    }
}
