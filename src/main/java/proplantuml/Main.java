package proplantuml;

import proplantuml.desktop.Workspace;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;

public final class Main {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(()->{
            JFrame window=new JFrame("ProPlantUML");
            window.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
            Workspace workbench=new Workspace(window);
            window.addWindowListener(new WindowAdapter(){
                public void windowClosing(WindowEvent e){workbench.close(true);}
            });
            window.setContentPane(workbench);
            var screen=GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
            window.setMinimumSize(new Dimension(880,560));
            window.setSize(Math.min(1440,screen.width),Math.min(920,screen.height));
            window.setLocationRelativeTo(null);
            window.setVisible(true);
            workbench.recover();
        });
    }
}
