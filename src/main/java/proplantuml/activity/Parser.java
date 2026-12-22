package proplantuml.activity;

import proplantuml.core.Source;
import proplantuml.activity.Model.*;
import java.util.*;
import java.util.regex.*;
import static proplantuml.activity.Model.Kind.*;
import static proplantuml.activity.Model.State.*;

/** A bounded, non-executing reader. Blank lines, comments and spacing stay in the source. */
public final class Parser {
    private static final Pattern PIN = Pattern.compile("^/' @proplantuml v1 xy (-?\\d{1,6}) (-?\\d{1,6}) '/ +");
    public static final Pattern POS = Pattern.compile("' @proplantuml v1 pos (\\w+) (-?\\d{1,6}) (-?\\d{1,6})");
    private static final Pattern IF = Pattern.compile("if\\s*\\(([^()]++)\\)\\s*then(?:\\s*\\(([^()]*)\\))?");
    private static final Pattern ELSE = Pattern.compile("else(?:\\s*\\(([^()]*)\\))?");
    private static final Pattern WHILE = Pattern.compile("while\\s*\\(([^()]++)\\)(?:\\s*is\\s*\\(([^()]*)\\))?");
    private static final Pattern END_LOOP = Pattern.compile("endwhile(?:\\s*\\(([^()]*)\\))?");
    private static final String ID = "[A-Za-z_][A-Za-z_0-9]*";
    private static final Pattern PARTICIPANT_DEF = Pattern.compile("(actor|participant|database|queue|boundary|control|entity|collections)\\s+(?:\"([^\"]+)\"\\s+as\\s+)?("+ID+")");
    private static final Pattern COMPONENT_DEF = Pattern.compile("(?:component\\s+)?\\[([^\\]]+)\\]\\s+as\\s+("+ID+")");
    public static final String DRAW="' @proplantuml v1 draw ";
    private static final Pattern SHAPE=Pattern.compile("(abstract class|[a-z]+)\\s+\"([^\"]++)\"\\s+as\\s+("+ID+")(?:\\s+<<([a-z_0-9]+)>>)?");
    private final List<Line> drawings=new ArrayList<>();
    private static final Pattern ARROW = Pattern.compile("("+ID+")\\s*(o\\.\\.>|<-->|--\\|>|\\.\\.\\|>|o--|\\*--|-->|->>|->|--|\\.\\.|\\.\\.>|-(?:left|right|up|down)->|\\.(?:left|right|up|down)\\.>)\\s*("+ID+")(?:\\s*:\\s*(.*))?");
    private final Source source;
    private final List<Line> lines = new ArrayList<>();
    private final List<Line> tokens = new ArrayList<>();
    private int pos;
    private final boolean strictA1;

    private Parser(Source source, boolean strictA1) { this.source=source; this.strictA1=strictA1; }
    public static Model parse(Source source) {
        Parser reader=new Parser(source,false);
        Model main=reader.parse();
        return reader.finish(main);
    }
    private Model finish(Model main){
        if(!drawings.isEmpty() && main.profile()==Profile.COMPONENT)
            throw bad(INVALID,drawings.getFirst(),"Для свободной схемы используйте обычные объявления");
        List<Node> extras=drawings.isEmpty()?List.of():readGraph(drawings,false);
        Model model=new Model(source,main.profile(),lines,main.roots(),extras);
        Set<String> names=new HashSet<>(), pins=new HashSet<>();
        for(Node n:model.graph())if(n.endpoint())names.add(n.a());
        for(Line l:lines)if(l.code().startsWith("' @proplantuml")){
            var m=POS.matcher(l.code());
            if(!m.matches() || !names.contains(m.group(1)) || !pins.add(m.group(1)))
                throw bad(INVALID,l,"Некорректная или повторная позиция фигуры");
            position(l.index(),m.group(2),m.group(3));
        }
        for(Line l:drawings)if(l.index()<=tokens.getFirst().index() || l.index()>=tokens.getLast().index())
            throw bad(INVALID,l,"Фигура должна находиться внутри диаграммы");
        return model;
    }
    public static Model a1(Source source) { return new Parser(source,true).parse(); }

