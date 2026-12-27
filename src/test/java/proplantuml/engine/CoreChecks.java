package proplantuml.engine;

import proplantuml.activity.Stencil;
import proplantuml.core.Source;

public final class CoreChecks {
    public static void main(String[] args){
        var engine=new DiagramEngine();
        var input=new Source(0,"@startuml\nstart\n:Request;\nstop\n@enduml\n");
        var scene=engine.analyze(input,DocumentMode.STRICT);
        var slot=scene.edges().getLast().slot();
        var command=new DiagramCommand.InsertStep(slot,Stencil.POD,"Pod");
        var output=engine.prepare(scene,engine.plan(scene,command,DocumentMode.STRICT),DocumentMode.STRICT);
        if(!output.model().source().text().equals("@startuml\nstart\n:Request;\n:Pod;\nstop\n@enduml\n"))
            throw new AssertionError("Unexpected pure core result");
        System.out.println("OK: independent diagram core");
    }
}
