package proplantuml.desktop;

import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import javax.swing.*;
import proplantuml.activity.*;
import proplantuml.activity.Model.*;
import proplantuml.core.Source;
import proplantuml.layout.*;
import proplantuml.storage.FilesLocal;
import proplantuml.engine.DiagramCommand;
import proplantuml.engine.DiagramEngine;
import proplantuml.engine.DocumentMode;
import proplantuml.session.History;
import java.nio.file.Path;

final class PaletteChecks {
    static Scene scene(String text){return Layout.create(Parser.parse(new Source(1,text)));}
    static Scene apply(Changes.Plan plan){return scene(plan.result(plan.base().revision()));}
    static Scene drop(Scene scene,Stencil s,int x,int y,Node selected){
        var pin=new Pin(x,y);
        return apply(Placement.drop(scene,s,pin,Placement.target(scene,s,pin,selected,12)));
    }
    static void check(boolean ok,Object msg){if(!ok)throw new AssertionError(msg);}
    static void activityResourceBaseline() throws IOException {
        var before=scene(FilesLocal.open(Path.of("examples/activity-resource-before.puml")).text());
        var m=before.model();
        var answer=m.roots().stream().filter(n->n.label().equals("Вернуть ответ")).findFirst().orElseThrow();
        var edge=before.edges().stream().filter(e->e.slot()!=null && e.slot().row()==m.attached(answer.line()))
                .findFirst().orElseThrow();
        var at=edge.handle();
        var pin=new Pin((int)Math.round(at.x()),(int)Math.round(at.y()));
        var control=Placement.target(before,Stencil.ACTION,pin,null,12);
        var resource=Placement.target(before,Stencil.POD,pin,null,12);
        check(edge.slot().equals(resource.slot()),"Pod must target the chosen Activity edge");
        check(edge.slot().equals(control.slot()),"Control action must target the selected edge");
        var expected=FilesLocal.open(Path.of("examples/activity-resource-strict.puml")).text();
        check(new Changes(m).insert(control.slot(),":Pod;").result(m.source().revision()).equals(expected),
                "Insertion must precede the comment attached to the original action");

        var engine=new DiagramEngine();
        var plan=engine.plan(before,new DiagramCommand.InsertStep(resource.slot(),Stencil.POD,"Pod"),DocumentMode.STRICT);
        var strict=engine.prepare(before,plan,DocumentMode.STRICT);
        check(strict.model().source().text().equals(expected),"Strict Pod patch");
        check(strict.model().extras().isEmpty() && strict.edges().size()==before.edges().size()+1,
                "The resource must split an incoming flow edge");
        var history=new History();
        history.record(m.source().text(),expected,0,0,false);
        check(history.step(expected,true).text().equals(m.source().text()),"Undo resource insertion");
        check(history.step(m.source().text(),false).text().equals(expected),"Redo resource insertion");
        var branch=scene(FilesLocal.open(Path.of("examples/activity-resource-branch.puml")).text());
        var right=branch.edges().stream().filter(e->e.slot()!=null && e.slot().row()==5)
                .findFirst().orElseThrow().slot();
        var rightPlan=engine.plan(branch,new DiagramCommand.InsertStep(right,Stencil.SERVICE,"Service"),DocumentMode.STRICT);
        var result=engine.prepare(branch,rightPlan,DocumentMode.STRICT).model().source().text();
        check(result.equals(FilesLocal.open(Path.of("examples/activity-resource-branch-after.puml")).text()),
                "Service must be inserted in the selected branch only");
        for(var stencil:java.util.List.of(Stencil.POD,Stencil.SERVICE,Stencil.INGRESS,Stencil.DEPLOYMENT)){
            var far=new Pin(-500,155);
            var target=Placement.target(before,stencil,far,null,12,DocumentMode.STRICT);
            check(!Placement.canDrop(before,stencil,target,DocumentMode.STRICT),"Strict drop outside flow");
            var near=Placement.target(before,stencil,pin,null,12,DocumentMode.STRICT);
            check(edge.slot().equals(near.slot()),stencil);
            var output=engine.prepare(before,Placement.drop(before,stencil,pin,near,DocumentMode.STRICT),DocumentMode.STRICT);
            check(output.model().source().text().contains(":"+stencil.title+";"),stencil);
        }

        var project=engine.prepare(before,Placement.drop(before,Stencil.POD,pin,resource),DocumentMode.PROJECT);
        var step=project.model().roots().stream().filter(n->n.activityResource()==Stencil.POD).findFirst().orElseThrow();
        var renamed=apply(new Changes(project.model()).rename(step,"Подготовить данные","",""));
        var projectExpected=FilesLocal.open(Path.of("examples/activity-resource-project.puml")).text();
        check(renamed.model().source().text().equals(projectExpected),"Rename must retain the activity stereotype");
        var restored=scene(projectExpected);
        check(restored.boxes().equals(renamed.boxes()) && restored.edges().equals(renamed.edges()),"Project reload");
        check(new String(Svg.render(restored),StandardCharsets.UTF_8).contains("#326ce5"),"SVG resource icon");
        check(Painter.png(restored,1).length>0,"PNG resource");
        try{
            scene(projectExpected.replace("<<pod>>","<<other>>"));
            throw new AssertionError("Unknown stereotype needs a diagnostic");
        }catch(Problem p){check(p.state==State.UNSUPPORTED,p);}

        var old=scene(FilesLocal.open(Path.of("examples/activity-resource-legacy.puml")).text());
        check(old.model().roots().equals(m.roots()),"Legacy drawing must remain outside the flow");
        var pod=old.model().extras().getFirst();
        check(pod.b().equals("pod") && old.boxes().stream().anyMatch(b->b.node()==pod && b.x()==520 && b.y()==230),
                "Legacy resource and position must survive opening");

        var separate=drop(before,Stencil.POD,-500,155,null);
        check(separate.model().roots().equals(m.roots()) && separate.model().extras().size()==1,
                "A resource dropped on empty space must remain separate");
    }

