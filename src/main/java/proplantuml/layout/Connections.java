package proplantuml.layout;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import proplantuml.activity.Changes;
import proplantuml.activity.Changes.Plan;
import proplantuml.activity.Changes.Slot;
import proplantuml.activity.Model;
import proplantuml.activity.Model.Node;
import proplantuml.activity.Stencil;
import proplantuml.engine.DocumentMode;
import static proplantuml.activity.Model.Kind.*;

/** Resolves directed gestures against nodes owned by the displayed scene. */
public final class Connections {
    public enum Port { FLOW_IN, FLOW_OUT, GRAPH, MESSAGE }
    public enum Intent { RELATE, REORDER, CONVERT }

    public record Connection(Intent intent, Plan plan) {}

    private Connections() {}

    public static boolean canStart(Node node) {
        return output(node) != null;
    }

    private static Port output(Node node) {
        return switch (node.kind()) {
            case ACTION, START -> Port.FLOW_OUT;
            case COMPONENT -> Port.GRAPH;
            case PARTICIPANT -> Port.MESSAGE;
            default -> null;
        };
    }

    private static Port input(Node node) {
        return switch (node.kind()) {
            case ACTION, STOP, IF, WHILE, FORK -> Port.FLOW_IN;
            case COMPONENT -> Port.GRAPH;
            case PARTICIPANT -> Port.MESSAGE;
            default -> null;
        };
    }

    public static Connection plan(Scene scene, Node from, Node to, DocumentMode mode) {
        Model model = scene.model();
        var nodes = model.all();
        require(nodes.stream().anyMatch(node -> node == from) && nodes.stream().anyMatch(node -> node == to),
                "Диаграмма изменилась. Выберите объекты ещё раз");
        Port output = output(from);
        Port input = input(to);
        require(output != null && input != null, "У этих объектов нет совместимых портов");
        Changes changes = new Changes(model);
        if (output == input) {
            require(mode != DocumentMode.STRICT || model.profile() != Model.Profile.ACTIVITY,
                    "Отдельные связи доступны в режиме проекта");
            String prefix = output == Port.GRAPH && model.profile() != Model.Profile.COMPONENT
                    ? proplantuml.activity.Parser.DRAW : "";
            String arrow = output == Port.MESSAGE ? " -> " : " --> ";
            return new Connection(Intent.RELATE, changes.insert(new Slot(model.endRow(),"",false,""),
                    prefix+from.a()+arrow+to.a()));
        }
        if (output == Port.FLOW_OUT && input == Port.FLOW_IN) {
            require(from != to, "Для повторения используйте цикл");
            Branch fromBranch = containing(model.roots(), from, model.endRow());
            Branch toBranch = containing(model.roots(), to, model.endRow());
            require(fromBranch != null && toBranch != null && fromBranch.nodes == toBranch.nodes
                    && model.ownerAt(from.line()).equals(model.ownerAt(to.line())),
                    "Выберите цель в той же ветви и дорожке");
            int index=fromBranch.nodes.indexOf(from);
            if(index+1<fromBranch.nodes.size() && fromBranch.nodes.get(index+1)==to)
                return new Connection(Intent.REORDER,new Plan(model.source(),List.of(),false,-1));
            require(to.kind()==ACTION,"Перемещать переходом можно только действие");
            return new Connection(Intent.REORDER, changes.move(to,after(scene,from)));
        }
        if (output == Port.FLOW_OUT && input == Port.GRAPH)
            return convert(scene,to,after(scene,from),mode);
        if (output == Port.GRAPH && input == Port.FLOW_IN)
            return convert(scene,from,changes.before(to),mode);
        throw new IllegalArgumentException("У этих объектов нет совместимых портов");
    }

    public static Connection convert(Scene scene,Node resource,Slot slot,DocumentMode mode){
        Model model=scene.model();
        require(mode==DocumentMode.PROJECT && model.extras().stream().anyMatch(node->node==resource),
                "Выберите свободный ресурс в режиме проекта");
        Stencil stencil=Stencil.of(resource.b());
        require(stencil.activityResource(),"Эту фигуру нельзя преобразовать в действие");
        var line=model.line(resource.line());
        boolean linked=model.graph().stream().anyMatch(n->n.relation()
                && (n.a().equals(resource.a()) || n.b().equals(resource.a())));
        boolean comment=model.attached(resource.line())<resource.line();
        require(!linked && line.geom().values().isEmpty() && line.decoration().styles().isEmpty() && !comment,
                "У фигуры есть связи, оформление или комментарий. Добавьте отдельный шаг из палитры");
        var insertion=Placement.insertResource(scene,stencil,slot,resource.label(),mode);
        var edits=new ArrayList<>(insertion.edits());
        edits.addAll(new Changes(model).delete(resource,0).edits());
        return new Connection(Intent.CONVERT,new Plan(model.source(),edits,false,insertion.focus()));
    }

    /** Choose the next structural slot without crossing a branch or swimlane boundary. */
    public static Slot after(Scene scene,Node node){
        Model model=scene.model();
        Branch branch=containing(model.roots(),node,model.endRow());
        require(branch!=null && (node.kind()==ACTION || node.kind()==START),"Выберите выход действия");
        int index=branch.nodes.indexOf(node);
        int row=index+1<branch.nodes.size()?model.attached(branch.nodes.get(index+1).line()):branch.end;
        require(model.ownerAt(node.line()).equals(model.ownerAt(row)), "Выберите точку в той же дорожке");
        return scene.edges().stream().map(Scene.Edge::slot).filter(Objects::nonNull)
                .filter(slot->slot.row()==row && !slot.openElse())
                .findFirst().orElseThrow(()->new IllegalArgumentException("У действия нет доступного продолжения"));
    }

    private record Branch(List<Node> nodes, int end) {}

    private static Branch containing(List<Node> nodes, Node target, int end) {
        for (Node node:nodes) {
            if(node==target) return new Branch(nodes,end);
            if(target.line()>node.line() && target.line()<node.last()) {
                return target.line()>node.middle() && node.middle()>=0
                        ?containing(node.right(),target,node.last())
                        :containing(node.left(),target,node.middle()<0?node.last():node.middle());
            }
        }
        return null;
    }

    private static void require(boolean valid,String message){
        if(!valid) throw new IllegalArgumentException(message);
    }
}
