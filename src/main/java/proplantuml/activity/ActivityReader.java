package proplantuml.activity;

import proplantuml.core.Source;
import proplantuml.activity.Model.*;
import java.util.*;
import java.util.regex.*;
import static proplantuml.activity.Model.Kind.*;
import static proplantuml.activity.Model.State.*;

import static proplantuml.activity.ParseNodes.*;

/** Activity grammar over validated source lines. */
final class ActivityReader {
    private static final Pattern ACTION_STEREOTYPE =
            Pattern.compile(":([^;]+);[ \t]*<<([a-zA-Z][a-zA-Z_0-9]*)>>");
    private static final Pattern IF = Pattern.compile("if\\s*\\(([^()]++)\\)\\s*then(?:\\s*\\(([^()]*)\\))?");
    private static final Pattern ELSE = Pattern.compile("else(?:\\s*\\(([^()]*)\\))?");
    private static final Pattern WHILE = Pattern.compile("while\\s*\\(([^()]++)\\)(?:\\s*is\\s*\\(([^()]*)\\))?");
    private static final Pattern END_LOOP = Pattern.compile("endwhile(?:\\s*\\(([^()]*)\\))?");
    private final Source source;
    private final List<Line> lines;
    private final List<Line> tokens;
    private final boolean strictA1;
    private int pos=1;

    ActivityReader(Source source, SourceScanner.Scan scan, boolean strictA1) {
        this.source=source;
        this.lines=scan.lines();
        this.tokens=scan.tokens();
        this.strictA1=strictA1;
    }

    Model read(){
        Line first=current();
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

    private Line current() { return tokens.get(pos); }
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
            if (c.equals("stop") || !strictA1 && c.equals("end")) result.add(simple(STOP,l,"","",""));
            else if (c.startsWith(":")) result.add(action(l));
            else if (c.startsWith("if")) result.add(decision(l,depth));
            else if (!strictA1 && c.startsWith("while")) result.add(loop(l,depth));
            else if (!strictA1 && c.equals("fork")) result.add(fork(l,depth));
            else throw bad(UNSUPPORTED,l,"Конструкция пока доступна только в тексте");
        }
        return result;
    }

    private Node action(Line line) {
        String code=line.code();
        var typed=ACTION_STEREOTYPE.matcher(code);
        if(!strictA1 && typed.matches()){
            String key=typed.group(2);
            Stencil type=Arrays.stream(Stencil.values())
                    .filter(s->s.activityResource() && s.key().equals(key)).findFirst().orElse(null);
            if(type==null) throw bad(UNSUPPORTED,line,"Этот стереотип действия пока доступен только в тексте");
            return new Node(ACTION,line.index(),line.index(),-1,required(typed.group(1),line),
                    "","",List.of(),List.of(),type);
        }
        if(!code.endsWith(";") || code.indexOf(';')!=code.length()-1)
            throw bad(INVALID,line,"Действие записывается как :Текст;");
        return simple(ACTION,line,required(code.substring(1,code.length()-1),line),"","");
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

}
