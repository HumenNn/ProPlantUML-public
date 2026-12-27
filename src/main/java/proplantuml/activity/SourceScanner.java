package proplantuml.activity;

import proplantuml.core.Source;
import proplantuml.activity.Model.*;
import java.util.*;
import static proplantuml.activity.Model.State.*;

import static proplantuml.activity.ParseNodes.*;

/** Bounded scanner retaining offsets, complete rows and comments. */
final class SourceScanner {
    private SourceScanner(){}
    record Scan(List<Line> lines,List<Line> tokens,List<Line> drawings) {}
    static Scan scan(Source source,boolean strictA1) {
        List<Line> lines=new ArrayList<>(), tokens=new ArrayList<>(), drawings=new ArrayList<>();
        String text=source.text();
        if (text.length()>Source.MAX_CHARS) throw new Problem(BLOCKED,0,"Слишком большой документ");
        int offset=0;
        while (offset<=text.length()) {
            int end=text.indexOf('\n',offset);
            if(end<0) end=text.length();
            int i=lines.size();
            if (i>=Source.MAX_LINES || end-offset>Source.MAX_COLUMN) throw new Problem(BLOCKED,i,"Превышен лимит строк или длины строки");
            String raw=text.substring(offset,end);
            String indent=raw.substring(0,raw.length()-raw.stripLeading().length());
            String code=raw.strip();
            Line line=LegacyMetadata.readLine(i,offset,raw,indent,code,strictA1);
            code=line.code();
            boolean drawing=line.drawingPrefix()!=0;
            lines.add(line);
            if (raw.chars().anyMatch(ch->(Character.isISOControl(ch) && ch!='\t')
                    || (ch>=0x202a && ch<=0x202e) || (ch>=0x2066 && ch<=0x2069)))
                throw bad(UNSUPPORTED,line,"Управляющие символы не поддерживаются");
            if(drawing && (code.isBlank() || line.comment() || line.lane()))throw bad(INVALID,line,"Пустая фигура");
            if (!code.isBlank() && !line.comment()) {
                String lower=code.toLowerCase(Locale.ROOT);
                if (code.startsWith("!") || code.contains("[[") || lower.contains("<img")
                        || lower.contains("<image") || code.matches(".*%[a-zA-Z_]+\\(.*"))
                    throw bad(BLOCKED,line,"Директивы и активные вставки отключены");
                if (code.contains("/'") || code.contains("'/") || code.indexOf('\0')>=0)
                    throw bad(UNSUPPORTED,line,"Неподдерживаемая разметка");
                if(drawing)drawings.add(line);
                else if(strictA1 || !line.lane())tokens.add(line);
                if(tokens.size()+drawings.size()>1002) throw bad(BLOCKED,line,"Более 1000 операторов");
            }
            offset=end+1;
        }
        return new Scan(List.copyOf(lines),List.copyOf(tokens),List.copyOf(drawings));
    }

}
