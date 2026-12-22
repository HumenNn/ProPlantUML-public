package proplantuml.desktop;

import java.awt.*;
import java.awt.event.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.*;
import javax.swing.event.*;

/** A local command and diagram index. Diagram text is always rendered as plain text. */
final class CommandSearch {
    record Entry(String label,Runnable action){}
    private final List<Entry> entries=new ArrayList<>();
    private final JTextField query=new JTextField();
    private final DefaultListModel<Entry> matches=new DefaultListModel<>();
    private final JList<Entry> list=new JList<>(matches);

    void command(String name,Runnable action){add(Language.tr(name),action);}
    void add(String label,Runnable action){entries.add(new Entry(label,action));}

    void filter(String text){
        String term=text.strip().toLowerCase(Locale.ROOT);
        matches.clear();
        for(Entry entry:entries)
            if(entry.label().toLowerCase(Locale.ROOT).contains(term))matches.addElement(entry);
        if(!matches.isEmpty())list.setSelectedIndex(0);
    }

    private void step(int direction){
        if(matches.isEmpty())return;
        int next=Math.floorMod(list.getSelectedIndex()+direction,matches.size());
        list.setSelectedIndex(next);
        list.ensureIndexIsVisible(next);
    }

    void show(Component parent,Theme theme){
        show(parent,theme,Language.tr("Поиск команд и объектов…"));
    }

    void show(Component parent,Theme theme,String title){
        var dialog=new JDialog(SwingUtilities.getWindowAncestor(parent),
                title,Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        var body=new JPanel(new BorderLayout(0,8));
        body.setBorder(BorderFactory.createEmptyBorder(12,12,12,12));
        body.setBackground(theme.surface);
        query.setBackground(theme.paper);
        query.setForeground(theme.ink);
        query.setCaretColor(theme.accent);
        query.setPreferredSize(new Dimension(460,34));
        query.getAccessibleContext().setAccessibleName(dialog.getTitle());
        list.setBackground(theme.paper);
        list.setFixedCellHeight(30);
        list.setFixedCellWidth(440);
        list.setCellRenderer((source,item,index,selected,focus)->{
            var label=new JLabel();
            label.putClientProperty("html.disable",true);
            label.setText(item.label());
            label.setBorder(BorderFactory.createEmptyBorder(0,9,0,9));
            label.setOpaque(true);
            label.setBackground(selected?theme.label:theme.paper);
            label.setForeground(selected?theme.accent:theme.ink);
            return label;
        });
        Runnable accept=()->{
            var match=list.getSelectedValue();
            if(match==null)return;
            dialog.dispose();
            SwingUtilities.invokeLater(match.action());
        };
        query.getDocument().addDocumentListener(new DocumentListener(){
            public void changedUpdate(DocumentEvent e){filter(query.getText());}
            public void insertUpdate(DocumentEvent e){changedUpdate(e);}
            public void removeUpdate(DocumentEvent e){changedUpdate(e);}
        });
        query.addKeyListener(new KeyAdapter(){
            @Override public void keyPressed(KeyEvent event){
                switch(event.getKeyCode()){
                    case KeyEvent.VK_UP -> step(-1);
                    case KeyEvent.VK_DOWN -> step(1);
                    default -> {return;}
                }
                event.consume();
            }
        });
        list.addMouseListener(new MouseAdapter(){
            @Override public void mouseClicked(MouseEvent event){
                int index=list.locationToIndex(event.getPoint());
                if(index>=0&&SwingUtilities.isLeftMouseButton(event)
                        &&list.getCellBounds(index,index).contains(event.getPoint()))accept.run();
            }
        });
        query.addActionListener(e->accept.run());
        list.registerKeyboardAction(e->accept.run(),KeyStroke.getKeyStroke("ENTER"),JComponent.WHEN_FOCUSED);
        body.registerKeyboardAction(e->dialog.dispose(),KeyStroke.getKeyStroke("ESCAPE"),JComponent.WHEN_IN_FOCUSED_WINDOW);
        body.add(query,BorderLayout.NORTH);
        body.add(new JScrollPane(list));
        var hint=new JLabel(Language.tr("↑ ↓  Выбор     Enter  Выполнить     Esc  Закрыть"));
        hint.setForeground(theme.muted);
        body.add(hint,BorderLayout.SOUTH);
        filter("");
        dialog.setContentPane(body);
        dialog.pack();
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);
    }
}
