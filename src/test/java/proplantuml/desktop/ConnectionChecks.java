package proplantuml.desktop;

import java.nio.file.Path;
import java.util.List;
import proplantuml.activity.Changes;
import proplantuml.activity.Model;
import proplantuml.engine.DiagramEngine;
import proplantuml.engine.DocumentMode;
import proplantuml.layout.Connections;
import proplantuml.session.History;
import proplantuml.storage.FilesLocal;
import static proplantuml.desktop.PaletteChecks.*;

final class ConnectionChecks {
    static void run() throws Exception {
        var engine=new DiagramEngine();
        var original=scene("""
            @startuml
            start
            :A;
            ' Comment attached to B
            :B;
            :Pod; <<pod>>
            :C;
            stop
            @enduml
            """);
        var source=original.model().source();
        var a=original.model().roots().get(1);
        var pod=original.model().roots().get(3);
        var plan=Connections.plan(original,a,pod,DocumentMode.PROJECT).plan();
        var changed=engine.prepare(original,plan);
        check(changed.model().roots().stream().map(Model.Node::label).toList().equals(
                List.of("","A","Pod","B","C","")),"Connection must move the target without deleting other nodes");
        var newText=changed.model().source().text();
        check(newText.contains(":Pod; <<pod>>\n' Comment attached to B\n:B;"),"Preserved labels and comment");
        var changedPod=changed.model().roots().get(2);
        var changedB=changed.model().roots().get(3);
        check(Connections.plan(changed,changedPod,changedB,DocumentMode.PROJECT).plan().edits().isEmpty(),
                "Repeated transition must be a no-op");
        try {
            Connections.plan(changed,a,changedPod,DocumentMode.PROJECT);
            throw new AssertionError("A gesture from an older scene was accepted");
        } catch(IllegalArgumentException expected) { }
        var history=new History();
        history.record(source.text(),newText,0,0,false);
        check(history.step(newText,true).text().equals(source.text()),"Undo restores exact flow");

        String legacy=FilesLocal.open(Path.of("examples/activity-resource-legacy.puml")).text();
        var separate=scene(legacy);
        var m=separate.model();
        var resource=m.extras().getFirst();
        for(boolean reverse:List.of(false,true)){
            var command=reverse
                    ? Connections.plan(separate,resource,m.roots().get(2),DocumentMode.PROJECT)
                    : Connections.plan(separate,m.roots().get(1),resource,DocumentMode.PROJECT);
            var result=engine.prepare(separate,command.plan()).model();
            check(result.extras().isEmpty(),"Converted resource retained old overlay");
            check(result.source().text().contains(":Pod; <<pod>>\n' Комментарий к ответу"),
                    "Both drag directions must place the resource at the selected transition");
            check(!result.source().text().contains("@proplantuml"),"Conversion left old coordinates");
        }
        var locked=scene(legacy.replace("v1 draw rectangle","v1 draw /' @proplantuml v1 geom lock=1 '/ rectangle"));
        try {
            Connections.plan(locked,locked.model().roots().get(1),locked.model().extras().getFirst(),DocumentMode.PROJECT);
            throw new AssertionError("Conversion lost locked presentation data");
        } catch(IllegalArgumentException expected) { }
        var branch=scene(FilesLocal.open(Path.of("examples/activity-resource-branch.puml")).text());
        var decision=branch.model().roots().get(1);
        try {
            Connections.plan(branch,decision.left().getFirst(),decision.right().getFirst(),DocumentMode.PROJECT);
            throw new AssertionError("Gesture crossed a branch");
        } catch(IllegalArgumentException expected) { }
        System.out.println("OK: Activity connection ports, flow order, stale targets and resource conversion");
    }
}
