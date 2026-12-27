package proplantuml.engine;

import proplantuml.activity.Changes.Slot;
import proplantuml.activity.Stencil;
import proplantuml.activity.Model.Node;

/** The caller selects targets from the scene. The engine resolves them against that snapshot. */
public sealed interface DiagramCommand permits DiagramCommand.InsertStep, DiagramCommand.MoveStep {
    record MoveStep(Node node, Slot slot) implements DiagramCommand {}
    record InsertStep(Slot slot, Stencil stencil, String label) implements DiagramCommand {}
}
