package com.ryuclick.desktop.ui;

import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.JComponent;

/**
 * Base de los controles pintados a mano. {@code JComponent} no trae contexto de accesibilidad,
 * así que los lectores de pantalla no los verían; aquí se les da uno con su rol.
 */
abstract class Widget extends JComponent {

    private final AccessibleRole role;

    protected Widget(AccessibleRole role) {
        this.role = role;
    }

    @Override
    public AccessibleContext getAccessibleContext() {
        if (accessibleContext == null) {
            accessibleContext = new AccessibleJComponent() {
                @Override
                public AccessibleRole getAccessibleRole() {
                    return role;
                }
            };
        }
        return accessibleContext;
    }
}
