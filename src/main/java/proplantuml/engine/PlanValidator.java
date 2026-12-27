package proplantuml.engine;

import java.util.Objects;
import proplantuml.activity.Model;
import proplantuml.activity.Changes.Plan;
import proplantuml.core.Source;

/** Compare the candidate produced by one atomic text plan before publishing it. */
final class PlanValidator {
    private PlanValidator(){}

    static Source apply(Model base,Plan plan){
        if(plan.base()!=base.source())throw new IllegalArgumentException("Версия изменилась");
        String text=plan.result(base.source().revision());
        return new Source(base.source().revision()+1,text);
    }

    static void validate(Model before,Model after,Plan plan,DocumentMode mode){
        if(mode==DocumentMode.STRICT && (before.profile()!=after.profile() || before.mixed()!=after.mixed()))
            throw new IllegalArgumentException("Операция меняет профиль диаграммы");
        if(plan.geometry() && (before.profile()!=after.profile() || !statements(before).equals(statements(after))))
            throw new IllegalArgumentException("Изменение оформления затронуло алгоритм");
    }

    private static java.util.List<String> statements(Model diagram){
        return diagram.lines().stream().map(line->{
            if(line.comment() || line.code().isEmpty())return null;
            return (line.drawingPrefix()!=0?"draw ":"")+line.code();
        }).filter(Objects::nonNull).toList();
    }
}
