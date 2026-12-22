package proplantuml.desktop;

import java.awt.*;
import java.util.prefs.Preferences;
import javax.swing.*;
import javax.swing.plaf.ColorUIResource;

/** All editor colours are selected on the EDT. PNG and SVG output always uses LIGHT. */
enum Theme {
    LIGHT(false), DARK(true);

    final boolean dark;
    final Color ink,accent,wire,paper,border,surface,grid,card,stroke,decision,outline,
            label,selection,keyword,comment,muted,warning,header,veil,drag;

    Theme(boolean dark){
        this.dark=dark;
        ink=choose(0x192D42,0xE7EFF7);            accent=choose(0x007A70,0x67E0C1);
        wire=choose(0x51677F,0xA7BCD1);           paper=choose(0xF5F8FB,0x101923);
        border=choose(0xDCE4EA,0x344354);         surface=choose(0xFFFFFF,0x17222F);
        grid=choose(0xDBE3EB,0x273746);           card=choose(0xFFFFFF,0x203446);
        stroke=choose(0x7197A5,0x7EA4C2);         decision=choose(0xFFF5DD,0x3A3024);
        outline=choose(0xB78021,0xF5BD60);        label=choose(0xE6F3F0,0x143B3C);
        selection=choose(0xC2E8E2,0x305A70);      keyword=choose(0x5844A2,0xC9ABFF);
        comment=choose(0x546D81,0x95AEC1);        muted=choose(0x64778A,0x8FA6BB);
        warning=choose(0xAB451E,0xFFB387);        header=choose(0x192D42,0x0C141E);
        drag=new Color(accent.getRed(),accent.getGreen(),accent.getBlue(),56);
        veil=new Color(paper.getRed(),paper.getGreen(),paper.getBlue(),175);
    }
    private Color choose(int day,int night){return new Color(dark?night:day);}

    static Theme initial(){
        if(GraphicsEnvironment.isHeadless())return LIGHT;
        try{return Preferences.userRoot().node("proplantuml").getBoolean("dark",false)?DARK:LIGHT;}
        catch(SecurityException ex){return LIGHT;}
    }
    void remember(){
        if(GraphicsEnvironment.isHeadless())return;
        try{
            var preferences=Preferences.userRoot().node("proplantuml");
            preferences.putBoolean("dark",dark);
            preferences.flush();
        }catch(SecurityException | java.util.prefs.BackingStoreException ignored){ /* Read-only user profile. Keep the current session theme. */ }
    }
    private static void set(Color color,String keys){
        for(String key:keys.split(" "))UIManager.put(key,new ColorUIResource(color));
    }
    void defaults(){
        set(surface,"Panel.background OptionPane.background PopupMenu.background MenuItem.background "+
            "Label.background CheckBox.background Viewport.background ScrollPane.background "+
            "ComboBox.background TextArea.background TextField.background TextPane.background");
        set(ink,"Label.foreground OptionPane.messageForeground MenuItem.foreground ComboBox.foreground "+
            "CheckBox.foreground TextField.foreground TextField.caretForeground TextArea.foreground "+
            "TextArea.caretForeground TextPane.foreground TextPane.selectionForeground TextField.selectionForeground "+
            "TextArea.selectionForeground MenuItem.selectionForeground List.selectionForeground");
        set(selection,"TextField.selectionBackground TextArea.selectionBackground TextPane.selectionBackground "+
            "MenuItem.selectionBackground ComboBox.selectionBackground List.selectionBackground");
        set(border,"SplitPane.background SplitPaneDivider.draggingColor Separator.foreground");
        set(muted,"ScrollBar.thumb Button.disabledText");
        // Use predictable Swing controls for popups on both OS families.
        set(surface,"List.background ToolTip.background ScrollBar.background ScrollBar.track");
        set(ink,"ToolTip.foreground");
        set(border,"ScrollBar.thumbShadow ScrollBar.thumbDarkShadow ScrollBar.thumbHighlight");
        UIManager.put("ToolTip.border",BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(border),
                BorderFactory.createEmptyBorder(4,7,4,7)));
        set(ink,"List.foreground ComboBox.selectionForeground");
        set(card,"Button.background ToggleButton.background");
        set(ink,"Button.foreground ToggleButton.foreground");
        set(selection,"Button.select ToggleButton.select");
        UIManager.put("ButtonUI","javax.swing.plaf.basic.BasicButtonUI");
        UIManager.put("ToggleButtonUI","javax.swing.plaf.basic.BasicToggleButtonUI");
        UIManager.put("TextFieldUI","javax.swing.plaf.basic.BasicTextFieldUI");
        UIManager.put("ComboBoxUI","javax.swing.plaf.basic.BasicComboBoxUI");
        UIManager.put("ScrollBarUI","javax.swing.plaf.basic.BasicScrollBarUI");
        UIManager.put("Button.border",BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(border),
                BorderFactory.createEmptyBorder(5,12,5,12)));
        UIManager.put("TextField.border",BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(stroke),
                BorderFactory.createEmptyBorder(6,7,6,7)));
    }
}