    static void run() throws Exception {
        activityResourceBaseline();
        var blank=scene(Workbench.BLANK);
        var demo=scene(Workbench.DEMO);
        var sequence=scene("@startuml\nactor A\nparticipant B\nA -> B : hi\n@enduml\n");
        var builder=new StringBuilder("@startuml\nallowmixing\n");
        int count=0;
        for(var s:Stencil.values()){
            var after=drop(blank,s,122,145,null);
            var b=after.boxes().getFirst();
            check(b.stencil()==s && b.x()==122 && b.y()==145,s);
            var n=b.node();
            var changed=apply(new Changes(after.model()).rename(n,"&<x>",n.a(),n.b()));
            check(changed.boxes().getFirst().stencil()==s,s);
            check(new String(Svg.render(changed),StandardCharsets.UTF_8).contains("&amp;"),s);
            var pinned=apply(new Changes(changed.model()).pin(changed.model().roots().getFirst(),new Pin(-20,250)));
            check(pinned.boxes().getFirst().x()==-20,s);
            check(apply(new Changes(pinned.model()).delete(pinned.model().roots().getFirst(),0)).boxes().isEmpty(),s);
            var restored=scene(after.model().source().text());
            check(restored.boxes().equals(after.boxes()),s);
            var added=drop(demo,s,-500,155,null);
            check(added.model().all().size()>demo.model().all().size(),s);
            if(!Placement.step(s)){
                check(added.model().roots().equals(demo.model().roots()),s);
                var extra=added.model().extras().getFirst();
                var moved=apply(new Changes(added.model()).pin(extra,new Pin(-650,201)));
                check(moved.boxes().stream().anyMatch(box->box.x()==-650),s);
                check(apply(new Changes(moved.model()).delete(moved.model().extras().getFirst(),0))
                        .model().source().text().equals(Workbench.DEMO),s);
            }
            var seq=drop(sequence,s,-200,131,null);
            check(seq.model().profile()==Profile.SEQUENCE && seq.model().all().size()==4,s);
            String id="S"+count;
            builder.append(s.declaration(s.title,id)).append("\n' @proplantuml v1 pos ").append(id)
                .append(" ").append(count%8*400).append(" ").append(count/8*315).append("\n");
            count++;
        }
        var sheet=scene(builder.append("@enduml\n").toString());
        check(!sheet.overlap(),"catalogue");
        var image=new BufferedImage(1580,((count+7)/8)*130,BufferedImage.TYPE_INT_RGB);
        var g=image.createGraphics();g.setColor(Color.WHITE);g.fillRect(0,0,image.getWidth(),image.getHeight());
        g.scale(.49,.40);g.translate(200,158);Painter.draw(g,sheet,null,false,Theme.LIGHT);g.dispose();
        ImageIO.write(image,"png",new File("build/shapes.png"));
        for(var base:java.util.List.of(blank,demo,sequence)){
            var a=drop(base,Stencil.CLASS,-570,80,null);
            var b=drop(a,Stencil.INTERFACE,-220,80,null);
            for(var st:Stencil.values())if(st.wire()){
                var linked=drop(b,st,-220,80,b.model().graph().getFirst());
                var rel=linked.edges().stream().filter(e->e.relation()!=null).toList().getLast();
                check(rel!=null && Svg.render(linked).length>300,st);
                if(rel.relation().kind()==Kind.LINK){
                    check(rel.relation().a().equals("Class1") && rel.relation().b().equals("Interface1"),st);
                    var removed=apply(new Changes(linked.model()).delete(linked.model().graph().getFirst(),0));
                    check(removed.model().graph().size()==1,st);
                }
            }
        }
        var branch=demo.edges().stream().filter(e->e.slot()!=null && e.slot().row()==8).findFirst().orElseThrow().handle();
        var action=drop(demo,Stencil.ACTION,(int)branch.x(),(int)branch.y(),null);
        check(action.model().source().text().contains("else (нет)\n  :Действие;\n  :Вернуть 400;"),"branch");
        for(String bad:java.util.List.of("!include x","rectangle \"<img:x>\" as A","rectangle \"ok\" as X <<unknown>>","a --> c")){
            try{scene(Workbench.DEMO.replace("@enduml",Parser.DRAW+bad+"\n@enduml"));throw new AssertionError(bad);}
            catch(Problem expected){}
        }
        System.out.println("OK: "+count+" stencils, positions, edits, deletion, three profiles, connectors, SVG and invalid input");
    }

    static <T extends Component> T find(Container c,Class<T> cls,String name){
        if(cls.isInstance(c) && (name==null || name.equals(c.getName()) ||
                c instanceof JButton b && name.equals(b.getText())))return cls.cast(c);
        for(Component child:c.getComponents())if(child instanceof Container cc){
            T found=find(cc,cls,name);if(found!=null)return found;
        }
        return null;
    }
    static void move(JComponent tile,Board board,Point point,boolean cancel){
        var p=SwingUtilities.convertPoint(board,point,tile);
        long now=System.currentTimeMillis();
        tile.dispatchEvent(new MouseEvent(tile,MouseEvent.MOUSE_PRESSED,now,InputEvent.BUTTON1_DOWN_MASK,12,12,1,false,1));
        tile.dispatchEvent(new MouseEvent(tile,MouseEvent.MOUSE_DRAGGED,now,InputEvent.BUTTON1_DOWN_MASK,p.x,p.y,1,false,0));
        check(board.placing!=null,"drag not started");
        if(cancel)board.cancel();
        tile.dispatchEvent(new MouseEvent(tile,MouseEvent.MOUSE_RELEASED,now,0,p.x,p.y,1,false,1));
        check(board.placing==null,"drag not finished");
    }
}
