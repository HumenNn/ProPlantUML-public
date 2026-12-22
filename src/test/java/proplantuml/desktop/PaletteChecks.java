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

final class PaletteChecks {
    static Scene scene(String text){return Layout.create(Parser.parse(new Source(1,text)));}
    static Scene apply(Changes.Plan plan){return scene(plan.result(plan.base().revision()));}
    static Scene drop(Scene scene,Stencil s,int x,int y,Node selected){
        var pin=new Pin(x,y);
        return apply(Placement.drop(scene,s,pin,Placement.target(scene,s,pin,selected,12)));
    }
    static void check(boolean ok,Object msg){if(!ok)throw new AssertionError(msg);}
    static void run() throws Exception {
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
