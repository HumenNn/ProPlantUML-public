package proplantuml.activity;

import proplantuml.activity.Model.*;
import proplantuml.core.Source;
import proplantuml.core.Source.Edit;
import proplantuml.activity.Changes.Plan;
import java.util.*;
import static proplantuml.activity.Model.Kind.*;

/** Plans edits to the project drawing annotations, preserving the executable statements. */
final class AppearanceChanges {
    private final Model model;
    private final Source source;
    AppearanceChanges(Model model){this.model=model;source=model.source();}

    private static void require(boolean valid,String message){
        if(!valid)throw new IllegalArgumentException(message);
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

    Line position(Node n) {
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
        return new Plan(source,edits,true,focus);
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

}
