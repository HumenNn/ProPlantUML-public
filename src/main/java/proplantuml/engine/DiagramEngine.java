package proplantuml.engine;

import proplantuml.activity.Changes.Plan;
import proplantuml.activity.Model;
import proplantuml.activity.Model.Problem;
import proplantuml.activity.Model.State;
import proplantuml.activity.Parser;
import proplantuml.core.Source;
import proplantuml.layout.Layout;
import proplantuml.layout.Placement;
import proplantuml.layout.Scene;

/** Parsing and command preparation can run outside the UI thread. */
public final class DiagramEngine {
    public Scene analyze(Source source) {
        return analyze(source, DocumentMode.PROJECT);
    }

    public Scene analyze(Source source, DocumentMode mode) {
        return Layout.create(parse(source, mode));
    }

    public Scene prepare(Scene before, Plan plan) {
        return prepare(before, plan, DocumentMode.PROJECT);
    }

    public Scene prepare(Scene before, Plan plan, DocumentMode mode) {
        if (!belongsTo(before, plan)) throw new IllegalArgumentException("Версия изменилась");
        if (mode == DocumentMode.STRICT) checkMetadata(before.model());
        Model after = parse(PlanValidator.apply(before.model(),plan),mode);
        PlanValidator.validate(before.model(),after,plan,mode);
        return Layout.create(after);
    }

    public Plan plan(Scene scene, DiagramCommand command, DocumentMode mode) {
        if (mode == DocumentMode.STRICT) checkMetadata(scene.model());
        return switch (command) {
            case DiagramCommand.InsertStep insert -> insertStep(scene,insert,mode);
            case DiagramCommand.MoveStep move -> {
                checkSlot(scene,move.slot());
                if(move.node().kind()!=Model.Kind.ACTION || scene.model().all().stream().noneMatch(n->n==move.node()))
                    throw new IllegalArgumentException("Выберите действие на текущей диаграмме");
                yield new proplantuml.activity.Changes(scene.model()).move(move.node(),move.slot());
            }
        };
    }

    private Plan insertStep(Scene scene,DiagramCommand.InsertStep insert,DocumentMode mode){
        if(insert.stencil()!=proplantuml.activity.Stencil.ACTION)
            return Placement.insertResource(scene,insert.stencil(),insert.slot(),insert.label(),mode);
        checkSlot(scene,insert.slot());
        return new proplantuml.activity.Changes(scene.model()).insert(insert.slot(),
                ":"+proplantuml.activity.Changes.field(insert.label(),";")+";");
    }

    private static void checkSlot(Scene scene,proplantuml.activity.Changes.Slot slot){
        if(scene.model().profile()!=Model.Profile.ACTIVITY || slot==null ||
                scene.edges().stream().noneMatch(edge->slot.equals(edge.slot())))
            throw new IllegalArgumentException("Выберите стрелку потока Activity");
    }

    private static Model parse(Source source, DocumentMode mode) {
        Model model = Parser.parse(source);
        if (mode == DocumentMode.STRICT) checkMetadata(model);
        return model;
    }

    private static void checkMetadata(Model model) {
        for (var line : model.lines()) {
            if (line.drawingPrefix() != 0 || line.pin() != null || line.geom().length() != 0
                    || line.decoration().length() != 0 || line.code().startsWith("' @proplantuml")) {
                throw new Problem(State.BLOCKED, line.index(),
                        "Строгий PlantUML не сохраняет служебные данные ProPlantUML");
            }
        }
    }

    /** Snapshot identity distinguishes tabs even when both contain the same text and revision. */
    public boolean belongsTo(Scene scene, Plan plan) {
        return scene != null && scene.model().source() == plan.base();
    }

    /** The owner of a document calls this before publishing a completed background job. */
    public boolean isCurrent(Source snapshot, long revision, String text) {
        return snapshot.revision() == revision && snapshot.text().equals(text);
    }
}
