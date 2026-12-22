package proplantuml.desktop;

import proplantuml.activity.*;
import proplantuml.activity.Model.*;
import proplantuml.activity.Changes.Slot;
import proplantuml.layout.Scene.Edge;
import java.awt.*;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;
import static proplantuml.activity.Model.Kind.*;

/** UI for explicit structural commands. Only Changes writes source ranges. */
final class Tools implements Board.Actions {
    final Board board=new Board(this);
    final CodePane code;
    final Consumer<Changes.Plan> commit;
    final JLabel status,zoom;
    Tools(CodePane code,Consumer<Changes.Plan> commit,JLabel status,JLabel zoom){
        this.code=code;this.commit=commit;this.status=status;this.zoom=zoom;
    }
    boolean ready;
    Consumer<String> links;
    Runnable openStyle=()->{};
    private Model model(){return board.scene.model();}
    private Changes changes(){return new Changes(model());}
    public void insert(Changes.Plan plan){run(()->commit.accept(plan));}
    public void scaleChanged(double scale){zoom.setText(Math.round(100*scale)+"%");}
    public void note(String text){status.setText(Language.tr(text));}
    public void select(Node n){code.showRow(n.line());}
    private void run(Runnable task){
        if(!ready){note("Сначала исправьте исходный текст");return;}
        try{task.run();}catch(IllegalArgumentException ex){note(ex.getMessage());Toolkit.getDefaultToolkit().beep();}
    }

    private boolean confirm(String title,Object content){
        return JOptionPane.showConfirmDialog(board,content,Language.tr(title),JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE)==JOptionPane.OK_OPTION;
    }
    private String[] ask(String title,String... pairs){
        JPanel form=new JPanel(new GridLayout(0,1,0,4));
        JTextField[] values=new JTextField[pairs.length/2];
        for(int i=0;i<values.length;i++){
            form.add(new JLabel(Language.tr(pairs[2*i])));
            values[i]=new JTextField(pairs[2*i+1],32);
            form.add(values[i]);
        }
        values[0].selectAll();
        SwingUtilities.invokeLater(()->values[0].requestFocusInWindow());
        if(!confirm(title,form))return null;
        return java.util.Arrays.stream(values).map(JTextField::getText).toArray(String[]::new);
    }
    private static void item(JPopupMenu menu,String text,Runnable op){
        JMenuItem entry=new JMenuItem(Language.tr(text));entry.addActionListener(e->op.run());menu.add(entry);
    }

    public void edit(Node n){run(()->{
        if(n==null || n.kind()==START || n.kind()==STOP || n.kind()==FORK)return;
        if(n.kind()==COMPONENT && Stencil.of(n.b()).glyph==Stencil.Glyph.CLASS_BOX){
            String[] fields=n.label().split("\\\\n",3);
            String[] values=ask("Класс","Название",fields[0],"Атрибуты",fields.length>1?fields[1]:"",
                    "Операции",fields.length>2?fields[2]:"");
            if(values!=null){
                String label=Changes.field(values[0],"\"")+(values[1].isBlank()&&values[2].isBlank()?"":"\\n"+values[1]+"\\n"+values[2]);
                commit.accept(changes().rename(n,label,n.a(),n.b()));
            }
            return;
        }
        boolean decision=n.kind()==IF||n.kind()==WHILE;
        String[] result=decision?ask("Условие","Вопрос",n.label(),"Первый выход",n.a(),"Второй выход",n.b())
            :ask("Редактирование",Language.tr("Подпись"),n.label());
        if(result!=null)commit.accept(changes().rename(n,result[0],decision?result[1]:n.a(),decision?result[2]:n.b()));
    });}
    public void relocate(Node n,Pin pin){run(()->commit.accept(changes().pin(n,pin)));}
    public void move(Node n,Slot slot){run(()->{
        var plan=changes().move(n,slot);
        if(!plan.edits().isEmpty() && confirm("Изменить порядок выполнения",
                "Перенести блок из строки "+(n.line()+1)+"?\n"+slot.description()+" · строка "+(slot.row()+1)))
            commit.accept(plan);
    });}
    void reset(){run(()->{
        var plan=changes().clear();
        if(plan.edits().isEmpty()){note("Все позиции уже автоматические");return;}
        if(confirm("Автораскладка","Сбросить закреплённые позиции: "+plan.edits().size()+"?"))commit.accept(plan);
    });}
    void delete(Node n,int keep){run(()->{
        if(n==null||n.kind()==START)return;
        Changes.Plan plan=changes().delete(n,keep);
        StringBuilder preview=new StringBuilder();
        for(var e:plan.edits()){
            e.expected().lines().forEach(s->preview.append("− ").append(s).append('\n'));
            e.replacement().lines().forEach(s->preview.append("+ ").append(s).append('\n'));
        }
        JTextArea view=new JTextArea(preview.toString(),Math.min(14,preview.toString().lines().toList().size()+1),44);
        view.setEditable(false);
        if(confirm("Подтвердите изменения",new JScrollPane(view)))commit.accept(plan);
    });}

