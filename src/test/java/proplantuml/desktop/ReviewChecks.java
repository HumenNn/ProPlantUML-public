package proplantuml.desktop;

import java.util.*;
import java.awt.event.MouseEvent;
import javax.swing.*;
import javax.swing.plaf.basic.ComboPopup;
import proplantuml.activity.*;
import proplantuml.activity.Model.*;
import proplantuml.activity.Review.*;
import proplantuml.storage.Pages;
import static proplantuml.desktop.PaletteChecks.*;
import static proplantuml.activity.Review.Type.*;

final class ReviewChecks {
    static Report review(String source){return Review.check(scene(source),AUTO);}
    static void run()throws Exception{
        var seq=review("""
            @startuml
            participant Client
            participant API
            participant Idle
            Client -> API : GET /test
            API --> Client : 201 Created
            API --> Client : 200
            Client -> API : POST /test
            Client ->> API : event
            @enduml
            """);
        check(seq.type()==SEQ,"sequence");
        for(var rule:List.of(Rule.REPLY,Rule.FAILURE,Rule.TIME,Rule.HTTP,Rule.ASYNC,Rule.ISLAND))
            check(seq.issues().stream().anyMatch(i->i.rule()==rule),rule);
        check(seq.issues().stream().filter(i->i.rule()==Rule.REPLY).count()==2,"reply count");
        var bad=Review.invalid("@startuml\nparticipant X\nalt A\nopt B\nend\n@enduml",new Problem(State.UNSUPPORTED,2,"alt"),AUTO);
        check(bad.issues().stream().anyMatch(i->i.row()==2&&i.level()==Level.ERROR),"fragment");
        check(review(Workbench.BPMN).type()==BPMN,"bpmn");
        check(review(Workbench.BPMN.replace("Reply --> End","End --> Reply")).issues().stream()
            .anyMatch(i->i.level()==Level.ERROR),"end event");
        check(review(Workbench.CLASSES).type()==CLASSES,"class");
        check(review(Workbench.CLASSES.replace("Order *-- Item","Order --|> Item\nItem --|> Order")).issues().stream()
            .anyMatch(i->i.level()==Level.ERROR),"cycle");
        check(Review.check(scene(Workbench.DEMO),SEQ).issues().stream().anyMatch(i->i.rule()==Rule.CORE),"override");
        var act=review("@startuml\nstart\nwhile (true)\n:work;\nendwhile\nstop\n@enduml");
        check(act.type()==ACT&&act.issues().stream().anyMatch(i->i.rule()==Rule.OWNER)&&act.issues().stream()
            .anyMatch(i->i.hint().contains("цикл")),"loop");
        var owner=act.issues().stream().filter(i->i.rule()==Rule.OWNER).findFirst().orElseThrow();
        check(owner.example()==ReviewExample.ACTIVITY_OWNER,"owner-specific example");
        check(review(owner.example().code()).issues().stream().noneMatch(i->i.rule()==Rule.OWNER),"owner example fixes missing lane");
        var reply=seq.issues().stream().filter(i->i.rule()==Rule.REPLY).findFirst().orElseThrow();
        check(reply.example().code().contains("API --> Client"),"reply example uses reverse arrow");
        var base=scene("@startuml\nallowmixing\nclass \"A\" as A\nclass \"B\" as B\nA --> B\n@enduml");
        var m=base.model();var a=m.roots().getFirst();var b=m.roots().get(1);var edge=m.roots().getLast();
        var moved=apply(new Changes(m).positions(Map.of(a,new Pin(100,50),b,new Pin(450,90))));
        check(moved.boxes().getFirst().x()==100&&moved.boxes().getLast().x()==450,"batch pins");
        var geom=Geometry.EMPTY.with("turn","1").with("w","190").with("h","120").with("lock","1").text("note","Примечание");
        var link=Geometry.EMPTY.with("route","curve").with("bend","250,200").text("start","<&>");
        var changed=apply(new Changes(moved.model()).geometry(Map.of(a,geom,edge,link)));
        check(changed.boxes().getFirst().w()==120&&changed.edges().getFirst().path().size()==25,"rotate and curve");
        check(new String(Svg.render(changed),java.nio.charset.StandardCharsets.UTF_8).contains("&lt;&amp;&gt;"),"escaped labels");
        check(apply(new Changes(changed.model()).clear()).boxes().getFirst().x()==100,"locked");
        try{Geometry.EMPTY.with("route","https://invalid");throw new AssertionError("route");}catch(IllegalArgumentException ok){}
        var texts=List.of(Workbench.DEMO,Workbench.BPMN,Workbench.CLASSES);
        check(Pages.decode(new String(Pages.encode(texts),java.nio.charset.StandardCharsets.UTF_8)).equals(texts),"project");
        try{Pages.decode("ProPlantUML-pages-1\n90\na");throw new AssertionError("truncation");}catch(java.io.IOException ok){}
        try{ProfileSettings.parse("ProPlantUML-settings-1\nCDVGU\ntrue\nfalse\nCORE\n!include\n");throw new AssertionError("settings");}
        catch(IllegalArgumentException ok){}
        SwingUtilities.invokeAndWait(()->{
            var workspace=new Workspace(null);
            workspace.addPage(Workbench.CLASSES);
            check(workspace.pages().size()==2,"tabs");
            var editor=workspace.current();
            var board=editor.canvas();
            board.publish(base,2);
            board.ops.pick(a,false);board.ops.pick(b,true);
            check(board.ops.selected().size()==2,"selection");
            board.ops.copy();
            var pane=new ReviewPane(()->{},i->{});
            checkTypes(pane);
            pane.showReport(seq);
            check(pane.rows.size()==seq.issues().size()-1,"async off");
            pane.results.setSize(520,360);
            pane.results.doLayout();
            pane.scroll.getViewport().doLayout();
            check(pane.exampleButton.isVisible()&&pane.list.getSelectedIndex()==0,"fix button next to first problem");
            pane.list.setSelectedIndex(1);
            var buttonBounds=SwingUtilities.convertRectangle(pane.results,pane.exampleButton.getBounds(),pane.list);
            check(pane.list.getCellBounds(1,1).contains(buttonBounds),"fix button follows selection");
            pane.showReport(null);
            check(!pane.exampleButton.isVisible(),"stale report has no fix button");
            pane.enabled.add(Rule.ASYNC);pane.showReport(seq);
            check(pane.rows.size()==seq.issues().size(),"async on");
            for(var w:workspace.pages())w.shutdown();
        });
        System.out.println("OK: local diagnostics, rule toggles, projects, geometry, SVG, locks, selection, tabs");
    }

