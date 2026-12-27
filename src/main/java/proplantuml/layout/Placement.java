package proplantuml.layout;

import java.util.*;
import proplantuml.activity.*;
import proplantuml.activity.Changes.*;
import proplantuml.activity.Model.*;
import proplantuml.layout.Scene.*;
import proplantuml.engine.DocumentMode;
import static proplantuml.activity.Stencil.*;

/** Resolve a palette drop against one immutable scene. No Swing coordinates enter the model. */
public final class Placement {
    private Placement(){}
    public record Target(Slot slot,Node from,Node to,boolean sequence){}
    public static boolean participant(Stencil s){
        return switch(s){
            case ACTOR,PARTICIPANT,DATABASE,QUEUE,BOUNDARY,CONTROL,ENTITY,COLLECTIONS,LIFELINE -> true;
            default -> false;
        };
    }
    public static boolean step(Stencil s){
        return s==ACTION || s==DECISION || s==LOOP || s==PARALLEL;
    }
    public static Target target(Scene scene,Stencil s,Pin pin,Node selected,double tolerance){
        return target(scene,s,pin,selected,tolerance,DocumentMode.PROJECT);
    }

    public static Target target(Scene scene,Stencil s,Pin pin,Node selected,double tolerance,DocumentMode mode){
        var m=scene.model();
        if(m.profile()==Profile.ACTIVITY && (step(s) || s.activityResource())){
            Edge closest=null;
            double distance=Double.MAX_VALUE;
            for(var e:scene.edges())if(e.slot()!=null){
                double d=e.distance(pin.x(),pin.y());
                if(d<distance){distance=d;closest=e;}
            }
            if(closest!=null && (distance<=tolerance || mode==DocumentMode.PROJECT && step(s)
                    && (s==PARALLEL || !scene.bands().isEmpty())))
                return new Target(closest.slot(),null,null,false);
        }
        boolean seq=m.profile()==Profile.SEQUENCE && (participant(s) || s.wire() &&
                (s==SYNCHRONOUS || s==ASYNCHRONOUS || s==RETURN || s==ARROW || s==DASHED));
        if(!s.wire())return new Target(null,null,null,seq);
        var candidates=scene.boxes().stream().filter(b->seq?b.style()==Style.HEAD:
                b.style()==Style.COMPONENT && !b.stencil().frame() && !b.stencil().wire())
                .sorted(Comparator.comparingDouble(b->Math.hypot(b.x()-pin.x(),seq?0:b.y()-pin.y())))
                .map(Box::node).toList();
        if(candidates.size()<2)return new Target(null,null,null,false);
        Node to=candidates.getFirst();
        Node from=selected!=null && !selected.equals(to) && candidates.contains(selected)?selected:candidates.get(1);
        return new Target(null,from,to,seq);
    }
    public static Plan drop(Scene scene,Stencil s,Pin pin,Target target){
        return drop(scene,s,pin,target,DocumentMode.PROJECT);
    }

    public static Plan insertResource(Scene scene,Stencil stencil,Slot slot,String label,DocumentMode mode){
        if(!stencil.activityResource() || scene.model().profile()!=Profile.ACTIVITY || slot==null
                || scene.edges().stream().noneMatch(edge->slot.equals(edge.slot()))){
            throw new IllegalArgumentException("Выберите стрелку потока Activity");
        }
        String step=":"+Changes.field(label,";")+";";
        if(mode==DocumentMode.PROJECT) step+=" <<"+stencil.key()+">>";
        return new Changes(scene.model()).insert(slot,step);
    }

    public static boolean canDrop(Scene scene,Stencil stencil,Target target,DocumentMode mode){
        if(mode==DocumentMode.PROJECT || target.sequence() || target.slot()!=null) return true;
        return scene.model().profile()==Profile.COMPONENT
                && (target.from()!=null || stencil==RECTANGLE || stencil==CLASS || stencil==COMPONENT);
    }

