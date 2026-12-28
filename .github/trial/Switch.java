import java.util.prefs.Preferences;

/** Stores the AI access setting as the app does, from another process. */
public class Switch {
    public static void main(String[] args) throws Exception {
        Preferences node = Preferences.userRoot().node("/com/timewgui/viewmodel");
        node.putBoolean("ai_access", Boolean.parseBoolean(args[0]));
        node.flush();
    }
}
