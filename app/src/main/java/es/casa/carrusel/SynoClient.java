package es.casa.carrusel;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lee un album compartido de Synology Photos. Solo usa el enlace, nunca una cuenta del NAS. */
final class SynoClient {
    static final class Reply {
        final int status; final String mime; final byte[] body;
        Reply(int status, String mime, byte[] body) { this.status = status; this.mime = mime; this.body = body; }
    }

    /** Dirección lista para el reproductor, con las cabeceras de la sesión. */
    static final class Video {
        final String url; final Map<String, String> headers;
        Video(String url, Map<String, String> headers) { this.url = url; this.headers = headers; }
    }

    private static final Pattern LINK =
            Pattern.compile("^(https?://.+)/([A-Za-z]{2}/sharing)/([^/?#]+)/?(?:[?#].*)?$");
    private static final Pattern FAILED = Pattern.compile("\"success\"\\s*:\\s*false");
    private static final Pattern CODE = Pattern.compile("\"code\"\\s*:\\s*(\\d+)");

    private final String api, thumb, id, password;
    private String cookie;

    SynoClient(String link, String password) {
        Matcher m = LINK.matcher(link.trim());
        if (!m.matches()) throw new IllegalArgumentException(
                "El enlace no es válido. Debe ser como http://192.168.1.10:5000/mo/sharing/AbCdEfGh");
        api = m.group(1) + "/" + m.group(2) + "/webapi/entry.cgi";
        thumb = m.group(1) + "/synofoto/api/v2/p/Thumbnail/get";
        id = m.group(3);
        this.password = password == null ? "" : password;
    }

    /** JSON de la API tal cual; lo interpreta la página. */
    byte[] list(int offset, int limit) throws IOException {
        String form = form("api", "SYNO.Foto.Browse.Item", "method", "list", "version", "4",
                "additional", "[\"thumbnail\",\"address\"]", "offset", "" + offset, "limit", "" + limit,
                "sort_by", "takentime", "sort_direction", "asc");
        String used = session(null);
        Reply r = send(api, form, used);
        if (failed(r)) r = send(api, form, session(used)); // la sesión pudo caducar
        if (failed(r)) throw new IOException("El NAS no devolvió las fotos" + code(r));
        return r.body;
    }

    Reply photo(String unit, String cacheKey, String size) throws IOException {
        String query = form("type", "unit", "id", unit, "cache_key", cacheKey, "_sharing_id", id, "size", size);
        String used = session(null);
        Reply r = send(thumb + "?" + query, null, used);
        if (!image(r)) {
            used = session(used);
            r = send(thumb + "?" + query, null, used);
        }
        if (!image(r)) r = send(api + "?" + form("api", "SYNO.Foto.Thumbnail", "method", "get", "version", "1")
                + "&" + query, null, used);
        if (!image(r)) throw new IOException("Foto no disponible" + code(r));
        return r;
    }

    /**
     * Busca una versión del vídeo que el NAS acepte servir: primero la convertida (H.264) y, si no hay,
     * el original. Pide solo dos bytes para comprobarlo; el resto lo descarga el reproductor.
     */
    Video video(String item) throws IOException {
        String share = "&" + form("passphrase", id, "_sharing_id", id);
        String stream = form("api", "SYNO.Foto.Streaming", "method", "streaming", "version", "2",
                "type", "item", "id", item);
        String[] ways = {
                stream + "&quality=high", stream + "&quality=medium", stream + "&quality=low",
                stream + "&" + form("quality", "\"high\""),
                form("api", "SYNO.Foto.Download", "method", "download", "version", "2",
                        "item_id", "[" + item + "]", "download_type", "source"),
        };
        String used = session(null);
        StringBuilder tried = new StringBuilder();
        for (int round = 0; round < 2; round++) {
            boolean expired = false;
            for (String w : ways) {
                String url = api + "?" + w + share;
                HttpURLConnection c = open(url, null, used, true, "bytes=0-1");
                try {
                    int status = c.getResponseCode();
                    String mime = c.getContentType();
                    if ((status == 200 || status == 206) && mime != null
                            && (mime.startsWith("video/") || mime.startsWith("application/octet-stream"))) {
                        Map<String, String> h = new HashMap<>();
                        h.put("X-SYNO-SHARING", id);
                        if (!used.isEmpty()) h.put("Cookie", used);
                        return new Video(url, h);
                    }
                    Reply r = read(c);
                    tried.append(code(r));
                    Matcher m = CODE.matcher(new String(r.body, "UTF-8"));
                    if (m.find() && m.group(1).matches("10[1567]|119|122")) { expired = true; break; }
                } finally { c.disconnect(); }
            }
            if (!expired) break;
            if (round == 0) used = session(used); // la sesión pudo caducar
        }
        throw new IOException("El NAS no sirve este vídeo:" + tried);
    }