    private static void checkTypes(ReviewPane pane){
        var popup=(ComboPopup)pane.type.getUI().getAccessibleChild(pane.type,0);
        var list=popup.getList();
        list.setFixedCellHeight(24);
        list.setSize(300,list.getModel().getSize()*24);
        int row=ACT.ordinal();
        var renderer=pane.type.getRenderer();
        var label=(JLabel)renderer.getListCellRendererComponent(new JList<Type>(),ACT,row,false,false);
        check(label.getText().equals("Activity Diagram"),"English type name");
        var bounds=list.getCellBounds(row,row);
        var hover=new MouseEvent(list,MouseEvent.MOUSE_MOVED,0L,0,
            bounds.x+4,bounds.y+bounds.height/2,0,false);
        check(ACT.tooltip().equals(list.getToolTipText(hover)),"Russian tooltip for hovered row");
        pane.type.setSelectedItem(COMPONENTS);
        check(COMPONENTS.tooltip().equals(pane.type.getToolTipText()),"Russian tooltip for selected type");
        pane.showReport(new Report(ACT,List.of()));
        check(pane.summary.getText().startsWith("Activity Diagram"),"English detected type");
        check(ACT.tooltip().equals(pane.summary.getToolTipText()),"Russian tooltip for detected type");
        pane.showReport(null);
        check(pane.summary.getToolTipText()==null,"pending report clears tooltip");
    }
}
