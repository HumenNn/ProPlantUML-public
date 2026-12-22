package proplantuml.desktop;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import proplantuml.activity.*;
import proplantuml.activity.Appearance.*;
import proplantuml.layout.Scene;
import static proplantuml.desktop.PaletteChecks.*;

final class StyleChecks {
    private static Scene decorate(Scene scene,Key key,Appearance style){
        return apply(new Changes(scene.model()).decorate(Map.of(key,style),key.row()));
    }
    static void run(){
        var style=new Appearance("#CFE5FF","#007A70","#7146B7",21,3,Dash.DASH_DOT,null);
        var base=drop(scene(Workbench.BLANK),Stencil.CLASS,100,100,null);
        var key=base.selectable().getFirst().key();
        var painted=decorate(base,key,style);
        check(decorate(painted,key,Appearance.DEFAULT).model().source().text().equals(base.model().source().text()),"restore");
        var node=painted.model().roots().getFirst();
        var renamed=apply(new Changes(painted.model()).rename(node,"Test",node.a(),node.b()));
        var moved=apply(new Changes(renamed.model()).pin(renamed.model().roots().getFirst(),new Model.Pin(120,130)));
        check(moved.selectable().getFirst().style().equals(style),"pin + rename");
        var xml=new String(Svg.render(moved),StandardCharsets.UTF_8);
        for(String token:new String[]{"#cfe5ff","#007a70","#7146b7","font-size=\"21\"","stroke-dasharray","stroke-width=\"3.0\""})
            check(xml.contains(token),token);
        var pair=drop(moved,Stencil.CLASS,120,130,null);
        var over=apply(pair.reorder(key,Scene.Order.FRONT));
        check(over.selectable().getLast().key().equals(key) && over.overlap(),"raise");
        check(pair.model().roots().equals(over.model().roots()),"z changed source meaning");
        var under=apply(over.reorder(key,Scene.Order.LOWER));
        check(under.selectable().getFirst().key().equals(key),"lower");
        var pic=Painter.render(over,1);
        var behind=Painter.render(under,1);
        int px=(int)(120-over.bounds().getX()),py=(int)(130-over.bounds().getY());
        check(pic.getRGB(px,py)==0xffcfe5ff && behind.getRGB(px,py)!=0xffcfe5ff,"PNG stacking");
        var source=new String(Svg.render(over),StandardCharsets.UTF_8);
        check(source.lastIndexOf("#cfe5ff")>source.lastIndexOf("#ffffff"),"SVG stacking");
        var demo=scene(Workbench.DEMO);
        for(var edge:demo.edges()){
            var after=decorate(demo,edge.key(),style);
            check(after.layers().stream().filter(l->l.style().equals(style)).count()==1,"isolated "+edge.key());
        }
        var extra=drop(demo,Stencil.POD,-200,50,null);
        var pod=extra.selectable().stream().filter(l->l.node()!=null && l.node().b().equals("pod")).findFirst().orElseThrow();
        check(decorate(extra,pod.key(),style).model().roots().equals(demo.model().roots()),"draw metadata");
        var connected=drop(drop(base,Stencil.DEPLOYMENT,500,130,null),Stencil.MESSAGE_FLOW,480,130,null);
        var edge=connected.edges().getFirst();
        check(edge.dashed() && edge.relation().arrow(connected.model()).equals("o..>"),"message flow");
        check(new String(Svg.render(decorate(connected,edge.key(),style)),StandardCharsets.UTF_8).contains("#007a70"),"wire style");
        for(String bad:new String[]{"#FF","url(test)","<html>"}){
            try{scene(painted.model().source().text().replace("#CFE5FF",bad));throw new AssertionError(bad);}
            catch(Model.Problem expected){}
        }
        System.out.println("OK: appearance, pins, layers, flow styles, overlapping PNG and SVG");
    }
}
