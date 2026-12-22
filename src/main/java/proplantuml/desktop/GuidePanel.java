package proplantuml.desktop;

import java.awt.*;
import javax.swing.*;
import proplantuml.layout.Scene;

/** A read-only guide. The illustration uses a separate scene built from the sample. */
final class GuidePanel extends JPanel {
    GuidePanel(SyntaxGuide guide,Theme theme,int width){
        super(new BorderLayout(0,12));
        setBackground(theme.surface);

        var rules=text(guide.rules,theme);
        rules.setLineWrap(true);
        rules.setWrapStyleWord(true);
        rules.setBorder(BorderFactory.createEmptyBorder(5,7,5,7));
        rules.setSize(width,Short.MAX_VALUE);
        rules.setPreferredSize(new Dimension(width,rules.getPreferredSize().height));
        add(rules,BorderLayout.NORTH);

        var example=new JPanel(new GridLayout(1,2,12,0));
        example.setBackground(theme.surface);
        example.setPreferredSize(new Dimension(width,305));
        example.add(section("Диаграмма из примера",new Illustration(guide.scene(),theme),theme));

        var code=text(guide.source,theme);
        code.setName("guide-code");
        code.setFont(new Font(Font.MONOSPACED,Font.PLAIN,13));
        code.setBorder(BorderFactory.createEmptyBorder(8,9,8,9));
        code.setBackground(theme.paper);
        code.setCaretPosition(0);
        example.add(section("Код примера",new JScrollPane(code),theme));
        add(example,BorderLayout.CENTER);
    }

    private static JTextArea text(String value,Theme theme){
        var area=new JTextArea(value);
        area.setEditable(false);
        area.setBackground(theme.surface);
        area.setForeground(theme.ink);
        area.setSelectionColor(theme.selection);
        area.setSelectedTextColor(theme.ink);
        area.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,13));
        return area;
    }

    private static JPanel section(String title,JComponent content,Theme theme){
        var panel=new JPanel(new BorderLayout(0,5));
        panel.setBackground(theme.surface);
        var label=new JLabel(Language.tr(title));
        label.setForeground(theme.ink);
        label.setFont(label.getFont().deriveFont(Font.BOLD));
        label.setLabelFor(content);
        panel.add(label,BorderLayout.NORTH);
        content.setBorder(BorderFactory.createLineBorder(theme.border));
        panel.add(content,BorderLayout.CENTER);
        return panel;
    }

    private static final class Illustration extends JComponent {
        private final Scene scene;
        private final Theme theme;

        Illustration(Scene scene,Theme theme){
            this.scene=scene;this.theme=theme;
        }

        @Override protected void paintComponent(Graphics graphics){
            var g=(Graphics2D)graphics.create();
            try{
                g.setColor(theme.paper);
                g.fillRect(0,0,getWidth(),getHeight());
                var bounds=scene.bounds();
                double scale=Math.min(1,Math.min((getWidth()-12)/bounds.getWidth(),
                        (getHeight()-12)/bounds.getHeight()));
                if(scale<=0)return;
                g.translate(getWidth()/2.0,getHeight()/2.0);
                g.scale(scale,scale);
                g.translate(-bounds.getCenterX(),-bounds.getCenterY());
                Painter.draw(g,scene,null,false,theme);
            }finally{g.dispose();}
        }
    }
}
