---
paths:
  - "src/main/kotlin/com/timewgui/ui/**"
  - "src/main/kotlin/com/timewgui/Main.kt"
---

# UI

`DESIGN.md` is the authority on looks. What the code needs on top:

- Take colors from `LocalTimewColors.current`: every screen must work in both themes, light and dark.
- Look in `Controls.kt`, `Table.kt` and `TimewDialog.kt` before using a stock Material part, and in `Formatting.kt` before formatting a date or duration.
- Add icons to `TimewIcons.kt` as paths. The `material-icons-extended` library takes up 36 MiB, and CI fails if the `.deb` is over 90 MiB.

## Check it in the running app

A UI change is done when you have looked at a screenshot of each affected screen, in light and dark if colors changed.

**macOS:** create `$D/db` as in the recipe below, run `TIMEWARRIORDB=$D/db make dev-feedback`, then read `screenshots/latest.png`. Only the time records are isolated: settings and tasks are still the user's own, so don't change them. It needs the Screen Recording permission. The app may crash with a MetalRedrawer error on the first launch after a full rebuild; run it again.

**Linux:** `make screenshot`, `wait-window` and `dev-feedback` don't work here. Use a virtual display, with its own database, settings and tasks:

```bash
./gradlew -q packageUberJarForCurrentOS
D=$(mktemp -d); mkdir -p "$D"/{db/data,home,prefs}; touch "$D/db/timewarrior.cfg"
export TIMEWARRIORDB=$D/db DISPLAY=:97 SKIKO_RENDER_API=SOFTWARE
timew track "$(date +%F)T00:05" - "$(date +%F)T00:50" demo   # test data
Xvfb :97 -screen 0 1400x900x24 2>/dev/null & XVFB=$!
sleep 1
java -Duser.home="$D/home" -Djava.util.prefs.userRoot="$D/prefs" -jar build/compose/jars/*.jar & APP=$!
until xdotool search --name '^TimewGUI$' >/dev/null 2>&1; do sleep 1; done; sleep 3
import -window root "$D/shot.png"                            # then read it
xdotool mousemove 100 206 click 1; sleep 2                   # opens Reports, for example
kill $APP $XVFB
```

Run it in one shell call, as the variables don't outlive it. Take another display number if `:97` is in use.