    private Slot defaultSlot(){
        Node target=board.selection;
        if(target!=null && !target.endpoint() && !target.relation() && target.kind()!=START) {
            for(Edge e:board.scene.edges())if(e.slot()!=null && e.slot().row()==model().attached(target.line()))
                return e.slot();
        }
        Node last=model().roots().getLast();
        if(last.kind()==STOP)return changes().before(last);
        return board.scene.edges().stream().map(Edge::slot).filter(java.util.Objects::nonNull).findFirst().orElseThrow();
    }
    void add(Kind kind,Slot slot){run(()->{
        if(model().profile()!=Profile.ACTIVITY) {interaction(kind==ACTION);return;}
        Slot target=slot==null?defaultSlot():slot;
        String block;
        switch(kind) {
            case IF,WHILE -> {
                boolean loop=kind==WHILE;
                String[] result=loop?ask("Цикл","Условие","Нужен повтор?","Действие","Повторить запрос"):
                        ask("Новое условие","Вопрос","Ответ получен?","Если да","Обработать ответ","Если нет","Вернуть ошибку");
                if(result==null)return;
                String head=Changes.field(result[0],"()"),action=Changes.field(result[1],";");
                block=loop?"while ("+head+") is (да)\n  :"+action+";\nendwhile (нет)":
                        "if ("+head+") then (да)\n  :"+action+";\nelse (нет)\n  :"+Changes.field(result[2],";")+";\nendif";
            }
            case FORK -> block="fork\n  :Первое действие;\nfork again\n  :Второе действие;\nend fork";
            case STOP -> block="stop";
            default -> {
                String[] result=ask("Новое действие · "+target.description(),Language.tr("Подпись"),"Новый шаг");
                if(result==null)return;
                block=":"+Changes.field(result[0],";")+";";
            }
        }
        commit.accept(changes().insert(target,block));
    });}

    private void interaction(boolean endpoint){
        boolean sequence=model().profile()==Profile.SEQUENCE;
        List<Node> people=model().roots().stream().filter(Node::endpoint).toList();
        int at=model().endRow();
        String block;
        if(endpoint){
            String[] fields=ask(sequence?"Участник":"Компонент","Название","Сервис","Алиас","Service"+(people.size()+1));
            if(fields==null)return;
            String name=Changes.field(fields[0],sequence?"\"":"[]");
            if(!fields[1].matches("[A-Za-z_][A-Za-z_0-9]*"))throw new IllegalArgumentException("Алиас должен быть латиницей без пробелов");
            block=(sequence?"participant \""+name+"\"":"["+name+"]")+" as "+fields[1];
            if(!people.isEmpty())at=people.getLast().last()+1;
        }else{
            if(people.isEmpty()){note("Сначала добавьте фигуры");return;}
            String[] ids=people.stream().map(Node::a).toArray(String[]::new);
            var from=new JComboBox<>(ids);var to=new JComboBox<>(ids);
            to.setSelectedIndex(Math.min(1,ids.length-1));
            var label=new JTextField("Запрос",28);var dashed=new JCheckBox(Language.tr("Пунктирная линия"));
            if(!confirm("Добавить связь",new Object[]{Language.tr("Откуда"),from,Language.tr("Куда"),to,Language.tr("Подпись"),label,dashed}))return;
            block=from.getSelectedItem()+(dashed.isSelected()?(sequence?" --> ":" ..> "):(sequence?" -> ":" --> "))
                    +to.getSelectedItem()+" : "+Changes.field(label.getText(),"");
        }
        if(sequence&&!endpoint&&board.selection!=null&&
                (board.selection.kind()==FRAGMENT||board.selection.kind()==OPERAND||board.selection.kind()==MESSAGE))
            at=board.selection.line()+1;
        commit.accept(changes().insert(new Slot(at,"",false,""),block));
    }
    public void menu(Node n,Slot slot,int x,int y){
        if(!ready)return;
        JPopupMenu m=new JPopupMenu();
        board.ops.menu(m,n);
        if(n!=null&&n.endpoint()&&links!=null)item(m,"Связанные диаграммы…",()->links.accept(n.a()));
        if(n!=null&&n.kind()==MESSAGE){
            for(String keyword:List.of("alt","loop","opt","par"))item(m,"Обрамить · "+keyword,()->run(()->{
                var result=ask("Фрагмент "+keyword,"Условие или название",keyword.equals("par")?"Ветка 1":"Условие");
                if(result!=null)commit.accept(changes().surround(n,keyword,result[0]));
            }));
        }
        if(board.selectedKey!=null)item(m,"Стиль и уровни…",openStyle);
        if(n!=null && n.kind()!=START){
            if(n.kind()!=STOP && n.kind()!=FORK)item(m,"Изменить подпись",()->edit(n));
            if(n.pinnedKind()||n.kind()==COMPONENT&&board.ops.geo(n).number("lock")==0)item(m,"Сбросить позицию",()->relocate(n,null));
            if(n.kind()==IF){
                item(m,"Оставить первую ветку",()->delete(n,1));
                if(n.middle()>=0)item(m,"Оставить вторую ветку",()->delete(n,2));
            }
            item(m,n.kind()==FRAGMENT?"Убрать рамку и разделители…":"Удалить…",()->delete(n,0));
            m.addSeparator();
        }
        if(model().profile()==Profile.ACTIVITY && (n==null || !n.endpoint() && !n.relation())) {
            Slot dest=slot!=null?slot:n==null||n.kind()==START?defaultSlot():changes().before(n);
            item(m,"Вставить действие",()->add(ACTION,dest));
            item(m,"Вставить условие",()->add(IF,dest));
            item(m,"Вставить цикл",()->add(WHILE,dest));
            item(m,"Параллельные ветки",()->add(FORK,dest));
            item(m,"Завершить путь",()->add(STOP,dest));
        } else if(model().profile()!=Profile.ACTIVITY){
            item(m,"Добавить участника",()->add(ACTION,null));item(m,"Добавить связь",()->add(IF,null));
        }
        m.show(board,x,y);
    }
}
