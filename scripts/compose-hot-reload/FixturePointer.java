import java.awt.Component;
import java.awt.EventQueue;
import java.awt.Frame;
import java.awt.Point;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import javax.swing.SwingUtilities;

/** One-shot pointer input for the isolated manual fixture window; never changes application state directly. */
public final class FixturePointer {
    public static void agentmain(String args) throws Exception {
        String[] fields = args.split(",");
        if (fields.length != 3) throw new IllegalArgumentException("Expected hover|click,x,y");
        int[] events = switch (fields[0]) {
            case "hover" -> new int[] { MouseEvent.MOUSE_MOVED };
            case "click" -> new int[] { MouseEvent.MOUSE_MOVED, MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED };
            default -> throw new IllegalArgumentException("Unknown pointer action: " + fields[0]);
        };
        int x = Integer.parseInt(fields[1]), y = Integer.parseInt(fields[2]);
        System.out.println("POINTER_ACTION " + fields[0]);
        for (int type : events) {
            EventQueue.invokeAndWait(() -> {
                Frame frame = null;
                for (Frame candidate : Frame.getFrames()) {
                    if (candidate.isShowing() && candidate.getTitle().equals("KMP Harness")) {
                        if (frame != null) throw new IllegalStateException("Ambiguous fixture window");
                        frame = candidate;
                    }
                }
                if (frame == null) throw new IllegalStateException("No fixture window");
                Component target = SwingUtilities.getDeepestComponentAt(frame, x, y);
                if (target == null) throw new IllegalArgumentException("Point outside fixture window");
                Point local = SwingUtilities.convertPoint(frame, x, y, target);
                Point screen = frame.getLocationOnScreen();
                boolean motion = type == MouseEvent.MOUSE_MOVED;
                System.out.println("POINTER " + type + " " + target.getClass().getName() + " " + local);
                target.dispatchEvent(new MouseEvent(target, type, System.currentTimeMillis(),
                    type == MouseEvent.MOUSE_PRESSED ? InputEvent.BUTTON1_DOWN_MASK : 0,
                    local.x, local.y, screen.x + x, screen.y + y, motion ? 0 : 1, false,
                    motion ? MouseEvent.NOBUTTON : MouseEvent.BUTTON1));
            });
            Thread.sleep(120);
        }
    }
}
