package proplantuml.activity;

import proplantuml.activity.Model.*;
import proplantuml.core.Source;
import proplantuml.core.Source.Edit;
import java.util.*;
import static proplantuml.activity.Model.Kind.*;

/** Commands only target the snapshot used to compute the displayed scene. */
public final class Changes {
    private final Model model;
    private final Source source;
    public Changes(Model model) { this.model=model; source=model.source(); }

    public record Slot(int row,String indent,boolean openElse,String description) {}
    public record Plan(Source base,List<Edit> edits,boolean geometry,int focus) {
        public Plan { edits=List.copyOf(edits); }
        public String result(long revision) { return base.apply(revision,edits); }
    }

    private Plan plan(int focus,Edit... edits) { return new Plan(source,List.of(edits),false,focus); }
    private Edit replace(Line line,String code) {
        return source.replace(line.codeStart(),line.codeStart()+line.code().length(),code);
    }
    private static void require(boolean valid,String message) {
        if(!valid) throw new IllegalArgumentException(message);
    }
    public static String field(String value,String forbidden) {
        String s=value.strip();
        require(!s.isEmpty() && s.length()<=4096,"Введите непустую подпись до 4096 символов");
        require(!s.contains("/'") && !s.contains("'/") && s.chars().noneMatch(c ->
                Character.isISOControl(c) || forbidden.indexOf(c)>=0),"Недопустимый символ в подписи");
        return s;
    }
    private static String tag(String s) { return s.isBlank()?"":" ("+field(s,"()")+")"; }

    public Plan rename(Node n,String value,String a,String b) {
        var line=model.line(n.line());
        String s=field(value,switch(n.kind()) {
            case IF,WHILE -> "()";
            case ACTION -> ";";
            case COMPONENT -> line.code().startsWith("[") || line.code().startsWith("component [")?"[]":"\"";
            case PARTICIPANT -> "\"";
            default -> "";
        });
        String c=line.code();
        if(n.kind()==FRAGMENT||n.kind()==OPERAND)return plan(n.line(),replace(line,n.a()+" "+s));
        if(n.kind()==ACTION) {
            int start=line.codeStart()+1+c.substring(1).length()-c.substring(1).stripLeading().length();
            return plan(n.line(),source.replace(start,start+n.label().length(),s));
        }
        if(n.kind()==IF || n.kind()==WHILE) {
            boolean loop=n.kind()==WHILE;
            List<Edit> edits=new ArrayList<>();
            if (!a.equals(n.a())) {
                String head=loop?"while ("+s+")"+(a.isBlank()?"":" is"+tag(a)):"if ("+s+") then"+tag(a);
                edits.add(replace(line,head));
            } else if(!s.equals(n.label())) {
                int i=c.indexOf('(')+1;
                while(i<c.length()&&Character.isWhitespace(c.charAt(i))) i++;
                edits.add(source.replace(line.codeStart()+i,line.codeStart()+i+n.label().length(),s));
            }
            if(!b.equals(n.b())) {
                if(loop) edits.add(replace(model.line(n.last()),"endwhile"+tag(b)));
                else if(n.middle()>=0) edits.add(replace(model.line(n.middle()),"else"+tag(b)));
                else {
                    int at=model.offset(n.last());
                    edits.add(source.replace(at,at,line.indent()+"else"+tag(b)+"\n"));
                }
            }
            return new Plan(source,edits,false,n.line());
        }
        if(n.kind()==COMPONENT && c.contains("\"") && !c.startsWith("[") && !c.startsWith("component ["))
            return plan(n.line(),replace(line,Stencil.of(n.b()).declaration(s,n.a())));
        if(n.endpoint()) return plan(n.line(),replace(line,n.kind()==COMPONENT?
                "["+s+"] as "+n.a():n.b()+" \""+s+"\" as "+n.a()));
        require(n.relation(),"Эта фигура не имеет подписи");
        int colon=c.indexOf(':');
        if(colon<0)return plan(n.line(),source.replace(line.end(),line.end()," : "+s));
        int pos=line.codeStart()+colon+1;
        while(pos<line.end()&&Character.isWhitespace(source.text().charAt(pos)))pos++;
        return plan(n.line(),source.replace(pos,pos+n.label().length(),s));
    }

