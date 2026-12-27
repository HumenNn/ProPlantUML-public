package proplantuml.desktop;

import proplantuml.activity.Changes;
import proplantuml.core.Source;
import proplantuml.engine.DiagramEngine;
import proplantuml.engine.DocumentMode;

final class EngineChecks {
    static void run() throws java.io.IOException {
        var implicit=PaletteChecks.scene(java.nio.file.Files.readString(
                java.nio.file.Path.of("examples/sequence-implicit.puml")));
        PaletteChecks.check(implicit.boxes().stream().filter(b->b.node().implicitParticipant())
                .map(b->b.node().a()).distinct().count()==2 && implicit.edges().size()==2,"Implicit participants");
        for(String name:java.util.List.of("activity-end","components-simple"))
            PaletteChecks.check(!PaletteChecks.scene(java.nio.file.Files.readString(
                    java.nio.file.Path.of("examples/"+name+".puml"))).edges().isEmpty(),name);
        var engine = new DiagramEngine();
        String text = "@startuml\nstart\n:Request;\nstop\n@enduml\n";
        var first = engine.analyze(new Source(1, text));
        var second = engine.analyze(new Source(1, text));
        var changes = new Changes(first.model());
        var plan = changes.insert(changes.before(first.model().roots().getLast()), ":Reply;");
        var prepared = engine.prepare(first, plan, DocumentMode.STRICT);
        var action = first.model().roots().get(1);
        var geometry = changes.pin(action, new proplantuml.activity.Model.Pin(20, 45));
        try {
            engine.prepare(first, geometry, DocumentMode.STRICT);
            throw new AssertionError("Strict mode accepted coordinates through the engine");
        } catch (proplantuml.activity.Model.Problem expected) {
            PaletteChecks.check(expected.state == proplantuml.activity.Model.State.BLOCKED, expected);
        }
        PaletteChecks.check(engine.prepare(first, geometry).model().line(2).pin() != null,
                "Project mode lost coordinates");
        PaletteChecks.check(prepared.model().source().text().contains(":Reply;"), "Prepared edit missing");
        for(var base:java.util.List.of(first,engine.analyze(new Source(1,"@startuml\n[Request] as API\n@enduml\n")))){
            var original=base.model().source();
            int offset=original.text().indexOf("Request");
            var fakeGeometry=new Changes.Plan(original,java.util.List.of(
                    original.replace(offset,offset+"Request".length(),"Another")),true,0);
            try{
                engine.prepare(base,fakeGeometry);
                throw new AssertionError("A geometry plan changed the meaning of the diagram");
            }catch(IllegalArgumentException expected){ }
        }
        var random=new java.util.Random(7126);
        for(int i=0;i<32;i++){
            int branch=random.nextInt(2);
            String caseText="@startuml\nstart\nif (Ok?) then (yes)\n  ' note\n  :left;\nelse (no)\n  :right;\nendif\nstop\n@enduml\n";
            var base=engine.analyze(new Source(i,caseText));
            int row=branch==0?3:6;
            var slot=base.edges().stream().map(e->e.slot()).filter(t->t!=null && t.row()==row).findFirst().orElseThrow();
            var edit=engine.plan(base,new proplantuml.engine.DiagramCommand.InsertStep(slot,
                    proplantuml.activity.Stencil.POD,"Pod"),DocumentMode.STRICT);
            var revised=engine.prepare(base,edit,DocumentMode.STRICT).model();
            int at=base.model().offset(row);
            PaletteChecks.check(revised.source().text().equals(caseText.substring(0,at)+"  :Pod;\n"+caseText.substring(at)),
                    "Exactly one insertion with preserved trivia");
            var updated=revised.roots().get(1);
            PaletteChecks.check(updated.left().size()==(branch==0?2:1) && updated.right().size()==(branch==1?2:1),
                    "Insertion chose the wrong branch");
        }
        PaletteChecks.check(engine.isCurrent(plan.base(), 1, text), "Current result discarded");
        PaletteChecks.check(!engine.isCurrent(plan.base(), 2, text), "Stale result accepted");
        try {
            engine.prepare(second, plan);
            throw new AssertionError("Another tab accepted a plan with the same revision and text");
        } catch (IllegalArgumentException expected) {
            PaletteChecks.check(second.model().source().text().equals(text), "Other tab was edited");
        }
    }
}
