package gui.components;

import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.JComponent;

/**
 * Base of the custom-painted interactive components (buttons, chips, menu items, rows).
 * A bare JComponent exposes no accessibility information; this one is announced as a button.
 */
public abstract class Clickable extends JComponent {

    @Override
    public AccessibleContext getAccessibleContext() {
        if (accessibleContext == null) {
            accessibleContext = new AccessibleJComponent() {
                @Override
                public AccessibleRole getAccessibleRole() { return AccessibleRole.PUSH_BUTTON; }
            };
        }
        return accessibleContext;
    }
}
