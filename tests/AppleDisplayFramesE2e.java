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
    private static final int FINAL_WIDTH = 1024;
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
                    events.client = client;
                    client.connect();
                    expect(events.changedFrames == 0, "layout was published as pixels before the first image");
                    try {
                        client.loop();
                    } catch (Exception error) {
                        if (!(error instanceof EOFException)) throw error;
                    }
                    fakeMac.get(5, TimeUnit.SECONDS);
                    expect(events.changedFrames == 4, "expected two original updates and two resized updates");
                    expect(events.activeSamples == 1, "only the slow, substantial incremental frame should count");
                    expect(events.activeReceiveNanos >= 150_000_000L, "throttled frame did not register its read time");
                    expect(events.resizedPixel == 0xff302010, "resized update was not decoded");
                    expect(client.getWidth() == FINAL_WIDTH && client.getHeight() == RESIZED_HEIGHT,
                            "mixed layout and pixel update did not change the geometry");
                    expect(client.pixelAt(FINAL_WIDTH - 1, 0) == 0xff605040,
                            "pixel after the layout rectangle was decoded using the wrong geometry");
                }
            }
        }
        System.out.println("PASS: Apple virtual session renders continuous updates and skips empty layout frames during resize");
        initialVirtualSizeRequest();
    }

    /** A size requested before connect() must reach the Mac after the first layout. */
    private static void initialVirtualSizeRequest() throws Exception {
        try (var listener = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            var fakeMac = CompletableFuture.runAsync(() -> {
                try (var peer = listener.accept()) {
                    peer.setSoTimeout(3000);
                    serveInitialSize(peer);
                } catch (Throwable error) {
                    error.printStackTrace();
                    throw new CompletionException(error);
                }
            });
            try (var socket = new Socket(listener.getInetAddress(), listener.getLocalPort())) {
                socket.setSoTimeout(4000);
                var events = new Frames();
                var options = new RfbOptions(new int[] {16, 1, 0, -223}, true, 16000000, true, false);
                try (var client = new RfbClient(socket.getInputStream(), socket.getOutputStream(),
                        new Credentials("fixture", "fixture", AuthMode.MAC_ACCOUNT, false), events, options)) {
                    events.client = client;
                    client.requestVirtualDisplaySize$app_debug(960, 720);
                    client.connect();
                    try {
                        client.loop();
                    } catch (Exception error) {
                        if (!(error instanceof EOFException)) throw error;
                    }
                    fakeMac.get(5, TimeUnit.SECONDS);
                    expect(client.getWidth() == 960 && client.getHeight() == 720,
                            "the initially requested virtual size was not applied");
                    expect(events.changedFrames == 1, "expected one pixel frame after the size request");
                    expect(client.pixelAt(0, 0) == 0xff302010, "pixel after the initial resize was not decoded");
                }
            }
        }
        System.out.println("PASS: an initial virtual size request is sent after the first layout and applied");
    }

    private static void serveInitialSize(Socket peer) throws IOException {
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

        expect(in.readUnsignedByte() == 0x1d, "initial display configuration");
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
        readArming(in, 1, 1);
        int[] requested = readDisplayConfiguration(in);
        expect(requested[0] == 960 && requested[1] == 720,
                "the pending virtual size was not sent after the first layout");
        sendLayout(out, 960, 720);
        readArming(in, 960, 720);
        readFullRequest(in, 960, 720);
        frameHeader(out, 1, 1, 0);
        out.write(new byte[] {16, 32, 48, 0});
        readArming(in, 960, 720);
    }

    private static int[] readDisplayConfiguration(DataInputStream in) throws IOException {
        expect(in.readUnsignedByte() == 0x1d, "dynamic display configuration");
        in.skipNBytes(1);
        int length = in.readUnsignedShort();
        var fields = ByteBuffer.wrap(in.readNBytes(length));
        expect(fields.getInt(130) == 1, "display configuration should be dynamic");
        return new int[] { fields.getInt(164), fields.getInt(168) };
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
        frameHeader(out, WIDTH / 2, HEIGHT / 2, 0);
        try {
            Thread.sleep(240);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IOException(error);
        }
        out.write(new byte[WIDTH * HEIGHT]);
        readArming(in, WIDTH, HEIGHT);
        sendLayout(out, RESIZED_WIDTH, RESIZED_HEIGHT);
        readArming(in, RESIZED_WIDTH, RESIZED_HEIGHT);
        readFullRequest(in, RESIZED_WIDTH, RESIZED_HEIGHT);
        frameHeader(out, 1, 1, 0);
        out.write(new byte[] {16, 32, 48, 0});
        readArming(in, RESIZED_WIDTH, RESIZED_HEIGHT);

        out.writeShort(0);
        out.writeShort(2);
        writeLayoutRectangle(out, FINAL_WIDTH, RESIZED_HEIGHT);
        writeRectangleHeader(out, FINAL_WIDTH - 1, 1, 1, 0);
        out.write(new byte[] {64, 80, 96, 0});
        readArming(in, FINAL_WIDTH, RESIZED_HEIGHT);
        readFullRequest(in, FINAL_WIDTH, RESIZED_HEIGHT);
    }

    private static void sendLayout(DataOutputStream out, int width, int height) throws IOException {
        out.writeShort(0);
        out.writeShort(1);
        writeLayoutRectangle(out, width, height);
    }

    private static void writeLayoutRectangle(DataOutputStream out, int width, int height) throws IOException {
        writeRectangleHeader(out, 0, 0, 0, 0x451);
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
        writeRectangleHeader(out, 0, width, height, encoding);
    }

    private static void writeRectangleHeader(DataOutputStream out, int x, int width, int height, int encoding)
            throws IOException {
        out.writeShort(x);
        out.writeShort(0);
        out.writeShort(width);
        out.writeShort(height);
        out.writeInt(encoding);
    }

    private static void expect(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }

    private static final class Frames implements RfbCallbacks {
        RfbClient client;
        int changedFrames;
        int activeSamples;
        int resizedPixel;
        long activeReceiveNanos;

        public void onFrame(DirtyRect dirty) {
            if (dirty == null) return;
            changedFrames++;
            if (client.getWidth() == RESIZED_WIDTH) resizedPixel = client.pixelAt(0, 0);
            long sample = client.getActiveFrameReceiveNanos$app_debug();
            if (sample > 0) {
                activeSamples++;
                activeReceiveNanos = sample;
            }
        }
        public void onConnected(String name, int width, int height) {}
        public void onAuthenticated(String method) {}
        public void onResize(int width, int height) {}
        public void onClipboard(String text) {}
        public void onCursor(RemoteCursor cursor) {}
        public void onBell() {}
    }
}
