package proplantuml.confluence;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import proplantuml.core.Source;
import proplantuml.desktop.Painter;
import proplantuml.engine.DiagramEngine;
import proplantuml.engine.DocumentMode;
import proplantuml.confluence.DiagramRepository.Preview;

/** The same headless project drawing as the desktop PNG export. */
public final class ProjectRenderer implements DiagramRepository.Renderer {
    private final DiagramEngine engine=new DiagramEngine();

    @Override public Map<String,Preview> render(DiagramContent content)throws IOException{
        var result=new HashMap<String,Preview>();
        for(var sheet:content.sheets()){
            var base=engine.analyze(new Source(0,sheet.source()),DocumentMode.PROJECT);
            var view=base.withPresentation(sheet.presentation());
            result.put(sheet.id(),new Preview(Painter.png(view,1)));
        }
        return Map.copyOf(result);
    }
}
