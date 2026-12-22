package proplantuml.desktop;

import java.util.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import proplantuml.activity.*;
import proplantuml.storage.*;
import proplantuml.layout.Scene;
import static proplantuml.desktop.PaletteChecks.*;

final class InteractionChecks {
    static void run()throws Exception{
        String partial="participant \"Gateway\" as API\nAPI -> AP";
        var completion=CodeAssist.suggestions(partial,partial.length());
        check(completion.items().containsKey("API")&&completion.start()==partial.length()-2,"Alias completion");
        String snippet=CodeAssist.suggestions("  if",4).items().get("if … endif");
        check(snippet.endsWith("\n  endif"),"Block indentation");
        scene("@startuml\nstart\n  "+snippet+"\nstop\n@enduml\n");
        var replaced=CodeAssist.replaceAll("a$ a$","a$","$1");
        check(replaced.count()==2&&replaced.text().equals("$1 $1"),"Literal replacements");
        try{
            CodeAssist.replaceAll("x".repeat(8192),"x","xx");
            throw new AssertionError("Oversized replacement");
        }catch(IllegalArgumentException expected){}
        String code=FilesLocal.open(Path.of("examples/sequence-nested.puml")).text();
        var nested=scene(code);
        var m=nested.model();
        check(nested.boxes().stream().filter(b->b.style()==Scene.Style.FRAGMENT).count()==4,"nested frames");
        check(nested.boxes().stream().filter(b->b.style()==Scene.Style.OPERAND).count()==2,"operands");
        check(nested.edges().size()==7,"messages");
        var report=Review.check(nested,Review.Type.AUTO);
        check(report.issues().stream().noneMatch(i->i.rule()==Review.Rule.REPLY),report);
        check(Review.check(scene(code.replace("API --> Bus : 503 Unavailable","API ->> Events : notify")),Review.Type.AUTO)
            .issues().stream().anyMatch(i->i.rule()==Review.Rule.REPLY),"missing reply in alternative");
        String svg=new String(Svg.render(nested),StandardCharsets.UTF_8);
        for(String word:List.of("alt","opt","loop","par","Ошибка","Таймаут"))check(svg.contains(word),word);
        javax.imageio.ImageIO.write(Painter.render(nested,1),"png",new java.io.File("build/sequence-nested.png"));
        for(String body:List.of("end","loop x\nelse y\nend","alt A","opt a\nend loop","alt a\n".repeat(33)+"end\n".repeat(33))){
            try{scene("@startuml\nparticipant A\n"+body+"\n@enduml");throw new AssertionError(body);}
            catch(Model.Problem expected){}
        }
        var wrapped=apply(new Changes(m).surround(m.at(5).orElseThrow(),"alt","ok"));
        check(wrapped.model().line(5).code().equals("alt ok"),"wrap");
        var unwrapped=apply(new Changes(wrapped.model()).delete(wrapped.model().at(5).orElseThrow(),0));
        check(unwrapped.edges().size()==nested.edges().size(),"preserved messages");
        var base=scene(Workbench.CLASSES);
        var link=base.model().graph().stream().filter(Model.Node::relation).findFirst().orElseThrow();
        var geo=Geometry.EMPTY.waypoint(0,new Model.Pin(235,-100),false).waypoint(1,new Model.Pin(355,-100),false);
        var routed=apply(new Changes(base.model()).geometry(Map.of(link,geo)));
        check(routed.edges().getFirst().path().size()==4,"waypoints");
        check(geo.waypoint(0,null,true).bends().size()==1,"remove bend");
        check(geo.waypoint(1,new Model.Pin(100,111),true).bends().getLast().x()==100,"move bend");
        var entries=Catalog.index(m,"demo.puml");
        check(Catalog.decode(new String(Catalog.encode(entries),StandardCharsets.UTF_8)).equals(entries),"catalog");
        try{Catalog.decode("ProPlantUML-catalog-1\nwrong id\tX\tY");throw new AssertionError("invalid catalog");}
        catch(IllegalArgumentException expected){}
        var content=FilesLocal.open(Path.of("examples/sequence-alt.puml"));
        var recovery=new Recovery.Snapshot("test",Path.of("examples/sequence-alt.puml"),content.digest());
        check(recovery.read().equals(content),"recovered");
        try{new Recovery.Snapshot("test",recovery.path(),"0".repeat(64)).read();throw new AssertionError("wrong digest");}
        catch(java.io.IOException expected){}
        Language.english=true;
        check(Language.hint("Закройте фрагмент оператором end.").equals("Close the fragment with end."),"English diagnostics");
        Language.english=false;
        System.out.println("OK: sequence branches, wrap and unwrap, routing, directory, recovery hash, English hints");
    }
}