    private Model parse() {
        scan();
        if (tokens.isEmpty() || !tokens.getFirst().code().equals("@startuml"))
            throw new Problem(INVALID,0,"Начните с @startuml");
        if (!tokens.getLast().code().equals("@enduml"))
            throw new Problem(INVALID,lines.size()-1,"Добавьте @enduml");
        pos=1;
        Line first=current();
        boolean mixed=first.code().equals("allowmixing");
        if (!strictA1 && (mixed || first.code().equals("@enduml") || SHAPE.matcher(first.code()).matches()
                || PARTICIPANT_DEF.matcher(first.code()).matches() || COMPONENT_DEF.matcher(first.code()).matches())) {
            for(Line line:lines)if(line.lane())throw bad(UNSUPPORTED,line,"Дорожки доступны для Activity");
            boolean seq=!mixed && PARTICIPANT_DEF.matcher(first.code()).matches();
            var graph=readGraph(tokens.subList(mixed?2:1,tokens.size()-1),seq);
            return new Model(source,seq?Profile.SEQUENCE:Profile.COMPONENT,lines,graph);
        }
        if(strictA1)for(Line l:lines)if(l.code().startsWith("' @proplantuml"))
            throw bad(UNSUPPORTED,l,"Неизвестный формат координат");
        if (!first.code().equals("start"))
            throw bad(first.code().equals("@enduml") || first.code().startsWith(":") ? INVALID : UNSUPPORTED,
                    first,"Для Activity ожидается start. Сложные конструкции доступны как текст");
        pos++;
        var roots=new ArrayList<Node>();
        roots.add(simple(START,first,"","",""));
        roots.addAll(body(0));
        if (pos!=tokens.size()-1) throw bad(INVALID,current(),"Лишний оператор или граница блока");
        if (!Node.closed(roots)) throw bad(INVALID,current(),"Добавьте stop для незавершённого пути");
        Model result=new Model(source,Profile.ACTIVITY,lines,roots);
        Set<String> lanes=new HashSet<>();
        for(Line line:lines)if(line.lane()) {
            String name=result.ownerAt(line.index());
            if(name.isEmpty() || name.contains("|") || name.length()>40 || name.startsWith("#")
                    || line.index()<=tokens.getFirst().index() || line.index()>=tokens.getLast().index())
                throw bad(UNSUPPORTED,line,"Используйте простую дорожку |Исполнитель| внутри Activity");
            lanes.add(name);
            if(lanes.size()>12)throw bad(BLOCKED,line,"Более 12 дорожек");
            for(Node n:roots)if(n.line()<line.index() && line.index()<n.last())
                throw bad(UNSUPPORTED,line,"Смена дорожки поддерживается между блоками верхнего уровня");
        }
        return result;
    }

    private void scan() {
        String text=source.text();
        if (text.length()>Source.MAX_CHARS) throw new Problem(BLOCKED,0,"Слишком большой документ");
        int offset=0;
        while (offset<=text.length()) {
            int end=text.indexOf('\n',offset);
            if(end<0) end=text.length();
            int i=lines.size();
            if (i>=Source.MAX_LINES || end-offset>Source.MAX_COLUMN) throw new Problem(BLOCKED,i,"Превышен лимит строк или длины строки");
            String raw=text.substring(offset,end);
            String indent=raw.substring(0,raw.length()-raw.stripLeading().length());
            String code=raw.strip();
            boolean drawing=!strictA1 && code.startsWith(DRAW);
            int drawingPrefix=0;
            if(drawing){
                String rest=code.substring(DRAW.length()).stripLeading();
                drawingPrefix=code.length()-rest.length();code=rest;
            }
            var geom=Geometry.read(code,i);
            code=code.substring(geom.length());
            var decoration=Appearance.read(code,i);
            code=code.substring(decoration.length());
            Pin pin=null;
            Matcher match=PIN.matcher(code);
            if (!drawing && match.find()) {
                pin=position(i,match.group(1),match.group(2));
                code=code.substring(match.end());
                if (!(code.startsWith(":") || code.startsWith("if") || code.startsWith("while")))
                    throw new Problem(UNSUPPORTED,i,"Метка должна относиться к действию или решению");
            } else if (code.startsWith("/'")) throw new Problem(UNSUPPORTED,i,"Неизвестная метка или блочный комментарий");
            Line line=new Line(i,offset,raw,indent,code,pin,decoration,geom,drawingPrefix);
            lines.add(line);
            if (raw.chars().anyMatch(ch->(Character.isISOControl(ch) && ch!='\t')
                    || (ch>=0x202a && ch<=0x202e) || (ch>=0x2066 && ch<=0x2069)))
                throw bad(UNSUPPORTED,line,"Управляющие символы не поддерживаются");
            if(drawing && (code.isBlank() || line.comment() || line.lane()))throw bad(INVALID,line,"Пустая фигура");
            if (!code.isBlank() && !line.comment()) {
                String lower=code.toLowerCase(Locale.ROOT);
                if (code.startsWith("!") || code.contains("[[") || lower.contains("<img")
                        || lower.contains("<image") || code.matches(".*%[a-zA-Z_]+\\(.*"))
                    throw bad(BLOCKED,line,"Директивы и активные вставки отключены");
                if (code.contains("/'") || code.contains("'/") || code.indexOf('\0')>=0)
                    throw bad(UNSUPPORTED,line,"Неподдерживаемая разметка");
                if(drawing)drawings.add(line);
                else if(strictA1 || !line.lane())tokens.add(line);
                if(tokens.size()+drawings.size()>1002) throw bad(BLOCKED,line,"Более 1000 операторов");
            }
            offset=end+1;
        }
    }

