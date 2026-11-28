package isleofsouls.launcher;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;

/**
 * Serves jav_config and the world list to the client on 127.0.0.1. RuneLite only accepts an
 * http(s) jav_config URL, so the launcher hosts it locally instead of needing a web server
 * anywhere else. Bound to loopback only, on a random free port.
 */
final class ConfigServer implements AutoCloseable {
    private static final Charset CP1252 = Charset.forName("windows-1252");

    private final HttpServer server;
    private final int port;

    ConfigServer(String javConfigTemplate, String title, String host, int worldId, int worldFlags,
                 String worldActivity, int worldLocation) throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        port = server.getAddress().getPort();
        String worldListUrl = "http://127.0.0.1:" + port + "/world_list.ws";
        byte[] jav = javConfigTemplate
            .replace("${title}", title)
            .replace("${codebase}", "http://" + host + "/")
            .replace("${worldId}", Integer.toString(worldId))
            .replace("${worldListUrl}", worldListUrl)
            .getBytes(StandardCharsets.ISO_8859_1);
        byte[] worlds = worldList(worldId, worldFlags, host, worldActivity, worldLocation);
        server.createContext("/jav_config.ws", ex -> reply(ex, jav, "text/plain; charset=iso-8859-1"));
        server.createContext("/world_list.ws", ex -> reply(ex, worlds, "application/octet-stream"));
        server.start();
    }

    String javConfigUrl() {
        return "http://127.0.0.1:" + port + "/jav_config.ws";
    }

    private static void reply(HttpExchange ex, byte[] body, String type) throws IOException {
        try (ex) {
            ex.getResponseHeaders().set("Content-Type", type);
            ex.sendResponseHeaders(200, body.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(body);
            }
        }
    }

    /**
     * World list format the client reads from jav_config param 17: int body length, then
     * short world count, then per world: short id, int flags, host and activity as
     * null-terminated strings, byte location, short population.
     */
    static byte[] worldList(int id, int flags, String host, String activity, int location) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(ByteBuffer.allocate(2).putShort((short) 1).array());
        body.write(ByteBuffer.allocate(6).putShort((short) id).putInt(flags).array());
        body.write(host.getBytes(CP1252));
        body.write(0);
        body.write(activity.getBytes(CP1252));
        body.write(0);
        body.write(location);
        body.write(ByteBuffer.allocate(2).putShort((short) 0).array());
        byte[] b = body.toByteArray();
        return ByteBuffer.allocate(4 + b.length).putInt(b.length).put(b).array();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
