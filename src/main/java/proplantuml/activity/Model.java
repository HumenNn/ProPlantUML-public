package proplantuml.activity;

import proplantuml.core.Source;
import java.util.List;
import java.util.Optional;

public record Model(Source source, Profile profile, List<Line> lines, List<Node> roots, List<Node> extras) {
    public Model(Source s,Profile p,List<Line> lines,List<Node> roots){this(s,p,lines,roots,List.of());}
    public List<Node> graph(){
        return profile==Profile.COMPONENT?roots:extras;
    }
    public boolean mixed(){return lines.stream().anyMatch(l->l.code().equals("allowmixing"));}
    public int endRow(){return lines.stream().filter(l->l.code().equals("@enduml")).findFirst().orElseThrow().index();}
    public enum Profile { ACTIVITY, SEQUENCE, COMPONENT }
    public enum Kind { START, STOP, ACTION, IF, WHILE, FORK, PARTICIPANT, MESSAGE, COMPONENT, LINK, FRAGMENT, OPERAND, END }
    public enum State { READY, INVALID, UNSUPPORTED, BLOCKED }
    public record Pin(int x, int y) {
        public Pin {
            if (Math.abs((long)x)>100000 || Math.abs((long)y)>100000)
                throw new IllegalArgumentException("Координата за пределами холста");
        }
        public String marker() { return "/' @proplantuml v1 xy " + x + " " + y + " '/ "; }
    }
    public record Line(int index, int offset, String raw, String indent, String code, Pin pin, Appearance.Prefix decoration, Geometry geom, int drawingPrefix) {
        public int styleStart(){return offset + indent.length()+drawingPrefix+geom.length();}
        public Appearance style(Appearance.Part part){return decoration.styles().getOrDefault(part,Appearance.DEFAULT);}
        public int start() { return styleStart()+decoration.length(); }
        public int codeStart() { return offset + raw.stripTrailing().length() - code.length(); }
        public int end() { return offset + raw.length(); }
        public boolean lane() { return code.length()>2 && code.startsWith("|") && code.endsWith("|"); }
        public boolean comment() { return code.startsWith("'"); }
    }

    /** 'middle' addresses else / fork again. A decision without else uses -1. */
    public record Node(Kind kind, int line, int last, int middle, String label, String a, String b,
                       List<Node> left, List<Node> right, Stencil activityResource, boolean implicitParticipant) {
        public Node(Kind kind, int line, int last, int middle, String label, String a, String b,
                    List<Node> left, List<Node> right, Stencil activityResource) {
            this(kind,line,last,middle,label,a,b,left,right,activityResource,false);
        }
        public Node(Kind kind, int line, int last, int middle, String label, String a, String b,
                    List<Node> left, List<Node> right) {
            this(kind,line,last,middle,label,a,b,left,right,null);
        }
        public Node {
            left = List.copyOf(left);
            right = List.copyOf(right);
        }
        public boolean group() { return last > line; }
        public boolean pinnedKind() { return kind == Kind.ACTION || kind == Kind.IF || kind == Kind.WHILE; }
        public boolean endpoint() { return kind == Kind.PARTICIPANT || kind == Kind.COMPONENT; }
        public boolean relation() { return kind == Kind.MESSAGE || kind == Kind.LINK; }
        public String arrow(Model m){
            String expr=m.line(line).code.split(":",2)[0].strip();
            return expr.substring(a.length(),expr.length()-b.length()).strip();
        }
        public boolean dashed(Model m) {
            String arrow = arrow(m);
            return kind == Kind.LINK ? arrow.contains(".") : arrow.contains("-->");
        }
        public boolean terminal() {
            return kind == Kind.STOP || kind == Kind.IF && closed(left) && closed(right);
        }
        public static boolean closed(List<Node> nodes) {
            return !nodes.isEmpty() && nodes.getLast().terminal();
        }
    }

    public Model {
        lines = List.copyOf(lines);
        roots = List.copyOf(roots);
        extras = List.copyOf(extras);
    }

    public Line line(int index) { return lines.get(index); }
    public int offset(int index) { return index == lines.size() ? source.text().length() : line(index).offset; }
    public String ownerAt(int index) {
        for(int i=Math.min(index,lines.size()-1);i>=0;i--) {
            Line line=line(i);
            if(line.lane())return line.code.substring(1,line.code.length()-1).strip();
        }
        return "";
    }
    public int attached(int index) {
        while (index > 0 && line(index-1).comment()) index--;
        return index;
    }
    public Optional<Node> at(int line) { return find(roots,line).or(()->find(extras,line)); }
    private static Optional<Node> find(List<Node> nodes,int row) {
        for (var n : nodes) {
            if(n.implicitParticipant())continue;
            if (row==n.line || row==n.middle || row==n.last) return Optional.of(n);
            if (row>n.line && row<n.last)
                return find(n.middle>=0 && row>n.middle ? n.right : n.left,row);
        }
        return Optional.empty();
    }
    public List<Node> all() {
        var result = new java.util.ArrayList<Node>();
        flatten(roots, result);
        result.addAll(extras);
        return List.copyOf(result);
    }
    private static void flatten(List<Node> nodes,List<Node> result) {
        for (Node node : nodes) {
            result.add(node);
            flatten(node.left,result);
            flatten(node.right,result);
        }
    }
    public static final class Problem extends IllegalArgumentException {
        public final State state;
        public final int row;
        public Problem(State state, int row, String message) {
            super(message);
            this.state=state;
            this.row=row;
        }
    }
}
