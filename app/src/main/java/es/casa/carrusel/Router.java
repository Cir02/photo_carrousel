package es.casa.carrusel;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

/** Sirve a la página sus ficheros, los ajustes y las fotos del NAS. Java puro, sin Android. */
final class Router {
    interface Assets { InputStream open(String name) throws IOException; }

    static final class Result {
        final int status; final String mime; final InputStream body;
        Result(int status, String mime, byte[] body) { this(status, mime, new ByteArrayInputStream(body)); }
        Result(int status, String mime, InputStream body) { this.status = status; this.mime = mime; this.body = body; }
    }

    private final Assets assets;
    private final String config, link, password;
    private SynoClient client;

    Router(Assets assets, String config, String link, String password) {
        this.assets = assets; this.config = config; this.link = link; this.password = password;
    }

    Result handle(String path, Map<String, String> q) {
        try {
            switch (path) {
                case "/": return new Result(200, "text/html", assets.open("index.html"));
                case "/config": return new Result(200, "application/json", config.getBytes("UTF-8"));
                case "/list": return new Result(200, "application/json",
                        client().list(Integer.parseInt(q.get("offset")), Integer.parseInt(q.get("limit"))));
                case "/photo":
                    SynoClient.Reply r = client().photo(q.get("id"), q.get("key"), "sm".equals(q.get("size")) ? "sm" : "xl");
                    return new Result(200, r.mime, r.body);
                default: return new Result(404, "text/plain", new byte[0]);
            }
        } catch (Exception e) {
            String text = e instanceof java.net.ConnectException || e instanceof java.net.SocketTimeoutException
                    || e instanceof java.net.UnknownHostException || e instanceof java.net.NoRouteToHostException
                    ? "No encuentro el NAS en la red. ¿Está encendido y en la misma red que la tele?"
                    : e instanceof javax.net.ssl.SSLException
                    ? "El certificado https del NAS no es de confianza. Usa su IP con http y el puerto 5000"
                    : e.getMessage() == null ? e.toString() : e.getMessage();
            return new Result(502, "text/plain", text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    /** Vídeos: los pide el reproductor nativo, no la página. */
    SynoClient.Video video(String id) throws IOException { return client().video(id); }

    private synchronized SynoClient client() {
        if (client == null) client = new SynoClient(link, password);
        return client;
    }
}
