package proplantuml.layout;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import proplantuml.activity.Appearance;
import proplantuml.activity.Appearance.Key;
import proplantuml.activity.Changes;
import proplantuml.activity.Model;
import proplantuml.activity.Model.Node;
import proplantuml.activity.Parser;
import proplantuml.core.Source;
import proplantuml.layout.Scene.Box;
import proplantuml.layout.Scene.Layer;

final class SceneChanges {
    private SceneChanges(){}

    static Changes.Plan reorder(Scene scene,Key key,Scene.Order order){
        var model=scene.model();
        var items=new ArrayList<>(scene.selectable());
        Layer current=items.stream().filter(l->l.key().equals(key)).findFirst().orElseThrow();
        int i=items.indexOf(current);
        items.remove(i);
        int index=switch(order){
            case BACK->0;case LOWER->Math.max(0,i-1);case RAISE->Math.min(items.size(),i+1);case FRONT->items.size();
        };
        var edits=new HashMap<Key,Appearance>();
        if(index!=i){
            int low=index==0?items.getFirst().level()-2048:items.get(index-1).level();
            int high=index==items.size()?items.getLast().level()+2048:items.get(index).level();
            int middle=(int)(((long)low+high)/2);
            if(low<middle && middle<high && Math.abs((long)middle)<=1_000_000_000)
                edits.put(key,current.style().level(middle));
            else{
                items.add(index,current);
                int rank=0;
                for(var layer:items)edits.put(layer.key(),layer.style().level(rank+=1024));
            }
        }
        return new Changes(model).decorate(edits,key.row());
    }

    /** Optional Component export: give other renderers relative hints without changing the open document. */
    static String directionalSource(Scene scene){
        var model=scene.model();
        if(model.profile()!=Model.Profile.COMPONENT)throw new IllegalArgumentException("Только для Component");
        var byId=new HashMap<String,Box>();
        for(Box box:scene.boxes())byId.put(box.node().a(),box);
        var source=model.source();
        var edits=new ArrayList<Source.Edit>();
        for(Node n:model.roots()){
            if(!n.relation() || n.a().equals(n.b()) || !List.of("-->","->","..>").contains(n.arrow(model)))continue;
            var from=byId.get(n.a());
            var to=byId.get(n.b());
            double dx=to.x()-from.x(),dy=to.y()-from.y();
            String side=Math.abs(dx)>Math.abs(dy)?(dx>0?"right":"left"):(dy>0?"down":"up");
            var line=model.line(n.line());
            String code=line.code();
            int start=n.a().length();
            while(Character.isWhitespace(code.charAt(start)))start++;
            int end=code.indexOf('>',start)+1;
            String arrow=n.dashed(model)?"."+side+".>":"-"+side+"->";
            edits.add(source.replace(line.codeStart()+start,line.codeStart()+end,arrow));
        }
        String text=source.apply(source.revision(),edits);
        var check=Parser.parse(new Source(source.revision(),text));
        if(!check.roots().equals(model.roots()))throw new IllegalArgumentException("Изменились связи");
        return text;
    }

}
