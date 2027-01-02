package io.github.apexpro2000.vilse;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Hands the game, which is packed inside the app, to the headset's browser.
 * It only listens inside the headset itself: nobody on the network can reach it.
 */
final class GameServer {
    static final int PORT = 17777;

    /** the game file */
    interface Game {
        InputStream open() throws IOException;
        long length() throws IOException;
    }

    private static GameServer running;

    private final Game game;
    private final byte[] links;
    private final CountDownLatch ready = new CountDownLatch(2);
    private volatile int listening = 0;

    private GameServer(Game game, String links) {
        this.game = game;
        this.links = links.getBytes(StandardCharsets.UTF_8);
    }

    /** Starts it once and waits until it listens. True when it does. */
    static synchronized boolean begin(Game game, String links) {
        if (running == null) {
            running = new GameServer(game, links);
            // "localhost" has two addresses, an old one and a new one. The browser may try either
            running.listen(new byte[] {127, 0, 0, 1});
            byte[] six = new byte[16];
            six[15] = 1;
            running.listen(six);
        }
        try {
            running.ready.await(3, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        boolean ok = running.listening > 0;
        if (!ok) running = null;
        return ok;
    }

    private void listen(final byte[] address) {
        Thread t = new Thread(() -> {
            ServerSocket s;
            try {
                s = new ServerSocket();
                s.setReuseAddress(true);
                s.bind(new InetSocketAddress(InetAddress.getByAddress("localhost", address), PORT), 16);
                synchronized (this) { listening++; }
            } catch (IOException e) {
                ready.countDown();
                return;
            }
            ready.countDown();
            while (true) {
                try {
                    final Socket c = s.accept();
                    Thread w = new Thread(() -> serve(c), "vilse-answer");
                    w.setDaemon(true);
                    w.start();
                } catch (IOException e) {
                    if (s.isClosed()) return;
                }
            }
        }, "vilse-server");
        t.setDaemon(true);
        t.start();
    }

    private void serve(Socket c) {
        try (Socket s = c) {
            s.setSoTimeout(10000);
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.ISO_8859_1));
            String first = in.readLine();
            if (first == null) return;
            for (String l = in.readLine(); l != null && !l.isEmpty(); l = in.readLine()) { /* the rest does not matter */ }
            String[] p = first.split(" ");
            OutputStream out = s.getOutputStream();
            if (p.length < 2 || !(p[0].equals("GET") || p[0].equals("HEAD"))) {
                head(out, "405 Method Not Allowed", "text/plain", 0);
                return;
            }
            boolean body = p[0].equals("GET");
            String path = p[1].split("[?#]", 2)[0];
            if (path.equals("/") || path.equals("/index.html")) {
                head(out, "200 OK", "text/html; charset=utf-8", game.length());
                if (body) try (InputStream g = game.open()) {
                    byte[] b = new byte[65536];
                    for (int n = g.read(b); n > 0; n = g.read(b)) out.write(b, 0, n);
                }
            } else if (path.equals("/.well-known/assetlinks.json")) {
                // the proof that this app and this address belong together. Without it the browser refuses to open in VR
                head(out, "200 OK", "application/json", links.length);
                if (body) out.write(links);
            } else {
                head(out, "404 Not Found", "text/plain", 0);
            }
            out.flush();
        } catch (IOException ignored) {
            // the browser hung up
        }
    }

    private static void head(OutputStream out, String status, String type, long length) throws IOException {
        out.write(("HTTP/1.1 " + status + "\r\nContent-Type: " + type + "\r\nContent-Length: " + length
                + "\r\nCache-Control: no-cache\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
        out.flush();
    }

    /** assetlinks.json for an app with this name and this signature */
    static String links(String app, byte[] sha256) {
        StringBuilder f = new StringBuilder();
        for (byte b : sha256) {
            if (f.length() > 0) f.append(':');
            f.append(String.format("%02X", b & 255));
        }
        return "[{\"relation\":[\"delegate_permission/common.handle_all_urls\",\"delegate_permission/common.use_as_origin\"],"
                + "\"target\":{\"namespace\":\"android_app\",\"package_name\":\"" + app + "\",\"sha256_cert_fingerprints\":[\"" + f + "\"]}}]";
    }
}
