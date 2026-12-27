package proplantuml.activity;

import java.util.regex.Pattern;
import proplantuml.core.Source;
import proplantuml.activity.Model.*;
import static proplantuml.activity.Model.State.*;
import static proplantuml.activity.ParseNodes.bad;

/** Dispatches complete documents to the supported PlantUML profile. */
public final class Parser {
    private Parser(){}
    public static final Pattern POS=LegacyMetadata.POS;
    public static final String DRAW=LegacyMetadata.DRAW;

    public static Model parse(Source source){return parse(source,false);}
    public static Model a1(Source source){return parse(source,true);}

    private static Model parse(Source source,boolean a1){
        var scan=SourceScanner.scan(source,a1);
        var lines=scan.lines();
        var tokens=scan.tokens();
        if(tokens.isEmpty() || !tokens.getFirst().code().equals("@startuml"))
            throw new Problem(INVALID,0,"Начните с @startuml");
        if(!tokens.getLast().code().equals("@enduml"))
            throw new Problem(INVALID,lines.size()-1,"Добавьте @enduml");
        Line first=tokens.get(1);
        boolean mixed=first.code().equals("allowmixing");
        Model model;
        if(!a1 && (mixed || first.code().equals("@enduml") || GraphReader.sequenceStart(first) || GraphReader.component(first))){
            for(Line line:lines)if(line.lane())throw bad(UNSUPPORTED,line,"Дорожки доступны для Activity");
            boolean sequence=!mixed && GraphReader.sequenceStart(first);
            var body=tokens.subList(mixed?2:1,tokens.size()-1);
            var graph=sequence?GraphReader.sequence(body):GraphReader.components(body);
            model=new Model(source,sequence?Profile.SEQUENCE:Profile.COMPONENT,lines,graph);
        }else model=new ActivityReader(source,scan,a1).read();
        return a1?model:LegacyMetadata.finish(model,scan);
    }
}