    public Plan pin(Node node,Pin pin) {
        List<Edit> edits=new ArrayList<>();
        if(node.kind()==COMPONENT) {
            int row=model.lines().stream().filter(l -> l.code().equals("@enduml")).findFirst().orElseThrow().index();
            String v=pin==null?"":"' @proplantuml v1 pos "+node.a()+" "+pin.x()+" "+pin.y()+"\n";
            Line prev=position(node);
            edits.add(prev==null?source.replace(model.offset(row),model.offset(row),v):
                    source.replace(prev.offset(),model.offset(prev.index()+1),v));
        } else {
            require(node.pinnedKind(),"Позиция вычисляется автоматически");
            Line line=model.line(node.line());
            edits.add(source.replace(line.start(),line.codeStart(),pin==null?"":pin.marker()));
        }
        return new Plan(source,edits,true,node.line());
    }

    private Line position(Node n) {
        for(Line line:model.lines()) {
            var match=Parser.POS.matcher(line.code());
            if(match.matches() && match.group(1).equals(n.a()))return line;
        }
        return null;
    }

    /** All affected layers are changed in a single undo step, without moving source statements. */
    public Plan decorate(Map<Appearance.Key,Appearance> changes,int focus){
        var rows=new TreeMap<Integer,EnumMap<Appearance.Part,Appearance>>();
        changes.forEach((key,value)->rows.computeIfAbsent(key.row(),i->{
            var fields=new EnumMap<Appearance.Part,Appearance>(Appearance.Part.class);
            fields.putAll(model.line(i).decoration().styles());return fields;
        }).put(key.part(),value));
        var edits=new ArrayList<Edit>();
        rows.forEach((row,styles)->{
            Line line=model.line(row);
            var markers=new StringBuilder();
            styles.forEach((part,style)->markers.append(style.marker(part)));
            if(!source.text().substring(line.styleStart(),line.start()).equals(markers.toString()))
                edits.add(source.replace(line.styleStart(),line.start(),markers.toString()));
        });
        return new Plan(source,edits,false,focus);
    }

    public Plan geometry(Map<Node,Geometry> values){
        var edits=new ArrayList<Edit>();
        values.forEach((n,g)->{
            var l=model.line(n.line());
            edits.add(source.replace(l.styleStart()-l.geom().length(),l.styleStart(),g.marker()));
        });
        return new Plan(source,edits,true,values.keySet().iterator().next().line());
    }
    public Plan positions(Map<Node,Pin> pins){
        var edits=new ArrayList<Edit>();
        var extra=new StringBuilder();
        int end=model.offset(model.endRow());
        for(var entry:pins.entrySet()){
            Node n=entry.getKey();
            require(model.line(n.line()).geom().number("lock")==0,"Положение заблокировано");
            for(var edit:pin(n,entry.getValue()).edits()){
                if(edit.at().start()==end)extra.append(edit.replacement());
                else edits.add(edit);
            }
        }
        if(!extra.isEmpty())edits.add(source.replace(end,end,extra.toString()));
        return new Plan(source,edits,true,pins.keySet().iterator().next().line());
    }
    public Plan clear(){return clear(false);}
    public Plan clear(boolean includeLocked) {
        var locked=new HashSet<String>();
        for(Node n:model.graph())if(n.endpoint()&&model.line(n.line()).geom().number("lock")==1)locked.add(n.a());
        var edits=new ArrayList<Edit>();
        for(Line l:model.lines()) {
            if(l.pin()!=null) edits.add(source.replace(l.start(),l.codeStart(),""));
            var pos=Parser.POS.matcher(l.code());if(pos.matches()&&(includeLocked||!locked.contains(pos.group(1)))) edits.add(source.replace(l.offset(),model.offset(l.index()+1),""));
        }
        return new Plan(source,edits,true,-1);
    }

    private String prefix(Slot slot) {
        if(!slot.openElse())return "";
        return model.line(slot.row()).indent()+"else (нет)\n";
    }

