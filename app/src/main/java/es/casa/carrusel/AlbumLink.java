package es.casa.carrusel;

import java.net.URI;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Arma el enlace del álbum a partir de la dirección del NAS y el código, y al revés. Java puro. */
final class AlbumLink {
    private static final Pattern SHARED = Pattern.compile("^(.*?)/?[A-Za-z]{2}/sharing/([^/?#]+)/?(?:[?#].*)?$");
    private static final Pattern CODE = Pattern.compile("^[A-Za-z0-9_-]+$");

    /**
     * address: IP o dominio, con puerto y http/https opcionales (192.168.1.10, nas.casa.es:5443, https://fotos.es).
     * code: el código del álbum, o el enlace entero pegado; en ese caso address puede ir vacío.
     */
    static String build(String address, String code) {
        address = address == null ? "" : address.trim();
        code = code == null ? "" : code.trim();
        Matcher pasted = SHARED.matcher(code);
        if (pasted.matches()) {
            code = pasted.group(2);
            if (address.isEmpty()) address = pasted.group(1);
        }
        if (address.isEmpty()) throw new IllegalArgumentException("Escribe la IP o el dominio del NAS, o pulsa Buscar");
        if (code.isEmpty()) throw new IllegalArgumentException("Escribe el código del álbum compartido");
        if (!CODE.matcher(code).matches()) throw new IllegalArgumentException(
                "El código del álbum es lo que va tras /sharing/ en el enlace, por ejemplo AbCdEfGh");
        return base(address) + "/mo/sharing/" + code;
    }

    /** http://IP:5000 a partir de lo escrito; sin protocolo se usa http y sin puerto el de DSM. */
    static String base(String address) {
        String a = address.trim();
        while (a.endsWith("/")) a = a.substring(0, a.length() - 1);
        if (!a.matches("(?i)^https?://.*")) a = "http://" + a;
        URI u;
        try { u = new URI(a); } catch (Exception e) { u = null; }
        if (u == null || u.getHost() == null || (u.getPath() != null && !u.getPath().isEmpty()))
            throw new IllegalArgumentException("La dirección del NAS no es válida. Ejemplos: 192.168.1.10 o nas.midominio.com");
        String scheme = u.getScheme().toLowerCase();
        int port = u.getPort() != -1 ? u.getPort() : "https".equals(scheme) ? 5001 : 5000;
        String host = u.getHost().contains(":") && !u.getHost().startsWith("[") ? "[" + u.getHost() + "]" : u.getHost();
        return scheme + "://" + host + ":" + port;
    }

    /** {dirección para mostrar, código} de un enlace guardado; vacíos si no se entiende. */
    static String[] split(String link) {
        Matcher m = SHARED.matcher(link == null ? "" : link.trim());
        if (!m.matches()) return new String[] {"", ""};
        String shown = m.group(1).replaceFirst("(?i)^http://", "").replaceFirst(":5000$", "");
        return new String[] {shown, m.group(2)};
    }

    private AlbumLink() { }
}