    private static Pin position(int row,String x,String y) {
        try { return new Pin(Integer.parseInt(x),Integer.parseInt(y)); }
        catch (IllegalArgumentException ex) { throw new Problem(INVALID,row,"Некорректные координаты"); }
    }
    private Line current() { return tokens.get(pos); }
    private Problem bad(State s,Line l,String message) { return new Problem(s,l.index(),message); }
    private Node simple(Kind k,Line l,String label,String a,String b) {
        return new Node(k,l.index(),l.index(),-1,label,a,b,List.of(),List.of());
    }
    private String optional(String label) { return label==null ? "" : label.strip(); }
    private String required(String value,Line l) {
        if (value.isBlank()) throw bad(INVALID,l,"Пустая подпись");
        return value.strip();
    }

    private List<Node> body(int depth) {
        if(depth>32) throw bad(BLOCKED,current(),"Превышено 32 уровня вложенности");
        List<Node> result=new ArrayList<>();
        while(pos<tokens.size()-1) {
            Line l=current();
            String c=l.code();
            if (c.equals("endif") || c.startsWith("else") || c.startsWith("endwhile")
                    || c.equals("fork again") || c.equals("end fork")) break;
            if(Node.closed(result)) throw bad(INVALID,l,"Недостижимый шаг после завершения");
            pos++;
            if (c.equals("stop")) result.add(simple(STOP,l,"","",""));
            else if (c.startsWith(":")) {
                if (!c.endsWith(";") || c.indexOf(';')!=c.length()-1)
                    throw bad(INVALID,l,"Действие записывается как :Текст;");
                result.add(simple(ACTION,l,required(c.substring(1,c.length()-1),l),"",""));
            } else if (c.startsWith("if")) result.add(decision(l,depth));
            else if (!strictA1 && c.startsWith("while")) result.add(loop(l,depth));
            else if (!strictA1 && c.equals("fork")) result.add(fork(l,depth));
            else throw bad(UNSUPPORTED,l,"Конструкция пока доступна только в тексте");
        }
        return result;
    }

    private Node decision(Line l,int depth) {
        Matcher head=IF.matcher(l.code());
        if (!head.matches()) throw bad(INVALID,l,"Пример условия: if (Вопрос?) then (да)");
        List<Node> yes=body(depth+1), no=List.of();
        String other="";
        int middle=-1;
        Matcher alt=ELSE.matcher(current().code());
        if(alt.matches()) {
            other=optional(alt.group(1));
            middle=current().index();
            pos++;
            no=body(depth+1);
        }
        if(!current().code().equals("endif")) throw bad(INVALID,l,"Условие не закрыто через endif");
        int end=current().index();
        pos++;
        return new Node(Kind.IF,l.index(),end,middle,required(head.group(1),l),optional(head.group(2)),other,yes,no);
    }

    private Node loop(Line l,int depth) {
        Matcher head=WHILE.matcher(l.code());
        if(!head.matches()) throw bad(INVALID,l,"Ожидается while (Условие?) is (да)");
        var steps=body(depth+1);
        Matcher end=END_LOOP.matcher(current().code());
        if(!end.matches()) throw bad(INVALID,l,"Отсутствует endwhile");
        int last=current().index();
        pos++;
        return new Node(Kind.WHILE,l.index(),last,-1,required(head.group(1),l),optional(head.group(2)),
                optional(end.group(1)),steps,List.of());
    }

