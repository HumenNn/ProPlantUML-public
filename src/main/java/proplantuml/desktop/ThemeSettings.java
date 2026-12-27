package proplantuml.desktop;

import java.awt.Color;
import java.awt.GraphicsEnvironment;
import java.util.prefs.Preferences;
import javax.swing.BorderFactory;
import javax.swing.UIManager;
import javax.swing.plaf.ColorUIResource;

final class ThemeSettings {
    private ThemeSettings(){}
    static Theme initial(){
        if(GraphicsEnvironment.isHeadless())return Theme.LIGHT;
        try{return Preferences.userRoot().node("proplantuml").getBoolean("dark",false)?Theme.DARK:Theme.LIGHT;}
        catch(SecurityException ex){return Theme.LIGHT;}
    }
    static void remember(Theme theme){
        if(GraphicsEnvironment.isHeadless())return;
        try{
            var preferences=Preferences.userRoot().node("proplantuml");
            preferences.putBoolean("dark",theme.dark);
            preferences.flush();
        }catch(SecurityException | java.util.prefs.BackingStoreException ignored){ /* Read-only user profile. Keep the current session theme. */ }
    }
    private static void set(Color color,String keys){
        for(String key:keys.split(" "))UIManager.put(key,new ColorUIResource(color));
    }
    static void defaults(Theme theme){
        set(theme.surface,"Panel.background OptionPane.background PopupMenu.background MenuItem.background "+
            "Label.background CheckBox.background Viewport.background ScrollPane.background "+
            "ComboBox.background TextArea.background TextField.background TextPane.background");
        set(theme.ink,"Label.foreground OptionPane.messageForeground MenuItem.foreground ComboBox.foreground "+
            "CheckBox.foreground TextField.foreground TextField.caretForeground TextArea.foreground "+
            "TextArea.caretForeground TextPane.foreground TextPane.selectionForeground TextField.selectionForeground "+
            "TextArea.selectionForeground MenuItem.selectionForeground List.selectionForeground");
        set(theme.selection,"TextField.selectionBackground TextArea.selectionBackground TextPane.selectionBackground "+
            "MenuItem.selectionBackground ComboBox.selectionBackground List.selectionBackground");
        set(theme.border,"SplitPane.background SplitPaneDivider.draggingColor Separator.foreground");
        set(theme.muted,"ScrollBar.thumb Button.disabledText");
        // Use predictable Swing controls for popups on both OS families.
        set(theme.surface,"List.background ToolTip.background ScrollBar.background ScrollBar.track");
        set(theme.ink,"ToolTip.foreground");
        set(theme.border,"ScrollBar.thumbShadow ScrollBar.thumbDarkShadow ScrollBar.thumbHighlight");
        UIManager.put("ToolTip.border",BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(theme.border),
                BorderFactory.createEmptyBorder(4,7,4,7)));
        set(theme.ink,"List.foreground ComboBox.selectionForeground");
        set(theme.card,"Button.background ToggleButton.background");
        set(theme.ink,"Button.foreground ToggleButton.foreground");
        set(theme.selection,"Button.select ToggleButton.select");
        UIManager.put("ButtonUI","javax.swing.plaf.basic.BasicButtonUI");
        UIManager.put("ToggleButtonUI","javax.swing.plaf.basic.BasicToggleButtonUI");
        UIManager.put("TextFieldUI","javax.swing.plaf.basic.BasicTextFieldUI");
        UIManager.put("ComboBoxUI","javax.swing.plaf.basic.BasicComboBoxUI");
        UIManager.put("ScrollBarUI","javax.swing.plaf.basic.BasicScrollBarUI");
        UIManager.put("Button.border",BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(theme.border),
                BorderFactory.createEmptyBorder(5,12,5,12)));
        UIManager.put("TextField.border",BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(theme.stroke),
                BorderFactory.createEmptyBorder(6,7,6,7)));
    }
}
