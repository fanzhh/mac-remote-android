import net.i2p.crypto.eddsa.EdDSAEngine;
import net.i2p.crypto.eddsa.EdDSAPrivateKey;
import net.i2p.crypto.eddsa.EdDSAPublicKey;
import net.i2p.crypto.eddsa.spec.EdDSANamedCurveTable;
import net.i2p.crypto.eddsa.spec.EdDSAParameterSpec;
import net.i2p.crypto.eddsa.spec.EdDSAPrivateKeySpec;
import net.i2p.crypto.eddsa.spec.EdDSAPublicKeySpec;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/**
 * Offline Ed25519 license key generator & verifier for GlassPort.
 *
 * Usage (via ./tools/keygen.sh):
 *   ./tools/keygen.sh single <LICENSE_ID> [E|L|F]
 *   ./tools/keygen.sh batch <COUNT> <PREFIX> [E|L] <OUTPUT_FILE>
 *   ./tools/keygen.sh verify <GP1-...>
 */
public class GlassPortKeygen {
    private static final String PREFIX = "GP1";
    private static final byte[] SIGN_DOMAIN = "GLASSPORT-LIC-V1:".getBytes(StandardCharsets.US_ASCII);
    private static final String PUBLIC_KEY_HEX =
        "d4425291fa811246a10f3535b546442e6e03b76f94cb519649a580e81bb105f0";
    private static final String BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final EdDSAParameterSpec SPEC = EdDSANamedCurveTable.getByName("Ed25519");

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            usage();
            System.exit(1);
        }
        Path privPath = Path.of(
            System.getenv().getOrDefault(
                "GLASSPORT_LICENSE_KEY_PATH",
                System.getProperty("user.home") + "/.android/glassport-license-ed25519.key"
            )
        );
        switch (args[0]) {
            case "single" -> {
                String id = args[1];
                String tier = args.length >= 3 ? args[2] : "E";
                byte[] seed = readSeed(privPath);
                String code = sign(id, tier, seed);
                if (!verify(code)) throw new AssertionError("Self-verification failed!");
                System.out.println(code);
            }
            case "batch" -> {
                if (args.length < 5) {
                    usage();
                    System.exit(1);
                }
                int count = Integer.parseInt(args[1]);
                String idPrefix = args[2];
                String tier = args[3];
                Path outPath = Path.of(args[4]);
                byte[] seed = readSeed(privPath);
                List<String> lines = new ArrayList<>(count);
                for (int i = 1; i <= count; i++) {
                    String id = String.format("%s%04d", idPrefix, i);
                    String code = sign(id, tier, seed);
                    if (!verify(code)) throw new AssertionError("Self-verification failed for " + id);
                    lines.add(code);
                }
                if (outPath.getParent() != null) Files.createDirectories(outPath.getParent());
                Files.write(outPath, lines, StandardCharsets.UTF_8);
                System.out.println("Generated " + count + " verified license keys -> " + outPath);
            }
            case "verify" -> {
                boolean ok = verify(args[1]);
                System.out.println(ok ? "VALID" : "INVALID");
                if (!ok) System.exit(2);
            }
            default -> {
                usage();
                System.exit(1);
            }
        }
    }

    private static byte[] readSeed(Path path) throws Exception {
        if (!Files.exists(path)) {
            throw new IllegalStateException("Private key not found: " + path);
        }
        byte[] seed = HexFormat.of().parseHex(Files.readString(path).trim());
        if (seed.length != 32) throw new IllegalStateException("Expected 32-byte Ed25519 seed");
        return seed;
    }

    private static String sign(String id, String tier, byte[] seed) throws Exception {
        byte[] payload = ("1|" + id + "|" + tier).getBytes(StandardCharsets.UTF_8);
        var priv = new EdDSAPrivateKey(new EdDSAPrivateKeySpec(seed, SPEC));
        var engine = new EdDSAEngine(MessageDigest.getInstance(SPEC.getHashAlgorithm()));
        engine.initSign(priv);
        engine.update(SIGN_DOMAIN);
        engine.update(payload);
        byte[] sig = engine.sign();
        return PREFIX + "-" + base32Encode(payload) + "-" + base32Encode(sig);
    }

    private static boolean verify(String code) throws Exception {
        String cleaned = code.trim().replaceAll("\\s+", "").toUpperCase();
        String[] parts = cleaned.split("-");
        if (parts.length != 3 || !PREFIX.equals(parts[0])) return false;
        byte[] payload = base32Decode(parts[1]);
        byte[] sig = base32Decode(parts[2]);
        if (payload == null || sig == null || sig.length != 64) return false;
        byte[] pubBytes = HexFormat.of().parseHex(PUBLIC_KEY_HEX);
        var pub = new EdDSAPublicKey(new EdDSAPublicKeySpec(pubBytes, SPEC));
        var engine = new EdDSAEngine(MessageDigest.getInstance(SPEC.getHashAlgorithm()));
        engine.initVerify(pub);
        engine.update(SIGN_DOMAIN);
        engine.update(payload);
        return engine.verify(sig);
    }

    private static String base32Encode(byte[] bytes) {
        StringBuilder out = new StringBuilder((bytes.length * 8 + 4) / 5);
        int buffer = 0, bitsLeft = 0;
        for (byte b : bytes) {
            buffer = (buffer << 8) | (b & 0xff);
            bitsLeft += 8;
            while (bitsLeft >= 5) {
                bitsLeft -= 5;
                out.append(BASE32.charAt((buffer >>> bitsLeft) & 0x1f));
            }
        }
        if (bitsLeft > 0) {
            out.append(BASE32.charAt((buffer << (5 - bitsLeft)) & 0x1f));
        }
        return out.toString();
    }

    private static byte[] base32Decode(String text) {
        byte[] out = new byte[(text.length() * 5) / 8];
        int idx = 0, buffer = 0, bitsLeft = 0;
        for (int i = 0; i < text.length(); i++) {
            int val = BASE32.indexOf(text.charAt(i));
            if (val < 0) return null;
            buffer = (buffer << 5) | val;
            bitsLeft += 5;
            if (bitsLeft >= 8) {
                bitsLeft -= 8;
                out[idx++] = (byte) ((buffer >>> bitsLeft) & 0xff);
            }
        }
        if (bitsLeft > 0 && (buffer & ((1 << bitsLeft) - 1)) != 0) return null;
        byte[] trimmed = new byte[idx];
        System.arraycopy(out, 0, trimmed, 0, idx);
        return trimmed;
    }

    private static void usage() {
        System.err.println("Usage:");
        System.err.println("  ./tools/keygen.sh single <LICENSE_ID> [E|L|F]");
        System.err.println("  ./tools/keygen.sh batch <COUNT> <PREFIX> [E|L] <OUTPUT_FILE>");
        System.err.println("  ./tools/keygen.sh verify <GP1-...>");
    }
}