    private Node fork(Line l,int depth) {
        var left=body(depth+1);
        if(!current().code().equals("fork again")) throw bad(INVALID,l,"Ожидается fork again");
        int middle=current().index();
        pos++;
        var right=body(depth+1);
        if(!current().code().equals("end fork")) throw bad(UNSUPPORTED,l,"Поддерживаются две параллельные ветки с end fork");
        if(Node.closed(left) || Node.closed(right)) throw bad(UNSUPPORTED,l,"Ветки fork должны дойти до объединения");
        int last=current().index();
        pos++;
        return new Node(FORK,l.index(),last,middle,"","","",left,right);
    }

    private static final Pattern FRAMES=Pattern.compile("(alt|loop|opt|par|else|end)(?:\\s+(.+))?");
    private List<Node> readGraph(List<Line> input,boolean seq){
        var nodes=new ArrayList<Node>();
        Set<String> names=new HashSet<>();
        var stack=new ArrayDeque<Line>();
        boolean links=false;
        for(Line l:input){
            var decl=(seq?PARTICIPANT_DEF:COMPONENT_DEF).matcher(l.code());
            var shape=SHAPE.matcher(l.code());
            var arrow=ARROW.matcher(l.code());
            var frame=FRAMES.matcher(l.code());
            if(seq&&frame.matches()&&!arrow.matches()){
                links=true;
                String word=frame.group(1),guard=optional(frame.group(2));
                if(word.equals("end")||word.equals("else")){
                    if(stack.isEmpty())throw bad(INVALID,l,"Лишний "+word+". Проверьте начало фрагмента.");
                    String opener=stack.peek().code().split("\\s",2)[0];
                    if(word.equals("end")){
                        if(!guard.isEmpty()&&!guard.equals(opener))throw bad(INVALID,l,"Закройте "+opener+" через end.");
                        stack.pop();nodes.add(simple(END,l,"",opener,""));
                    }else{
                        if(!opener.equals("alt")&&!opener.equals("par"))throw bad(INVALID,l,"Ветка else допустима внутри alt или par.");
                        nodes.add(simple(OPERAND,l,guard,"else",opener));
                    }
                }else{
                    if(stack.size()>=32)throw bad(BLOCKED,l,"Более 32 вложенных фрагментов");
                    stack.push(l);nodes.add(simple(FRAGMENT,l,guard,word,""));
                }
            }else if(!seq && !links && shape.matches()){
                String id=shape.group(3);
                String type=shape.group(4)==null?shape.group(1).replace(' ','_'):shape.group(4);
                Stencil stencil;
                try{stencil=Stencil.of(type);}catch(IllegalArgumentException ex){throw bad(UNSUPPORTED,l,ex.getMessage());}
                String keyword=stencil.wire()||stencil==Stencil.PARTICIPANT?"rectangle":stencil.syntax;
                if(!keyword.equals(shape.group(1)))throw bad(UNSUPPORTED,l,"Неподдерживаемое объявление фигуры");
                if(!names.add(id))throw bad(INVALID,l,"Повторяется алиас фигуры");
                nodes.add(simple(COMPONENT,l,required(shape.group(2),l),id,stencil.key()));
            }else if(decl.matches() && !links){
                String id=decl.group(seq?3:2),label=decl.group(seq?2:1);
                if(!names.add(id))throw bad(INVALID,l,"Повторяется алиас участника");
                nodes.add(simple(seq?PARTICIPANT:COMPONENT,l,label==null?id:required(label,l),id,seq?decl.group(1):"component"));
            }else if(arrow.matches()){
                links=true;
                String from=arrow.group(1),to=arrow.group(3);
                if(!names.contains(from)||!names.contains(to))throw bad(INVALID,l,"Укажите объявленные алиасы");
                if(seq && !Set.of("->","-->","->>").contains(arrow.group(2)))throw bad(UNSUPPORTED,l,"Для ответа используйте -->");
                nodes.add(simple(seq?MESSAGE:LINK,l,optional(arrow.group(4)),from,to));
            }else throw bad(UNSUPPORTED,l,"Используйте объявления с алиасами перед связями");
        }
        if(!stack.isEmpty())throw bad(INVALID,stack.peek(),"Закройте фрагмент оператором end.");
        return nodes;
    }
}