    /** Devuelve la cookie actual. Si es la que acaba de fallar, inicia otra sesión. */
    private synchronized String session(String rejected) throws IOException {
        if (cookie != null && !cookie.equals(rejected)) return cookie;
        cookie = null;
        String quoted = password.isEmpty() ? ""
                : "\"" + password.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
        String call = form("api", "SYNO.Core.Sharing.Login", "method", "login", "version", "1");
        String who = form("sharing_id", id);
        String full = who + "&" + form("password", quoted);
        String root = api.replaceFirst("/[A-Za-z]{2}/sharing/webapi/", "/webapi/");
        // Según la versión de DSM cambia dónde espera los parámetros. La contraseña va siempre en el cuerpo.
        String[][] ways = {
                {api, call + "&" + full},
                {api + "?" + call, full},
                {api, call + "&" + (quoted.isEmpty() ? who : full)},
                {root, call + "&" + full},
                {root + "?" + call, full},
        };
        StringBuilder tried = new StringBuilder();
        for (String[] w : ways) {
            HttpURLConnection c = open(w[0], w[1], null, false);
            try {
                Reply r = read(c);
                if (!failed(r)) return cookie = cookies(c);
                tried.append(code(r));
                // 101-104: petición no entendida, se prueba otra forma. El resto es un rechazo
                // real: no se insiste, para que el NAS no bloquee la IP de la tele.
                Matcher m = CODE.matcher(new String(r.body, "UTF-8"));
                if (r.status == 200 && m.find() && !m.group(1).matches("10[1-4]"))
                    throw new IOException("El NAS rechaza el enlace o la contraseña del álbum" + code(r));
            } finally { c.disconnect(); }
        }
        throw new IOException("El NAS no entiende la petición de acceso al álbum:" + tried);
    }

    private static String cookies(HttpURLConnection c) {
        StringBuilder jar = new StringBuilder();
        for (Map.Entry<String, List<String>> h : c.getHeaderFields().entrySet()) {
            if (!"Set-Cookie".equalsIgnoreCase(h.getKey())) continue;
            for (String v : h.getValue()) {
                if (jar.length() > 0) jar.append("; ");
                jar.append(v.split(";", 2)[0]);
            }
        }
        return jar.toString();
    }

    private Reply send(String url, String form, String cookie) throws IOException {
        return read(open(url, form, cookie, true));
    }

    private HttpURLConnection open(String url, String form, String cookie, boolean sharing) throws IOException {
        return open(url, form, cookie, sharing, null);
    }

    private HttpURLConnection open(String url, String form, String cookie, boolean sharing, String range)
            throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(30000);
        c.setInstanceFollowRedirects(false);
        if (range != null) c.setRequestProperty("Range", range);
        if (sharing) c.setRequestProperty("X-SYNO-SHARING", id);
        if (cookie != null && !cookie.isEmpty()) c.setRequestProperty("Cookie", cookie);
        if (form != null) {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            try (OutputStream out = c.getOutputStream()) { out.write(form.getBytes("UTF-8")); }
        }
        return c;
    }

    private static Reply read(HttpURLConnection c) throws IOException {
        int status = c.getResponseCode();
        if (status >= 300 && status < 400) throw new IOException(
                "El NAS redirige a otra dirección (" + c.getHeaderField("Location") + "). Usa su IP con http y el puerto 5000");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        InputStream raw = status >= 400 ? c.getErrorStream() : c.getInputStream();
        if (raw != null) try (InputStream in = raw) {
            byte[] buf = new byte[16384];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
        }
        String mime = c.getContentType();
        return new Reply(status, mime == null ? "" : mime.split(";")[0].trim(), out.toByteArray());
    }

    private static boolean image(Reply r) { return r.status == 200 && r.mime.startsWith("image/") && r.body.length > 0; }

    private static boolean failed(Reply r) throws IOException {
        return r.status != 200 || FAILED.matcher(new String(r.body, "UTF-8")).find();
    }

    private static String code(Reply r) throws IOException {
        if (r.status != 200) return " (HTTP " + r.status + ")";
        if (r.mime.startsWith("image/")) return "";
        Matcher m = CODE.matcher(new String(r.body, "UTF-8"));
        return m.find() ? " (código " + m.group(1) + ")" : "";
    }

    private static String form(String... kv) throws IOException {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < kv.length; i += 2) {
            if (i > 0) s.append('&');
            s.append(kv[i]).append('=').append(URLEncoder.encode(kv[i + 1], "UTF-8"));
        }
        return s.toString();
    }
}
