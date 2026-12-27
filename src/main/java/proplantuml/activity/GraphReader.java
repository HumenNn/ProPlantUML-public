package proplantuml.activity;

import proplantuml.activity.Model.*;
import java.util.*;
import java.util.regex.*;
import static proplantuml.activity.Model.Kind.*;
import static proplantuml.activity.Model.State.*;

import static proplantuml.activity.ParseNodes.*;

/** Shared declaration and edge syntax, with separate entry points for the two graph grammars. */
final class GraphReader {
    private GraphReader(){}
    private static final String ID = "[A-Za-z_][A-Za-z_0-9]*";
    private static final Pattern PARTICIPANT_DEF = Pattern.compile("(actor|participant|database|queue|boundary|control|entity|collections)\\s+(?:\"([^\"]+)\"\\s+as\\s+)?("+ID+")");
    private static final Pattern COMPONENT_DEF = Pattern.compile("(?:component\\s+)?\\[([^\\]]+)\\]\\s+as\\s+("+ID+")");
    private static final Pattern SHAPE=Pattern.compile("(abstract class|[a-z]+)\\s+\"([^\"]++)\"\\s+as\\s+("+ID+")(?:\\s+<<([a-z_0-9]+)>>)?");
    private static final Pattern ARROW = Pattern.compile("("+ID+")\\s*(o\\.\\.>|<-->|--\\|>|\\.\\.\\|>|o--|\\*--|-->|->>|->|--|\\.\\.|\\.\\.>|-(?:left|right|up|down)->|\\.(?:left|right|up|down)\\.>)\\s*("+ID+")(?:\\s*:\\s*(.*))?");

    private static final Pattern SIMPLE_COMPONENT=Pattern.compile("\\[("+ID+")\\]");
    private static final Set<String> MESSAGES=Set.of("->","-->","->>");

    static boolean sequenceStart(Line line){
        var arrow=ARROW.matcher(line.code());
        return participant(line) || arrow.matches() && MESSAGES.contains(arrow.group(2));
    }

    static boolean participant(Line line){return PARTICIPANT_DEF.matcher(line.code()).matches();}
    static boolean component(Line line){
        return SHAPE.matcher(line.code()).matches() || COMPONENT_DEF.matcher(line.code()).matches()
                || SIMPLE_COMPONENT.matcher(line.code()).matches();
    }
    static List<Node> sequence(List<Line> lines){return readGraph(lines,true);}
    static List<Node> components(List<Line> lines){return readGraph(lines,false);}

    private static final Pattern FRAMES=Pattern.compile("(alt|loop|opt|par|else|end)(?:\\s+(.+))?");
    private static List<Node> readGraph(List<Line> input,boolean seq){
        var nodes=new ArrayList<Node>();
        Set<String> names=new HashSet<>();
        var stack=new ArrayDeque<Line>();
        boolean links=false;
        for(Line l:input){
            var decl=(seq?PARTICIPANT_DEF:COMPONENT_DEF).matcher(l.code());
            var simpleComponent=SIMPLE_COMPONENT.matcher(l.code());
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
            }else if(!seq && !links && simpleComponent.matches()){
                String alias=simpleComponent.group(1);
                if(!names.add(alias))throw bad(INVALID,l,"Повторяется алиас фигуры");
                nodes.add(simple(COMPONENT,l,alias,alias,"component"));
            }else if(decl.matches() && !links){
                String id=decl.group(seq?3:2),label=decl.group(seq?2:1);
                if(!names.add(id))throw bad(INVALID,l,"Повторяется алиас участника");
                nodes.add(simple(seq?PARTICIPANT:COMPONENT,l,label==null?id:required(label,l),id,seq?decl.group(1):"component"));
            }else if(arrow.matches()){
                links=true;
                String from=arrow.group(1),to=arrow.group(3);
                if(seq){
                    if(!MESSAGES.contains(arrow.group(2)))throw bad(INVALID,l,"Для ответа используйте -->");
                    for(String alias:List.of(from,to))
                        if(names.add(alias))nodes.add(new Node(PARTICIPANT,l.index(),l.index(),-1,
                                alias,alias,"participant",List.of(),List.of(),null,true));
                }else if(!names.contains(from)||!names.contains(to))throw bad(INVALID,l,"Укажите объявленные алиасы");
                nodes.add(simple(seq?MESSAGE:LINK,l,optional(arrow.group(4)),from,to));
            }else throw bad(UNSUPPORTED,l,"Используйте объявления с алиасами перед связями");
        }
        if(!stack.isEmpty())throw bad(INVALID,stack.peek(),"Закройте фрагмент оператором end.");
        return nodes;
    }
}
