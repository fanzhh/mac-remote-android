import com.fanzhh.screenport.protocol.*;
import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.*;

/** Run with JDK 17 source-file mode and the debug Kotlin classes plus kotlin-stdlib on the classpath. */
class AppleDisplayFramesE2e {
    private static final int WIDTH = 800;
    private static final int HEIGHT = 600;
    private static final int RESIZED_WIDTH = 960;
    private static final int RESIZED_HEIGHT = 720;
    private static final byte[] VERSION = "RFB 003.889\n".getBytes(StandardCharsets.US_ASCII);

    public static void main(String[] args) throws Exception {
        try (var listener = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            var fakeMac = CompletableFuture.runAsync(() -> {
                try (var peer = listener.accept()) {
                    peer.setSoTimeout(3000);
                    serve(peer);
                } catch (IOException error) {
                    throw new CompletionException(error);
                }
            });
            try (var socket = new Socket(listener.getInetAddress(), listener.getLocalPort())) {
                socket.setSoTimeout(4000);
                var events = new Frames();
                var options = new RfbOptions(new int[] {16, 1, 0, -223}, true, 16000000, true, false);
                try (var client = new RfbClient(socket.getInputStream(), socket.getOutputStream(),
                        new Credentials("fixture", "fixture", AuthMode.MAC_ACCOUNT, false), events, options)) {
                    client.connect();
                    expect(events.changedFrames == 0, "layout was published as pixels before the first image");
                    try {
                        client.loop();
                    } catch (Exception error) {
                        if (!(error instanceof EOFException)) throw error;
                    }
                    fakeMac.get(5, TimeUnit.SECONDS);
                    expect(events.changedFrames == 3, "expected two original updates and one resized update");
                    expect(client.getWidth() == RESIZED_WIDTH && client.getHeight() == RESIZED_HEIGHT, "new size was not accepted");
                    expect(client.pixelAt(0, 0) == 0xff302010, "resized update was not decoded");
                }
            }
        }
        System.out.println("PASS: Apple virtual session renders continuous updates and skips empty layout frames during resize");
    }

    private static void serve(Socket peer) throws IOException {
        var in = new DataInputStream(peer.getInputStream());
        var out = new DataOutputStream(peer.getOutputStream());
        out.write(VERSION);
        expect(Arrays.equals(in.readNBytes(12), VERSION), "Apple RFB version");
        out.write(new byte[] {1, 30});
        expect(in.readUnsignedByte() == 30, "ARD security type");
        out.writeShort(2);
        out.writeShort(16);
        byte[] modulus = new byte[16];
        Arrays.fill(modulus, (byte) 0xff);
        modulus[15] = 0x61;
        out.write(modulus);
        byte[] publicValue = new byte[16];
        publicValue[15] = 32;
        out.write(publicValue);
        in.skipNBytes(144);
        out.writeInt(0);
        expect(in.readUnsignedByte() == 0x81, "virtual display client init");
        out.writeShort(WIDTH);
        out.writeShort(HEIGHT);
        out.write(new byte[16]);
        byte[] capabilities = new byte[22];
        capabilities[9] = 4;
        out.writeInt(capabilities.length);
        out.write(capabilities);

        expect(in.readUnsignedByte() == 0x1d, "display configuration");
        in.skipNBytes(1);
        in.skipNBytes(in.readUnsignedShort());
        expect(in.readUnsignedByte() == 0, "pixel format");
        in.skipNBytes(19);
        expect(in.readUnsignedByte() == 2, "encodings");
        in.skipNBytes(1);
        in.skipNBytes(in.readUnsignedShort() * 4L);
        expect(in.readUnsignedByte() == 10, "interactive mode");
        in.skipNBytes(3);

        sendLayout(out, WIDTH, HEIGHT);
        readArming(in, WIDTH, HEIGHT);
        readFullRequest(in, WIDTH, HEIGHT);
        frameHeader(out, 1, 1, 0);
        out.write(new byte[] {1, 2, 3, 0});
        readArming(in, WIDTH, HEIGHT);
        out.writeInt(0); // Idle update, no pixel change.
        frameHeader(out, 1, 1, 0);
        out.write(new byte[] {4, 5, 6, 0});
        readArming(in, WIDTH, HEIGHT);
        sendLayout(out, RESIZED_WIDTH, RESIZED_HEIGHT);
        readArming(in, RESIZED_WIDTH, RESIZED_HEIGHT);
        readFullRequest(in, RESIZED_WIDTH, RESIZED_HEIGHT);
        frameHeader(out, 1, 1, 0);
        out.write(new byte[] {16, 32, 48, 0});
        readArming(in, RESIZED_WIDTH, RESIZED_HEIGHT);
    }

    private static void sendLayout(DataOutputStream out, int width, int height) throws IOException {
        frameHeader(out, 0, 0, 0x451);
        var layout = ByteBuffer.allocate(20);
        layout.putShort(6, (short) width).putShort(8, (short) height).putInt(14, 1);
        out.writeShort(layout.capacity());
        out.write(layout.array());
    }

    private static void readFullRequest(DataInputStream in, int width, int height) throws IOException {
        expect(in.readUnsignedByte() == 3 && in.readUnsignedByte() == 0, "full-frame request");
        in.skipNBytes(4);
        expect(in.readUnsignedShort() == width && in.readUnsignedShort() == height, "requested frame dimensions");
    }

    private static void readArming(DataInputStream in, int width, int height) throws IOException {
        expect(in.readUnsignedByte() == 9, "expected an Apple update region");
        in.skipNBytes(11);
        expect(in.readUnsignedShort() == width && in.readUnsignedShort() == height, "update region dimensions");
    }

    private static void frameHeader(DataOutputStream out, int width, int height, int encoding) throws IOException {
        out.writeShort(0);
        out.writeShort(1);
        out.writeInt(0);
        out.writeShort(width);
        out.writeShort(height);
        out.writeInt(encoding);
    }

    private static void expect(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }

    private static final class Frames implements RfbCallbacks {
        int changedFrames;
        public void onFrame(DirtyRect dirty) {
            if (dirty != null) changedFrames++;
        }
        public void onConnected(String name, int width, int height) {}
        public void onAuthenticated(String method) {}
        public void onResize(int width, int height) {}
        public void onClipboard(String text) {}
        public void onBell() {}
    }
}
