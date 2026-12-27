package proplantuml.desktop;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import proplantuml.activity.Changes;
import proplantuml.session.History;
import proplantuml.engine.Presentation;
import proplantuml.storage.DiagramFile;
import proplantuml.storage.FilesLocal;
import proplantuml.storage.Recovery;
import proplantuml.storage.Pages;
import static proplantuml.desktop.PaletteChecks.*;

final class PresentationChecks {
    static void run() throws Exception {
        String legacy=FilesLocal.open(Path.of("examples/activity-resource-legacy.puml")).text();
        String original=legacy.replace(":Проверить запрос;\n",":Проверить запрос;\n:Проверить запрос;\n");
        var before=scene(original);
        var m=before.model();
        var action=m.roots().get(2);
        var pod=m.extras().getFirst();
        var data=Presentation.EMPTY.associate(m,action,pod).associate(m,pod,action);
        var link=data.links().getFirst();
        check(before.withPresentation(data).associations().size()==2,"Both association directions");
        check(data.endpoint(m,link.from())==action,"Second duplicate label");
        check(data.associate(m,action,pod).equals(data),"Duplicate link");

        // Insert an identical line exactly at the anchored row. It must not steal the link.
        int offset=m.offset(action.line());
        var insert=m.source().replace(offset,offset,m.line(action.line()).raw()+"\n");
        String typed=m.source().apply(m.source().revision(),List.of(insert));
        var rebased=data.rebase(m.source(),typed,List.of(insert),false);
        var typedModel=scene(typed).model();
        check(rebased.endpoint(typedModel,link.from()).line()==action.line()+1,"Edit interval anchors identical labels");
        var raw=m.line(action.line()).raw();
        var replace=m.source().replace(offset,offset+raw.length()+1,":Изменить;\n:Ответить;\n");
        String rewritten=m.source().apply(m.source().revision(),List.of(replace));
        var ambiguous=data.rebase(m.source(),rewritten,List.of(replace),false);
        var rewrittenModel=scene(rewritten).model();
        check(ambiguous.endpoint(rewrittenModel,link.from())==null,"Manual rewrite must not bind to a neighbour");
        check(ambiguous.rebind(rewrittenModel,link.from(),rewrittenModel.roots().get(2))
                .endpoint(rewrittenModel,link.from())==rewrittenModel.roots().get(2),"Explicit rebinding");

        var changes=new Changes(m);
        var deletion=changes.delete(action,0);
        String deleted=deletion.result(m.source().revision());
        var noLinks=data.rebase(m.source(),deleted,deletion.edits(),true);
        check(noLinks.isEmpty(),"Deleting a node removes both incident links");
        var history=new History();
        history.record(original,deleted,0,0,false,data,noLinks);
        var restored=history.step(deleted,true);
        check(restored.text().equals(original) && restored.presentation().equals(data),"Undo deletes text and links together");
        history.record(original,original,0,0,false,Presentation.EMPTY,data);
        check(history.step(original,true).presentation().isEmpty(),"Undo for an association without text edit");

        Path dir=Files.createTempDirectory("diagram-project-test").toRealPath();
        Path file=dir.resolve("diagram.ppdiagram");
        Path bundle=dir.resolve("two-tabs.pproject");
        try {
            var format=new FilesLocal.Document(original,"\r\n",true,null);
            byte[] encoded=DiagramFile.encode(format,original,data);
            FilesLocal.save(file,encoded,null);
            var project=DiagramFile.open(file);
            check(project.project() && project.document().text().equals(original)
                    && project.presentation().equals(data),"Open a saved project");
            FilesLocal.save(bundle,Pages.encodeDiagrams(List.of(project,
                    new DiagramFile.LanguageDocument(new FilesLocal.Document(legacy,"\n",false,null),Presentation.EMPTY,false))),null);
            var tabs=Pages.openDiagrams(bundle);
            check(tabs.getFirst().presentation().equals(data) && tabs.getLast().document().text().equals(legacy),
                    "Multi-tab snapshot must keep source and associations");
            var snapshot=new Recovery.Snapshot("test",file,FilesLocal.hash(encoded));
            check(snapshot.readDiagram().presentation().equals(data),"Recovery retains associations");
            var view=scene(project.document().text()).withPresentation(project.presentation());
            check(Svg.render(view).length>Svg.render(before).length,"SVG includes associations");
            try {
                FilesLocal.save(file,encoded,"stale-edit");
                throw new AssertionError("An external change would be overwritten");
            } catch(java.io.IOException expected) { }
            check(DiagramFile.open(file).presentation().equals(data),"Project survives conflict");
            try {
                DiagramFile.decode(new FilesLocal.Document("ProPlantUML-diagram-9\n0 0\n"+original,"\n",false,null));
                throw new AssertionError("Future versions must be rejected");
            } catch(java.io.IOException expected) { }
        }finally{
            Files.deleteIfExists(bundle);
            Files.deleteIfExists(file);
            Files.deleteIfExists(dir);
        }
        System.out.println("OK: project associations, duplicate labels, undo, recovery, conflict and export");
    }
}
