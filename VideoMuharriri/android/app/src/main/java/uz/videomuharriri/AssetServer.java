package uz.videomuharriri;

import android.content.res.AssetManager;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * APK ichidagi assets/web papkasini faqat telefonning o'zida (127.0.0.1) beradigan
 * kichik HTTP server. Shu tufayli veb-ilova, uning Web Worker'lari, WASM va AI
 * modellari internetsiz, oddiy veb-sahifadagidek ishlaydi.
 */
final class AssetServer {
    private final AssetManager assets;
    private final ServerSocket server;
    private final ExecutorService pool = Executors.newFixedThreadPool(6);
    private volatile boolean running = true;

    AssetServer(AssetManager assets) throws IOException {
        this.assets = assets;
        ServerSocket s;
        try {
            s = new ServerSocket(18733, 50, InetAddress.getByName("127.0.0.1"));
        } catch (IOException busy) {
            s = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
        }
        server = s;
        Thread t = new Thread(this::loop, "asset-server");
        t.setDaemon(true);
        t.start();
    }

    int port() { return server.getLocalPort(); }

    void stop() {
        running = false;
        try { server.close(); } catch (IOException ignored) { }
        pool.shutdownNow();
    }

    private void loop() {
        while (running) {
            try {
                Socket c = server.accept();
                pool.execute(() -> handle(c));
            } catch (IOException e) {
                if (!running) return;
            }
        }
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int ch;
        while ((ch = in.read()) != -1) {
            if (ch == '\n') break;
            if (ch != '\r') b.write(ch);
            if (b.size() > 8192) throw new IOException("line too long");
        }
        return ch == -1 && b.size() == 0 ? null : b.toString("ISO-8859-1");
    }

    private void handle(Socket c) {
        try (Socket sock = c; InputStream in = sock.getInputStream();
             OutputStream out = new BufferedOutputStream(sock.getOutputStream(), 65536)) {
            String req = readLine(in);
            if (req == null) return;
            String line;
            while ((line = readLine(in)) != null && !line.isEmpty()) { /* sarlavhalar e'tiborsiz */ }
            String[] parts = req.split(" ");
            if (parts.length < 2) { status(out, 400, "Bad Request"); return; }
            String method = parts[0];
            boolean head = method.equals("HEAD");
            if (!method.equals("GET") && !head) { status(out, 405, "Method Not Allowed"); return; }

            String path = parts[1];
            int q = path.indexOf('?');
            if (q >= 0) path = path.substring(0, q);
            int h = path.indexOf('#');
            if (h >= 0) path = path.substring(0, h);
            path = URLDecoder.decode(path, "UTF-8");
            if (path.endsWith("/")) path += "index.html";
            if (path.contains("..") || !path.startsWith("/")) { status(out, 403, "Forbidden"); return; }

            InputStream file;
            try {
                file = assets.open("web" + path, AssetManager.ACCESS_STREAMING);
            } catch (IOException notFound) {
                status(out, 404, "Not Found");
                return;
            }
            try (InputStream f = file) {
                String hdr = "HTTP/1.1 200 OK\r\n"
                        + "Content-Type: " + mime(path) + "\r\n"
                        + "Cache-Control: no-cache\r\n"
                        + "Access-Control-Allow-Origin: *\r\n"
                        + "Connection: close\r\n\r\n";
                out.write(hdr.getBytes(StandardCharsets.ISO_8859_1));
                if (!head) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = f.read(buf)) > 0) out.write(buf, 0, n);
                }
                out.flush();
            }
        } catch (IOException ignored) {
            // mijoz ulanishni uzdi — e'tiborsiz qoldiramiz
        }
    }

    private static void status(OutputStream out, int code, String msg) throws IOException {
        String body = code + " " + msg;
        String r = "HTTP/1.1 " + code + " " + msg + "\r\nContent-Type: text/plain\r\nContent-Length: "
                + body.length() + "\r\nConnection: close\r\n\r\n" + body;
        out.write(r.getBytes(StandardCharsets.ISO_8859_1));
        out.flush();
    }

    static String mime(String path) {
        String p = path.toLowerCase(Locale.ROOT);
        if (p.endsWith(".html") || p.endsWith(".htm")) return "text/html; charset=utf-8";
        if (p.endsWith(".js") || p.endsWith(".mjs")) return "text/javascript; charset=utf-8";
        if (p.endsWith(".css")) return "text/css; charset=utf-8";
        if (p.endsWith(".json")) return "application/json; charset=utf-8";
        if (p.endsWith(".wasm")) return "application/wasm";
        if (p.endsWith(".txt")) return "text/plain; charset=utf-8";
        if (p.endsWith(".png")) return "image/png";
        if (p.endsWith(".jpg") || p.endsWith(".jpeg")) return "image/jpeg";
        if (p.endsWith(".svg")) return "image/svg+xml";
        return "application/octet-stream";
    }
}
