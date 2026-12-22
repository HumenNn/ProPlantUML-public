package proplantuml.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Offsets address the LF-normalized Swing text, in UTF-16 code units. */
public record Source(long revision, String text) {
    public static final int MAX_CHARS=2*1024*1024, MAX_LINES=20_000, MAX_COLUMN=8192;

    /** Check an LF-normalized insertion before Swing allocates its paragraph views. */
    public static boolean fits(String value,int remainingLines,int prefix,int suffix) {
        int start=0;
        for(int end;(end=value.indexOf('\n',start))>=0;start=end+1){
            if(++remainingLines>MAX_LINES || prefix+end-start>MAX_COLUMN)return false;
            prefix=0;
        }
        return prefix+value.length()-start+suffix<=MAX_COLUMN;
    }

    public record Span(int start, int end) {
        public Span {
            if (start < 0 || end < start) throw new IllegalArgumentException("Неверные границы текста");
        }
        public String in(String text) { return text.substring(start, end); }
    }

    public record Edit(Span at, String expected, String replacement) {}

    public Edit replace(int start, int end, String value) {
        return new Edit(new Span(start, end), text.substring(start, end), value);
    }

    private boolean boundary(int i) {
        if (i > text.length()) return false;
        if (i == 0 || i == text.length()) return true;
        char left = text.charAt(i - 1), right = text.charAt(i);
        return !(Character.isSurrogatePair(left, right) || left == '\r' && right == '\n');
    }

    public String apply(long current, List<Edit> edits) {
        if (revision != current) throw new IllegalArgumentException("Версия изменилась");
        var sorted = new ArrayList<>(edits);
        sorted.sort(Comparator.comparingInt((Edit e) -> e.at.start).reversed());
        var result = new StringBuilder(text);
        int next = text.length() + 1;
        for (Edit e : sorted) {
            Span s = e.at;
            if (s.start >= next || s.end > next || !boundary(s.start) || !boundary(s.end)
                    || !s.in(text).equals(e.expected))
                throw new IllegalArgumentException("Конфликт правок");
            result.replace(s.start, s.end, e.replacement);
            next = s.start;
        }
        return result.toString();
    }
}
