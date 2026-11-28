package isleofsouls.launcher;

import isleofsouls.common.Signing;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;

/**
 * Asks the game server for its JS5 master index (archive 255, group 255) and returns a hash of
 * it. The master index lists every archive's checksum, so the hash changes exactly when the
 * server starts serving a different cache (after a packCache and a server restart).
 *
 * <p>Protocol (rev 233, as handled by rsprot): send opcode 15 (INIT_JS5REMOTE_CONNECTION) with
 * the revision and four seed ints; the server answers one byte, 0 when accepted. Then send an
 * urgent request {@code [1][archive u8][group u16]}. The reply is {@code [archive u8][group u16]}
 * followed by the group's container ({@code compression u8, length int, [uncompressed length int],
 * data}), with a 0xFF separator byte at every 512-byte boundary of the reply.
 */
final class CacheWatcher {
    private static final int OPCODE_INIT_JS5 = 15;
    private static final int URGENT_REQUEST = 1;
    private static final int BLOCK = 512;

    private CacheWatcher() {}

    static String masterIndexHash(String host, int port, int revision) throws IOException {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(host, port), 3000);
            s.setSoTimeout(5000);
            DataOutputStream out = new DataOutputStream(s.getOutputStream());
            DataInputStream in = new DataInputStream(s.getInputStream());

            out.writeByte(OPCODE_INIT_JS5);
            out.writeInt(revision);
            for (int k = 0; k < 4; k++) {
                out.writeInt(0);
            }
            out.flush();
            int status = in.readUnsignedByte();
            if (status != 0) {
                throw new IOException("JS5 connection refused with status " + status);
            }

            out.writeByte(URGENT_REQUEST);
            out.writeByte(255);
            out.writeShort(255);
            out.flush();

            BlockReader r = new BlockReader(in);
            int archive = r.read();
            int group = (r.read() << 8) | r.read();
            if (archive != 255 || group != 255) {
                throw new IOException("Unexpected JS5 reply for " + archive + ":" + group);
            }
            ByteArrayOutputStream container = new ByteArrayOutputStream();
            int compression = r.read();
            container.write(compression);
            int length = 0;
            for (int k = 0; k < 4; k++) {
                int b = r.read();
                container.write(b);
                length = (length << 8) | b;
            }
            int remaining = length + (compression == 0 ? 0 : 4);
            if (remaining < 0 || remaining > (8 << 20)) {
                throw new IOException("Implausible master index length " + remaining);
            }
            for (int k = 0; k < remaining; k++) {
                container.write(r.read());
            }
            return Signing.sha256(container.toByteArray());
        }
    }

    /** Reads reply bytes, skipping the 0xFF separator that precedes every further 512-byte block. */
    private static final class BlockReader {
        private final DataInputStream in;
        private int position;

        BlockReader(DataInputStream in) {
            this.in = in;
        }

        int read() throws IOException {
            if (position > 0 && position % BLOCK == 0) {
                int sep = in.read();
                if (sep < 0) {
                    throw new EOFException();
                }
                if (sep != 0xFF) {
                    throw new IOException("Missing JS5 block separator");
                }
                position++;
            }
            int b = in.read();
            if (b < 0) {
                throw new EOFException();
            }
            position++;
            return b;
        }
    }
}
