import java.awt.Component;
import java.awt.Container;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.Window;
import java.awt.datatransfer.StringSelection;
import java.io.File;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import javax.accessibility.Accessible;
import javax.accessibility.AccessibleBundle;
import javax.accessibility.AccessibleComponent;
import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.accessibility.AccessibleState;
import javax.accessibility.AccessibleText;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/**
 * Starts TimewGUI in this JVM and answers driver.py on a Unix socket, one request per connection:
 * "tree" gives the accessibility tree as JSON lines, "shot PATH" writes a PNG of the whole display and
 * "clip TEXT" fills the clipboard.
 * Compose puts its semantics (roles, names, bounds) into that tree, so nothing in the app has to change.
 */
public class Harness {
    public static void main(String[] args) throws Exception {
        var server = ServerSocketChannel.open(StandardProtocolFamily.UNIX);
        server.bind(UnixDomainSocketAddress.of(Path.of(args[0])));
        Thread listener = new Thread(() -> serve(server), "driver");
        listener.setDaemon(true);
        listener.start();
        com.timewgui.MainKt.main(new String[0]);
    }

    private static void serve(ServerSocketChannel server) {
        while (true) {
            try (SocketChannel client = server.accept()) {
                // Until the client is done writing
                String request = new String(Channels.newInputStream(client).readAllBytes(), StandardCharsets.UTF_8);
                String answer;
                try {
                    answer = answer(request);
                } catch (Throwable e) {
                    answer = "ERROR " + e;
                }
                ByteBuffer out = StandardCharsets.UTF_8.encode(answer);
                while (out.hasRemaining()) client.write(out);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    private static String answer(String request) throws Exception {
        if (request.startsWith("shot ")) {
            var screen = new Rectangle(java.awt.Toolkit.getDefaultToolkit().getScreenSize());
            ImageIO.write(new Robot().createScreenCapture(screen), "png", new File(request.substring(5)));
            return "ok";
        }
        if (request.startsWith("clip ")) {
            java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(request.substring(5)), null);
            return "ok";
        }
        var result = new AtomicReference<>("");
        SwingUtilities.invokeAndWait(() -> {
            var out = new StringBuilder();
            for (Window window : Window.getWindows()) {
                if (window.isShowing() && window instanceof Accessible accessible) walk(accessible, 0, out);
            }
            result.set(out.toString());
        });
        return result.get();
    }

    private static void walk(Accessible accessible, int depth, StringBuilder out) {
        AccessibleContext context = accessible == null ? null : accessible.getAccessibleContext();
        if (context == null) return;
        AccessibleComponent component = context.getAccessibleComponent();
        Point at = null;
        Rectangle bounds = null;
        try {
            if (component != null) {
                at = component.getLocationOnScreen();
                bounds = component.getBounds();
            }
        } catch (RuntimeException e) {
            // Not on the screen
        }
        AccessibleText text = context.getAccessibleText();
        String value = null;
        if (text != null && context.getAccessibleEditableText() != null) {
            value = context.getAccessibleEditableText().getTextRange(0, text.getCharCount());
        }
        out.append("{\"depth\":").append(depth)
            .append(",\"role\":").append(quote(ENGLISH.get(context.getAccessibleRole())))
            .append(",\"name\":").append(quote(context.getAccessibleName()))
            .append(",\"value\":").append(quote(value))
            .append(",\"states\":").append(quote(states(context)));
        if (at != null && bounds != null) {
            out.append(",\"box\":[").append(at.x).append(',').append(at.y).append(',')
                .append(bounds.width).append(',').append(bounds.height).append(']');
        }
        out.append("}\n");
        for (int i = 0; i < context.getAccessibleChildrenCount(); i++) walk(context.getAccessibleChild(i), depth + 1, out);
    }

    private static String states(AccessibleContext context) {
        var states = context.getAccessibleStateSet();
        return states == null ? "" : Arrays.stream(states.toArray()).map(ENGLISH::get).collect(Collectors.joining(","));
    }

    /** The names of roles and states, such as "push button". Java itself gives them in the language of the system. */
    private static final Map<AccessibleBundle, String> ENGLISH = new HashMap<>();

    static {
        for (var type : List.of(AccessibleRole.class, AccessibleState.class)) {
            for (var field : type.getFields()) {
                try {
                    if (field.get(null) instanceof AccessibleBundle constant) {
                        ENGLISH.put(constant, field.getName().toLowerCase(Locale.ROOT).replace('_', ' '));
                    }
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
    }

    private static String quote(String text) {
        if (text == null) return "null";
        var out = new StringBuilder("\"");
        for (char c : text.toCharArray()) {
            if (c == '"' || c == '\\') out.append('\\').append(c);
            else if (c < ' ') out.append(String.format("\\u%04x", (int) c));
            else out.append(c);
        }
        return out.append('"').toString();
    }
}