    public static Plan drop(Scene scene,Stencil s,Pin pin,Target target,DocumentMode mode){
        var m=scene.model();
        var changes=new Changes(m);
        if(!canDrop(scene,s,target,mode)) throw new IllegalArgumentException("Выберите допустимую цель на схеме");
        if(m.profile()==Profile.ACTIVITY && s.activityResource() && target.slot()!=null)
            return insertResource(scene,s,target.slot(),s.title,mode);
        if(m.profile()==Profile.ACTIVITY && step(s)){
            String block=switch(s){
                case ACTION -> ":Действие;";
                case DECISION -> "if (Условие?) then (да)\n  :Действие;\nelse (нет)\n  :Альтернатива;\nendif";
                case LOOP -> "while (Продолжить?) is (да)\n  :Действие;\nendwhile (нет)";
                case PARALLEL -> "fork\n  :Первое действие;\nfork again\n  :Второе действие;\nend fork";
                default -> throw new AssertionError();
            };
            Slot slot=target.slot();
            if(slot==null){
                slot=scene.edges().stream().filter(e->e.slot()!=null)
                        .min(Comparator.comparingDouble(e->e.distance(pin.x(),pin.y()))).orElseThrow().slot();
                block=pin.marker()+block;
            }
            return changes.insert(slot,block);
        }
        boolean free=m.profile()==Profile.COMPONENT;
        String prefix=free||target.sequence()?"":Parser.DRAW;
        if(target.from()!=null){
            String arrow=s.syntax;
            String label=s.arrowLabel();
            int row=m.endRow();
            if(target.sequence()){
                if(s==DASHED)arrow="-->";
                for(var e:scene.edges())if(e.relation()!=null && e.relation().kind()==Kind.MESSAGE && e.path().getFirst().y()>pin.y()){
                    row=m.attached(e.relation().line());break;
                }
            }else if(s==ASYNCHRONOUS)arrow="..>";
            return changes.insert(new Slot(row,"",false,""),prefix+target.from().a()+" "+arrow+" "+target.to().a()+
                    (label.isBlank()?"":" : "+label));
        }
        Set<String> names=new HashSet<>();
        for(Node n:m.all())if(n.endpoint())names.add(n.a());
        int count=1;
        String stem=s.name().substring(0,1)+s.key().substring(1);
        while(names.contains(stem+count))count++;
        String id=stem+count,label=s.title+(count==1 || s.symbolic()?"":" "+count);
        if(target.sequence()){
            int row=m.roots().stream().filter(n->n.endpoint() && !n.implicitParticipant())
                    .mapToInt(Node::line).max().orElse(m.roots().getFirst().line()-1)+1;
            for(Box b:scene.boxes())if(b.style()==Style.HEAD && !b.node().implicitParticipant() && b.x()>pin.x()){
                row=m.attached(b.node().line());break;
            }
            return changes.insert(new Slot(row,"",false,""),(s==LIFELINE?"participant":s.syntax)+" \""+label+"\" as "+id);
        }
        int row=m.graph().stream().filter(Node::relation).mapToInt(Node::line).findFirst().orElse(m.endRow());
        if(mode==DocumentMode.STRICT){
            String declaration=s.syntax+" \""+label+"\" as "+id;
            return changes.insert(new Slot(row,"",false,""),declaration);
        }
        String code=prefix+s.declaration(label,id)+"\n' @proplantuml v1 pos "+id+" "+pin.x()+" "+pin.y();
        if(free && !m.mixed()){
            int first=m.lines().stream().filter(l->l.code().equals("@startuml")).findFirst().orElseThrow().index()+1;
            if(first==row)return new Plan(m.source(),List.of(m.source().replace(m.offset(row),m.offset(row),
                    "allowmixing\n"+code+"\n")),false,row+1);
            return new Plan(m.source(),List.of(m.source().replace(m.offset(first),m.offset(first),"allowmixing\n"),
                    m.source().replace(m.offset(row),m.offset(row),code+"\n")),false,row+1);
        }
        return changes.insert(new Slot(row,"",false,""),code);
    }
}
