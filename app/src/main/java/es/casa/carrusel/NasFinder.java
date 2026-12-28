package es.casa.carrusel;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Busca NAS Synology en la red local: prueba el puerto de DSM en cada equipo de la subred. Java puro. */
final class NasFinder {
    static final int PORT = 5000;

    /** Direcciones "IP:puerto" de los NAS encontrados, ordenadas. Tarda unos segundos. */
    static List<String> find() throws InterruptedException {
        Set<String> candidates = new LinkedHashSet<>();
        for (byte[] own : ownAddresses()) {
            for (int last = 1; last < 255; last++) {
                if (last == (own[3] & 0xFF)) continue;
                candidates.add((own[0] & 0xFF) + "." + (own[1] & 0xFF) + "." + (own[2] & 0xFF) + "." + last);
            }
        }
        ExecutorService pool = Executors.newFixedThreadPool(48);
        try {
            List<Future<String>> jobs = new ArrayList<>();
            for (String ip : candidates) jobs.add(pool.submit(() -> isSynology(ip) ? ip + ":" + PORT : null));
            List<String> found = new ArrayList<>();
            for (Future<String> f : jobs) {
                try { String r = f.get(); if (r != null) found.add(r); }
                catch (java.util.concurrent.ExecutionException ignored) { }
            }
            Collections.sort(found);
            return found;
        } finally { pool.shutdownNow(); }
    }

    /** IPv4 privadas de este equipo (wifi o cable). Se explora el /24 de cada una. */
    private static List<byte[]> ownAddresses() {
        List<byte[]> out = new ArrayList<>();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InterfaceAddress ia : ni.getInterfaceAddresses()) {
                    InetAddress a = ia.getAddress();
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) out.add(a.getAddress());
                }
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static boolean isSynology(String ip) {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(ip, PORT), 400);
        } catch (Exception e) { return false; }
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL("http://" + ip + ":" + PORT
                    + "/webapi/query.cgi?api=SYNO.API.Info&version=1&method=query&query=SYNO.API.Info").openConnection();
            c.setConnectTimeout(1500);
            c.setReadTimeout(2500);
            c.setInstanceFollowRedirects(false);
            int status = c.getResponseCode();
            // DSM configurado para redirigir a https: también es un Synology, aunque luego avise la app.
            if (status >= 300 && status < 400) return true;
            if (status != 200) return false;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) {
                byte[] buf = new byte[4096];
                for (int n; (n = in.read(buf)) > 0 && out.size() < 65536; ) out.write(buf, 0, n);
            }
            return out.toString("UTF-8").contains("SYNO.API.Info");
        } catch (Exception e) {
            return false;
        } finally { if (c != null) c.disconnect(); }
    }

    private NasFinder() { }
}
