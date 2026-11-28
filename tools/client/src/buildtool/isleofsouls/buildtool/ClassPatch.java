package isleofsouls.buildtool;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.function.UnaryOperator;

/**
 * Rewrites CONSTANT_Utf8 entries in a class file's constant pool. Nothing in a class file points
 * at constant-pool byte offsets (only at indexes), so an entry may change length safely.
 *
 * <p>Only ASCII replacements are supported, which is all the client patches need (hex modulus,
 * host suffix, folder name).
 */
final class ClassPatch {
    private ClassPatch() {}

    /** Result of {@link #rewriteUtf8}: the new class bytes and how many constants changed. */
    record Result(byte[] bytes, int changed) {}

    /**
     * Calls {@code fn} for every Utf8 constant; a non-null return different from the input
     * replaces the constant.
     */
    static Result rewriteUtf8(byte[] cls, UnaryOperator<String> fn) throws IOException {
        ByteBuffer in = ByteBuffer.wrap(cls);
        if (in.getInt() != 0xCAFEBABE) {
            throw new IOException("not a class file");
        }
        ByteArrayOutputStream bos = new ByteArrayOutputStream(cls.length + 64);
        DataOutputStream out = new DataOutputStream(bos);
        out.writeInt(0xCAFEBABE);
        out.writeShort(in.getShort()); // minor
        out.writeShort(in.getShort()); // major
        int count = in.getShort() & 0xFFFF;
        out.writeShort(count);
        int changed = 0;
        for (int idx = 1; idx < count; idx++) {
            int tag = in.get() & 0xFF;
            out.writeByte(tag);
            switch (tag) {
                case 1: { // Utf8
                    int len = in.getShort() & 0xFFFF;
                    byte[] raw = new byte[len];
                    in.get(raw);
                    String value = isAscii(raw) ? new String(raw, StandardCharsets.US_ASCII) : null;
                    String replaced = value == null ? null : fn.apply(value);
                    if (replaced != null && !replaced.equals(value)) {
                        byte[] nb = replaced.getBytes(StandardCharsets.US_ASCII);
                        out.writeShort(nb.length);
                        out.write(nb);
                        changed++;
                    } else {
                        out.writeShort(len);
                        out.write(raw);
                    }
                    break;
                }
                case 3: case 4: // Integer, Float
                case 9: case 10: case 11: // field/method/interface method refs
                case 12: case 17: case 18: // NameAndType, Dynamic, InvokeDynamic
                    copy(in, out, 4);
                    break;
                case 5: case 6: // Long, Double take two slots
                    copy(in, out, 8);
                    idx++;
                    break;
                case 7: case 8: case 16: case 19: case 20: // Class, String, MethodType, Module, Package
                    copy(in, out, 2);
                    break;
                case 15: // MethodHandle
                    copy(in, out, 3);
                    break;
                default:
                    throw new IOException("unknown constant pool tag " + tag + " at index " + idx);
            }
        }
        byte[] rest = new byte[in.remaining()];
        in.get(rest);
        out.write(rest);
        out.flush();
        return new Result(bos.toByteArray(), changed);
    }

    private static void copy(ByteBuffer in, DataOutputStream out, int n) throws IOException {
        byte[] b = new byte[n];
        in.get(b);
        out.write(b);
    }

    private static boolean isAscii(byte[] raw) {
        for (byte b : raw) {
            if (b < 0x20 || b > 0x7E) {
                return false;
            }
        }
        return true;
    }
}