    public Plan insert(Slot target,String block) {
        int at=model.offset(target.row());
        StringBuilder text=new StringBuilder(prefix(target));
        for(String row:block.split("\n")) text.append(target.indent()).append(row).append('\n');
        return plan(target.row()+(target.openElse()?1:0),source.replace(at,at,text.toString()));
    }

    public Plan move(Node n,Slot slot) {
        require(n.kind()!=START && n.kind()!=STOP,"Нельзя перемещать вход и выход");
        require(model.ownerAt(n.line()).equals(model.ownerAt(slot.row()-1)),
                "Смена исполнителя выполняется в тексте");
        int begin=model.attached(n.line()), end=n.last()+1;
        if(slot.row()==begin && !slot.openElse())return plan(n.line());
        require(slot.row()<begin || slot.row()>=end,"Нельзя переместить блок внутрь себя");
        if(slot.row()==end && !slot.openElse())return plan(n.line());
        String indent=model.line(n.line()).indent();
        StringBuilder text=new StringBuilder(prefix(slot));
        for(int i=begin;i<end;i++) {
            Line line=model.line(i);
            String raw=line.raw();
            if(!raw.isBlank() && raw.startsWith(indent))raw=slot.indent()+raw.substring(indent.length());
            text.append(raw).append('\n');
        }
        int at=model.offset(slot.row());
        int dest=slot.row()-(slot.row()>begin?end-begin:0)+n.line()-begin+(slot.openElse()?1:0);
        return plan(dest,source.replace(model.offset(begin),model.offset(end),""),
                source.replace(at,at,text.toString()));
    }

    public Plan surround(Node message,String keyword,String guard){
        require(message.kind()==MESSAGE&&Set.of("alt","opt","loop","par").contains(keyword),"Выберите сообщение");
        Line l=model.line(message.line());
        String tail=(keyword.equals("alt")||keyword.equals("par")?l.indent()+"else "+(keyword.equals("alt")?"иначе":"ветка 2")+"\n":"")+l.indent()+"end";
        return plan(message.line(),source.replace(l.offset(),l.end(),l.indent()+keyword+" "+field(guard,"")+"\n  "+l.raw()+"\n"+tail));
    }
    public Plan delete(Node n,int keep) {
        require(n.kind()!=START,"Нельзя удалить начало");
        List<Edit> edits=new ArrayList<>();
        if(n.kind()==FRAGMENT){
            int depth=0;
            for(Node next:model.roots()){
                if(next.line()<=n.line())continue;
                if(next.kind()==FRAGMENT)depth++;
                else if(next.kind()==END){
                    if(depth--==0){
                        edits.add(source.replace(model.offset(next.line()),model.offset(next.line()+1),""));break;
                    }
                }else if(next.kind()==OPERAND&&depth==0)
                    edits.add(source.replace(model.offset(next.line()),model.offset(next.line()+1),""));
            }
        }
        if(n.endpoint()) {
            for(Node other:n.kind()==COMPONENT?model.graph():model.roots()) if(other.relation()&&(other.a().equals(n.a())||other.b().equals(n.a())))
                edits.add(source.replace(model.offset(other.line()),model.offset(other.line()+1),""));
            Line pin=position(n);
            if(pin!=null) edits.add(source.replace(pin.offset(),model.offset(pin.index()+1),""));
        }
        StringBuilder value=new StringBuilder();
        if(keep!=0) {
            require(n.kind()==IF,"Оставить ветку можно только у условия");
            int mid=n.middle()<0?n.last():n.middle();
            int first=keep==1?n.line()+1:mid+1, limit=keep==1?mid:n.last();
            String indent=model.line(n.line()).indent();
            for(int i=first;i<limit;i++) {
                String row=model.line(i).raw();
                if(row.startsWith(indent+"  ")) row=indent+row.substring(indent.length()+2);
                else if(row.startsWith(indent+"\t")) row=indent+row.substring(indent.length()+1);
                value.append(row).append('\n');
            }
        }
        edits.add(source.replace(model.offset(n.line()),model.offset(n.last()+1),value.toString()));
        return new Plan(source,edits,false,n.line());
    }

    public Slot before(Node n) {
        return new Slot(model.attached(n.line()),model.line(n.line()).indent(),false,"Перед строкой "+(n.line()+1));
    }
}
