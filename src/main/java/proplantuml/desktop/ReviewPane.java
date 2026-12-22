package proplantuml.desktop;

import javax.swing.*;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import javax.swing.plaf.basic.ComboPopup;
import java.awt.*;
import java.awt.event.*;
import java.util.EnumSet;
import java.util.function.IntConsumer;
import proplantuml.activity.Review.*;

/** Only fixed messages and line numbers reach Swing labels. */
final class ReviewPane extends JPanel {
    final JButton toggle=new JButton("Проверка");
    final JComboBox<Type> type=new JComboBox<>(Type.values());
    final EnumSet<Rule> enabled=EnumSet.complementOf(EnumSet.of(Rule.ASYNC));
    final DefaultListModel<Issue> rows=new DefaultListModel<>();
    final JButton exampleButton=new JButton("Пример исправления");
    final JList<Issue> list=new JList<>(rows){
        @Override public boolean getScrollableTracksViewportWidth(){return true;}
    };
    final JLabel summary=new JLabel();
    final JScrollPane scroll=new JScrollPane(list);
    final JLayeredPane results=new JLayeredPane(){
        @Override public void doLayout(){
            scroll.setBounds(0,0,getWidth(),getHeight());
            scroll.doLayout();
            layoutExampleButton();
        }
    };
    final JPanel bar=new JPanel(new FlowLayout(FlowLayout.LEFT,8,2));
    private Theme theme=Theme.LIGHT;
    private Report report;
    ReviewPane(Runnable refresh,IntConsumer jump){
        super(new BorderLayout());
        var settings=new JButton("Правила…");
        var close=new JButton("×");
        bar.add(type);bar.add(settings);bar.add(summary);bar.add(close);
        add(bar,BorderLayout.NORTH);add(results);
        setPreferredSize(new Dimension(500,156));setVisible(false);
        toggle.addActionListener(e->{setVisible(!isVisible());revalidate();});
        close.addActionListener(e->toggle.doClick());
        type.setMaximumRowCount(Type.values().length);
        type.setRenderer(new DefaultListCellRenderer(){
            @Override public Component getListCellRendererComponent(JList<?> l,Object value,int index,boolean selected,boolean focus){
                super.getListCellRendererComponent(l,value,index,selected,focus);
                setToolTipText(value instanceof Type item?item.tooltip():null);
                return this;
            }
        });
        type.setToolTipText(Type.AUTO.tooltip());
        type.addPopupMenuListener(new PopupMenuListener(){
            @Override public void popupMenuWillBecomeVisible(PopupMenuEvent e){
                if(type.getUI().getAccessibleChild(type,0) instanceof ComboPopup popup)
                    ToolTipManager.sharedInstance().registerComponent(popup.getList());
            }
            @Override public void popupMenuWillBecomeInvisible(PopupMenuEvent e){}
            @Override public void popupMenuCanceled(PopupMenuEvent e){}
        });
        type.addActionListener(e->{
            Type selected=choice();
            type.setToolTipText(selected==null?null:selected.tooltip());
            refresh.run();
        });
        settings.addActionListener(e->{
            var menu=new JPopupMenu();
            for(var rule:Rule.values()){
                var item=new JCheckBoxMenuItem(Language.tr(rule.toString()),enabled.contains(rule));
                item.setEnabled(rule!=Rule.CORE);
                item.addActionListener(x->{if(item.isSelected())enabled.add(rule);else enabled.remove(rule);showReport(report);});
                menu.add(item);
            }
            menu.show(settings,0,settings.getHeight());
        });
        exampleButton.setVisible(false);
        exampleButton.setMargin(new Insets(0,8,0,8));
        exampleButton.addActionListener(e->showExample(list.getSelectedValue()));
        results.add(scroll,JLayeredPane.DEFAULT_LAYER);
        results.add(exampleButton,JLayeredPane.PALETTE_LAYER);
        scroll.getViewport().addChangeListener(e->layoutExampleButton());
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setFixedCellHeight(32);
        list.setCellRenderer((source,item,index,selected,focus)->{
            var label=new JLabel((Language.english?"  "+Language.readable(item.level()):switch(item.level()){case ERROR->"  Ошибка";case WARN->"  Внимание";case TIP->"  Совет";})+
                "   ·   "+(item.row()+1)+"    "+Language.hint(item.hint()));
            label.setFont(source.getFont().deriveFont(Font.PLAIN,13f));label.setOpaque(true);
            label.setBackground(selected?theme.label:theme.surface);
            label.setForeground(switch(item.level()){case ERROR->theme.warning;case WARN->theme.dark?new Color(0xFFD579):new Color(0x945800);case TIP->theme.dark?new Color(0x97CFFF):new Color(0x1759A6);});
            if(selected)label.setBorder(BorderFactory.createEmptyBorder(0,0,0,exampleButton.getPreferredSize().width+12));
            label.setToolTipText(Language.hint(item.hint()));
            return label;
        });
        ToolTipManager.sharedInstance().registerComponent(list);
        list.addListSelectionListener(e->{if(!e.getValueIsAdjusting())layoutExampleButton();});
        list.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER,InputEvent.SHIFT_DOWN_MASK),"showExample");
        list.getActionMap().put("showExample",new AbstractAction(){
            @Override public void actionPerformed(ActionEvent e){showExample(list.getSelectedValue());}
        });
        list.addMouseListener(new MouseAdapter(){public void mouseClicked(MouseEvent e){
            int i=list.locationToIndex(e.getPoint());
            if(i>=0&&list.getCellBounds(i,i).contains(e.getPoint()))jump.accept(rows.get(i).row());
        }});
        list.addKeyListener(new KeyAdapter(){public void keyPressed(KeyEvent e){
            if(e.getKeyCode()==KeyEvent.VK_ENTER&&!e.isShiftDown()&&list.getSelectedValue()!=null)jump.accept(list.getSelectedValue().row());
        }});
    }
    private void layoutExampleButton(){
        int index=list.getSelectedIndex();
        Rectangle row=index<0?null:list.getCellBounds(index,index);
        Rectangle visible=scroll.getViewport().getViewRect();
        boolean onScreen=row!=null&&visible.width>0&&row.y>=visible.y&&row.y+row.height<=visible.y+visible.height;
        exampleButton.setVisible(onScreen);
        if(onScreen){
            int width=exampleButton.getPreferredSize().width;
            var point=SwingUtilities.convertPoint(list,Math.max(0,visible.width-width-6),row.y+3,results);
            exampleButton.setBounds(point.x,point.y,width,row.height-6);
        }
    }
    private void showExample(Issue issue){
        if(issue==null)return;
        var content=new JPanel(new BorderLayout(0,10));
        content.setBackground(theme.surface);
        var text=new JTextArea(Language.hint(issue.hint())+"\n\n"+issue.example().instructions(),6,52);
        text.setEditable(false);text.setLineWrap(true);text.setWrapStyleWord(true);
        text.setBackground(theme.surface);text.setForeground(theme.ink);
        content.add(text,BorderLayout.NORTH);
        if(!issue.example().code().isEmpty()){
            var code=new JTextArea(issue.example().code(),(int)issue.example().code().lines().count(),52);
            code.setEditable(false);code.setFont(new Font(Font.MONOSPACED,Font.PLAIN,13));
            code.setBackground(theme.paper);code.setForeground(theme.ink);
            content.add(new JScrollPane(code),BorderLayout.CENTER);
        }
        JOptionPane.showMessageDialog(this,content,exampleButton.getText(),JOptionPane.PLAIN_MESSAGE);
    }
    void apply(Theme t){
        theme=t;bar.setBackground(t.surface);list.setBackground(t.surface);scroll.getViewport().setBackground(t.surface);
        scroll.setBorder(BorderFactory.createLineBorder(t.border));
        exampleButton.setBackground(t.card);exampleButton.setForeground(t.accent);
        exampleButton.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(t.border),
                BorderFactory.createEmptyBorder(2,8,2,8)));
        summary.setForeground(t.ink);toggle.setForeground(t.accent);toggle.setBackground(t.surface);
        for(Component c:bar.getComponents()){c.setBackground(t.surface);c.setForeground(t.ink);}
    }
    void language(){exampleButton.setText(Language.tr("Пример исправления"));type.repaint();showReport(report);}
    Type choice(){return (Type)type.getSelectedItem();}
    void showReport(Report value){
        var selected=list.getSelectedValue();
        report=value;rows.clear();
        if(value==null){
            summary.setToolTipText(null);
            summary.setText(Language.tr("Проверяем…"));toggle.setText(Language.tr("Проверка…"));return;
        }
        int errors=0,warnings=0;
        for(var item:value.issues())if(enabled.contains(item.rule())){
            rows.addElement(item);
            if(item.level()==Level.ERROR)errors++;
            if(item.level()==Level.WARN)warnings++;
        }
        int tips=rows.size()-errors-warnings;
        summary.setToolTipText(value.type().tooltip());
        String counts=Language.english?"Errors "+errors+"    Warnings "+warnings+"    Tips "+tips:
            rows.isEmpty()?"Замечаний по выбранным правилам нет":
            "Ошибок "+errors+"    Предупреждений "+warnings+"    Советов "+tips;
        summary.setText(value.type()+"   ·   "+counts);
        toggle.setText((Language.english?"Review":"Проверка")+" · "+rows.size());
        if(!rows.isEmpty()){
            int index=selected==null?-1:rows.indexOf(selected);
            list.setSelectedIndex(Math.max(0,index));
        }
    }
}
